package com.example.core

import com.example.ai.LocalOfflineAiEngine
import com.example.data.MemoryNoteEntity

enum class AutomationMode(val label: String, val subtitle: String) {
    HANDLE_YOURSELF(
        "Handle Yourself",
        "Auto-executes every safe step • resolves minor issues • notifies only on serious problems or permission gates"
    ),
    GUIDED(
        "Ask Before Major Steps",
        "Pauses before risky or external steps so you choose how to proceed"
    )
}

enum class StepStatus(val label: String) {
    PENDING("Pending"),
    DONE("Completed"),
    NEEDS_HANDOFF("Send to AI App"),
    NEEDS_PERMISSION("Permission Needed"),
    PROBLEM("Problem Found")
}

enum class TargetExternalApp(val label: String, val packageName: String?) {
    GEMINI("Gemini", "com.google.android.apps.bard"),
    CHATGPT("ChatGPT", "com.openai.chatgpt"),
    CLAUDE("Claude", "com.anthropic.claude"),
    ANY_APP("Any App", null)
}

data class AutomationStep(
    val index: Int,
    val title: String,
    val status: StepStatus,
    val result: String = "",
    val problem: String = "",
    val suggestions: List<String> = emptyList(),
    val handoffPrompt: String = ""
)

data class AutomationRun(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val mode: AutomationMode,
    val sourcePlanTitle: String,
    val blueprintRaw: String,
    val steps: List<AutomationStep>,
    val overallSummary: String,
    val needsUserAttentionReason: String? = null,
    val isComplete: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val completedCount: Int get() = steps.count { it.status == StepStatus.DONE }
    val handoffCount: Int get() = steps.count { it.status == StepStatus.NEEDS_HANDOFF }
    val problemCount: Int get() = steps.count { it.status == StepStatus.PROBLEM }
    val permissionCount: Int get() = steps.count { it.status == StepStatus.NEEDS_PERMISSION }
}

/**
 * Pure Kotlin, zero-network Blueprint Automation Engine.
 * - Parses any Plan Note or typed blueprint into executable steps.
 * - Runs offline checks/analysis/math/code scans directly inside RAVAN.
 * - Flags permission gates (pay/send/delete/publish/login) & serious issues.
 * - Generates strict copy/share-ready command prompts for Gemini, ChatGPT, or other apps
 *   whenever open-ended cloud work is beyond the local offline engine.
 */
object AutomationEngine {

    private val permissionKeywords = listOf(
        "delete", "remove permanently", "pay", "payment", "purchase", "buy", "bank",
        "send email", "send message", "whatsapp", "sms", "call ", "publish", "deploy",
        "upload", "share publicly", "login", "password", "otp", "permission", "install",
        "grant access", "form submit", "submit", "checkout", "transfer", "erase"
    )

    private val externalAiKeywords = listOf(
        "build", "create app", "write code", "generate", "design ui", "api", "backend",
        "database", "train", "model", "image", "video", "search web", "research",
        "debug", "refactor", "fix bug", "architecture", "full code", "screen", "shader",
        "chatgpt", "gemini", "cloud", "prompt", "script", "website", "deploy"
    )

    fun extractStepsFromBlueprint(raw: String): List<String> {
        val lines = raw.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("===") &&
                    !line.startsWith("---") &&
                    !line.startsWith("Goal / Request:") &&
                    !line.startsWith("Active Project:") &&
                    !line.startsWith("Tasks Active") &&
                    !line.startsWith("Linked Notes") &&
                    !line.startsWith("Action Steps:") &&
                    !line.startsWith("Implementation Action:")
            }

        val cleaned = lines.mapNotNull { ln ->
            val stripped = ln
                .replace(Regex("^\\d+[.)]\\s*"), "")
                .replace(Regex("^[•\\-*]\\s*"), "")
                .trim()
            if (stripped.length >= 4) stripped else null
        }

        if (cleaned.isNotEmpty()) return cleaned.take(12)

