package com.example.core

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class KeywordWeight(val term: String, val count: Int, val score: Float)

data class ExtractedEntities(
    val urls: List<String>,
    val emails: List<String>,
    val phones: List<String>,
    val dates: List<String>,
    val amounts: List<String>,
    val actionItems: List<String>,
    val questions: List<String>
) {
    val totalCount: Int
        get() = urls.size + emails.size + phones.size + dates.size + amounts.size + actionItems.size + questions.size
}

data class TextAnalysisResult(
    val summarySentences: List<String>,
    val topKeywords: List<KeywordWeight>,
    val entities: ExtractedEntities,
    val charCount: Int,
    val wordCount: Int,
    val sentenceCount: Int,
    val readingMinutes: Int,
    val readabilityLabel: String,
    val lexicalDiversity: Float,
    val latencyMs: Long
)

data class DataSeriesPoint(val label: String, val value: Double, val isOutlier: Boolean)

data class DataAnalysisResult(
    val points: List<DataSeriesPoint>,
    val count: Int,
    val sum: Double,
    val mean: Double,
    val median: Double,
    val minValue: Double,
    val maxValue: Double,
    val stdDev: Double,
    val outlierCount: Int,
    val categoryTotals: Map<String, Double>,
    val trendNote: String,
    val latencyMs: Long
)

enum class DiffLineKind { SAME, ADDED, REMOVED }
data class DiffLine(val kind: DiffLineKind, val lineNumber: Int, val text: String)

data class DiffAnalysisResult(
    val lines: List<DiffLine>,
    val addedCount: Int,
    val removedCount: Int,
    val unchangedCount: Int,
    val latencyMs: Long
)

data class LogTriageResult(
    val errorCount: Int,
    val warnCount: Int,
    val infoCount: Int,
    val exceptions: Map<String, Int>,
    val topRootCause: String,
    val highlightedLines: List<String>,
    val latencyMs: Long
)

data class JsonValidationResult(
    val isValid: Boolean,
    val formattedOrError: String,
    val keyCount: Int,
    val maxDepth: Int,
    val latencyMs: Long
)

data class KnowledgeNode(
    val id: String,
    val label: String,
    val type: String, // "Note", "Project", "Task", "Answer"
    val keywords: Set<String>
)

data class KnowledgeEdge(
    val fromId: String,
    val toId: String,
    val sharedTerms: List<String>,
    val strength: Float
)

data class KnowledgeGraphResult(
    val nodes: List<KnowledgeNode>,
    val edges: List<KnowledgeEdge>,
    val potentialConflicts: List<String>,
    val topClusters: List<Pair<String, Int>>,
    val latencyMs: Long
)

/**
 * Pure Kotlin deterministic, zero-network, model-free analysis engine.
 * Runs cleanly within a tiny RAM footprint (< 10 MB transient heap on 4 GB phones).
 */
object AdvancedAnalysisEngine {

    private val stopWords = setOf(
        "the", "and", "for", "that", "this", "with", "from", "have", "your", "are",
        "was", "were", "not", "but", "can", "will", "about", "what", "when", "where",
        "which", "into", "their", "there", "then", "than", "been", "being", "also",
        "more", "some", "such", "only", "over", "very", "just", "like", "make", "made",
        "does", "done", "each", "both", "all", "any", "its", "our", "out", "you", "they",
        "has", "had", "would", "could", "should", "need", "needs", "using", "used",
        "hai", "aur", "par", "nahi", "kya", "mein", "kar", "karo", "mera", "meri", "yeh"
    )

