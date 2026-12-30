package com.example.ai

import com.example.core.RavanLanguage
import kotlinx.coroutines.delay
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 100% On-Device, Zero-Network Private Local Engine for RAVAN.
 * - Never sends data off the device.
 * - Never fabricates facts beyond what exists in local memory, tools, math, or static code inspection.
 * - Honestly states its offline limitations when open-ended cloud reasoning would be needed.
 */
class LocalOfflineAiEngine : AiRepository {
    override val isCloudAiConnected: Boolean = false
    override val engineLabel: String = "RAVAN Local Engine (100% Offline • Zero-Network)"

    private fun isHindiOrHinglish(text: String, language: RavanLanguage): Boolean {
        if (language == RavanLanguage.HINDI || language == RavanLanguage.HINGLISH) return true
        val lower = text.lowercase()
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val hints = listOf(
            "kya", "kaise", "mera", "meri", "batao", "samjhao", "nahi", "karo",
            "hai", "bhai", "ruk", "yaad", "kitna", "kitne", "samay", "tareekh", "kaun"
        )
        return hasDevanagari || hints.any { lower.contains(it) }
    }

    override suspend fun chatReply(
        prompt: String,
        language: RavanLanguage,
        memoryMatches: List<MemoryMatch>,
        customAnswerMatch: Pair<String, String>?,
        activeProject: ProjectSnapshot?,
        activeTaskCount: Int,
        chatMode: ChatMode,
        chatPlanNotes: List<MemoryMatch>
    ): AiReply {
        delay(180)
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase()
        val hindi = isHindiOrHinglish(trimmed, language)

        // 0. PLAN MODE — pull ALL plan notes of this chat and write a new structured plan entry
        if (chatMode == ChatMode.PLAN) {
            return buildPlanModeReply(
                trimmed = trimmed,
                hindi = hindi,
                chatPlanNotes = chatPlanNotes,
                memoryMatches = memoryMatches,
                activeProject = activeProject,
                activeTaskCount = activeTaskCount
            )
        }

        // 0b. DEFAULT MODE — detect direct plan changes and append non-destructively (never delete old plans!)
        if (isPlanChangeRequest(lower, chatPlanNotes.isNotEmpty())) {
            return buildDefaultPlanUpdateReply(
                trimmed = trimmed,
                hindi = hindi,
                chatPlanNotes = chatPlanNotes,
                activeProject = activeProject
            )
        }

        // 1. Exact/strong Custom Answer match (Requirement 9: word-for-word reuse)
        if (customAnswerMatch != null) {
            return AiReply(
                text = customAnswerMatch.second,
                sourceRef = "Custom Answer • \"${customAnswerMatch.first}\""
            )
        }

        // 2. Teach / Save / Remember / Correction detection (supports "save i am raj", "remember that ...", "yaad rakhna ...", etc.)
        val rememberPrefixes = listOf(
            "remember that ", "remember: ", "remember ",
            "save that ", "save: ", "save ",
            "store that ", "store: ", "store ",
            "note that ", "note: ", "note ",
            "keep in mind that ", "keep in mind ",
            "yaad rakhna ", "yaad rakho ", "save kar lo ", "save karo ", "note kar lo "
        )
        val matchedPrefix = rememberPrefixes.firstOrNull { lower.startsWith(it) }
        val isQuestionAboutSaving = lower.endsWith("?") ||
            lower.startsWith("save file") ||
            lower.startsWith("save backup") ||
            lower.startsWith("save project")
        if (matchedPrefix != null && !isQuestionAboutSaving) {
            val fact = trimmed.substring(matchedPrefix.length).trim()
            if (fact.isNotBlank()) {
                val category = if (lower.contains("actually") || lower.contains("correction")) "correction" else "fact"
                val title = when {
                    fact.lowercase().startsWith("i am ") -> "Identity: ${fact.substring(5).trim().take(36)}"
                    fact.lowercase().startsWith("my name is ") -> "Identity: ${fact.substring(11).trim().take(36)}"
                    else -> fact.take(44)
                }
                return AiReply(
                    text = if (hindi) {
                        "Maine yeh note save kar liya hai (auto-masked & encrypted):\n\"$fact\"\n\nAb main future chats aur searches mein isse yaad rakhunga."
                    } else {
                        "Saved to your encrypted local memory (secrets masked first):\n\"$fact\"\n\nI will recall and use this whenever relevant."
                    },
                    sourceRef = "Local Memory • Saved",
                    suggestedMemoryTitle = title,
                    suggestedMemoryContent = fact,
                    suggestedMemoryCategory = category
                )
            }
        }

        // 3. Date / Time offline utility
        if (lower.contains("time") || lower.contains("samay") || lower.contains("baje")) {
            val now = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return AiReply(
                text = if (hindi) "Abhi samay $now hai." else "It is currently $now.",
                sourceRef = "Device Clock (Offline)"
            )
        }
        if (lower.contains("date") || lower.contains("today") || lower.contains("tareekh") || lower.contains("aaj")) {
            val today = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
            return AiReply(
                text = if (hindi) "Aaj $today hai." else "Today is $today.",
                sourceRef = "Device Clock (Offline)"
            )
        }

        // 4. Offline Math / Percentage / Unit conversion
        tryEvaluateUtility(lower)?.let { result ->
            return AiReply(
                text = result,
                sourceRef = "Offline Calculator"
            )
        }

        // 5. Status / Vault Summary / Tasks / Project introspection
        if (lower == "status" || lower.contains("my tasks") || lower.contains("pending tasks") || lower.contains("mera kaam") || lower.contains("summarize") || lower == "summary") {
            val projectInfo = activeProject?.let {
                "\n• Active project: ${it.name} (${it.status})" +
                    if (it.nextSteps.isNotBlank()) "\n  Next step: ${it.nextSteps.take(100)}" else ""
            }.orEmpty()
            return AiReply(
                text = if (hindi) {
                    "RAVAN Offline Vault Summary:\n• Zero-Network privacy active (kuch bhi internet par nahi jaata).\n• Active responsibilities: $activeTaskCount\n• Memory matches for query: ${memoryMatches.size}$projectInfo\n• Encryption: Android Keystore AES-256-GCM"
                } else {
                    "RAVAN Offline Vault Summary:\n• Zero-Network Mode active — nothing leaves this phone.\n• Active responsibilities: $activeTaskCount\n• Matched memory notes: ${memoryMatches.size}$projectInfo\n• Encryption: Android Keystore AES-256-GCM"
                },
                sourceRef = "Local System Summary"
            )
        }

        // 6. Code / Error detection directly inside chat
        if (looksLikeCode(trimmed)) {
            return explainCode(trimmed, "", language)
        }

        // 7. Project update proposal detection
        val projectKeywords = listOf("decision:", "next step:", "built:", "todo:", "project update")
        val proposedField = when {
            lower.contains("decision") -> "decisions"
            lower.contains("built") || lower.contains("completed") -> "builtSoFar"
            lower.contains("next step") || lower.contains("todo") -> "nextSteps"
            else -> null
        }
        val proposalText = if (activeProject != null && (proposedField != null || projectKeywords.any { lower.contains(it) })) {
            trimmed.take(180)
        } else null

        // 8. Grounded Memory Recall reply
        if (memoryMatches.isNotEmpty()) {
            val topNotes = memoryMatches.take(3)
            val body = buildString {
                if (hindi) append("Maine aapki encrypted memory mein related notes dhoondhe hain:\n\n")
                else append("Here is what I found in your encrypted local memory:\n\n")
                topNotes.forEachIndexed { i, n ->
                    append("${i + 1}. **${n.title}** (${n.category})\n${n.content.take(260)}\n\n")
                }
                if (proposalText != null && activeProject != null) {
                    append("Note: I also proposed adding this to project '${activeProject.name}' — review it in Projects.")
                }
            }.trim()
            return AiReply(
                text = body,
                sourceRef = "Memory Vault (${topNotes.size} match${if (topNotes.size > 1) "es" else ""})",
                proposedProjectNote = proposalText,
                proposedField = proposedField ?: "nextSteps"
            )
        }

        // 9. Friendly bilingual greetings
        val greetings = listOf("hi", "hello", "hey", "namaste", "hola", "good morning", "good evening")
        if (greetings.any { lower == it || lower.startsWith("$it ") }) {
            val nameHint = activeProject?.let { " Current project: ${it.name}." }.orEmpty()
            return AiReply(
                text = if (hindi) {
                    "Namaste! Main RAVAN hoon. Aap kuch bhi save kar sakte hain ('save i am raj' / 'yaad rakhna ...'), discount/split calculate karein, password/UUID banayein, ya code check karein.$nameHint"
                } else {
                    "Hey! I'm RAVAN. I can remember notes (\"save i am raj\"), calculate discounts & splits, generate passwords & UUIDs, analyze code/JSON, and summarize shared text or chats.$nameHint"
                },
                sourceRef = "RAVAN"
            )
        }

        // 10. Clean local fallback
        return AiReply(
            text = if (hindi) {
                "\"$trimmed\" ke liye aapke vault mein abhi koi note ya saved answer nahi mila.\n\nAap ye kar sakte hain:\n• \"save ...\" ya \"yaad rakhna ...\" likhkar memory mein save karein\n• Discount/Math (\"20% off 1200\", \"split 1500 by 3\") ya \"uuid\" try karein\n• Code/JSON paste karke check karein\n• Text ya chat file summarize karein."
            } else {
                "No saved note or answer matched \"${trimmed.take(80)}\" yet.\n\nYou can:\n• Say \"save ...\" or \"remember that ...\" to store it\n• Run quick math like \"20% off 1200\" or \"split 2400 by 4\"\n• Generate a \"uuid\" or \"generate password 16\", or paste code/JSON to inspect\n• Share text or files to Live View for instant analysis."
            },
            sourceRef = "RAVAN",
            proposedProjectNote = proposalText,
            proposedField = proposedField ?: "nextSteps"
        )
    }

