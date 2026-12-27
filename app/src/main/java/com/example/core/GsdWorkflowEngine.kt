package com.example.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class GsdPhase(val label: String, val shortCode: String, val promptHint: String) {
    DISCUSS("Discuss", "01", "Capture objective, constraints, open questions, and key decisions."),
    PLAN("Plan", "02", "Break work into milestones, ordered tasks, and acceptance criteria."),
    EXECUTE("Execute", "03", "Work through tasks one at a time using compact fresh-context packets."),
    VERIFY("Verify", "04", "Check each acceptance item with Pass/Fail status and short evidence notes."),
    SHIP("Ship", "05", "Lock an encrypted summary snapshot and advance to the next milestone.")
}

enum class GsdVerifyStatus(val label: String) {
    PENDING("Pending"),
    PASS("Pass"),
    FAIL("Fail")
}

data class GsdDecision(
    val id: String = newGsdId("dec"),
    val date: String = currentGsdDate(),
    val title: String,
    val rationale: String
)

data class GsdTaskItem(
    val id: String = newGsdId("task"),
    val title: String,
    val isDone: Boolean = false,
    val blocker: String = ""
)

data class GsdMilestone(
    val id: String = newGsdId("ms"),
    val title: String,
    val summary: String = "",
    val isShipped: Boolean = false,
    val tasks: List<GsdTaskItem> = emptyList()
) {
    val doneCount: Int get() = tasks.count { it.isDone }
    val totalCount: Int get() = tasks.size
    val completionFraction: Float
        get() = if (tasks.isEmpty()) 0f else doneCount.toFloat() / tasks.size.toFloat()
}

data class GsdVerifyItem(
    val id: String = newGsdId("ver"),
    val criterion: String,
    val status: GsdVerifyStatus = GsdVerifyStatus.PENDING,
    val evidence: String = ""
)

data class GsdProjectState(
    val projectId: Long,
    val projectName: String,
    val activePhase: GsdPhase = GsdPhase.DISCUSS,
    val tokenBudget: Int = 1200,
    val objective: String = "",
    val constraints: String = "",
    val openQuestions: String = "",
    val activeMilestoneId: String = "",
    val decisions: List<GsdDecision> = emptyList(),
    val milestones: List<GsdMilestone> = emptyList(),
    val verifyItems: List<GsdVerifyItem> = emptyList(),
    val lastUpdated: String = currentGsdTimestamp(),
    val shippedCount: Int = 0,
    val autoMode: Boolean = true,
    val autoShip: Boolean = false
) {
    val activeMilestone: GsdMilestone?
        get() = milestones.firstOrNull { it.id == activeMilestoneId }
            ?: milestones.firstOrNull { !it.isShipped }
            ?: milestones.firstOrNull()

    val openTasksCount: Int
        get() = activeMilestone?.tasks?.count { !it.isDone } ?: 0

    val totalTasksCount: Int
        get() = activeMilestone?.tasks?.size ?: 0

    val doneTasksCount: Int
        get() = activeMilestone?.tasks?.count { it.isDone } ?: 0

    val passedVerifyCount: Int
        get() = verifyItems.count { it.status == GsdVerifyStatus.PASS }

    val failedVerifyCount: Int
        get() = verifyItems.count { it.status == GsdVerifyStatus.FAIL }

    val badgeLabel: String
        get() = if (totalTasksCount > 0) {
            "${activePhase.label} • $doneTasksCount/$totalTasksCount"
        } else {
            activePhase.label
        }
}

data class GsdContextPacket(
    val phase: GsdPhase,
    val markdownBody: String,
    val estimatedTokens: Int,
    val tokenBudget: Int,
    val includedSections: List<String>,
    val wasTrimmed: Boolean,
    val ragHitCount: Int
)

enum class GsdAutoRunPhaseStatus { PENDING, RUNNING, DONE, SKIPPED, FAILED }

data class GsdAutoRunStep(
    val phase: GsdPhase,
    val status: GsdAutoRunPhaseStatus = GsdAutoRunPhaseStatus.PENDING,
    val detail: String = ""
)

data class GsdAutoRunState(
    val isRunning: Boolean = false,
    val projectId: Long? = null,
    val projectName: String = "",
    val currentPhase: GsdPhase? = null,
    val statusMessage: String = "",
    val steps: List<GsdAutoRunStep> = GsdPhase.entries.map { GsdAutoRunStep(it) },
    val usedLocalModel: Boolean = false,
    val summary: String = "",
    val finishedAt: String? = null
)

private fun newGsdId(prefix: String): String =
    "${prefix}_${System.nanoTime().toString(36).takeLast(6)}"

fun currentGsdDate(): String =
    SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

fun currentGsdTimestamp(): String =
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())

