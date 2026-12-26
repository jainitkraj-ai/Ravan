package com.example.core

import kotlin.math.ln

enum class RagSourceKind(val label: String) {
    CHAT_CODE("Chat Code"),
    CHAT_MESSAGE("Chat Message"),
    PROJECT_FILE("Project File"),
    MEMORY_NOTE("Memory Note"),
    BRANCH_SUMMARY("Branch Context")
}

data class RagSourceDocument(
    val sourceLabel: String,
    val sourceKind: RagSourceKind,
    val text: String
)

data class RagChunk(
    val id: String,
    val sourceLabel: String,
    val sourceKind: RagSourceKind,
    val startLine: Int,
    val endLine: Int,
    val symbolName: String?,
    val text: String,
    val isCode: Boolean
) {
    val lineRangeLabel: String
        get() = if (startLine == endLine) "L$startLine" else "L$startLine–L$endLine"
}

data class RagSymbolRef(
    val symbol: String,
    val sourceLabel: String,
    val lineNumber: Int,
    val preview: String,
    val isDefinition: Boolean
)

data class RagHit(
    val chunk: RagChunk,
    val score: Float,
    val matchedTerms: List<String>,
    val matchReasons: List<String>
)

data class RagRelatedNote(
    val sourceLabel: String,
    val sourceKind: RagSourceKind,
    val excerpt: String,
    val matchedTerms: List<String>
)

data class RagQueryResult(
    val query: String,
    val parsedLineRange: IntRange?,
    val totalChunksIndexed: Int,
    val totalLinesIndexed: Int,
    val hits: List<RagHit>,
    val symbolRefs: List<RagSymbolRef>,
    val relatedNotes: List<RagRelatedNote>,
    val contextPacket: String,
    val latencyMs: Long
)

/**
 * Pure Kotlin, zero-network Offline Hybrid RAG Engine.
 * Combines:
 * - Code-aware overlapping chunking with preserved line numbers
 * - Exact line-number & range lookup (e.g. "line 482", "lines 450-490", "L482")
 * - Symbol definition & usage cross-referencing
 * - BM25-inspired keyword + fuzzy retrieval
 * - Linked "why I used it" recall from earlier chat messages, branch summaries, and memory notes
 * - Compact Context Packet builder ready to feed directly into a local .gguf model (llama.cpp)
 */
