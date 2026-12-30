package com.example.core

import android.app.ActivityManager
import android.content.Context

enum class IncompleteReason(val label: String) {
    UNCLOSED_CODE_FENCE("Unclosed code block"),
    TRAILING_PUNCTUATION("Cut off mid-phrase"),
    TRAILING_CONNECTOR("Cut off mid-sentence"),
    INCOMPLETE_LIST_ITEM("List stopped early"),
    UNCLOSED_BRACKET("Unclosed bracket"),
    MISSING_ENDING("Incomplete ending"),
    TOKEN_LIMIT("Reached chunk limit")
}

data class ContinuationPrompt(
    val contextPacket: String,
    val userPrompt: String,
    val tailAnchor: String
)

/**
 * Pure-Kotlin, ultra-lightweight helper designed for 1 GB RAM devices.
 * Handles:
 *  - Low-RAM device detection and safe context/token budgets
 *  - Detecting when an assistant reply looks cut off or incomplete
 *  - Building tiny tail-anchored continuation prompts (no full-history RAM spike)
 *  - Stitching continued text seamlessly with overlap deduplication
 *  - Extracting compact, masked summaries for opt-in ARJUN auto-save
 */
object AnswerContinuationHelper {

    const val LOW_RAM_THRESHOLD_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB total -> treat as low-RAM
    const val LOW_RAM_CTX = 768
    const val LOW_RAM_THREADS = 2
    const val LOW_RAM_MAX_TOKENS = 192
    const val LOW_RAM_ARJUN_BUDGET_CHARS = 700
    const val LOW_RAM_TAIL_ANCHOR_CHARS = 320

    const val STANDARD_CTX = 2048
    const val STANDARD_MAX_TOKENS = 384
    const val STANDARD_ARJUN_BUDGET_CHARS = 2000
    const val STANDARD_TAIL_ANCHOR_CHARS = 480

    private val continuePhrases = setOf(
        "continue", "/continue", "continue please", "continue it", "continue from there",
        "continue where you left", "continue where you left off", "keep going", "go on",
        "finish", "finish it", "finish answer", "next part", "complete it", "more",
        "aage", "aage batao", "aage likho", "agla", "poora karo", "pura karo",
        "आगे", "आगे बताओ", "आगे लिखो", "पूरा करो"
    )

    private val trailingConnectors = setOf(
        "and", "or", "but", "because", "therefore", "however", "so", "then",
        "with", "for", "to", "that", "which", "who", "where", "when", "if",
        "the", "a", "an", "in", "on", "of", "at", "by", "from", "as",
        "aur", "lekin", "kyunki", "isliye", "toh", "phir", "ya", "ka", "ki", "ke",
        "और", "लेकिन", "क्योंकि", "इसलिए", "तो", "फिर", "या"
    )

    private val leadingEchoPrefixes = listOf(
        "continuing from where we left off:",
        "continuing from where i left off:",
        "here is the continuation:",
        "continuation:",
        "continuing:",
        "resuming:"
    )

    fun isLowRamDevice(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return true
        if (am.isLowRamDevice) return true
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return memInfo.totalMem in 1L..LOW_RAM_THRESHOLD_BYTES
    }

    fun isContinueCommand(rawInput: String): Boolean {
        val clean = rawInput.trim().lowercase().replace(Regex("\\s+"), " ").trimEnd('.', '!', '?')
        if (clean.isBlank()) return false
        return clean in continuePhrases || clean.startsWith("/continue ")
    }