    override suspend fun explainScreen(
        descriptionOrTitle: String,
        extractedText: String?,
        question: String,
        watchOnly: Boolean,
        formAssistMode: Boolean,
        language: RavanLanguage
    ): AiReply {
        delay(220)
        val text = extractedText.orEmpty().trim()
        val hasText = text.isNotBlank()

        if (watchOnly) {
            return AiReply(
                text = buildString {
                    append("Watch-Only Mode active for \"$descriptionOrTitle\". Zero taps or actions will be executed.\n")
                    if (hasText) {
                        append("\nObserved ${text.lines().size} line(s) / ${wordsOf(text).size} words.\n")
                        append("Key lines detected:\n")
                        text.lines().map { it.trim() }.filter { it.isNotBlank() }.take(5).forEachIndexed { idx, line ->
                            append("${idx + 1}. ${line.take(100)}\n")
                        }
                    }
                    append("\nAdd steps manually below and tap Save to store a reusable workflow (passwords/OTPs auto-stripped).")
                },
                sourceRef = "Live View • Watch Only (Offline)"
            )
        }

        if (formAssistMode) {
            val questions = text.lines().map { it.trim() }.filter { it.endsWith("?") || it.contains(":") }
            return AiReply(
                text = buildString {
                    append("Offline Form Field Scanner — \"$descriptionOrTitle\"\n\n")
                    if (questions.isNotEmpty()) {
                        append("Detected ${questions.size} potential field(s)/question(s):\n")
                        questions.take(10).forEachIndexed { idx, q ->
                            append("${idx + 1}. ${q.take(120)}\n")
                        }
                    } else if (hasText) {
                        append("No '?' fields detected in text. Paste form questions (one per line) to list them for review.\n")
                    } else {
                        append("Pick a .txt/.md file or paste/share visible form text so RAVAN can extract every question offline.\n")
                    }
                    append("\nPrivacy Rule: RAVAN never auto-submits forms or copies passwords/OTPs.")
                },
                sourceRef = "Live View • Form Scanner (Offline)"
            )
        }

        if (!hasText) {
            return AiReply(
                text = "Loaded \"$descriptionOrTitle\". Paste or share visible text above for a line-by-line summary, keywords, and link scan.",
                sourceRef = "Live View"
            )
        }

        // Real offline text + ML Kit visual label analysis
        val rawLines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val visualHeader = rawLines.firstOrNull { it.startsWith("[Visual Objects / Scenes (ML Kit):") }
        val visualTagsText = visualHeader
            ?.removePrefix("[Visual Objects / Scenes (ML Kit):")
            ?.removeSuffix("]")
            ?.trim()
            .orEmpty()
        val lines = rawLines.filterNot { it == visualHeader }
        val ocrOnlyText = lines.joinToString("\n")
        val wordCount = wordsOf(ocrOnlyText).size
        val urls = Regex("https?://\\S+").findAll(ocrOnlyText).map { it.value }.distinct().take(5).toList()
        val questions = lines.filter { it.endsWith("?") }.take(5)
        val topTerms = extractKeywords(ocrOnlyText, 8)
        val qWords = wordsOf(question).filter { it.length >= 3 }.toSet()
        val matchingLines = if (qWords.isNotEmpty() && !question.lowercase().contains("explain this screen")) {
            lines.filter { ln ->
                val l = ln.lowercase()
                qWords.any { l.contains(it) }
            }.take(6)
        } else emptyList()

        val summary = buildString {
            append("Offline Breakdown — \"$descriptionOrTitle\"\n")
            if (visualTagsText.isNotBlank()) {
                append("• Visual tags (ML Kit): $visualTagsText\n")
            }
            if (lines.isNotEmpty()) {
                append("• Text stats: ${lines.size} lines • $wordCount words • ~${(wordCount / 200).coerceAtLeast(1)} min read\n")
                if (topTerms.isNotEmpty()) append("• Key topics: ${topTerms.joinToString(", ")}\n")
                if (urls.isNotEmpty()) append("• Links found (${urls.size}): ${urls.joinToString(", ")}\n")
                if (matchingLines.isNotEmpty()) {
                    append("\nLines matching your question:\n")
                    matchingLines.forEachIndexed { i, ln -> append("${i + 1}. ${ln.take(150)}\n") }
                } else {
                    append("\nPreview of key lines:\n")
                    lines.take(6).forEachIndexed { i, ln -> append("${i + 1}. ${ln.take(140)}\n") }
                }
                if (questions.isNotEmpty()) {
                    append("\nQuestions spotted:\n")
                    questions.forEach { append("• ${it.take(120)}\n") }
                }
            } else if (visualTagsText.isNotBlank()) {
                append("\nNo readable text found in this frame. Identified objects/scenes above using offline ML Kit Image Labeling.")
            }
        }.trim()

        val sourceLabel = if (visualTagsText.isNotBlank()) {
            "Live View • OCR + ML Kit Labels (Offline)"
        } else {
            "Live View • Offline Text Analyzer"
        }
        return AiReply(text = summary, sourceRef = sourceLabel)
    }