        return raw.split(Regex("[;.]+"))
            .map { it.trim() }
            .filter { it.length >= 4 }
            .take(10)
            .ifEmpty { listOf(raw.trim().ifBlank { "Review project blueprint" }) }
    }

    suspend fun executeBlueprint(
        title: String,
        blueprintRaw: String,
        sourcePlanTitle: String,
        mode: AutomationMode,
        localEngine: LocalOfflineAiEngine,
        vaultNotesSummary: List<Pair<String, String>> = emptyList()
    ): AutomationRun {
        val parsedSteps = extractStepsFromBlueprint(blueprintRaw)
        val executed = mutableListOf<AutomationStep>()
        var firstSeriousBlocker: String? = null

        parsedSteps.forEachIndexed { idx, stepText ->
            val lower = stepText.lowercase()
            val needsPerm = permissionKeywords.any { lower.contains(it) }
            val needsExternal = externalAiKeywords.any { lower.contains(it) }
            val looksLikeCodeOrJson = stepText.contains('{') || stepText.contains("fun ") ||
                stepText.contains("def ") || stepText.contains("SELECT ") || stepText.contains("Exception")

            val promptPacket = buildExternalHandoffPrompt(
                runTitle = title,
                stepIndex = idx + 1,
                totalSteps = parsedSteps.size,
                stepText = stepText,
                blueprintContext = blueprintRaw,
                mode = mode,
                targetApp = TargetExternalApp.GEMINI
            )

            val step = when {
                // Serious permission/safety boundary ALWAYS asks the user (even in Handle Yourself mode!)
                needsPerm -> {
                    if (firstSeriousBlocker == null) {
                        firstSeriousBlocker = "Step ${idx + 1} needs your permission: \"${stepText.take(90)}\""
                    }
                    AutomationStep(
                        index = idx + 1,
                        title = stepText,
                        status = StepStatus.NEEDS_PERMISSION,
                        result = "Paused safely before running sensitive action.",
                        problem = "This step touches a sensitive action (delete/pay/send/publish/account/permission). RAVAN requires explicit approval.",
                        suggestions = listOf(
                            "Approve & continue with this step",
                            "Skip this step and finish safe work",
                            "Send instructions to Gemini/ChatGPT to draft safely first"
                        ),
                        handoffPrompt = promptPacket
                    )
                }

                // Inline code / JSON inspection runs directly inside RAVAN!
                looksLikeCodeOrJson -> {
                    val codeReply = localEngine.explainCode(stepText, "", RavanLanguage.ENGLISH)
                    val hasIssue = codeReply.text.contains("Unbalanced") ||
                        codeReply.text.contains("hardcoded credential") ||
                        codeReply.text.contains("Empty catch") ||
                        codeReply.text.contains("SQL string concatenation")
                    AutomationStep(
                        index = idx + 1,
                        title = stepText,
                        status = if (hasIssue && mode == AutomationMode.GUIDED) StepStatus.PROBLEM else StepStatus.DONE,
                        result = codeReply.text.take(450),
                        problem = if (hasIssue) "Static safety/balance issue detected inside snippet." else "",
                        suggestions = if (hasIssue) listOf(
                            "Auto-accept warning & continue",
                            "Send snippet to Gemini/ChatGPT for full fix"
                        ) else listOf("Continue to next step"),
                        handoffPrompt = promptPacket
                    )
                }

                // Built-in offline math / utility / note recall check
                else -> {
                    val localMatchNotes = vaultNotesSummary.filter { (t, b) ->
                        val tokens = lower.split(Regex("\\W+")).filter { it.length >= 4 }
                        tokens.any { t.lowercase().contains(it) || b.lowercase().contains(it) }
                    }.take(2)

                    val analysis = AdvancedAnalysisEngine.analyzeText(stepText)
                    val shouldHandoff = needsExternal && !(mode == AutomationMode.HANDLE_YOURSELF && localMatchNotes.isNotEmpty() && !lower.contains("build") && !lower.contains("generate"))

                    if (shouldHandoff) {
                        AutomationStep(
                            index = idx + 1,
                            title = stepText,
                            status = StepStatus.NEEDS_HANDOFF,
                            result = if (mode == AutomationMode.HANDLE_YOURSELF) {
                                "Local model cannot perform open-ended generation/cloud build. RAVAN prepared a complete command prompt for Gemini/ChatGPT so you get the job done seamlessly."
                            } else {
                                "Prepared step instructions for external AI app (Gemini / ChatGPT / Any App)."
                            },
                            problem = "Requires capabilities beyond offline local rules engine.",
                            suggestions = listOf(
                                "Send prompt to Gemini",
                                "Send prompt to ChatGPT",
                                "Mark done locally & continue"
                            ),
                            handoffPrompt = promptPacket
                        )
                    } else {
                        val noteInfo = if (localMatchNotes.isNotEmpty()) {
                            "\nMatched vault note(s): ${localMatchNotes.joinToString { it.first }}"
                        } else ""
                        val keyTerms = analysis.topKeywords.take(4).joinToString(", ") { it.term }
                        AutomationStep(
                            index = idx + 1,
                            title = stepText,
                            status = StepStatus.DONE,
                            result = "Executed locally via RAVAN Offline Engine.\n• Key focus: ${keyTerms.ifBlank { stepText.take(60) }}$noteInfo",
                            suggestions = listOf("Send to Gemini/ChatGPT for deeper expansion"),
                            handoffPrompt = promptPacket
                        )
                    }
                }
            }
            executed += step
        }

        val done = executed.count { it.status == StepStatus.DONE }
        val handoffs = executed.count { it.status == StepStatus.NEEDS_HANDOFF }
        val probs = executed.count { it.status == StepStatus.PROBLEM }
        val perms = executed.count { it.status == StepStatus.NEEDS_PERMISSION }
        val allDone = done == executed.size

        val summary = buildString {
            append("$done/${executed.size} step(s) completed locally")
            if (handoffs > 0) append(" • $handoffs ready for Gemini/ChatGPT")
            if (perms > 0) append(" • $perms need your permission")
            if (probs > 0) append(" • $probs problem(s) spotted")
        }

        return AutomationRun(
            title = title.ifBlank { "Blueprint Run" },
            mode = mode,
            sourcePlanTitle = sourcePlanTitle,
            blueprintRaw = blueprintRaw,
            steps = executed,
            overallSummary = summary,
            needsUserAttentionReason = firstSeriousBlocker
                ?: if (probs > 0) "$probs problem(s) found during execution — review suggestions." else null,
            isComplete = allDone
        )
    }

    fun buildExternalHandoffPrompt(
        runTitle: String,
        stepIndex: Int,
        totalSteps: Int,
        stepText: String,
        blueprintContext: String,
        mode: AutomationMode,
        targetApp: TargetExternalApp
    ): String {
        val modeDirective = if (mode == AutomationMode.HANDLE_YOURSELF) {
            "MODE: HANDLE YOURSELF — Complete this step thoroughly on your own. Fix minor issues directly without stopping. Only ask me if there is a serious blocker, irreversible deletion, payment, or permission required."
        } else {
            "MODE: GUIDED — Present your solution clearly and pause to offer choices before risky changes."
        }

        return buildString {
            append("[RAVAN AUTOMATION HANDOFF → ${targetApp.label.uppercase()}]\n")
            append("Project / Blueprint: $runTitle\n")
            append("Current Step: $stepIndex of $totalSteps\n")
            append("$modeDirective\n\n")
            append("TASK TO COMPLETE:\n$stepText\n\n")
            append("FULL BLUEPRINT CONTEXT (keep all prior decisions):\n")
            append(blueprintContext.take(2600))
            append("\n\n")
            append("STRICT OUTPUT FORMAT (so I can share your reply back into RAVAN):\n")
            append("RESULT: <exact completed work / code / answer>\n")
            append("PROBLEMS: <none, or exact blockers>\n")
            append("CHOICES: <option A | option B if user decision needed>\n")
            append("STATUS: DONE | NEEDS_PERMISSION | BLOCKED")
        }
    }

    /**
     * One-Shot "Full & Final Output" handoff packet:
     * Sends ALL steps + ALL plan history at once so Gemini / ChatGPT returns
     * the COMPLETE, READY-TO-USE final result in a SINGLE reply (no step-by-step delays!).
     */
    fun buildFullFinalHandoffPrompt(
        run: AutomationRun,
        targetApp: TargetExternalApp
    ): String {
        val pendingSteps = run.steps.filter { it.status != StepStatus.DONE }
        val stepsList = (pendingSteps.ifEmpty { run.steps }).joinToString("\n") { s ->
            "${s.index}. [${s.status.label}] ${s.title}" +
                if (s.problem.isNotBlank()) " (Note: ${s.problem.take(100)})" else ""
        }
        val completedContext = run.steps.filter { it.status == StepStatus.DONE && it.result.isNotBlank() }
            .joinToString("\n") { s -> "✓ Step ${s.index}: ${s.title} -> ${s.result.take(140)}" }

        return buildString {
            append("[RAVAN ONE-SHOT FINAL OUTPUT → ${targetApp.label.uppercase()}]\n")
            append("Project / Blueprint: ${run.title}\n")
            append("IMPORTANT: Do NOT respond step-by-step or ask me to say 'next' or 'continue'.\n")
            append("Do NOT leave TODOs, placeholders, or partial snippets.\n")
            append("Deliver the 100% COMPLETE, FINAL, READY-TO-USE output for ALL items below in ONE single message.\n")
            if (run.mode == AutomationMode.HANDLE_YOURSELF) {
                append("Solve minor decisions yourself cleanly and list any key choice at the bottom.\n")
            }
            append("\nALL ITEMS TO COMPLETE NOW:\n$stepsList\n\n")
            if (completedContext.isNotBlank()) {
                append("ALREADY COMPLETED LOCALLY BY RAVAN (keep consistent):\n$completedContext\n\n")
            }
            append("FULL SAVED PLAN & CONTEXT (never ignore prior updates):\n")
            append(run.blueprintRaw.take(3200))
            append("\n\nOUTPUT FORMAT (so I can Share/Copy once straight back into RAVAN):\n")
            append("FINAL OUTPUT:\n<complete finished deliverable / code / solution>\n\n")
            append("SUMMARY:\n<3-bullet summary of what was completed>\n")
            append("ISSUES / CHOICES:\n<none, or only critical blockers / final choices>\n")
            append("STATUS: DONE | NEEDS_PERMISSION | BLOCKED")
        }
    }

    suspend fun inspectReturnedExternalOutput(rawOutput: String, localEngine: LocalOfflineAiEngine): Pair<Boolean, String> {
        val trimmed = rawOutput.trim()
        if (trimmed.isBlank()) return false to "Empty reply received."
        val lower = trimmed.lowercase()
        val blocked = lower.contains("status: blocked") || lower.contains("needs_permission") ||
            lower.contains("cannot proceed") || lower.contains("permission required")
        val hasCode = trimmed.contains('{') && trimmed.contains('}')
        val note = if (hasCode) {
            val scan = localEngine.explainCode(trimmed, "", RavanLanguage.ENGLISH)
            val flagged = scan.text.contains("Unbalanced") || scan.text.contains("hardcoded credential")
            if (flagged) "\n\nRAVAN Safety Check flagged an issue in returned code — review before use."
            else "\n\nRAVAN Safety Check passed basic balance & secret scans."
        } else ""
        return !blocked to (trimmed.take(500) + note)
    }

    fun pickLatestPlanText(notes: List<MemoryNoteEntity>, decrypt: (MemoryNoteEntity) -> String): Pair<String, String>? {
        val plan = notes.filter { it.category == "plan" }.maxByOrNull { it.updatedAt } ?: return null
        return plan.title to decrypt(plan)
    }
}
