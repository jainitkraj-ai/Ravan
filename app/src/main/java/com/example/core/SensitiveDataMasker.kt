package com.example.core

/**
 * Masks passwords, OTPs, PINs, card numbers, bank account numbers, and secret tokens
 * before anything is persisted locally (Master Rule: Safe Mode & Requirement 9).
 */
object SensitiveDataMasker {
    private val passwordPattern = Regex(
        pattern = "(?i)(?<!generate\\s)(?<!create\\s)(?<!make\\s)(?<!random\\s)(password|passwd|pwd|passcode|pin|secret|api[_\\s-]?key|access[_\\s-]?token|auth[_\\s-]?token|token)(?:\\s*[:=]\\s*|\\s+is\\s+)(\\S+)",
    )
    private val otpPattern = Regex(
        pattern = "(?i)(otp|verification\\s*code|one[\\s-]?time\\s*password|cvv|cvc)(?:\\s*[:=]\\s*|\\s+is\\s+|\\s+)(\\d{3,8}\\b)"
    )
    private val cardPattern = Regex("\\b(?:\\d[ -]*?){13,19}\\b")
    private val bankIfscPattern = Regex("(?i)\\b[A-Z]{4}0[A-Z0-9]{6}\\b")
    private val upiPinPattern = Regex("(?i)(upi\\s*pin|mpin|atm\\s*pin)(?:\\s*[:=]\\s*|\\s+is\\s+|\\s+)(\\d{4,6}\\b)")
    private val bearerPattern = Regex("(?i)bearer\\s+[A-Za-z0-9._\\-]{16,}")

    data class MaskResult(val sanitizedText: String, val maskedCount: Int)

    fun mask(input: String): MaskResult {
        var count = 0
        var text = input

        listOf(
            passwordPattern to { match: MatchResult ->
                val label = match.groupValues[1]
                "$label: [MASKED]"
            },
            otpPattern to { match: MatchResult ->
                val label = match.groupValues[1]
                "$label: [OTP MASKED]"
            },
            upiPinPattern to { match: MatchResult ->
                val label = match.groupValues[1]
                "$label: [PIN MASKED]"
            },
            cardPattern to { _: MatchResult -> "[CARD MASKED]" },
            bankIfscPattern to { _: MatchResult -> "[IFSC MASKED]" },
            bearerPattern to { _: MatchResult -> "Bearer [TOKEN MASKED]" }
        ).forEach { (regex, replacement) ->
            text = regex.replace(text) { m ->
                count++
                replacement(m)
            }
        }
        return MaskResult(sanitizedText = text, maskedCount = count)
    }

    fun containsSensitiveContent(input: String): Boolean = mask(input).maskedCount > 0
}