    override suspend fun inspectCameraScene(
        mode: String,
        question: String,
        language: RavanLanguage
    ): AiReply {
        delay(200)
        val isCoach = mode.equals("Live Coach", ignoreCase = true)
        return AiReply(
            text = if (isCoach) {
                "Live Coach active — no photos or video are saved. Use the alignment reticle while following your step checklist.\n\nNote: For electrical or mechanical work, always power off and verify manually."
            } else {
                "Scene noted: \"${question.ifBlank { "Inspect visible scene" }}\".\n\nNo images are saved or uploaded."
            },
            sourceRef = "Real World • $mode"
        )
    }

    override suspend fun explainCode(
        codeSnippet: String,
        errorText: String,
        language: RavanLanguage
    ): AiReply {
        delay(180)
        val code = codeSnippet.trim()
        val err = errorText.trim()
        val lines = code.lines()
        val nonEmpty = lines.count { it.isNotBlank() }

        val findings = mutableListOf<String>()
        val openBraces = code.count { it == '{' }
        val closeBraces = code.count { it == '}' }
        if (openBraces != closeBraces) {
            findings += "Unbalanced braces: $openBraces '{' vs $closeBraces '}'."
        }
        val openParens = code.count { it == '(' }
        val closeParens = code.count { it == ')' }
        if (openParens != closeParens) {
            findings += "Unbalanced parentheses: $openParens '(' vs $closeParens ')'."
        }
        if (code.contains("!!")) {
            findings += "Found Kotlin non-null assertion '!!' — risk of NullPointerException. Prefer safe calls (?.) or ?:."
        }
        if (Regex("catch\\s*\\([^)]*\\)\\s*\\{\\s*\\}").containsMatchIn(code)) {
            findings += "Empty catch block detected — silently swallows errors. Log or surface the error to UI state."
        }
        if (Regex("(?i)(api[_-]?key|password|secret)\\s*=\\s*[\"'][^\"']+[\"']").containsMatchIn(code)) {
            findings += "Possible hardcoded credential/secret detected — never store secrets in source code."
        }
        if (code.contains("GlobalScope.")) {
            findings += "GlobalScope usage detected — prefer viewModelScope or lifecycleScope to prevent memory leaks."
        }
        if (code.contains("Thread.sleep")) {
            findings += "Thread.sleep blocks threads — prefer coroutine delay() on Android."
        }
        if (Regex("except\\s*:").containsMatchIn(code)) {
            findings += "Bare Python 'except:' catches system exits & masks bugs — catch a specific exception."
        }
        if (Regex("(?i)(SELECT|UPDATE|DELETE)\\s+.+\\+\\s*[A-Za-z_]").containsMatchIn(code)) {
            findings += "Possible SQL string concatenation — use parameterized queries to prevent SQL injection."
        }
        if (Regex("\\b(Log\\.d|println\\(|console\\.log\\()").containsMatchIn(code)) {
            findings += "Debug logging calls detected — consider removing or guarding them in release builds."
        }
        if (code.contains("TODO")) {
            val todoCount = Regex("TODO").findAll(code).count()
            findings += "Found $todoCount TODO marker(s) still pending."
        }

        val funcs = Regex("(?:fun|function|def|void|public|private)\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*\\(")
            .findAll(code).map { it.groupValues[1] }.distinct().take(10).toList()

        // Error text diagnostics
        val errLower = err.lowercase()
        val errTip = when {
            errLower.contains("nullpointerexception") -> "NullPointerException: an object was null when dereferenced. Check initialization order and use safe calls (?.) / Elvis (?:)."
            errLower.contains("indexoutofboundsexception") || errLower.contains("arrayindexoutofbounds") -> "IndexOutOfBounds: list/array accessed outside 0..size-1. Use getOrNull() or check bounds first."
            errLower.contains("classcastexception") -> "ClassCastException: unsafe cast failed. Use safe cast 'as?' and check with 'is'."
            errLower.contains("networkonmainthread") -> "NetworkOnMainThreadException: move network I/O onto Dispatchers.IO (or keep RAVAN offline)."
            errLower.contains("unresolved reference") -> "Unresolved reference: missing import, typo, or dependency not declared in Gradle."
            errLower.contains("securityexception") -> "SecurityException: missing Android permission in Manifest or runtime permission grant."
            errLower.contains("calledfromwrongthread") -> "UI touched from a background thread. Switch to Dispatchers.Main before updating views."
            errLower.contains("outofmemoryerror") -> "OutOfMemoryError: large bitmap or leak holding references. Downsample images & bound caches."
            err.isNotBlank() -> "Error noted: \"$err\". Check the top frame inside your own package name in the stack trace."
            else -> null
        }

        val text = buildString {
            append("Offline Static Code Inspector ($nonEmpty non-empty lines)\n\n")
            if (errTip != null) append("Error Diagnosis:\n• $errTip\n\n")
            if (funcs.isNotEmpty()) append("Functions / methods spotted: ${funcs.joinToString(", ")}\n\n")
            if (findings.isNotEmpty()) {
                append("Issues & checks:\n")
                findings.forEach { append("• $it\n") }
            } else {
                append("• No common syntax/balance/safety red flags caught by static checks.\n")
            }
            append("\nPolicy: RAVAN helps explain, debug, and study your own code — never cracking licenses or bypassing logins.")
        }.trim()

        return AiReply(text = text, sourceRef = "Offline Static Code Analyzer")
    }