    /**
     * Checks whether [text] appears cut off or incomplete.
     * Skips short confirmations, ARJUN command notices, and explicit slash-command receipts.
     */
    fun detectIncomplete(text: String, hitTokenCap: Boolean = false): IncompleteReason? {
        val trimmed = text.trimEnd()
        if (trimmed.isEmpty()) return null
        if (hitTokenCap) return IncompleteReason.TOKEN_LIMIT

        // Skip short system notices / receipts (e.g. "Saved to ARJUN as #1.")
        if (trimmed.startsWith("ARJUN ") || trimmed.startsWith("Saved ") || trimmed.startsWith("Deleted ")) {
            return null
        }

        // 1. Unclosed markdown code fence ```
        val fenceCount = Regex("```").findAll(trimmed).count()
        if (fenceCount % 2 == 1) return IncompleteReason.UNCLOSED_CODE_FENCE

        val lastLine = trimmed.lineSequence().lastOrNull()?.trim().orEmpty()
        if (lastLine.isEmpty()) return null

        // 2. Truncated ellipsis or open connector punctuation
        if (trimmed.endsWith("...") || trimmed.endsWith("…") ||
            trimmed.endsWith(",") || trimmed.endsWith(";") ||
            trimmed.endsWith("-") || trimmed.endsWith("—") ||
            trimmed.endsWith("–") || trimmed.endsWith("/")
        ) {
            return IncompleteReason.TRAILING_PUNCTUATION
        }

        // 3. Abrupt list marker with no content (e.g. "3." or "-" or "*")
        if (Regex("^(\\d+[.)]|[-*•])$").matches(lastLine)) {
            return IncompleteReason.INCOMPLETE_LIST_ITEM
        }

        // 4. Trailing colon after substantial multi-word lead-in (likely cut off before list/code)
        if (trimmed.endsWith(":") && trimmed.length >= 24 && !trimmed.contains("\n- ") && lastLine.split(" ").size >= 3) {
            return IncompleteReason.TRAILING_PUNCTUATION
        }

        // 5. Unclosed parenthesis / square bracket on the last line
        val openParens = lastLine.count { it == '(' } - lastLine.count { it == ')' }
        val openBrackets = lastLine.count { it == '[' } - lastLine.count { it == ']' }
        if (openParens > 0 || openBrackets > 0) {
            return IncompleteReason.UNCLOSED_BRACKET
        }

        // 6. Ends with a dangling connector word (English / Hinglish / Hindi)
        val lastWord = lastLine
            .substringAfterLast(' ')
            .trim()
            .lowercase()
            .trimEnd('.', ',', ';', ':')
        if (lastWord in trailingConnectors && trimmed.length >= 20 && !hasSentenceTerminator(lastLine)) {
            return IncompleteReason.TRAILING_CONNECTOR
        }

        // 7. Longer prose ending with no sentence-ending punctuation
        val looksLikeHeading = lastLine.startsWith("#") || lastLine.startsWith("**") && lastLine.endsWith("**")
        if (trimmed.length >= 80 && !looksLikeHeading && !hasSentenceTerminator(lastLine)) {
            return IncompleteReason.MISSING_ENDING
        }

        return null
    }

    /**
     * Detects the language tag of an unclosed code fence (e.g. ```kotlin), if any.
     */
    fun openCodeFenceLanguage(text: String): String? {
        val matches = Regex("```([a-zA-Z0-9_+#.-]*)").findAll(text).toList()
        return if (matches.size % 2 == 1) matches.last().groupValues[1].ifBlank { null } else null
    }

    /**
     * Builds a tiny, RAM-safe continuation prompt anchored strictly at the end of [existingAnswer].
     */
    fun buildContinuationPrompt(
        originalPrompt: String,
        existingAnswer: String,
        lowRamMode: Boolean = true
    ): ContinuationPrompt {
        val anchorBudget = if (lowRamMode) LOW_RAM_TAIL_ANCHOR_CHARS else STANDARD_TAIL_ANCHOR_CHARS
        val trimmedAnswer = existingAnswer.trimEnd()
        val anchor = if (trimmedAnswer.length <= anchorBudget) {
            trimmedAnswer
        } else {
            val rawTail = trimmedAnswer.takeLast(anchorBudget)
            val cleanBreak = rawTail.indexOf(' ')
            if (cleanBreak in 1..40) rawTail.substring(cleanBreak + 1) else rawTail
        }
        val openLang = openCodeFenceLanguage(trimmedAnswer)
        val contextPacket = buildString {
            appendLine("[Continuation Task]")
            if (originalPrompt.isNotBlank()) {
                appendLine("Original question: ${originalPrompt.trim().take(160)}")
            }
            if (openLang != null) {
                appendLine("Note: You are inside an unclosed ```$openLang code block. Continue the code directly and close with ``` when finished.")
            } else if (Regex("```").findAll(trimmedAnswer).count() % 2 == 1) {
                appendLine("Note: You are inside an unclosed ``` code block. Continue the code directly and close with ``` when finished.")
            }
            appendLine("Text ended exactly at:")
            append("\"\"\"")
            append(anchor)
            append("\"\"\"")
        }
        val instruction =
            "Continue strictly from the exact next word/character after the quote above. Do NOT repeat any words from the quote, do NOT summarize, and do NOT say 'continuing'."
        return ContinuationPrompt(
            contextPacket = contextPacket,
            userPrompt = instruction,
            tailAnchor = anchor
        )
    }