object LocalRagEngine {
    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "what", "when", "where",
        "which", "your", "into", "about", "there", "their", "would", "could", "should", "also",
        "then", "than", "line", "lines", "show", "find", "explain", "code", "used", "using",
        "why", "did", "was", "were", "are", "is", "it", "in", "on", "to", "of", "at", "by", "as",
        "an", "my", "me", "we", "you", "kya", "kyu", "kyun", "mera", "meri", "hai", "tha", "batao",
        "samjhao", "dikhhao", "dikhao", "rag", "recall", "search", "check", "look", "need", "want"
    )

    private val lineRangeRegex = Regex(
        """(?i)(?:\blines?\s*#?\s*(\d{1,6})\s*(?:-|–|to|\.\.)\s*(\d{1,6})|\blines?\s*#?\s*(\d{1,6})|\bL(\d{1,6})(?:\s*[-–]\s*L?(\d{1,6}))?\b)"""
    )

    private val defRegex = Regex(
        """^\s*(?:(?:public|private|protected|internal|override|suspend|open|inline|data|sealed|abstract|async|export|static|final)\s+)*(?:fun|class|interface|object|enum\s+class|def|function|const|let|var|val|struct|type)\s+([A-Za-z_][A-Za-z0-9_]*)"""
    )

    private val identifierRegex = Regex("""[A-Za-z_][A-Za-z0-9_]{2,}""")

    fun isRagQuery(rawPrompt: String): Boolean {
        val low = rawPrompt.trim().lowercase()
        if (low.isBlank() || low.length > 260) return false
        if (low.startsWith("rag:") || low.startsWith("/rag") || low.startsWith("recall:") || low.startsWith("lookup:")) return true
        if (lineRangeRegex.containsMatchIn(rawPrompt) &&
            (low.contains("line") || low.contains("why") || low.contains("explain") || low.contains("show") || low.contains("what") || low.matches(Regex("""^l\d+(?:[-–]l?\d+)?$""")))
        ) {
            return true
        }
        val triggers = listOf(
            "where is ", "where did i ", "why did i use ", "why i use ", "why is ",
            "find definition", "find usage", "usages of ", "references to ", "show line"
        )
        return triggers.any { low.startsWith(it) }
    }

    fun parseLineRange(query: String): IntRange? {
        val m = lineRangeRegex.find(query) ?: return null
        val rangeStart = m.groups[1]?.value?.toIntOrNull()
        val rangeEnd = m.groups[2]?.value?.toIntOrNull()
        val singleLine = m.groups[3]?.value?.toIntOrNull()
        val lStart = m.groups[4]?.value?.toIntOrNull()
        val lEnd = m.groups[5]?.value?.toIntOrNull()
        return when {
            rangeStart != null && rangeEnd != null -> {
                val a = minOf(rangeStart, rangeEnd).coerceAtLeast(1)
                val b = maxOf(rangeStart, rangeEnd).coerceAtLeast(a)
                a..b
            }
            singleLine != null -> singleLine.coerceAtLeast(1)..singleLine.coerceAtLeast(1)
            lStart != null -> {
                val end = (lEnd ?: lStart).coerceAtLeast(lStart)
                lStart.coerceAtLeast(1)..end
            }
            else -> null
        }
    }

    fun query(
        rawQuery: String,
        documents: List<RagSourceDocument>,
        maxHits: Int = 5,
        contextPaddingLines: Int = 4
    ): RagQueryResult {
        val startMs = System.currentTimeMillis()
        val cleanQuery = rawQuery.trim()
            .removePrefix("rag:").removePrefix("RAG:")
            .removePrefix("/rag").removePrefix("recall:").removePrefix("lookup:")
            .trim()
        val lineRange = parseLineRange(cleanQuery)
        val qLower = cleanQuery.lowercase()
        val queryTokens = tokenizeMeaningful(cleanQuery)
        val candidateSymbols = extractCandidateSymbols(cleanQuery)

        // 1. Index documents into line-numbered code-aware chunks
        val allChunks = mutableListOf<RagChunk>()
        var totalLines = 0
        documents.forEachIndexed { docIdx, doc ->
            val trimmed = doc.text.trim()
            if (trimmed.isNotEmpty()) {
                totalLines += doc.text.lines().size
                allChunks += chunkDocument(doc, docIdx)
            }
        }

        if (allChunks.isEmpty()) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            return RagQueryResult(
                query = cleanQuery,
                parsedLineRange = lineRange,
                totalChunksIndexed = 0,
                totalLinesIndexed = 0,
                hits = emptyList(),
                symbolRefs = emptyList(),
                relatedNotes = emptyList(),
                contextPacket = "No indexed chat messages, code blocks, or project files yet.",
                latencyMs = latency
            )
        }

        // 2. Build document-frequency table for BM25-like IDF weighting
        val chunkTokensList = allChunks.map { tokenizeMeaningful(it.text + " " + it.sourceLabel + " " + (it.symbolName.orEmpty())) }
        val docCount = allChunks.size.toDouble()
        val avgLen = chunkTokensList.map { it.size }.average().coerceAtLeast(1.0)
        val dfMap = mutableMapOf<String, Int>()
        chunkTokensList.forEach { toks ->
            toks.toSet().forEach { t -> dfMap[t] = (dfMap[t] ?: 0) + 1 }
        }

        fun idf(term: String): Double {
            val df = dfMap[term] ?: 0
            return ln(((docCount - df + 0.5) / (df + 0.5)) + 1.0).coerceAtLeast(0.1)
        }

        // 3. Exact line-range slice extraction across long code documents
        val lineHits = mutableListOf<RagHit>()
        if (lineRange != null) {
            val expandedStart = (lineRange.first - contextPaddingLines).coerceAtLeast(1)
            val expandedEnd = lineRange.last + contextPaddingLines
            documents
                .filter { it.sourceKind == RagSourceKind.CHAT_CODE || it.sourceKind == RagSourceKind.PROJECT_FILE || it.text.lines().size >= lineRange.first }
                .forEachIndexed { idx, doc ->
                    val lines = doc.text.lines()
                    if (lineRange.first <= lines.size) {
                        val sliceStart = expandedStart.coerceAtMost(lines.size)
                        val sliceEnd = expandedEnd.coerceAtMost(lines.size)
                        val numbered = buildString {
                            for (lnNum in sliceStart..sliceEnd) {
                                val marker = if (lnNum in lineRange) ">>" else "  "
                                append("$marker ${lnNum.toString().padStart(4)}: ${lines[lnNum - 1]}\n")
                            }
                        }.trimEnd()
                        val focusText = lines.subList(
                            (lineRange.first - 1).coerceIn(0, lines.lastIndex),
                            lineRange.last.coerceIn(1, lines.size)
                        ).joinToString(" ")
                        val lineSymbols = extractCandidateSymbols(focusText).filter { it !in candidateSymbols }
                        val reasons = listOf("Exact line match (${formatRange(lineRange)})")
                        lineHits += RagHit(
                            chunk = RagChunk(
                                id = "exact_${idx}_${lineRange.first}",
                                sourceLabel = doc.sourceLabel,
                                sourceKind = doc.sourceKind,
                                startLine = sliceStart,
                                endLine = sliceEnd,
                                symbolName = defRegex.find(focusText)?.groupValues?.getOrNull(1),
                                text = numbered,
                                isCode = true
                            ),
                            score = 120f + if (doc.sourceKind == RagSourceKind.CHAT_CODE || doc.sourceKind == RagSourceKind.PROJECT_FILE) 20f else 0f,
                            matchedTerms = (listOf("L${lineRange.first}") + lineSymbols.take(3)).distinct(),
                            matchReasons = reasons
                        )
                    }
                }
        }

        // 4. Score all chunks with BM25 + exact phrase + symbol + fuzzy matching
        val k1 = 1.4
        val b = 0.72
        val bm25Hits = mutableListOf<RagHit>()
        allChunks.forEachIndexed { idx, chunk ->
            val toks = chunkTokensList[idx]
            val chunkLower = chunk.text.lowercase()
            val tfMap = toks.groupingBy { it }.eachCount()
            var score = 0.0
            val matched = mutableListOf<String>()
            val reasons = mutableListOf<String>()

            if (qLower.length >= 4 && !lineRangeOnlyQuery(cleanQuery) && chunkLower.contains(qLower)) {
                score += 18.0
                reasons += "Exact phrase"
            }

            if (lineRange != null && chunk.startLine <= lineRange.last && chunk.endLine >= lineRange.first &&
                (chunk.sourceKind == RagSourceKind.CHAT_CODE || chunk.sourceKind == RagSourceKind.PROJECT_FILE)
            ) {
                score += 24.0
                reasons += "Contains ${formatRange(lineRange)}"
            }

            queryTokens.forEach { qt ->
                val exactTf = tfMap[qt] ?: 0
                if (exactTf > 0) {
                    val termIdf = idf(qt)
                    val norm = exactTf * (k1 + 1.0) / (exactTf + k1 * (1.0 - b + b * (toks.size / avgLen)))
                    score += termIdf * norm * 5.0
                    matched += qt
                } else if (qt.length >= 4 && toks.any { AdvancedAnalysisEngine.isFuzzyMatch(qt, it) }) {
                    score += idf(qt) * 1.8
                    matched += "$qt~"
                }
            }

            candidateSymbols.forEach { sym ->
                if (chunk.symbolName?.equals(sym, ignoreCase = true) == true) {
                    score += 14.0
                    reasons += "Defines `$sym`"
                    if (sym !in matched) matched += sym
                } else if (Regex("""\b${Regex.escape(sym)}\b""").containsMatchIn(chunk.text)) {
                    score += 6.0
                    if (sym !in matched) matched += sym
                }
            }

            if (chunk.sourceKind == RagSourceKind.BRANCH_SUMMARY && score > 0.0) {
                score += 2.5
                reasons += "Branch context"
            }

            if (score >= 1.5) {
                val numbered = if (chunk.isCode) formatNumberedBlock(chunk.text, chunk.startLine) else chunk.text
                bm25Hits += RagHit(
                    chunk = chunk.copy(text = numbered),
                    score = score.toFloat(),
                    matchedTerms = matched.distinct().take(6),
                    matchReasons = reasons.distinct().ifEmpty { listOf("BM25 keyword match") }
                )
            }
        }

        val combinedHits = (lineHits + bm25Hits)
            .sortedByDescending { it.score }
            .distinctBy { "${it.chunk.sourceLabel}_${it.chunk.startLine}_${it.chunk.endLine}" }
            .take(maxHits)

        // 5. Gather symbols from query + top hit lines to trace definitions, usages, and "why" notes
        val activeSymbols = buildList {
            addAll(candidateSymbols)
            lineHits.take(2).forEach { hit ->
                hit.chunk.text.lines()
                    .filter { it.startsWith(">>") }
                    .forEach { focusLine ->
                        addAll(extractCandidateSymbols(focusLine.substringAfter(":", focusLine)))
                    }
            }
        }.map { it.trim() }
            .filter { it.length >= 3 && it.lowercase() !in stopWords }
            .distinctBy { it.lowercase() }
            .take(5)

        val symbolRefs = findSymbolReferences(activeSymbols, documents, maxRefs = 10)

        // 6. Recall related non-code notes / earlier discussion explaining "why I used it"
        val whyTerms = (queryTokens + activeSymbols.map { it.lowercase() }).distinct().take(8)
        val relatedNotes = findRelatedNotes(whyTerms, documents, maxNotes = 4)

        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val packet = buildContextPacket(
            query = cleanQuery,
            lineRange = lineRange,
            hits = combinedHits,
            symbolRefs = symbolRefs,
            relatedNotes = relatedNotes
        )

        return RagQueryResult(
            query = cleanQuery,
            parsedLineRange = lineRange,
            totalChunksIndexed = allChunks.size,
            totalLinesIndexed = totalLines,
            hits = combinedHits,
            symbolRefs = symbolRefs,
            relatedNotes = relatedNotes,
            contextPacket = packet,
            latencyMs = latency
        )
    }

    private fun lineRangeOnlyQuery(q: String): Boolean {
        val stripped = lineRangeRegex.replace(q, "").trim().lowercase()
        val words = stripped.split(Regex("""\s+""")).filter { it.isNotBlank() && it !in stopWords }
        return words.isEmpty()
    }

    private fun chunkDocument(doc: RagSourceDocument, docIdx: Int): List<RagChunk> {
        val lines = doc.text.lines()
        val isCodeDoc = doc.sourceKind == RagSourceKind.CHAT_CODE ||
            doc.sourceKind == RagSourceKind.PROJECT_FILE ||
            looksLikeCodeBlock(doc.text)

        if (!isCodeDoc || lines.size <= 36) {
            val sym = defRegex.find(doc.text)?.groupValues?.getOrNull(1)
            return listOf(
                RagChunk(
                    id = "c_${docIdx}_1",
                    sourceLabel = doc.sourceLabel,
                    sourceKind = doc.sourceKind,
                    startLine = 1,
                    endLine = lines.size.coerceAtLeast(1),
                    symbolName = sym,
                    text = doc.text,
                    isCode = isCodeDoc
                )
            )
        }

        // Code-aware overlapping chunker preserving exact 1-based line numbers
        val chunks = mutableListOf<RagChunk>()
        val targetLines = 32
        val overlap = 6
        var startIdx = 0
        var chunkNum = 1
        while (startIdx < lines.size) {
            var endIdx = (startIdx + targetLines).coerceAtMost(lines.size)
            // Try to snap chunk end near a blank line or function boundary for cleaner code blocks
            if (endIdx < lines.size) {
                for (probe in endIdx downTo (startIdx + targetLines / 2).coerceAtLeast(startIdx + 1)) {
                    val line = lines[probe - 1]
                    if (line.isBlank() || defRegex.containsMatchIn(line)) {
                        endIdx = if (defRegex.containsMatchIn(line) && probe > startIdx + 1) probe - 1 else probe
                        break
                    }
                }
            }
            val sliceText = lines.subList(startIdx, endIdx).joinToString("\n")
            val sym = lines.subList(startIdx, endIdx)
                .firstNotNullOfOrNull { defRegex.find(it)?.groupValues?.getOrNull(1) }
            chunks += RagChunk(
                id = "c_${docIdx}_$chunkNum",
                sourceLabel = doc.sourceLabel,
                sourceKind = doc.sourceKind,
                startLine = startIdx + 1,
                endLine = endIdx,
                symbolName = sym,
                text = sliceText,
                isCode = true
            )
            chunkNum++
            if (endIdx >= lines.size) break
            startIdx = (endIdx - overlap).coerceAtLeast(startIdx + 1)
        }
        return chunks
    }

    private fun findSymbolReferences(
        symbols: List<String>,
        documents: List<RagSourceDocument>,
        maxRefs: Int
    ): List<RagSymbolRef> {
        if (symbols.isEmpty()) return emptyList()
        val refs = mutableListOf<RagSymbolRef>()
        val codeDocs = documents.filter {
            it.sourceKind == RagSourceKind.CHAT_CODE ||
                it.sourceKind == RagSourceKind.PROJECT_FILE ||
                looksLikeCodeBlock(it.text)
        }
        for (sym in symbols) {
            val wordRegex = Regex("""\b${Regex.escape(sym)}\b""")
            for (doc in codeDocs) {
                doc.text.lines().forEachIndexed { idx, line ->
                    if (wordRegex.containsMatchIn(line)) {
                        val isDef = defRegex.find(line)?.groupValues?.getOrNull(1)?.equals(sym, ignoreCase = true) == true
                        refs += RagSymbolRef(
                            symbol = sym,
                            sourceLabel = doc.sourceLabel,
                            lineNumber = idx + 1,
                            preview = line.trim().take(120),
                            isDefinition = isDef
                        )
                    }
                }
            }
        }
        return refs
            .sortedByDescending { it.isDefinition }
            .distinctBy { "${it.sourceLabel}_${it.lineNumber}_${it.symbol}" }
            .take(maxRefs)
    }

    private fun findRelatedNotes(
        terms: List<String>,
        documents: List<RagSourceDocument>,
        maxNotes: Int
    ): List<RagRelatedNote> {
        if (terms.isEmpty()) return emptyList()
        val noteDocs = documents.filter {
            it.sourceKind == RagSourceKind.MEMORY_NOTE ||
                it.sourceKind == RagSourceKind.BRANCH_SUMMARY ||
                it.sourceKind == RagSourceKind.CHAT_MESSAGE
        }
        return noteDocs.mapNotNull { doc ->
            val low = doc.text.lowercase()
            val hits = terms.filter { low.contains(it) }
            if (hits.isEmpty()) return@mapNotNull null
            val priorityBonus = when (doc.sourceKind) {
                RagSourceKind.BRANCH_SUMMARY -> 2
                RagSourceKind.MEMORY_NOTE -> 1
                else -> 0
            }
            (hits.size + priorityBonus) to RagRelatedNote(
                sourceLabel = doc.sourceLabel,
                sourceKind = doc.sourceKind,
                excerpt = doc.text.trim().take(240),
                matchedTerms = hits.take(5)
            )
        }
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.excerpt.take(80) }
            .take(maxNotes)
    }

    private fun formatNumberedBlock(text: String, startLine: Int): String =
        text.lines().mapIndexed { i, line ->
            "   ${(startLine + i).toString().padStart(4)}: $line"
        }.joinToString("\n")

    private fun formatRange(range: IntRange): String =
        if (range.first == range.last) "L${range.first}" else "L${range.first}–L${range.last}"

    private fun extractCandidateSymbols(text: String): List<String> {
        val codeKeywords = setOf(
            "fun", "val", "var", "class", "object", "interface", "return", "true", "false", "null",
            "void", "int", "string", "boolean", "float", "double", "import", "package", "private",
            "public", "override", "suspend", "if", "else", "for", "while", "when", "try", "catch",
            "const", "let", "def", "function", "async", "await", "export", "this", "super", "new"
        )
        return identifierRegex.findAll(text)
            .map { it.value }
            .filter { tok ->
                val low = tok.lowercase()
                low !in stopWords && low !in codeKeywords &&
                    (tok.contains("_") || tok.any { it.isUpperCase() } && tok.any { it.isLowerCase() } || tok.length >= 5)
            }
            .distinctBy { it.lowercase() }
            .take(6)
            .toList()
    }

    private fun tokenizeMeaningful(text: String): List<String> =
        text.lowercase()
            .split(Regex("""[^a-z0-9_\u0900-\u097F]+"""))
            .filter { it.length >= 2 && it !in stopWords }

    fun looksLikeCodeBlock(text: String): Boolean {
        val lines = text.lines()
        if (lines.size >= 12) return true
        val signals = listOf(
            "fun ", "class ", "val ", "var ", "import ", "def ", "function ", "const ",
            "return ", "{", "}", "=>", "->", "SELECT ", "CREATE TABLE"
        )
        val count = signals.count { text.contains(it) }
        return count >= 3
    }

    fun formatChatReply(result: RagQueryResult, hasLinkedGgufModel: Boolean): String = buildString {
        append("RAG Recall (${result.totalLinesIndexed} lines • ${result.totalChunksIndexed} chunks • ${result.latencyMs}ms)\n")
        if (result.hits.isEmpty()) {
            append("\nNo matching lines or code chunks found for \"${result.query}\".\n")
            append("Try a line number (e.g. \"line 42\"), range (\"lines 10-35\"), or a function/variable name.")
            return@buildString
        }
        result.hits.take(3).forEachIndexed { idx, hit ->
            append("\n${idx + 1}. ${hit.chunk.sourceLabel} [${hit.chunk.lineRangeLabel}] • ${hit.matchReasons.joinToString(", ")}\n")
            val preview = hit.chunk.text.lines().take(18).joinToString("\n")
            append(preview)
            if (hit.chunk.text.lines().size > 18) append("\n   … (+${hit.chunk.text.lines().size - 18} more lines)")
            append("\n")
        }
        if (result.symbolRefs.isNotEmpty()) {
            append("\nSymbol References:\n")
            result.symbolRefs.take(5).forEach { ref ->
                val tag = if (ref.isDefinition) "DEF" else "USE"
                append("• [$tag] ${ref.symbol} @ ${ref.sourceLabel} L${ref.lineNumber}: ${ref.preview}\n")
            }
        }
        if (result.relatedNotes.isNotEmpty()) {
            append("\nRelated Context / Notes (Why):\n")
            result.relatedNotes.take(3).forEach { note ->
                append("• ${note.sourceLabel}: ${note.excerpt.take(150)}\n")
            }
        }
        if (hasLinkedGgufModel) {
            append("\nTip: Context packet is ready for your linked .gguf model (open RAG Lookup to copy).")
        }
    }.trim()

    fun buildContextPacket(
        query: String,
        lineRange: IntRange?,
        hits: List<RagHit>,
        symbolRefs: List<RagSymbolRef>,
        relatedNotes: List<RagRelatedNote>
    ): String = buildString {
        append("### RAVAN Offline Hybrid RAG Context Packet\n")
        append("Question: $query\n")
        if (lineRange != null) append("Target Lines: ${formatRange(lineRange)}\n")
        append("\n")
        if (hits.isNotEmpty()) {
            append("## Retrieved Code / Chat Chunks\n")
            hits.forEachIndexed { idx, hit ->
                append("[${idx + 1}] ${hit.chunk.sourceLabel} (${hit.chunk.lineRangeLabel})\n")
                append(hit.chunk.text)
                append("\n\n")
            }
        }
        if (symbolRefs.isNotEmpty()) {
            append("## Symbol Definitions & Usages\n")
            symbolRefs.forEach { ref ->
                val role = if (ref.isDefinition) "DEF" else "USE"
                append("- [$role] ${ref.symbol} (${ref.sourceLabel} L${ref.lineNumber}): ${ref.preview}\n")
            }
            append("\n")
        }
        if (relatedNotes.isNotEmpty()) {
            append("## Earlier Notes & Discussion (Why)\n")
            relatedNotes.forEach { note ->
                append("- [${note.sourceKind.label}] ${note.sourceLabel}: ${note.excerpt}\n")
            }
            append("\n")
        }
        append("## Task\n")
        append("Explain clearly what the target lines do, why they were used based on the notes above, and any risks if changed.")
    }.trim()
}