    override suspend fun liveVoiceTurn(
        spokenText: String,
        language: RavanLanguage,
        memoryMatches: List<MemoryMatch>,
        customAnswerMatch: Pair<String, String>?
    ): AiReply = chatReply(
        prompt = spokenText,
        language = language,
        memoryMatches = memoryMatches,
        customAnswerMatch = customAnswerMatch,
        activeProject = null,
        activeTaskCount = 0
    )

    private fun looksLikeCode(text: String): Boolean {
        val codeHints = listOf("fun ", "class ", "val ", "var ", "def ", "function ", "NullPointerException", "Exception:", "import ", "SELECT ")
        return text.contains('{') && text.contains('}') || codeHints.count { text.contains(it) } >= 2
    }

    private fun wordsOf(text: String): List<String> =
        text.lowercase().split(Regex("[^a-zA-Z0-9\\u0900-\\u097F]+")).filter { it.isNotBlank() }

    private fun extractKeywords(text: String, limit: Int): List<String> {
        val stop = setOf("the", "and", "for", "that", "this", "with", "from", "have", "your", "are", "was", "not", "but", "can", "will", "about", "what", "when", "where", "which", "into", "hai", "aur", "par", "nahi", "kya")
        return wordsOf(text)
            .filter { it.length >= 4 && it !in stop }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    private fun tryEvaluateUtility(lower: String): String? {
        // Offline UUID generator
        if (lower == "uuid" || lower == "generate uuid" || lower == "new uuid") {
            return "UUID v4 (generated offline):\n${UUID.randomUUID()}"
        }

        // Offline secure random password generator (never persisted)
        Regex("(?:generate|new|create)\\s+password(?:\\s+(\\d{1,2}))?").find(lower)?.let { m ->
            val len = (m.groupValues[1].toIntOrNull() ?: 16).coerceIn(8, 48)
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*"
            val rng = SecureRandom()
            val pwd = (1..len).map { alphabet[rng.nextInt(alphabet.length)] }.joinToString("")
            return "Random $len-char password (not saved to vault):\n$pwd"
        }

        // Offline SHA-256 hash
        if (lower.startsWith("sha256 ") || lower.startsWith("hash ")) {
            val target = lower.substringAfter(" ").trim()
            if (target.isNotEmpty()) {
                val digest = MessageDigest.getInstance("SHA-256").digest(target.toByteArray(Charsets.UTF_8))
                val hex = digest.joinToString("") { "%02x".format(it) }
                return "SHA-256(\"$target\"):\n$hex"
            }
        }

        // Discount calculator: "20% off 1200"
        Regex("([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*(?:off|discount)\\s*(?:on|from)?\\s*([0-9]+(?:\\.[0-9]+)?)").find(lower)?.let { m ->
            val pct = m.groupValues[1].toDoubleOrNull() ?: return null
            val price = m.groupValues[2].toDoubleOrNull() ?: return null
            val save = price * (pct / 100.0)
            return "Discount ($pct% off ${formatNum(price)}):\n• You save: ${formatNum(save)}\n• Final price: ${formatNum(price - save)}"
        }

        // Split bill: "split 2400 by 4"
        Regex("split\\s+([0-9]+(?:\\.[0-9]+)?)\\s*(?:by|between|among|/)\\s*([0-9]+)").find(lower)?.let { m ->
            val total = m.groupValues[1].toDoubleOrNull() ?: return null
            val people = m.groupValues[2].toIntOrNull() ?: return null
            if (people <= 0) return "Cannot split among 0 people."
            return "Split ${formatNum(total)} among $people people = ${formatNum(total / people)} each"
        }

        // EMI calculator: "emi 100000 10 12" (principal, annual %, months)
        Regex("emi\\s+([0-9]+(?:\\.[0-9]+)?)\\s+([0-9]+(?:\\.[0-9]+)?)%?\\s+([0-9]+)").find(lower)?.let { m ->
            val p = m.groupValues[1].toDoubleOrNull() ?: return null
            val annual = m.groupValues[2].toDoubleOrNull() ?: return null
            val n = m.groupValues[3].toIntOrNull() ?: return null
            if (n <= 0) return null
            val r = (annual / 12.0) / 100.0
            val emi = if (r == 0.0) p / n else p * r * (1 + r).pow(n) / ((1 + r).pow(n) - 1)
            val totalPay = emi * n
            return "EMI Estimate (${formatNum(p)} @ $annual% for $n months):\n• Monthly EMI: ${formatNum(emi)}\n• Total Interest: ${formatNum(totalPay - p)}\n• Total Payable: ${formatNum(totalPay)}"
        }

        // Square root: "sqrt 144"
        Regex("sqrt\\s*\\(?([0-9]+(?:\\.[0-9]+)?)\\)?").find(lower)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull() ?: return null
            return "√${formatNum(v)} = ${formatNum(sqrt(v))}"
        }

        // Base64 encode (safe offline)
        if (lower.startsWith("base64 encode ") && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val raw = lower.removePrefix("base64 encode ")
            return "Base64 Encoded:\n${Base64.getEncoder().encodeToString(raw.toByteArray(Charsets.UTF_8))}"
        }

        // Percentage: "25% of 4800"
        Regex("([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*(?:of|ka)\\s*([0-9]+(?:\\.[0-9]+)?)").find(lower)?.let { m ->
            val pct = m.groupValues[1].toDoubleOrNull() ?: return null
            val total = m.groupValues[2].toDoubleOrNull() ?: return null
            val result = (pct / 100.0) * total
            return "$pct% of $total = ${formatNum(result)}"
        }

        // Unit conversions
        Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(km|kilometer|kilometers|miles|mile|kg|lb|lbs|c|celsius|f|fahrenheit|cm|inch|inches|m|ft)\\s*(?:to|in|into|me)\\s*(km|miles|mile|kg|lb|lbs|c|celsius|f|fahrenheit|cm|inch|inches|m|ft)")
            .find(lower)?.let { m ->
                val v = m.groupValues[1].toDoubleOrNull() ?: return null
                val from = m.groupValues[2]
                val to = m.groupValues[3]
                val converted: Pair<Double, String>? = when {
                    from.startsWith("km") && to.startsWith("mile") -> (v * 0.621371) to "miles"
                    from.startsWith("mile") && to.startsWith("km") -> (v / 0.621371) to "km"
                    from == "kg" && to.startsWith("lb") -> (v * 2.20462) to "lbs"
                    from.startsWith("lb") && to == "kg" -> (v / 2.20462) to "kg"
                    from.startsWith("c") && to.startsWith("f") -> ((v * 9.0 / 5.0) + 32.0) to "°F"
                    from.startsWith("f") && to.startsWith("c") -> ((v - 32.0) * 5.0 / 9.0) to "°C"
                    from == "cm" && to.startsWith("inch") -> (v / 2.54) to "inches"
                    from.startsWith("inch") && to == "cm" -> (v * 2.54) to "cm"
                    from == "m" && to == "ft" -> (v * 3.28084) to "ft"
                    from == "ft" && to == "m" -> (v / 3.28084) to "m"
                    else -> null
                }
                if (converted != null) return "${formatNum(v)} $from = ${formatNum(converted.first)} ${converted.second}"
            }

        // Basic arithmetic: "145 * 32", "calculate 2^10 + 5"
        val expr = lower.removePrefix("calculate").removePrefix("what is").removePrefix("calc").trim()
        if (expr.matches(Regex("[0-9.+\\-*/^()\\s]+")) && expr.any { it in "+-*/^" }) {
            return evalArithmetic(expr)?.let { "$expr = ${formatNum(it)}" }
        }
        return null
    }