    fun analyzeText(rawText: String, maxSummarySentences: Int = 3): TextAnalysisResult {
        val start = System.nanoTime()
        val text = rawText.trim()
        if (text.isEmpty()) {
            return TextAnalysisResult(
                summarySentences = emptyList(),
                topKeywords = emptyList(),
                entities = ExtractedEntities(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()),
                charCount = 0,
                wordCount = 0,
                sentenceCount = 0,
                readingMinutes = 0,
                readabilityLabel = "Empty",
                lexicalDiversity = 0f,
                latencyMs = elapsedMs(start)
            )
        }

        val sentences = splitSentences(text)
        val allWords = tokenize(text)
        val meaningful = allWords.filter { it.length >= 3 && it !in stopWords }
        val uniqueMeaningful = meaningful.toSet()

        // Term frequency + inverse document frequency across sentences
        val tf = meaningful.groupingBy { it }.eachCount()
        val df = mutableMapOf<String, Int>()
        sentences.forEach { s ->
            tokenize(s).toSet().forEach { tok ->
                if (tok.length >= 3 && tok !in stopWords) {
                    df[tok] = (df[tok] ?: 0) + 1
                }
            }
        }
        val nDocs = max(1, sentences.size).toFloat()
        val tfidfWeights = tf.map { (term, count) ->
            val docFreq = (df[term] ?: 1).toFloat()
            val idf = ln((nDocs + 1f) / (docFreq + 0.5f)) + 1f
            KeywordWeight(term = term, count = count, score = count * idf)
        }.sortedByDescending { it.score }

        val topScore = tfidfWeights.firstOrNull()?.score ?: 1f
        val normalizedKeywords = tfidfWeights.take(10).map {
            it.copy(score = (it.score / topScore).coerceIn(0.05f, 1f))
        }
        val weightMap = tfidfWeights.associate { it.term to it.score }

        // Score each sentence for extractive summarization
        val scoredSentences = sentences.mapIndexed { idx, s ->
            val sTokens = tokenize(s).filter { it.length >= 3 && it !in stopWords }
            val kwScore = if (sTokens.isEmpty()) 0f else sTokens.sumOf { (weightMap[it] ?: 0f).toDouble() }.toFloat() / sqrt(sTokens.size.toFloat())
            val positionBonus = if (idx == 0) 1.25f else if (idx == sentences.lastIndex) 1.08f else 1f
            val numericBonus = if (s.any { it.isDigit() }) 1.12f else 1f
            Triple(idx, s, kwScore * positionBonus * numericBonus)
        }
        val summary = scoredSentences
            .sortedByDescending { it.third }
            .take(maxSummarySentences.coerceIn(1, 6))
            .sortedBy { it.first }
            .map { it.second }

        val avgWordsPerSentence = if (sentences.isEmpty()) 0f else allWords.size.toFloat() / sentences.size
        val readability = when {
            avgWordsPerSentence <= 12f -> "Crisp & Easy"
            avgWordsPerSentence <= 20f -> "Balanced"
            else -> "Dense / Technical"
        }
        val diversity = if (meaningful.isEmpty()) 0f else uniqueMeaningful.size.toFloat() / meaningful.size

        return TextAnalysisResult(
            summarySentences = summary,
            topKeywords = normalizedKeywords,
            entities = extractEntities(text),
            charCount = text.length,
            wordCount = allWords.size,
            sentenceCount = sentences.size,
            readingMinutes = (allWords.size / 190).coerceAtLeast(1),
            readabilityLabel = readability,
            lexicalDiversity = diversity,
            latencyMs = elapsedMs(start)
        )
    }

    fun extractEntities(text: String): ExtractedEntities {
        val urls = Regex("https?://[^\\s,)\"']+").findAll(text).map { it.value }.distinct().take(12).toList()
        val emails = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").findAll(text).map { it.value }.distinct().take(12).toList()
        val phones = Regex("(?:\\+91[-\\s]?)?[6-9]\\d{9}\\b").findAll(text).map { it.value }.distinct().take(10).toList()
        val dates = Regex("\\b(?:\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|\\d{4}-\\d{2}-\\d{2}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2}(?:,?\\s+\\d{4})?)\\b", RegexOption.IGNORE_CASE)
            .findAll(text).map { it.value }.distinct().take(12).toList()
        val amounts = Regex("(?:₹|Rs\\.?|INR|\\$|€)\\s?[0-9]+(?:,[0-9]+)*(?:\\.[0-9]{1,2})?", RegexOption.IGNORE_CASE)
            .findAll(text).map { it.value }.distinct().take(15).toList()
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val actionItems = lines.filter { ln ->
            val l = ln.lowercase()
            l.startsWith("todo") || l.startsWith("- [ ]") || l.startsWith("action:") ||
                l.startsWith("next:") || l.startsWith("fix ") || l.contains("must ") || l.contains("deadline")
        }.distinct().take(10)
        val questions = lines.filter { it.contains("?") }.map { it.take(120) }.distinct().take(10)
        return ExtractedEntities(urls, emails, phones, dates, amounts, actionItems, questions)
    }

    fun analyzeData(rawInput: String): DataAnalysisResult {
        val start = System.nanoTime()
        val lines = rawInput.lines().map { it.trim() }.filter { it.isNotBlank() }
        val rawPoints = mutableListOf<Triple<String, Double, String>>() // label, value, category

        val numRegex = Regex("-?[0-9]+(?:,[0-9]+)*(?:\\.[0-9]+)?")
        lines.forEachIndexed { idx, line ->
            val parts = line.split(Regex("[,;\\t]")).map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size >= 2) {
                val valToken = parts.firstNotNullOfOrNull { p ->
                    val cleaned = p.replace(Regex("[^0-9.,-]"), "").replace(",", "")
                    cleaned.toDoubleOrNull()
                }
                if (valToken != null) {
                    val label = parts.first().take(18)
                    val category = if (parts.size >= 3) parts[2].take(18) else parts.first().take(18)
                    rawPoints += Triple(label, valToken, category)
                }
            } else {
                val matches = numRegex.findAll(line).toList()
                matches.forEachIndexed { mIdx, m ->
                    val num = m.value.replace(",", "").toDoubleOrNull()
                    if (num != null) {
                        rawPoints += Triple("#${rawPoints.size + 1}", num, "Series")
                    }
                }
            }
        }

