package com.example.core

/**
 * Parses natural & slash commands from voice or text (Master Rules C, D, E, 13).
 * Typing is never required — every command also has a voice phrase or UI control.
 */
sealed interface ParsedCommand {
    data class SetWakePhrase(val phrase: String) : ParsedCommand
    data object WakeListeningOff : ParsedCommand
    data object WakeListeningOn : ParsedCommand
    data class SetTheftPhrase(val phrase: String) : ParsedCommand
    data object TheftOff : ParsedCommand
    data object StopAll : ParsedCommand
    data object ShareScreen : ParsedCommand
    data object WatchOnly : ParsedCommand
    data object StopSharing : ParsedCommand
    data class PermissionGrant(val scope: String) : ParsedCommand
    data class PermissionRevoke(val scope: String) : ParsedCommand
    data class RememberSteps(val raw: String) : ParsedCommand
    data class OpenPanel(val trailingQuery: String = "") : ParsedCommand
    data class NormalMessage(val text: String) : ParsedCommand
}

object CommandParser {
    fun parse(raw: String, currentWakePhrase: String = "hey dude"): ParsedCommand {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()
        val wake = currentWakePhrase.lowercase().trim()

        // Stop command (Master Rule E: "stop", "ruk jao", "<wake> stop")
        if (
            lower == "stop" ||
            lower == "ruk jao" ||
            lower == "ruko" ||
            lower == "$wake stop" ||
            lower == "$wake ruk jao"
        ) {
            return ParsedCommand.StopAll
        }

        // Wake phrase commands
        if (lower == "/mic off" || lower == "turn off wake listening" || lower == "wake listening off") {
            return ParsedCommand.WakeListeningOff
        }
        if (lower == "/mic on" || lower == "turn on wake listening" || lower == "wake listening on") {
            return ParsedCommand.WakeListeningOn
        }
        if (lower.startsWith("/mic ")) {
            val phrase = trimmed.substring(5).trim()
            if (phrase.isNotEmpty()) return ParsedCommand.SetWakePhrase(phrase)
        }
        if (lower.startsWith("change my wake phrase to ")) {
            val phrase = trimmed.substringAfterLast("to ").trim().trim('"')
            if (phrase.isNotEmpty()) return ParsedCommand.SetWakePhrase(phrase)
        }

        // Wake phrase or explicit panel open ("hey dude", "hey dude <query>", "open panel")
        if (lower == "open panel" || lower == "show panel" || lower == "ravan panel") {
            return ParsedCommand.OpenPanel()
        }
        val wakeMatch = extractWakeCommand(trimmed, currentWakePhrase)
        if (wakeMatch.matched) {
            return ParsedCommand.OpenPanel(trailingQuery = wakeMatch.trailingCommand)
        }

        // Theft mode commands
        if (lower == "/theft off" || lower == "turn off theft mode") {
            return ParsedCommand.TheftOff
        }
        if (lower.startsWith("/theft ")) {
            val phrase = trimmed.substring(7).trim()
            if (phrase.isNotEmpty()) return ParsedCommand.SetTheftPhrase(phrase)
        }

        // Screen share & watch-only commands
        if (lower.contains("stop sharing")) return ParsedCommand.StopSharing
        if (lower.contains("share my screen") || lower == "share screen") return ParsedCommand.ShareScreen
        if (lower.contains("watch how i open") || lower.contains("don't do anything") || lower.contains("watch only")) {
            return ParsedCommand.WatchOnly
        }
        if (lower.contains("remember these steps")) {
            return ParsedCommand.RememberSteps(trimmed)
        }

        // Chat permission grant/revoke (Section 13)
        if (lower.startsWith("i allow you to ") || lower.startsWith("allow ")) {
            return ParsedCommand.PermissionGrant(trimmed)
        }
        if (lower.startsWith("revoke permission") || lower.startsWith("stop allowing")) {
            return ParsedCommand.PermissionRevoke(trimmed)
        }

        return ParsedCommand.NormalMessage(trimmed)
    }

    data class WakeMatchResult(
        val matched: Boolean,
        val trailingCommand: String = ""
    )