    private fun formatNum(d: Double): String {
        return if (abs(d - d.toLong().toDouble()) < 1e-6) d.toLong().toString()
        else String.format(Locale.getDefault(), "%.2f", d)
    }

    // Tiny safe recursive descent arithmetic parser (no eval/JS engines!)
    private fun evalArithmetic(input: String): Double? = runCatching {
        val s = input.replace(" ", "")
        val parser = object {
            var pos = 0
            fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'
            fun eat(c: Char): Boolean {
                if (peek() == c) { pos++; return true }
                return false
            }
            fun parseExpr(): Double {
                var x = parseTerm()
                while (true) {
                    x = when {
                        eat('+') -> x + parseTerm()
                        eat('-') -> x - parseTerm()
                        else -> return x
                    }
                }
            }
            fun parseTerm(): Double {
                var x = parseFactor()
                while (true) {
                    x = when {
                        eat('*') -> x * parseFactor()
                        eat('/') -> {
                            val d = parseFactor()
                            if (d == 0.0) throw ArithmeticException("Divide by zero")
                            x / d
                        }
                        else -> return x
                    }
                }
            }
            fun parseFactor(): Double {
                if (eat('+')) return parseFactor()
                if (eat('-')) return -parseFactor()
                val start = pos
                var v = if (eat('(')) {
                    val inner = parseExpr()
                    if (!eat(')')) throw IllegalArgumentException("Unclosed paren")
                    inner
                } else {
                    while (peek() in '0'..'9' || peek() == '.') pos++
                    if (start == pos) throw IllegalArgumentException("Expected number")
                    s.substring(start, pos).toDouble()
                }
                if (eat('^')) {
                    v = v.pow(parseFactor())
                }
                return v
            }
        }
        val res = parser.parseExpr()
        if (parser.pos != s.length) throw IllegalArgumentException("Trailing chars")
        res
    }.getOrNull()