        if (rawPoints.isEmpty()) {
            return DataAnalysisResult(emptyList(), 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, emptyMap(), "No numeric rows found.", elapsedMs(start))
        }

        val values = rawPoints.map { it.second }
        val sum = values.sum()
        val mean = sum / values.size
        val sorted = values.sorted()
        val median = if (sorted.size % 2 == 1) sorted[sorted.size / 2] else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        val stdDev = sqrt(variance)
        val threshold = if (stdDev > 0.0) stdDev * 1.65 else Double.MAX_VALUE

        val points = rawPoints.map { (lbl, v, _) ->
            DataSeriesPoint(label = lbl, value = v, isOutlier = abs(v - mean) > threshold)
        }
        val categories = rawPoints.groupBy { it.third }
            .mapValues { (_, list) -> list.sumOf { it.second } }
            .entries.sortedByDescending { it.value }
            .associate { it.key to it.value }

        val trend = if (values.size >= 2) {
            val first = values.first()
            val last = values.last()
            val delta = last - first
            val pct = if (abs(first) > 1e-6) (delta / abs(first)) * 100.0 else 0.0
            when {
                delta > 0 -> "Upward trend (+${"%.1f".format(pct)}% from first to last)"
                delta < 0 -> "Downward trend (${"%.1f".format(pct)}% from first to last)"
                else -> "Flat trend (0.0% change)"
            }
        } else "Add 2+ rows to compute trend."

