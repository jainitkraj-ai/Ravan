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
        if (wake.isNotEmpty() && (lower == wake || lower.startsWith("$wake ") || lower.startsWith("$wake,"))) {
            val trailing = trimmed.substring(wake.length).trimStart(',', ' ', ':', '-')
            return ParsedCommand.OpenPanel(trailingQuery = trailing)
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
}