/**
 * Pure Kotlin, zero-network GSD Core engine for RAVAN.
 *
 * Persists five human-readable Markdown state documents per project inside
 * filesDir/ravan_projects/<slug>/gsd/:
 *   - STATE.md      (phase, token budget, active milestone, timestamp)
 *   - ROADMAP.md    (milestones and ordered tasks with checkboxes)
 *   - PLAN.md       (objective, constraints, open questions, active milestone plan)
 *   - DECISIONS.md  (dated architectural/product decision log)
 *   - VERIFY.md     (acceptance checks with Pass/Fail/Pending status & proof)
 *
 * Automatically indexes well with LocalRagEngine and generates token-budgeted
 * context packets sized for 2K–4K token local .gguf models.
 */
object GsdWorkflowEngine {

    const val FILE_STATE = "STATE.md"
    const val FILE_ROADMAP = "ROADMAP.md"
    const val FILE_PLAN = "PLAN.md"
    const val FILE_DECISIONS = "DECISIONS.md"
    const val FILE_VERIFY = "VERIFY.md"
    const val FILE_EXECUTION_BRIEF = "EXECUTION_BRIEF.md"

    val availableTokenBudgets = listOf(768, 1200, 1800)

    fun estimateTokens(text: String): Int =
        if (text.isBlank()) 0 else ((text.length + 3) / 4).coerceAtLeast(1)

    fun createSeedState(
        projectId: Long,
        projectName: String,
        goal: String,
        existingDecisions: String,
        existingNextSteps: String
    ): GsdProjectState {
        val decisions = parseSeedDecisions(existingDecisions)
        val initialTasks = existingNextSteps
            .lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter { it.isNotBlank() }
            .take(8)
            .map { GsdTaskItem(title = it) }

        val milestones = if (initialTasks.isNotEmpty()) {
            listOf(
                GsdMilestone(
                    title = "Milestone 1: Core Scope",
                    summary = goal.take(120),
                    tasks = initialTasks
                )
            )
        } else {
            emptyList()
        }

        return GsdProjectState(
            projectId = projectId,
            projectName = projectName,
            activePhase = GsdPhase.DISCUSS,
            tokenBudget = 1200,
            objective = goal.trim(),
            decisions = decisions,
            milestones = milestones,
            activeMilestoneId = milestones.firstOrNull()?.id.orEmpty(),
            lastUpdated = currentGsdTimestamp()
        )
    }

    private fun parseSeedDecisions(raw: String): List<GsdDecision> {
        return raw.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter { it.isNotBlank() }
            .take(6)
            .map { line ->
                val parts = line.split(":", limit = 2)
                if (parts.size == 2) {
                    GsdDecision(title = parts[0].trim(), rationale = parts[1].trim())
                } else {
                    GsdDecision(title = line.take(48), rationale = line)
                }
            }
    }

    // --- Serialization to Markdown ---

    fun serializeStateMd(state: GsdProjectState): String = buildString {
        appendLine("# GSD State: ${state.projectName}")
        appendLine("phase: ${state.activePhase.name}")
        appendLine("token_budget: ${state.tokenBudget}")
        appendLine("active_milestone: ${state.activeMilestoneId}")
        appendLine("shipped_count: ${state.shippedCount}")
        appendLine("auto_mode: ${state.autoMode}")
        appendLine("auto_ship: ${state.autoShip}")
        appendLine("updated: ${state.lastUpdated}")
    }

    fun serializePlanMd(state: GsdProjectState): String = buildString {
        appendLine("# Plan: ${state.projectName}")
        appendLine()
        appendLine("## Objective")
        appendLine(state.objective.ifBlank { "(Define the goal in Discuss phase)" })
        appendLine()
        appendLine("## Constraints")
        appendLine(state.constraints.ifBlank { "(None listed)" })
        appendLine()
        appendLine("## Open Questions")
        appendLine(state.openQuestions.ifBlank { "(None open)" })
        state.activeMilestone?.let { ms ->
            appendLine()
            appendLine("## Active Milestone")
            appendLine("${ms.title}")
            if (ms.summary.isNotBlank()) appendLine(ms.summary)
            ms.tasks.forEach { t ->
                val mark = if (t.isDone) "x" else " "
                val block = if (t.blocker.isNotBlank()) " [blocker: ${t.blocker}]" else ""
                appendLine("- [$mark] ${t.title}$block")
            }
        }
    }

    fun serializeRoadmapMd(state: GsdProjectState): String = buildString {
        appendLine("# Roadmap: ${state.projectName}")
        appendLine()
        if (state.milestones.isEmpty()) {
            appendLine("(No milestones added yet)")
            return@buildString
        }
        state.milestones.forEach { ms ->
            val shippedTag = if (ms.isShipped) " [SHIPPED]" else ""
            appendLine("## ${ms.id} | ${ms.title}$shippedTag")
            if (ms.summary.isNotBlank()) {
                appendLine("summary: ${ms.summary.replace('\n', ' ')}")
            }
            ms.tasks.forEach { t ->
                val mark = if (t.isDone) "x" else " "
                val safeBlocker = t.blocker.replace('\n', ' ').trim()
                val blockerSuffix = if (safeBlocker.isNotBlank()) " | blocker: $safeBlocker" else ""
                appendLine("- [$mark] ${t.id} | ${t.title.replace('\n', ' ')}$blockerSuffix")
            }
            appendLine()
        }
    }