        return DataAnalysisResult(
            points = points,
            count = values.size,
            sum = sum,
            mean = mean,
            median = median,
            minValue = sorted.first(),
            maxValue = sorted.last(),
            stdDev = stdDev,
            outlierCount = points.count { it.isOutlier },
            categoryTotals = categories,
            trendNote = trend,
            latencyMs = elapsedMs(start)
        )
    }

    fun validateJson(raw: String): JsonValidationResult {
        val start = System.nanoTime()
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return JsonValidationResult(false, "Paste a JSON object { } or array [ ] to validate.", 0, 0, elapsedMs(start))
        }
        return try {
            var keys = 0
            var depth = 0
            fun walk(obj: Any?, level: Int) {
                if (level > depth) depth = level
                when (obj) {
                    is JSONObject -> {
                        val it = obj.keys()
                        while (it.hasNext()) {
                            keys++
                            walk(obj.opt(it.next()), level + 1)
                        }
                    }
                    is JSONArray -> {
                        for (i in 0 until obj.length()) {
                            walk(obj.opt(i), level + 1)
                        }
                    }
                }
            }
            val pretty = if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                walk(arr, 1)
                arr.toString(2)
            } else {
                val obj = JSONObject(trimmed)
                walk(obj, 1)
                obj.toString(2)
            }
            JsonValidationResult(true, pretty, keys, depth, elapsedMs(start))
        } catch (e: Exception) {
            JsonValidationResult(false, "Invalid JSON: ${e.message ?: "Syntax error"}", 0, 0, elapsedMs(start))
        }
    }

    fun triageLogs(raw: String): LogTriageResult {
        val start = System.nanoTime()
        val lines = raw.lines().filter { it.isNotBlank() }
        var errors = 0
        var warns = 0
        var infos = 0
        val excMap = mutableMapOf<String, Int>()
        val highlights = mutableListOf<String>()
        val excRegex = Regex("\\b([A-Za-z0-9_]+(?:Exception|Error))\\b")

        lines.forEach { ln ->
            val u = ln.uppercase()
            when {
                u.contains("ERROR") || u.contains("FATAL") || u.contains("EXCEPTION") || u.contains(" E/") || u.contains("CRASH") -> {
                    errors++
                    if (highlights.size < 12) highlights += ln.trim().take(150)
                }
                u.contains("WARN") || u.contains(" W/") -> {
                    warns++
                    if (highlights.size < 12) highlights += ln.trim().take(150)
                }
                else -> infos++
            }
            excRegex.findAll(ln).forEach { m ->
                val name = m.groupValues[1]
                excMap[name] = (excMap[name] ?: 0) + 1
            }
        }

        val topExc = excMap.maxByOrNull { it.value }?.key
        val cause = when (topExc) {
            "NullPointerException" -> "Null dereference detected — inspect uninitialized fields & add safe calls (?.)."
            "OutOfMemoryError" -> "Memory pressure / large bitmap allocation — downsample images & bound caches."
            "SecurityException" -> "Missing Android runtime or Manifest permission."
            "IllegalStateException" -> "Invalid lifecycle or state transition — guard UI/coroutine state updates."
            "IndexOutOfBoundsException" -> "Collection index out of range — check bounds or use getOrNull()."
            null -> if (errors > 0) "Errors detected in $errors line(s). Inspect top highlighted frames." else "Clean log — no critical errors spotted."
            else -> "Most frequent failure: $topExc (${excMap[topExc]} occurrence(s))."
        }

        return LogTriageResult(errors, warns, infos, excMap, cause, highlights, elapsedMs(start))
    }

    fun diffTexts(textA: String, textB: String): DiffAnalysisResult {
        val start = System.nanoTime()
        val a = if (textA.isBlank()) emptyList() else textA.lines()
        val b = if (textB.isBlank()) emptyList() else textB.lines()
        val result = mutableListOf<DiffLine>()
        val setA = a.toSet()
        val setB = b.toSet()
        var added = 0
        var removed = 0
        var same = 0

        val maxLen = max(a.size, b.size)
        for (i in 0 until maxLen) {
            val la = a.getOrNull(i)
            val lb = b.getOrNull(i)
            when {
                la == lb && la != null -> {
                    same++
                    result += DiffLine(DiffLineKind.SAME, i + 1, la)
                }
                else -> {
                    if (la != null) {
                        if (la !in setB) {
                            removed++
                            result += DiffLine(DiffLineKind.REMOVED, i + 1, la)
                        } else {
                            same++
                            result += DiffLine(DiffLineKind.SAME, i + 1, la)
                        }
                    }
                    if (lb != null && lb !in setA) {
                        added++
                        result += DiffLine(DiffLineKind.ADDED, i + 1, lb)
                    }
                }
            }
        }
        return DiffAnalysisResult(result, added, removed, same, elapsedMs(start))
    }

    fun buildKnowledgeGraph(nodes: List<KnowledgeNode>): KnowledgeGraphResult {
        val start = System.nanoTime()
        val edges = mutableListOf<KnowledgeEdge>()
        val conflicts = mutableListOf<String>()
        val termFreq = mutableMapOf<String, Int>()

        nodes.forEach { n -> n.keywords.forEach { termFreq[it] = (termFreq[it] ?: 0) + 1 } }

        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val a = nodes[i]
                val b = nodes[j]
                val shared = a.keywords.intersect(b.keywords).toList()
                if (shared.isNotEmpty()) {
                    val unionSize = a.keywords.union(b.keywords).size.coerceAtLeast(1)
                    val strength = (shared.size.toFloat() / unionSize).coerceIn(0.15f, 1f)
                    edges += KnowledgeEdge(a.id, b.id, shared.take(4), strength)
                    if ((a.type == "Correction" || b.type == "Correction") && shared.size >= 2) {
                        conflicts += "Correction overlap: \"${a.label}\" ↔ \"${b.label}\" (${shared.take(3).joinToString(", ")})"
                    }
                }
            }
        }

        val clusters = termFreq.entries
            .filter { it.value >= 2 }
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key to it.value }

        return KnowledgeGraphResult(nodes, edges.sortedByDescending { it.strength }.take(30), conflicts, clusters, elapsedMs(start))
    }

    fun extractImportantKeywords(text: String, limit: Int = 8): Set<String> =
        tokenize(text)
            .filter { it.length >= 4 && it !in stopWords }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
            .toSet()

    /**
     * Fuzzy token similarity using Levenshtein distance for typo-tolerant vault search.
     */
    /**
     * Pure-Kotlin 2-phase Conversation Analyzer & Extractive Summarizer (NO AI model needed).
     * Built for long mixed conversations (English + Hindi + Hinglish, multiple speakers,
     * decisions, action items, questions, blockers, dates, amounts, links, and code).
     */
    fun analyzeAndSummarizeConversation(
        chatTitle: String,
        rawConversation: String,
        maxSummaryPoints: Int = 5
    ): String {
        val start = System.nanoTime()
        val text = rawConversation.trim()
        if (text.isBlank()) {
            return "No messages found to analyze in \"$chatTitle\"."
        }

        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val base = analyzeText(text, maxSummarySentences = 8)

        // Phase 1: Speaker / turn detection
        val speakerRegex = Regex("^(?:\\[[^\\]]+\\]\\s*)?([A-Za-z][A-Za-z0-9_ ]{0,22}):\\s+(.+)$")
        val speakerCounts = linkedMapOf<String, Int>()
        val cleanTurns = mutableListOf<String>()
        lines.forEach { ln ->
            val m = speakerRegex.find(ln)
            if (m != null) {
                val sp = m.groupValues[1].trim()
                val body = m.groupValues[2].trim()
                if (sp.lowercase() !in setOf("http", "https", "note", "source", "step", "result", "problem", "status", "goal")) {
                    speakerCounts[sp] = (speakerCounts[sp] ?: 0) + 1
                    cleanTurns += body
                } else {
                    cleanTurns += ln
                }
            } else {
                cleanTurns += ln
            }
        }

        // Language mix check
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val hinglishHints = setOf("hai", "kya", "kaise", "nahi", "karo", "mera", "meri", "bhai", "batao", "samjhao", "achha", "theek", "abhi", "matlab", "hoga", "karna")
        val lowerTokens = tokenize(text)
        val hasHinglish = lowerTokens.count { it in hinglishHints } >= 2
        val langLabel = when {
            hasDevanagari && lowerTokens.any { it.all { c -> c in 'a'..'z' } && it.length >= 4 } -> "Mixed English + हिंदी"
            hasDevanagari -> "हिंदी (Hindi)"
            hasHinglish -> "Mixed English + Hinglish"
            else -> "English"
        }

        // Extract key conversation buckets deterministically
        val decisionKeys = listOf("decided", "final", "agreed", "confirmed", "approved", "resolved", "fixed", "locked", "pakka", "done!", "completed", "chosen", "switch to", "let's use", "use ")
        val blockerKeys = listOf("error", "bug", "issue", "problem", "failed", "crash", "blocked", "warning", "cannot", "unable", "nahi chal", "dikkat", "exception")
        val actionKeys = listOf("todo", "next step", "need to", "must ", "will ", "please ", "implement", "add ", "fix ", "update ", "build ", "create ", "check ", "send ", "save ", "karna", "banao", "jodo")

        val decisions = cleanTurns.filter { t ->
            val l = t.lowercase()
            t.length in 10..260 && decisionKeys.any { l.contains(it) }
        }.distinct().take(4)

        val blockers = cleanTurns.filter { t ->
            val l = t.lowercase()
            t.length in 10..240 && blockerKeys.any { l.contains(it) }
        }.distinct().take(4)

        val actions = (base.entities.actionItems + cleanTurns.filter { t ->
            val l = t.lowercase()
            t.length in 8..220 && actionKeys.any { l.contains(it) }
        }).distinct().take(5)

        val openQuestions = (base.entities.questions + cleanTurns.filter { t ->
            t.endsWith("?") && t.length in 6..200
        }).distinct().take(4)

        val hasCode = text.contains("```") || (text.contains('{') && text.contains('}')) || text.contains("fun ") || text.contains("SELECT ")

        // Phase 2: Non-redundant extractive summary (Jaccard diversity filter + chronological order)
        val candidates = splitSentences(cleanTurns.joinToString("\n"))
            .filter { it.length in 18..280 }
            .distinct()
        val kwScoreMap = base.topKeywords.associate { it.term to it.score }

        val ranked = candidates.mapIndexed { idx, sent ->
            val toks = tokenize(sent).filter { it.length >= 3 && it !in stopWords }.toSet()
            var score = toks.sumOf { (kwScoreMap[it] ?: 0f).toDouble() }
            if (idx == 0 || idx == candidates.lastIndex) score *= 1.15 // preserve start/conclusion context
            val low = sent.lowercase()
            if (decisionKeys.any { low.contains(it) } || actionKeys.any { low.contains(it) }) score *= 1.25
            Triple(idx, sent, score to toks)
        }.sortedByDescending { it.third.first }

        val picked = mutableListOf<Pair<Int, String>>()
        val pickedSets = mutableListOf<Set<String>>()
        for ((idx, sent, pair) in ranked) {
            if (picked.size >= maxSummaryPoints) break
            val toks = pair.second
            val isDuplicate = pickedSets.any { prev ->
                val union = (prev + toks).size.coerceAtLeast(1)
                val inter = prev.intersect(toks).size
                inter.toFloat() / union.toFloat() >= 0.55f
            }
            if (!isDuplicate) {
                picked += idx to sent
                pickedSets += toks
            }
        }
        val orderedSummary = picked.sortedBy { it.first }.map { it.second }
        val latency = elapsedMs(start)

        return buildString {
            append("📊 Chat Analysis & Summary — \"$chatTitle\"\n")
            append("Engine: Local Model-Free TF-IDF Analyzer (${latency}ms • 0% internet)\n\n")

            append("STEP 1 • ANALYSIS\n")
            append("• Volume: ${cleanTurns.size} message line(s) • ${base.wordCount} words • ~${base.readingMinutes} min read\n")
            append("• Language mix: $langLabel\n")
            if (speakerCounts.isNotEmpty()) {
                val spStr = speakerCounts.entries.joinToString(", ") { "${it.key} (${it.value})" }
                append("• Participants: $spStr\n")
            }
            if (base.topKeywords.isNotEmpty()) {
                append("• Top topics: ${base.topKeywords.take(7).joinToString(", ") { it.term }}\n")
            }
            if (hasCode) append("• Technical content: Code / structured snippets detected\n")
            if (base.entities.amounts.isNotEmpty()) append("• Numbers / amounts: ${base.entities.amounts.take(6).joinToString(", ")}\n")
            if (base.entities.dates.isNotEmpty()) append("• Dates mentioned: ${base.entities.dates.take(5).joinToString(", ")}\n")
            if (base.entities.urls.isNotEmpty()) append("• Links (${base.entities.urls.size}): ${base.entities.urls.take(4).joinToString(", ")}\n")

            append("\nSTEP 2 • SUMMARY (KEY POINTS)\n")
            if (orderedSummary.isEmpty()) {
                append("• ${text.take(260)}\n")
            } else {
                orderedSummary.forEachIndexed { i, s ->
                    append("${i + 1}. ${s.take(240)}\n")
                }
            }

            if (decisions.isNotEmpty()) {
                append("\nDECISIONS / AGREEMENTS\n")
                decisions.forEach { append("• ${it.take(190)}\n") }
            }
            if (actions.isNotEmpty()) {
                append("\nACTION ITEMS / NEXT STEPS\n")
                actions.forEach { append("• ${it.take(190)}\n") }
            }
            if (blockers.isNotEmpty()) {
                append("\nPROBLEMS / BLOCKERS\n")
                blockers.forEach { append("• ${it.take(190)}\n") }
            }
            if (openQuestions.isNotEmpty()) {
                append("\nOPEN QUESTIONS\n")
                openQuestions.forEach { append("• ${it.take(170)}\n") }
            }
            append("\nNote: Built deterministically from exact words in your chat (no guessing, no cloud model).")
        }.trim()
    }

    fun isChatSummaryCommand(prompt: String): Boolean {
        val l = prompt.trim().lowercase()
        val phrases = listOf(
            "summarize the chat", "summarise the chat", "summarize this chat", "summarise this chat",
            "summarize chat", "summarise chat", "analyse the chat", "analyze the chat",
            "analyse this chat", "analyze this chat", "chat summary", "summary of this chat",
            "summary of chat", "analyse and summarize", "analyze and summarize",
            "analyse then summarize", "analyze then summarize", "is chat ko summarize",
            "chat ka summary", "is chat ka", "chat analyse", "chat analyze"
        )
        return phrases.any { l.contains(it) } ||
            ((l.contains("analyz") || l.contains("analys")) && l.contains("summar"))
    }

    /**
     * Detects when the user asks RAVAN to analyze/analyse text, JSON, CSV/data,
     * logs, diffs, or their encrypted vault directly inside chat.
     */
    fun isAnalysisCommand(prompt: String): Boolean {
        val l = prompt.trim().lowercase()
        if (l.isBlank()) return false
        val triggers = listOf(
            "analyze ", "analyse ", "analyze:", "analyse:", "analyze\n", "analyse\n",
            "please analyze", "please analyse", "can you analyze", "can you analyse",
            "validate json", "check json", "inspect json", "triage log", "analyze log",
            "analyse log", "csv stats", "data stats", "find outliers", "knowledge graph",
            "vault graph", "diff these", "compare these"
        )
        return triggers.any { l.contains(it) } || l == "analyze" || l == "analyse"
    }

    /**
     * Automatically selects the right deterministic offline analyzer (JSON, logs, diff,
     * CSV/numbers, vault graph, conversation, or general text summary) right inside chat.
     */
    fun runSmartAnalysis(
        prompt: String,
        attachedText: String,
        chatTranscript: String,
        vaultNodes: List<KnowledgeNode>
    ): Pair<String, String> {
        val lowerPrompt = prompt.lowercase()
        val trimmedPrompt = prompt.trim()
        // Strip leading directive line like "Analyze this JSON:" if body follows on next lines
        val lines = trimmedPrompt.lines()
        val directiveOnly = if (lines.size > 1) lines.drop(1).joinToString("\n").trim() else ""
        val afterColon = trimmedPrompt.substringAfter(':', "").trim()
        val inlineBody = when {
            attachedText.isNotBlank() -> attachedText.trim()
            directiveOnly.length >= 12 -> directiveOnly
            afterColon.length >= 12 && (afterColon.startsWith("{") || afterColon.startsWith("[") || afterColon.contains(",") || afterColon.contains(" ")) -> afterColon
            else -> ""
        }

        val wantsGraph = lowerPrompt.contains("graph") ||
            ((lowerPrompt.contains("vault") || lowerPrompt.contains("notes") || lowerPrompt.contains("projects")) && inlineBody.isBlank())
        if (wantsGraph) {
            if (vaultNodes.isEmpty()) {
                return "Vault Analysis (Offline)" to "Your vault has no items yet to analyze. Save a note, project, or task first and ask me to analyze your vault again."
            }
            val graph = buildKnowledgeGraph(vaultNodes)
            val text = buildString {
                append("VAULT GRAPH ANALYSIS (${graph.nodes.size} items • ${graph.edges.size} links • ${graph.latencyMs}ms)\n")
                if (graph.topClusters.isNotEmpty()) {
                    append("\nTOP THEMES\n")
                    graph.topClusters.take(6).forEach { (term, count) ->
                        append("• $term ($count items)\n")
                    }
                }
                if (graph.edges.isNotEmpty()) {
                    append("\nSTRONGEST CONNECTIONS\n")
                    val byId = graph.nodes.associateBy { it.id }
                    graph.edges.take(6).forEach { e ->
                        val from = byId[e.fromId]?.label ?: e.fromId
                        val to = byId[e.toId]?.label ?: e.toId
                        append("• $from ↔ $to (${e.sharedTerms.take(3).joinToString(", ")})\n")
                    }
                }
                if (graph.potentialConflicts.isNotEmpty()) {
                    append("\nITEMS TO REVIEW\n")
                    graph.potentialConflicts.take(5).forEach { append("• $it\n") }
                }
            }.trim()
            return "Vault Graph Analysis (Offline)" to text
        }

        // Diff detection: compare A and B separated by --- or ===
        if ((lowerPrompt.contains("diff") || lowerPrompt.contains("compare")) && inlineBody.isNotBlank()) {
            val parts = when {
                inlineBody.contains("\n---\n") -> inlineBody.split("\n---\n", limit = 2)
                inlineBody.contains("\n===\n") -> inlineBody.split("\n===\n", limit = 2)
                else -> emptyList()
            }
            if (parts.size == 2) {
                val diff = diffTexts(parts[0], parts[1])
                val text = buildString {
                    append("DIFF ANALYSIS (+${diff.addedCount} / -${diff.removedCount} / ${diff.unchangedCount} same • ${diff.latencyMs}ms)\n\n")
                    diff.lines.filter { it.kind != DiffLineKind.SAME }.take(18).forEach { line ->
                        val sign = if (line.kind == DiffLineKind.ADDED) "+" else "-"
                        append("$sign L${line.lineNumber}: ${line.text}\n")
                    }
                    if (diff.addedCount == 0 && diff.removedCount == 0) {
                        append("Both versions are identical.")
                    }
                }.trim()
                return "Diff Analysis (Offline)" to text
            }
        }

        // JSON detection
        val looksJson = inlineBody.startsWith("{") || inlineBody.startsWith("[") || lowerPrompt.contains("json")
        if (looksJson && inlineBody.isNotBlank()) {
            val res = validateJson(inlineBody)
            val text = buildString {
                if (res.isValid) {
                    append("JSON ANALYSIS • VALID (${res.keyCount} keys • depth ${res.maxDepth} • ${res.latencyMs}ms)\n\n")
                    append("```\n${res.formattedOrError.take(1600)}\n```")
                } else {
                    append("JSON ANALYSIS • INVALID (${res.latencyMs}ms)\n\n")
                    append("Issue: ${res.formattedOrError}")
                }
            }.trim()
            return "JSON Analysis (Offline)" to text
        }

        // Log triage detection
        val looksLogs = lowerPrompt.contains("log") || lowerPrompt.contains("crash") ||
            lowerPrompt.contains("stacktrace") || lowerPrompt.contains("exception") ||
            Regex("(?m)^.*\\b(ERROR|WARN|FATAL|Exception|Caused by)\\b").containsMatchIn(inlineBody)
        if (looksLogs && inlineBody.isNotBlank()) {
            val res = triageLogs(inlineBody)
            val text = buildString {
                append("LOG TRIAGE (${res.errorCount} errors • ${res.warnCount} warns • ${res.infoCount} info • ${res.latencyMs}ms)\n")
                append("Top cause: ${res.topRootCause}\n")
                if (res.exceptions.isNotEmpty()) {
                    append("\nEXCEPTIONS\n")
                    res.exceptions.entries.take(6).forEach { (name, count) ->
                        append("• $name: $count\n")
                    }
                }
                if (res.highlightedLines.isNotEmpty()) {
                    append("\nKEY LINES\n")
                    res.highlightedLines.take(6).forEach { append("• ${it.take(160)}\n") }
                }
            }.trim()
            return "Log Triage (Offline)" to text
        }

        // CSV / Numeric Data detection
        val numberMatches = Regex("-?\\d+(?:\\.\\d+)?").findAll(inlineBody).count()
        val looksData = lowerPrompt.contains("csv") || lowerPrompt.contains("data") ||
            lowerPrompt.contains("stats") || lowerPrompt.contains("outlier") ||
            lowerPrompt.contains("average") || (inlineBody.contains(",") && numberMatches >= 3) ||
            (inlineBody.lines().size >= 3 && numberMatches >= inlineBody.lines().size)
        if (looksData && inlineBody.isNotBlank() && numberMatches >= 2) {
            val res = analyzeData(inlineBody)
            if (res.count >= 2) {
                val fmt = { v: Double -> String.format(java.util.Locale.US, "%.2f", v) }
                val text = buildString {
                    append("DATA ANALYSIS (${res.count} values • ${res.latencyMs}ms)\n")
                    append("• Sum: ${fmt(res.sum)}  • Mean: ${fmt(res.mean)}  • Median: ${fmt(res.median)}\n")
                    append("• Min: ${fmt(res.minValue)}  • Max: ${fmt(res.maxValue)}  • Std Dev: ${fmt(res.stdDev)}\n")
                    append("• Outliers: ${res.outlierCount}\n")
                    append("• Trend: ${res.trendNote}\n")
                    if (res.categoryTotals.isNotEmpty()) {
                        append("\nCATEGORIES\n")
                        res.categoryTotals.entries.take(6).forEach { (k, v) ->
                            append("• $k: ${fmt(v)}\n")
                        }
                    }
                }.trim()
                return "Data Analysis (Offline)" to text
            }
        }

        // If user didn't paste/attach text, analyze the current chat conversation
        if (inlineBody.isBlank()) {
            return if (chatTranscript.isNotBlank()) {
                "Chat Analysis (Offline)" to analyzeAndSummarizeConversation("Current Chat", chatTranscript)
            } else {
                "Chat Analysis (Offline)" to "Tell me what to analyze — paste text, JSON, CSV/numbers, logs, or two snippets separated by `---`, attach a file, or ask \"Analyze my vault\"."
            }
        }

        // General Text / Summary / Entity analysis
        val res = analyzeText(inlineBody)
        val text = buildString {
            append("TEXT ANALYSIS (${res.wordCount} words • ${res.sentenceCount} sentences • ~${res.readingMinutes} min read • ${res.readabilityLabel} • ${res.latencyMs}ms)\n")
            if (res.summarySentences.isNotEmpty()) {
                append("\nKEY SUMMARY\n")
                res.summarySentences.forEach { append("• ${it.take(220)}\n") }
            }
            if (res.topKeywords.isNotEmpty()) {
                append("\nTOP KEYWORDS\n")
                append(res.topKeywords.take(8).joinToString(" • ") { "${it.term} (${it.count})" })
                append("\n")
            }
            if (res.entities.totalCount > 0) {
                append("\nDETECTED DETAILS\n")
                if (res.entities.dates.isNotEmpty()) append("• Dates: ${res.entities.dates.take(5).joinToString(", ")}\n")
                if (res.entities.amounts.isNotEmpty()) append("• Amounts: ${res.entities.amounts.take(5).joinToString(", ")}\n")
                if (res.entities.emails.isNotEmpty()) append("• Emails: ${res.entities.emails.take(4).joinToString(", ")}\n")
                if (res.entities.urls.isNotEmpty()) append("• Links: ${res.entities.urls.take(4).joinToString(", ")}\n")
                if (res.entities.actionItems.isNotEmpty()) {
                    append("• Action items:\n")
                    res.entities.actionItems.take(4).forEach { append("  - ${it.take(150)}\n") }
                }
                if (res.entities.questions.isNotEmpty()) {
                    append("• Questions: ${res.entities.questions.size}\n")
                }
            }
        }.trim()
        return "Text Analysis (Offline)" to text
    }

    fun isFuzzyMatch(token: String, targetWord: String): Boolean {
        if (targetWord.contains(token)) return true
        val maxDist = when {
            token.length <= 3 -> return false
            token.length <= 6 -> 1
            else -> 2
        }
        if (abs(token.length - targetWord.length) > maxDist) return false
        return levenshtein(token, targetWord) <= maxDist
    }

    private fun levenshtein(a: String, b: String): Int {
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            for (j in 0..b.length) prev[j] = curr[j]
        }
        return prev[b.length]
    }

    private fun splitSentences(text: String): List<String> =
        text.split(Regex("(?<=[.!?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 4 }

    private fun tokenize(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^a-zA-Z0-9\\u0900-\\u097F]+"))
            .filter { it.isNotBlank() }

    private fun elapsedMs(startNs: Long): Long =
        ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
}