    /**
     * Seamlessly appends [continuation] onto [existing], removing echo prefixes and seam overlap.
     */
    fun stitchContinuation(existing: String, continuation: String): String {
        val base = existing.trimEnd()
        var cont = continuation.trimStart()
        if (cont.isEmpty()) return existing
        if (base.isEmpty()) return cont

        // Strip polite meta-prefix if a small model emitted one despite instructions
        val lowerCont = cont.lowercase()
        for (prefix in leadingEchoPrefixes) {
            if (lowerCont.startsWith(prefix)) {
                cont = cont.substring(prefix.length).trimStart()
                break
            }
        }
        if (cont.isEmpty()) return existing

        // Remove exact character-level suffix/prefix overlap (longest match >= 6 chars, up to 120 chars)
        val maxCharOverlap = minOf(base.length, cont.length, 120)
        var charOverlap = 0
        for (len in maxCharOverlap downTo 6) {
            if (base.endsWith(cont.substring(0, len), ignoreCase = true)) {
                charOverlap = len
                break
            }
        }
        if (charOverlap > 0) {
            cont = cont.substring(charOverlap).trimStart()
        } else {
            // Remove word-level overlap (up to 6 words)
            val baseWords = base.split(Regex("\\s+")).takeLast(6)
            val contWords = cont.split(Regex("\\s+"), limit = 7)
            val maxWords = minOf(baseWords.size, contWords.size)
            var matchedWords = 0
            for (k in maxWords downTo 1) {
                val tail = baseWords.takeLast(k).joinToString(" ").lowercase()
                val head = contWords.take(k).joinToString(" ").lowercase()
                if (tail == head) {
                    matchedWords = k
                    break
                }
            }
            if (matchedWords > 0) {
                cont = cont.split(Regex("\\s+"), limit = matchedWords + 1)
                    .drop(matchedWords)
                    .joinToString(" ")
            }
        }

        if (cont.isBlank()) return existing

        val firstChar = cont.first()
        val lastChar = base.last()
        val separator = when {
            firstChar == '\n' || lastChar == '\n' -> ""
            firstChar in ".,;:!?)]}>\"'" -> ""
            lastChar in "([{\"-—–/" -> ""
            cont.startsWith("```") -> "\n"
            else -> " "
        }
        return base + separator + cont
    }

    /**
     * Compact, pure-Kotlin extractive summary safe for 1 GB RAM devices and ARJUN auto-save.
     * Masks sensitive patterns before returning.
     */
    fun extractCompactSummary(prompt: String, answer: String, maxChars: Int = 260): String {
        val maskedPrompt = SensitiveDataMasker.mask(prompt.trim()).sanitizedText
        val maskedAnswer = SensitiveDataMasker.mask(answer.trim()).sanitizedText
        if (maskedAnswer.isBlank()) return ""
        val firstUseful = maskedAnswer
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { line ->
                line.length >= 12 &&
                    !line.startsWith("```") &&
                    !line.startsWith("[Untrusted") &&
                    !line.startsWith("Source:")
            } ?: maskedAnswer.take(maxChars)
        val combined = if (maskedPrompt.isNotBlank() && maskedPrompt.length <= 80) {
            "$maskedPrompt -> $firstUseful"
        } else {
            firstUseful
        }
        return if (combined.length <= maxChars) combined else combined.take(maxChars - 1).trimEnd() + "…"
    }

    private fun hasSentenceTerminator(line: String): Boolean {
        val trimmed = line.trimEnd()
        if (trimmed.isEmpty()) return true
        val last = trimmed.last()
        return last in ".!?।\"')]}*`" || trimmed.endsWith("```")
    }
}