    private val defaultWakeAliases = listOf(
        "hey dude", "hey dood", "hay dude", "he dude", "hi dude",
        "a dude", "hey jude", "hey duud", "hey doode", "ok dude", "okay dude"
    )

    private val greetingVariants = setOf("hey", "he", "hay", "hi", "ok", "okay", "hello", "o", "yo", "a")

    /**
     * Fuzzy offline wake-phrase detector for ANY custom wake phrase saved in Settings
     * (e.g. "hey dude", "hey ravan", "ok boss", "hello jarvis", "suno bro").
     * Handles punctuation, greeting variations, and slight offline speech-recognition typos,
     * then extracts everything spoken right after the wake phrase as the command.
     */
    fun extractWakeCommand(raw: String, currentWakePhrase: String = "hey dude"): WakeMatchResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return WakeMatchResult(false)
        val wake = currentWakePhrase.lowercase().trim().replace(Regex("\\s+"), " ")
        if (wake.isEmpty()) return WakeMatchResult(false)

        val candidates = if (wake == "hey dude") {
            defaultWakeAliases
        } else {
            buildList {
                add(wake)
                val wParts = wake.split(" ").filter { it.isNotBlank() }
                if (wParts.size >= 2 && wParts.first() in greetingVariants) {
                    val rest = wParts.drop(1).joinToString(" ")
                    listOf("hey", "hi", "he", "hay", "ok", "okay", "hello").forEach { g ->
                        add("$g $rest")
                    }
                }
            }.distinct()
        }

        // 1) Fast exact/punctuation-insensitive regex pass
        val normalized = trimmed.lowercase()
        for (alias in candidates) {
            val words = alias.split(" ").filter { it.isNotBlank() }
            if (words.isEmpty()) continue
            val pattern = words.joinToString("[\\s,.:;!?\\-]+") { Regex.escape(it) }
            val regex = Regex("(?i)(?:^|[\\s,.:;!?])$pattern(?=$|[\\s,.:;!?\\-])[,.:;!?\\s\\-]*")
            val match = regex.find(normalized)
            if (match != null) {
                val endIndex = match.range.last + 1
                val trailing = if (endIndex <= trimmed.length) {
                    trimmed.substring(endIndex).trimStart(',', '.', ' ', ':', ';', '-', '!', '?').trim()
                } else ""
                return WakeMatchResult(matched = true, trailingCommand = trailing)
            }
        }

        // 2) Sliding-window fuzzy word edit-distance pass for ANY custom wake phrase
        val targetWords = wake.split(" ").filter { it.isNotBlank() }
        if (targetWords.isEmpty()) return WakeMatchResult(false)
        val spokenMatches = Regex("[\\p{L}\\p{N}']+").findAll(trimmed).toList()
        if (spokenMatches.size < targetWords.size) return WakeMatchResult(false)

        for (start in 0..(spokenMatches.size - targetWords.size)) {
            var allClose = true
            for (offset in targetWords.indices) {
                val targetWord = targetWords[offset]
                val spokenWord = spokenMatches[start + offset].value.lowercase()
                val isGreetingSlot = offset == 0 && targetWords.size >= 2 && targetWord in greetingVariants
                if (isGreetingSlot && spokenWord in greetingVariants) {
                    continue
                }
                val maxDist = when {
                    targetWord.length <= 2 -> 0
                    targetWord.length <= 5 -> 1
                    else -> 2
                }
                if (editDistance(spokenWord, targetWord) > maxDist) {
                    allClose = false
                    break
                }
            }
            if (allClose) {
                val lastMatch = spokenMatches[start + targetWords.size - 1]
                val endIndex = lastMatch.range.last + 1
                val trailing = if (endIndex <= trimmed.length) {
                    trimmed.substring(endIndex).trimStart(',', '.', ' ', ':', ';', '-', '!', '?').trim()
                } else ""
                return WakeMatchResult(matched = true, trailingCommand = trailing)
            }
        }
        return WakeMatchResult(false)
    }

    private fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }
}