    private fun isPlanChangeRequest(lower: String, hasExistingPlan: Boolean): Boolean {
        val explicitPlanPhrases = listOf(
            "update plan", "change plan", "modify plan", "edit plan", "revise plan",
            "add to plan", "remove from plan", "in the plan", "on the plan",
            "plan update", "plan change", "plan badlo", "plan mein"
        )
        if (explicitPlanPhrases.any { lower.contains(it) }) return true
        if (!hasExistingPlan) return false

        // When this chat already has saved plan notes, treat direct modification/implementation requests as plan updates!
        val changeVerbs = listOf(
            "change", "update", "modify", "revise", "replace", "instead", "switch to",
            "add ", "remove ", "drop ", "move ", "skip ", "priority", "milestone",
            "deadline", "step ", "implement", "badal", "jodo", "hatao", "naya step"
        )
        return changeVerbs.any { lower.contains(it) }
    }

    private fun buildPlanModeReply(
        trimmed: String,
        hindi: Boolean,
        chatPlanNotes: List<MemoryMatch>,
        memoryMatches: List<MemoryMatch>,
        activeProject: ProjectSnapshot?,
        activeTaskCount: Int
    ): AiReply {
        val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        val existingVersions = chatPlanNotes.sumOf { note ->
            1 + Regex("---\\s*Update v\\d+").findAll(note.content).count()
        }
        val nextVerLabel = if (existingVersions == 0) "v1" else "v${existingVersions + 1}"
        val cleanGoal = trimmed.ifBlank { "Update project roadmap from attached notes" }
        val extractedPoints = cleanGoal
            .split(Regex("[\\n;.]+"))
            .map { it.trim().removePrefix("-").removePrefix("•").trim() }
            .filter { it.length >= 3 }
            .take(8)
            .ifEmpty { listOf(cleanGoal) }

        val priorContextBlock = if (chatPlanNotes.isNotEmpty()) {
            chatPlanNotes.joinToString("\n") { n ->
                val latestSnippet = n.content.lines()
                    .filter { it.isNotBlank() }
                    .takeLast(6)
                    .joinToString(" | ")
                    .take(260)
                "• ${n.title}: $latestSnippet"
            }
        } else {
            if (hindi) "• Is chat ke liye pehla plan ban raha hai (koi purana plan note nahi mila)."
            else "• First plan for this chat (no prior plan notes linked yet)."
        }

        val relatedNotesBlock = if (memoryMatches.isNotEmpty()) {
            memoryMatches.filter { it.category != "plan" }.take(3).joinToString("\n") { n ->
                "• ${n.title} (${n.category}): ${n.content.take(140)}"
            }
        } else ""

        val planNoteEntry = buildString {
            append("Goal / Request: $cleanGoal\n")
            if (activeProject != null) append("Active Project: ${activeProject.name} (${activeProject.status})\n")
            append("Action Steps:\n")
            extractedPoints.forEachIndexed { idx, step ->
                append("${idx + 1}. $step\n")
            }
            if (relatedNotesBlock.isNotBlank()) {
                append("Linked Notes Used:\n$relatedNotesBlock\n")
            }
            append("Tasks Active at Plan Time: $activeTaskCount")
        }.trim()

        val replyText = buildString {
            if (hindi) {
                append("📋 Project Plan $nextVerLabel ($stamp) — Auto-saved to Notes\n\n")
                append("1) Goal:\n$cleanGoal\n\n")
                append("2) Pichhle Chat Notes (${chatPlanNotes.size}):\n$priorContextBlock\n\n")
                append("3) Action Steps:\n")
                extractedPoints.forEachIndexed { i, s -> append("${i + 1}. $s\n") }
                if (relatedNotesBlock.isNotBlank()) {
                    append("\n4) Extra Vault Context:\n$relatedNotesBlock\n")
                }
                append("\n✅ yeh plan aapke Memory → Plans mein safe append ho gaya hai (koi purana plan delete nahi hua).")
            } else {
                append("📋 Project Plan $nextVerLabel ($stamp) — Auto-saved to Notes\n\n")
                append("1. Goal / Scope:\n$cleanGoal\n\n")
                append("2. Context from All Chat Plan Notes (${chatPlanNotes.size}):\n$priorContextBlock\n\n")
                append("3. Planned Steps:\n")
                extractedPoints.forEachIndexed { i, s -> append("${i + 1}. $s\n") }
                if (relatedNotesBlock.isNotBlank()) {
                    append("\n4. Related Memory Notes Pulled In:\n$relatedNotesBlock\n")
                }
                append("\n✅ Saved non-destructively to encrypted Memory → Plans (all previous plans kept intact). Switch to Default anytime — direct edits will still auto-log updates.")
            }
        }.trim()

        return AiReply(
            text = replyText,
            sourceRef = "Plan Mode • Auto-saved ($nextVerLabel)",
            proposedProjectNote = if (activeProject != null) "Plan $nextVerLabel: ${cleanGoal.take(140)}" else null,
            proposedField = "nextSteps",
            planEntryToAppend = planNoteEntry,
            planEntryLabel = "Plan Mode"
        )
    }