    fun serializeDecisionsMd(state: GsdProjectState): String = buildString {
        appendLine("# Decisions: ${state.projectName}")
        appendLine()
        if (state.decisions.isEmpty()) {
            appendLine("(No decisions recorded yet)")
            return@buildString
        }
        state.decisions.forEach { d ->
            appendLine("## ${d.id} | ${d.date} | ${d.title.replace('\n', ' ')}")
            appendLine(d.rationale.trim())
            appendLine()
        }
    }

    fun serializeVerifyMd(state: GsdProjectState): String = buildString {
        appendLine("# Verification: ${state.projectName}")
        appendLine()
        if (state.verifyItems.isEmpty()) {
            appendLine("(No verification checks yet)")
            return@buildString
        }
        state.verifyItems.forEach { v ->
            val evidence = v.evidence.replace('\n', ' ').trim()
            val evSuffix = if (evidence.isNotBlank()) " | note: $evidence" else ""
            appendLine("- [${v.status.name}] ${v.id} | ${v.criterion.replace('\n', ' ')}$evSuffix")
        }
    }

    // --- Resilient Parsing from Markdown ---

    fun parseFromFiles(
        projectId: Long,
        projectName: String,
        stateMd: String,
        roadmapMd: String,
        planMd: String,
        decisionsMd: String,
        verifyMd: String
    ): GsdProjectState {
        var phase = GsdPhase.DISCUSS
        var budget = 1200
        var activeMsId = ""
        var shippedCount = 0
        var autoMode = true
        var autoShip = false
        var updated = currentGsdTimestamp()

        stateMd.lines().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("phase:") -> {
                    val pName = trimmed.removePrefix("phase:").trim()
                    phase = GsdPhase.entries.firstOrNull { it.name.equals(pName, ignoreCase = true) } ?: phase
                }
                trimmed.startsWith("token_budget:") -> {
                    budget = trimmed.removePrefix("token_budget:").trim().toIntOrNull()?.coerceIn(512, 3000) ?: budget
                }
                trimmed.startsWith("active_milestone:") -> {
                    activeMsId = trimmed.removePrefix("active_milestone:").trim()
                }
                trimmed.startsWith("shipped_count:") -> {
                    shippedCount = trimmed.removePrefix("shipped_count:").trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
                }
                trimmed.startsWith("auto_mode:") -> {
                    autoMode = trimmed.removePrefix("auto_mode:").trim().equals("true", ignoreCase = true)
                }
                trimmed.startsWith("auto_ship:") -> {
                    autoShip = trimmed.removePrefix("auto_ship:").trim().equals("true", ignoreCase = true)
                }
                trimmed.startsWith("updated:") -> {
                    updated = trimmed.removePrefix("updated:").trim().ifBlank { updated }
                }
            }
        }

        val sections = parseMarkdownSections(planMd)
        val objective = cleanPlaceholder(sections["Objective"].orEmpty())
        val constraints = cleanPlaceholder(sections["Constraints"].orEmpty())
        val openQuestions = cleanPlaceholder(sections["Open Questions"].orEmpty())

        val milestones = parseRoadmap(roadmapMd)
        val decisions = parseDecisions(decisionsMd)
        val verifyItems = parseVerify(verifyMd)

        return GsdProjectState(
            projectId = projectId,
            projectName = projectName,
            activePhase = phase,
            tokenBudget = budget,
            objective = objective,
            constraints = constraints,
            openQuestions = openQuestions,
            activeMilestoneId = activeMsId.ifBlank {
                milestones.firstOrNull { !it.isShipped }?.id ?: milestones.firstOrNull()?.id.orEmpty()
            },
            decisions = decisions,
            milestones = milestones,
            verifyItems = verifyItems,
            lastUpdated = updated,
            shippedCount = shippedCount,
            autoMode = autoMode,
            autoShip = autoShip
        )
    }

    private fun cleanPlaceholder(raw: String): String {
        val t = raw.trim()
        return if (t.startsWith("(") && t.endsWith(")")) "" else t
    }

    private fun parseMarkdownSections(md: String): Map<String, String> {
        val result = mutableMapOf<String, StringBuilder>()
        var currentHeader: String? = null
        md.lines().forEach { line ->
            if (line.startsWith("## ")) {
                val h = line.removePrefix("## ").trim()
                currentHeader = h
                result.getOrPut(h) { StringBuilder() }
            } else if (currentHeader != null && !line.startsWith("# ")) {
                result[currentHeader]?.appendLine(line)
            }
        }
        return result.mapValues { it.value.toString().trim() }
    }

    private fun parseRoadmap(md: String): List<GsdMilestone> {
        val milestones = mutableListOf<GsdMilestone>()
        var curId = ""
        var curTitle = ""
        var curSummary = ""
        var curShipped = false
        var curTasks = mutableListOf<GsdTaskItem>()

        fun flush() {
            if (curTitle.isNotBlank()) {
                milestones += GsdMilestone(
                    id = curId.ifBlank { newGsdId("ms") },
                    title = curTitle,
                    summary = curSummary,
                    isShipped = curShipped,
                    tasks = curTasks.toList()
                )
            }
            curId = ""
            curTitle = ""
            curSummary = ""
            curShipped = false
            curTasks = mutableListOf()
        }

        md.lines().forEach { line ->
            val trimmed = line.trim()
            when {
                trimmed.startsWith("## ") -> {
                    flush()
                    var header = trimmed.removePrefix("## ").trim()
                    if (header.endsWith("[SHIPPED]")) {
                        curShipped = true
                        header = header.removeSuffix("[SHIPPED]").trim()
                    }
                    val parts = header.split("|", limit = 2)
                    if (parts.size == 2) {
                        curId = parts[0].trim()
                        curTitle = parts[1].trim()
                    } else {
                        curTitle = header
                    }
                }
                trimmed.startsWith("summary:") -> {
                    curSummary = trimmed.removePrefix("summary:").trim()
                }
                trimmed.startsWith("- [x]") || trimmed.startsWith("- [X]") || trimmed.startsWith("- [ ]") -> {
                    val done = trimmed.startsWith("- [x]", ignoreCase = true)
                    val rest = trimmed.substring(5).trim()
                    val blockerSplit = rest.split(" | blocker:", limit = 2)
                    val mainPart = blockerSplit[0].trim()
                    val blocker = blockerSplit.getOrNull(1)?.trim().orEmpty()
                    val idSplit = mainPart.split("|", limit = 2)
                    val taskId = if (idSplit.size == 2) idSplit[0].trim() else newGsdId("task")
                    val taskTitle = if (idSplit.size == 2) idSplit[1].trim() else mainPart
                    if (taskTitle.isNotBlank()) {
                        curTasks += GsdTaskItem(id = taskId, title = taskTitle, isDone = done, blocker = blocker)
                    }
                }
            }
        }
        flush()
        return milestones
    }

    private fun parseDecisions(md: String): List<GsdDecision> {
        val decisions = mutableListOf<GsdDecision>()
        var curId = ""
        var curDate = ""
        var curTitle = ""
        var curBody = StringBuilder()

        fun flush() {
            if (curTitle.isNotBlank()) {
                decisions += GsdDecision(
                    id = curId.ifBlank { newGsdId("dec") },
                    date = curDate.ifBlank { currentGsdDate() },
                    title = curTitle,
                    rationale = curBody.toString().trim()
                )
            }
            curId = ""
            curDate = ""
            curTitle = ""
            curBody = StringBuilder()
        }

        md.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("## ")) {
                flush()
                val header = trimmed.removePrefix("## ").trim()
                val parts = header.split("|", limit = 3)
                when (parts.size) {
                    3 -> {
                        curId = parts[0].trim()
                        curDate = parts[1].trim()
                        curTitle = parts[2].trim()
                    }
                    2 -> {
                        curDate = parts[0].trim()
                        curTitle = parts[1].trim()
                    }
                    else -> curTitle = header
                }
            } else if (curTitle.isNotBlank()) {
                if (curBody.isNotEmpty() || trimmed.isNotEmpty()) {
                    curBody.appendLine(line)
                }
            }
        }
        flush()
        return decisions
    }

    private fun parseVerify(md: String): List<GsdVerifyItem> {
        val items = mutableListOf<GsdVerifyItem>()
        val regex = Regex("""^-\s+\[(PENDING|PASS|FAIL)]\s+(.+)$""", RegexOption.IGNORE_CASE)
        md.lines().forEach { raw ->
            val match = regex.matchEntire(raw.trim()) ?: return@forEach
            val status = GsdVerifyStatus.entries.firstOrNull {
                it.name.equals(match.groupValues[1], ignoreCase = true)
            } ?: GsdVerifyStatus.PENDING
            val rest = match.groupValues[2].trim()
            val noteSplit = rest.split(" | note:", limit = 2)
            val main = noteSplit[0].trim()
            val evidence = noteSplit.getOrNull(1)?.trim().orEmpty()
            val idSplit = main.split("|", limit = 2)
            val id = if (idSplit.size == 2) idSplit[0].trim() else newGsdId("ver")
            val criterion = if (idSplit.size == 2) idSplit[1].trim() else main
            if (criterion.isNotBlank()) {
                items += GsdVerifyItem(id = id, criterion = criterion, status = status, evidence = evidence)
            }
        }
        return items
    }

    // --- Offline Deterministic Template Builders (Zero Fake AI) ---

    fun generateStarterPlan(state: GsdProjectState): GsdProjectState {
        val goalLabel = state.objective.ifBlank { state.projectName }
        val nextNum = state.milestones.size + 1
        val ms = GsdMilestone(
            title = "Milestone $nextNum: ${goalLabel.take(36).ifBlank { "Core Implementation" }}",
            summary = "Offline starter checklist generated from project goal and current decisions.",
            tasks = listOf(
                GsdTaskItem(title = "Confirm exact scope & edge cases for \"${goalLabel.take(36)}\""),
                GsdTaskItem(title = "Implement core flow and connect local state/storage"),
                GsdTaskItem(title = "Review existing code references via Offline RAG Lookup"),
                GsdTaskItem(title = "Run checks for error handling, empty states, and permissions"),
                GsdTaskItem(title = "Verify acceptance items and archive milestone snapshot")
            )
        )
        val checks = if (state.verifyItems.isEmpty()) {
            listOf(
                GsdVerifyItem(criterion = "Core goal works end-to-end offline without crashes"),
                GsdVerifyItem(criterion = "All saved inputs survive app restart"),
                GsdVerifyItem(criterion = "No sensitive secrets written unmasked to notes or files")
            )
        } else state.verifyItems

        return state.copy(
            milestones = state.milestones + ms,
            activeMilestoneId = ms.id,
            verifyItems = checks,
            activePhase = GsdPhase.PLAN,
            lastUpdated = currentGsdTimestamp()
        )
    }

    fun generateVerifyChecklistFromMilestone(state: GsdProjectState): GsdProjectState {
        val ms = state.activeMilestone ?: return state
        val existing = state.verifyItems.map { it.criterion.lowercase() }.toSet()
        val added = ms.tasks
            .map { "Confirm: ${it.title}" }
            .filter { it.lowercase() !in existing }
            .take(8)
            .map { GsdVerifyItem(criterion = it) }
        return if (added.isEmpty()) state else state.copy(
            verifyItems = state.verifyItems + added,
            lastUpdated = currentGsdTimestamp()
        )
    }

    // --- Automatic GSD Pipeline Helpers (Offline Deterministic + Real Vault Inspection) ---

    fun autoPopulateDiscuss(
        state: GsdProjectState,
        projectGoal: String,
        projectDecisions: String,
        recentChatExcerpt: String,
        sourceFileNames: List<String>
    ): Pair<GsdProjectState, String> {
        val notes = mutableListOf<String>()
        val objective = state.objective.ifBlank {
            projectGoal.trim().ifBlank {
                "Deliver ${state.projectName} offline with verified milestones."
            }.also { notes += "objective filled" }
        }
        val constraints = state.constraints.ifBlank {
            buildString {
                append("100% offline local storage; zero network access; secrets masked.")
                if (sourceFileNames.isNotEmpty()) {
                    append(" Ground work in ${sourceFileNames.size} project source file(s).")
                }
            }.also { notes += "constraints initialized" }
        }
        val detectedDecisions = if (state.decisions.isEmpty() && projectDecisions.isNotBlank()) {
            notes += "imported decisions"
            parseSeedDecisions(projectDecisions)
        } else {
            state.decisions
        }
        val openQuestions = if (state.openQuestions.isBlank() && recentChatExcerpt.contains("?")) {
            val foundQs = recentChatExcerpt.lines()
                .map { it.trim() }
                .filter { it.endsWith("?") && it.length in 10..160 }
                .distinct()
                .take(3)
            if (foundQs.isNotEmpty()) {
                notes += "${foundQs.size} question(s) extracted"
                foundQs.joinToString("\n") { "- $it" }
            } else {
                state.openQuestions
            }
        } else {
            state.openQuestions
        }

        val updated = state.copy(
            objective = objective,
            constraints = constraints,
            openQuestions = openQuestions,
            decisions = detectedDecisions,
            lastUpdated = currentGsdTimestamp()
        )
        val detail = if (notes.isEmpty()) "Scope verified (${detectedDecisions.size} decision(s))" else notes.joinToString(", ")
        return updated to detail
    }

    fun autoEnsurePlan(
        state: GsdProjectState,
        projectNextSteps: String,
        sourceFileNames: List<String>
    ): Pair<GsdProjectState, String> {
        val openMs = state.milestones.firstOrNull { !it.isShipped }
        if (openMs != null && openMs.tasks.isNotEmpty()) {
            return state.copy(activeMilestoneId = openMs.id) to "Active milestone ready (${openMs.doneCount}/${openMs.totalCount} done)"
        }

        val goalLabel = state.objective.ifBlank { state.projectName }
        val stepTasks = projectNextSteps.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)

        val fileTasks = sourceFileNames
            .filterNot { it.endsWith(".md", ignoreCase = true) && it.startsWith("ship_", ignoreCase = true) }
            .take(3)
            .map { "Review & update source file: $it" }

        val taskTitles = buildList {
            addAll(stepTasks)
            if (size < 3) addAll(fileTasks)
            if (isEmpty()) {
                add("Confirm exact scope & edge cases for \"${goalLabel.take(36)}\"")
                add("Implement core flow and connect local state/storage")
                add("Review references via Offline Hybrid RAG")
                add("Audit security masking, empty states & error handling")
                add("Verify checks and archive milestone snapshot")
            }
        }.distinct().take(8)

        val targetMs = if (openMs != null) {
            openMs.copy(tasks = taskTitles.map { GsdTaskItem(title = it) })
        } else {
            GsdMilestone(
                title = "Milestone ${state.milestones.size + 1}: ${goalLabel.take(36).ifBlank { "Core Scope" }}",
                summary = "Auto-generated from project objective, next steps, and linked sources.",
                tasks = taskTitles.map { GsdTaskItem(title = it) }
            )
        }

        val updatedMilestones = if (openMs != null) {
            state.milestones.map { if (it.id == openMs.id) targetMs else it }
        } else {
            state.milestones + targetMs
        }

        val updated = state.copy(
            milestones = updatedMilestones,
            activeMilestoneId = targetMs.id,
            lastUpdated = currentGsdTimestamp()
        )
        return updated to "Built ${targetMs.tasks.size} task(s) in ${targetMs.title}"
    }

    fun buildExecutionBriefMd(
        state: GsdProjectState,
        ragResult: RagQueryResult?,
        sourceFileNames: List<String>,
        modelOutput: String? = null
    ): String = buildString {
        appendLine("# GSD Auto Execution Brief: ${state.projectName}")
        appendLine("Generated: ${currentGsdTimestamp()}")
        appendLine("Phase: ${state.activePhase.label} | Budget: ~${state.tokenBudget} tok")
        appendLine()
        appendLine("## Objective")
        appendLine(state.objective.ifBlank { "(Not set)" })
        appendLine()
        val ms = state.activeMilestone
        if (ms != null) {
            appendLine("## Active Milestone: ${ms.title} (${ms.doneCount}/${ms.totalCount} done)")
            ms.tasks.forEach { t ->
                val mark = if (t.isDone) "x" else " "
                val b = if (t.blocker.isNotBlank()) " [blocker: ${t.blocker}]" else ""
                appendLine("- [$mark] ${t.title}$b")
            }
            appendLine()
        }
        if (sourceFileNames.isNotEmpty()) {
            appendLine("## Indexed Sources (${sourceFileNames.size})")
            sourceFileNames.take(12).forEach { appendLine("- $it") }
            appendLine()
        }
        if (ragResult != null && ragResult.hits.isNotEmpty()) {
            appendLine("## Grounded RAG Hits (${ragResult.hits.size})")
            ragResult.hits.take(5).forEachIndexed { i, hit ->
                appendLine("### ${i + 1}. ${hit.chunk.sourceLabel} (${hit.chunk.lineRangeLabel})")
                appendLine(hit.chunk.text.lines().take(8).joinToString("\n"))
                appendLine()
            }
        } else {
            appendLine("## Grounded RAG Hits")
            appendLine("No matching text snippets yet. Add notes/files to Sources or chat inside this project for richer recall.")
            appendLine()
        }
        if (!modelOutput.isNullOrBlank()) {
            appendLine("## Local .gguf Analysis")
            appendLine(SensitiveDataMasker.mask(modelOutput.trim()).sanitizedText)
            appendLine()
        }
    }.trim()

    fun runOfflineVerificationAudit(
        state: GsdProjectState,
        gsdFilesPresentCount: Int,
        scannedFileCount: Int,
        unmaskedSecretHits: Int,
        ragHitCount: Int
    ): Pair<GsdProjectState, String> {
        val baseState = if (state.verifyItems.isEmpty()) {
            val ms = state.activeMilestone
            val seeded = buildList {
                add(GsdVerifyItem(criterion = "Project objective and active milestone defined"))
                add(GsdVerifyItem(criterion = "GSD Markdown state files synced (5/5)"))
                add(GsdVerifyItem(criterion = "Project sources scanned clean for unmasked secrets"))
                add(GsdVerifyItem(criterion = "Offline RAG grounding checked for active scope"))
                if (ms != null && ms.tasks.isNotEmpty()) {
                    add(GsdVerifyItem(criterion = "All active milestone tasks completed (${ms.totalCount} total)"))
                }
            }
            state.copy(verifyItems = seeded)
        } else {
            state
        }

        val ms = baseState.activeMilestone
        val updatedItems = baseState.verifyItems.map { item ->
            val lower = item.criterion.lowercase()
            when {
                lower.contains("objective") && lower.contains("milestone") -> {
                    val ok = baseState.objective.isNotBlank() && ms != null
                    item.copy(
                        status = if (ok) GsdVerifyStatus.PASS else GsdVerifyStatus.FAIL,
                        evidence = if (ok) "Objective set • active: ${ms?.title}" else "Missing objective or milestone"
                    )
                }
                lower.contains("markdown") || lower.contains("state files") -> {
                    val ok = gsdFilesPresentCount >= 5
                    item.copy(
                        status = if (ok) GsdVerifyStatus.PASS else GsdVerifyStatus.PENDING,
                        evidence = "$gsdFilesPresentCount/5 GSD state files present"
                    )
                }
                lower.contains("secret") || lower.contains("unmasked") || lower.contains("sensitive") -> {
                    val ok = unmaskedSecretHits == 0
                    item.copy(
                        status = if (ok) GsdVerifyStatus.PASS else GsdVerifyStatus.FAIL,
                        evidence = if (ok) "Scanned $scannedFileCount file(s) • 0 secret hits" else "$unmaskedSecretHits potential secret hit(s) detected"
                    )
                }
                lower.contains("rag") || lower.contains("grounding") -> {
                    val ok = ragHitCount > 0 || scannedFileCount == 0
                    item.copy(
                        status = if (ragHitCount > 0) GsdVerifyStatus.PASS else GsdVerifyStatus.PENDING,
                        evidence = "$ragHitCount RAG hit(s) across $scannedFileCount source(s)"
                    )
                }
                lower.contains("all active milestone tasks") -> {
                    val done = ms?.doneCount ?: 0
                    val total = ms?.totalCount ?: 0
                    val ok = total > 0 && done == total
                    item.copy(
                        status = if (ok) GsdVerifyStatus.PASS else GsdVerifyStatus.PENDING,
                        evidence = "$done/$total task(s) checked off"
                    )
                }
                item.status == GsdVerifyStatus.PENDING && lower.startsWith("confirm:") && ms != null -> {
                    val taskText = item.criterion.substringAfter(":", "").trim()
                    val matchingTask = ms.tasks.firstOrNull { it.title.equals(taskText, ignoreCase = true) }
                    if (matchingTask?.isDone == true) {
                        item.copy(status = GsdVerifyStatus.PASS, evidence = "Task checked off in roadmap")
                    } else if (matchingTask != null && matchingTask.blocker.isNotBlank()) {
                        item.copy(status = GsdVerifyStatus.FAIL, evidence = "Blocked: ${matchingTask.blocker}")
                    } else {
                        item
                    }
                }
                else -> item
            }
        }

        val updated = baseState.copy(
            verifyItems = updatedItems,
            lastUpdated = currentGsdTimestamp()
        )
        val pass = updated.passedVerifyCount
        val fail = updated.failedVerifyCount
        val pending = updatedItems.count { it.status == GsdVerifyStatus.PENDING }
        return updated to "$pass pass, $fail fail, $pending pending"
    }

    /**
     * When autoMode is enabled, gently advances the active phase as real milestones finish.
     */
    fun autoAdvancePhaseIfReady(state: GsdProjectState): GsdProjectState {
        if (!state.autoMode) return state
        val ms = state.activeMilestone
        return when (state.activePhase) {
            GsdPhase.DISCUSS -> {
                if (state.objective.isNotBlank() && state.constraints.isNotBlank()) {
                    state.copy(activePhase = GsdPhase.PLAN)
                } else state
            }
            GsdPhase.PLAN -> {
                if (ms != null && ms.tasks.isNotEmpty() && ms.tasks.any { !it.isDone }) {
                    state.copy(activePhase = GsdPhase.EXECUTE)
                } else state
            }
            GsdPhase.EXECUTE -> {
                if (ms != null && ms.tasks.isNotEmpty() && ms.tasks.all { it.isDone }) {
                    generateVerifyChecklistFromMilestone(state).copy(activePhase = GsdPhase.VERIFY)
                } else state
            }
            GsdPhase.VERIFY -> {
                if (state.verifyItems.isNotEmpty() &&
                    state.failedVerifyCount == 0 &&
                    state.verifyItems.all { it.status == GsdVerifyStatus.PASS }
                ) {
                    state.copy(activePhase = GsdPhase.SHIP)
                } else state
            }
            GsdPhase.SHIP -> state
        }
    }

    // --- Token-Budgeted Fresh-Context Packet Builder (.gguf Friendly) ---

    fun buildContextPacket(
        state: GsdProjectState,
        ragResult: RagQueryResult? = null
    ): GsdContextPacket {
        val maxChars = (state.tokenBudget * 4).coerceAtLeast(1600)
        val included = mutableListOf<String>()
        var trimmed = false
        val body = StringBuilder()

        fun tryAppendSection(label: String, text: String, allowTrim: Boolean = false): Boolean {
            if (text.isBlank()) return false
            val block = "## $label\n${text.trim()}\n\n"
            if (body.length + block.length <= maxChars) {
                body.append(block)
                included += label
                return true
            }
            if (allowTrim) {
                val room = maxChars - body.length - label.length - 28
                if (room >= 120) {
                    body.append("## $label (trimmed)\n")
                    body.append(text.trim().take(room))
                    body.append("\n…\n\n")
                    included += label
                    trimmed = true
                    return true
                }
            }
            trimmed = true
            return false
        }

        // Core header (always included)
        val header = buildString {
            appendLine("# GSD CONTEXT • ${state.projectName}")
            appendLine("Phase: ${state.activePhase.label} (${state.activePhase.shortCode}/05) | Budget: ~${state.tokenBudget} tok")
            appendLine("Updated: ${state.lastUpdated}")
            appendLine()
        }
        body.append(header)

        // Objective & phase focus
        tryAppendSection(
            "Objective",
            state.objective.ifBlank { "Define clear objective in Discuss phase." },
            allowTrim = true
        )

        when (state.activePhase) {
            GsdPhase.DISCUSS -> {
                tryAppendSection("Constraints", state.constraints, allowTrim = true)
                tryAppendSection("Open Questions", state.openQuestions, allowTrim = true)
            }
            GsdPhase.PLAN, GsdPhase.EXECUTE -> {
                val ms = state.activeMilestone
                if (ms != null) {
                    val taskText = buildString {
                        appendLine("Milestone: ${ms.title} (${ms.doneCount}/${ms.totalCount} done)")
                        val open = ms.tasks.filter { !it.isDone }
                        val done = ms.tasks.filter { it.isDone }
                        open.forEach { t ->
                            val b = if (t.blocker.isNotBlank()) " [BLOCKED: ${t.blocker}]" else ""
                            appendLine("- [ ] ${t.title}$b")
                        }
                        if (done.isNotEmpty()) {
                            appendLine("Done: ${done.size} task(s) completed.")
                        }
                    }
                    tryAppendSection("Active Tasks", taskText, allowTrim = true)
                }
                if (state.constraints.isNotBlank()) {
                    tryAppendSection("Constraints", state.constraints, allowTrim = true)
                }
            }
            GsdPhase.VERIFY -> {
                val checkText = state.verifyItems.joinToString("\n") { v ->
                    val ev = if (v.evidence.isNotBlank()) " — ${v.evidence}" else ""
                    "- [${v.status.name}] ${v.criterion}$ev"
                }
                tryAppendSection("Verification Checks", checkText, allowTrim = true)
            }
            GsdPhase.SHIP -> {
                tryAppendSection("Release Summary", buildShipSummary(state), allowTrim = true)
            }
        }

        // Most recent key decisions (kept compact so context stays sharp)
        if (state.decisions.isNotEmpty()) {
            val decText = state.decisions.takeLast(5).joinToString("\n") { d ->
                "- ${d.title} (${d.date}): ${d.rationale.take(140)}"
            }
            tryAppendSection("Recent Decisions", decText, allowTrim = true)
        }

        // Compact Offline Hybrid RAG recall hits (exact lines & linked notes)
        val ragHitsUsed = if (ragResult != null && ragResult.hits.isNotEmpty()) {
            val ragText = buildString {
                ragResult.hits.take(3).forEachIndexed { idx, hit ->
                    appendLine("${idx + 1}. [${hit.chunk.sourceLabel} ${hit.chunk.lineRangeLabel}]")
                    appendLine(hit.chunk.text.lines().take(8).joinToString("\n"))
                }
                if (ragResult.relatedNotes.isNotEmpty()) {
                    appendLine("Notes:")
                    ragResult.relatedNotes.take(2).forEach { n ->
                        appendLine("- ${n.sourceLabel}: ${n.excerpt.take(120)}")
                    }
                }
            }
            if (tryAppendSection("RAG Recall Hits", ragText, allowTrim = true)) {
                ragResult.hits.take(3).size
            } else 0
        } else 0

        val maskedBody = SensitiveDataMasker.mask(body.toString().trim()).sanitizedText
        return GsdContextPacket(
            phase = state.activePhase,
            markdownBody = maskedBody,
            estimatedTokens = estimateTokens(maskedBody),
            tokenBudget = state.tokenBudget,
            includedSections = included,
            wasTrimmed = trimmed,
            ragHitCount = ragHitsUsed
        )
    }

    fun buildShipSummary(state: GsdProjectState): String = buildString {
        val ms = state.activeMilestone
        appendLine("Shipped Snapshot — ${state.projectName} (${currentGsdTimestamp()})")
        if (ms != null) {
            appendLine("Milestone: ${ms.title} (${ms.doneCount}/${ms.totalCount} tasks complete)")
            ms.tasks.filter { it.isDone }.forEach { appendLine("  [x] ${it.title}") }
            val remaining = ms.tasks.filter { !it.isDone }
            if (remaining.isNotEmpty()) {
                appendLine("Carry-over tasks:")
                remaining.forEach { appendLine("  [ ] ${it.title}") }
            }
        }
        appendLine("Checks: ${state.passedVerifyCount} passed, ${state.failedVerifyCount} failed, ${state.verifyItems.count { it.status == GsdVerifyStatus.PENDING }} pending.")
        if (state.decisions.isNotEmpty()) {
            appendLine("Key decisions recorded: ${state.decisions.size}")
            state.decisions.takeLast(4).forEach { appendLine("  • ${it.title}: ${it.rationale.take(110)}") }
        }
    }.trim()
}