    private fun buildDefaultPlanUpdateReply(
        trimmed: String,
        hindi: Boolean,
        chatPlanNotes: List<MemoryMatch>,
        activeProject: ProjectSnapshot?
    ): AiReply {
        val stamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
        val existingVersions = chatPlanNotes.sumOf { note ->
            1 + Regex("---\\s*Update v\\d+").findAll(note.content).count()
        }
        val nextVerLabel = if (existingVersions == 0) "v1" else "v${existingVersions + 1}"

        val changeEntry = buildString {
            append("Change Requested (Default Mode): $trimmed\n")
            if (activeProject != null) append("Project: ${activeProject.name}\n")
            append("Implementation Action:\n")
            append("1. Recorded this change in Plan Notes without deleting any prior plan.\n")
            append("2. Apply & verify: ${trimmed.take(220)}\n")
            append("3. Review Memory → Plans to trace full history from v1 to $nextVerLabel.")
        }.trim()

        val replyText = buildString {
            if (hindi) {
                append("📝 Plan Update $nextVerLabel ($stamp) — Purana Plan Safe Hai\n\n")
                append("Notes mein append kiye gaye changes:\n• $trimmed\n\n")
                append("Implementation Steps:\n")
                append("1. Purane sabhi plans untouched rakhe gaye hain.\n")
                append("2. Naya update \"$nextVerLabel\" Memory → Plans mein save ho gaya.\n")
                append("3. Ab is change ke hisaab se next action: ${trimmed.take(180)}")
            } else {
                append("📝 Plan Update $nextVerLabel Logged ($stamp) — Previous Plans Preserved\n\n")
                append("Written to Memory → Plans (Default Mode auto-update):\n• $trimmed\n\n")
                append("Implementation Steps:\n")
                append("1. Kept all previous plan versions intact (zero deletions).\n")
                append("2. Appended revision $nextVerLabel to this chat's encrypted plan note.\n")
                append("3. Ready to execute: ${trimmed.take(180)}\n\n")
                append("Tip: Switch to \"Plan\" mode anytime to review all chat notes together as a full roadmap.")
            }
        }.trim()

        return AiReply(
            text = replyText,
            sourceRef = "Default Mode • Plan Update Logged ($nextVerLabel)",
            proposedProjectNote = if (activeProject != null) "Plan Update $nextVerLabel: ${trimmed.take(140)}" else null,
            proposedField = "decisions",
            planEntryToAppend = changeEntry,
            planEntryLabel = "Default Mode • Plan Update"
        )
    }
}
