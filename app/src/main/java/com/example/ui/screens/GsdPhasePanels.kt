package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.core.GsdDecision
import com.example.core.GsdMilestone
import com.example.core.GsdPhase
import com.example.core.GsdProjectState
import com.example.core.GsdTaskItem
import com.example.core.GsdVerifyItem
import com.example.core.GsdVerifyStatus
import com.example.core.GsdWorkflowEngine
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanAmberBg
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

@Composable
internal fun DiscussPanel(
    state: GsdProjectState,
    onUpdateDiscussFields: (objective: String, constraints: String, openQuestions: String) -> Unit,
    onAddDecision: (title: String, rationale: String) -> Unit,
    onDeleteDecision: (String) -> Unit,
    onAdvanceToPlan: () -> Unit
) {
    var objective by remember(state.projectId, state.objective) { mutableStateOf(state.objective) }
    var constraints by remember(state.projectId, state.constraints) { mutableStateOf(state.constraints) }
    var questions by remember(state.projectId, state.openQuestions) { mutableStateOf(state.openQuestions) }
    var decTitle by remember { mutableStateOf("") }
    var decRationale by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GsdCard(title = "Scope & Objective", badge = "DISCUSS") {
            OutlinedTextField(
                value = objective,
                onValueChange = { objective = it },
                label = { Text("Objective") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("gsd_objective_input")
            )
            OutlinedTextField(
                value = constraints,
                onValueChange = { constraints = it },
                label = { Text("Constraints (offline limits, RAM, time)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("gsd_constraints_input")
            )
            OutlinedTextField(
                value = questions,
                onValueChange = { questions = it },
                label = { Text("Open questions") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("gsd_questions_input")
            )
            Button(
                onClick = { onUpdateDiscussFields(objective, constraints, questions) },
                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_save_discuss_button")
            ) {
                Text("Save Objective & Scope", color = Color.White)
            }
        }

        GsdCard(title = "Decisions Log (${state.decisions.size})", badge = "DECISIONS.md") {
            OutlinedTextField(
                value = decTitle,
                onValueChange = { decTitle = it },
                label = { Text("Decision title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("gsd_decision_title_input")
            )
            OutlinedTextField(
                value = decRationale,
                onValueChange = { decRationale = it },
                label = { Text("Why we chose this") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("gsd_decision_rationale_input")
            )
            OutlinedButton(
                onClick = {
                    if (decTitle.isNotBlank() && decRationale.isNotBlank()) {
                        onAddDecision(decTitle.trim(), decRationale.trim())
                        decTitle = ""
                        decRationale = ""
                    }
                },
                border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_add_decision_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Record Decision", color = RavanCyan)
            }

            if (state.decisions.isEmpty()) {
                Text(
                    "No decisions logged yet. Recording why you chose an approach helps RAG explain it later.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RavanTextMuted
                )
            } else {
                state.decisions.reversed().forEach { dec ->
                    DecisionRow(decision = dec, onDelete = { onDeleteDecision(dec.id) })
                }
            }
        }

        Button(
            onClick = {
                onUpdateDiscussFields(objective, constraints, questions)
                onAdvanceToPlan()
            },
            colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_next_plan_button")
        ) {
            Text("Continue to Plan →", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun DecisionRow(decision: GsdDecision, onDelete: () -> Unit) {
    Surface(
        color = RavanSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(decision.title, style = MaterialTheme.typography.titleSmall, color = RavanCyan)
                Text(decision.rationale, style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                Text(decision.date, style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove decision", tint = RavanTextMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun PlanPanel(
    state: GsdProjectState,
    onGenerateStarterPlan: () -> Unit,
    onAddMilestone: (title: String, summary: String) -> Unit,
    onSelectMilestone: (String) -> Unit,
    onAddTask: (milestoneId: String, title: String) -> Unit,
    onToggleTask: (milestoneId: String, taskId: String) -> Unit,
    onDeleteTask: (milestoneId: String, taskId: String) -> Unit,
    onAdvanceToExecute: () -> Unit
) {
    var msTitle by remember { mutableStateOf("") }
    var newTaskTitle by remember { mutableStateOf("") }
    val activeMs = state.activeMilestone

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GsdCard(title = "Offline Starter Template", badge = "ZERO-MODEL") {
            Text(
                "No .gguf model required. Scaffold a structured milestone, starter tasks, and baseline verification checks straight from your objective.",
                style = MaterialTheme.typography.bodySmall,
                color = RavanTextSecondary
            )
            OutlinedButton(
                onClick = onGenerateStarterPlan,
                border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_generate_plan_template_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Generate Starter Plan", color = RavanCyan)
            }
        }

        GsdCard(title = "Milestones (${state.milestones.size})", badge = "ROADMAP.md") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = msTitle,
                    onValueChange = { msTitle = it },
                    label = { Text("New milestone title") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("gsd_milestone_input")
                )
                Button(
                    onClick = {
                        if (msTitle.isNotBlank()) {
                            onAddMilestone(msTitle.trim(), "")
                            msTitle = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp).testTag("gsd_add_milestone_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add milestone", tint = Color.White)
                }
            }

            if (state.milestones.isEmpty()) {
                Text(
                    "Add a milestone above or tap Generate Starter Plan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RavanTextMuted
                )
            } else {
                state.milestones.forEach { ms ->
                    MilestoneCard(
                        milestone = ms,
                        isSelected = activeMs?.id == ms.id,
                        onSelect = { onSelectMilestone(ms.id) }
                    )
                }
            }
        }

        if (activeMs != null) {
            GsdCard(title = "Tasks • ${activeMs.title}", badge = "${activeMs.doneCount}/${activeMs.totalCount}") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newTaskTitle,
                        onValueChange = { newTaskTitle = it },
                        label = { Text("Add task") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("gsd_task_input")
                    )
                    Button(
                        onClick = {
                            if (newTaskTitle.isNotBlank()) {
                                onAddTask(activeMs.id, newTaskTitle.trim())
                                newTaskTitle = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp).testTag("gsd_add_task_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add task", tint = Color.White)
                    }
                }

                activeMs.tasks.forEach { task ->
                    TaskChecklistRow(
                        task = task,
                        onToggle = { onToggleTask(activeMs.id, task.id) },
                        onDelete = { onDeleteTask(activeMs.id, task.id) }
                    )
                }
            }
        }

        Button(
            onClick = onAdvanceToExecute,
            colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_next_execute_button")
        ) {
            Text("Start Execute Phase →", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MilestoneCard(
    milestone: GsdMilestone,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Surface(
        color = if (isSelected) RavanBlue.copy(alpha = 0.14f) else RavanSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isSelected) RavanCyan else RavanBorderSubtle),
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    milestone.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (milestone.isShipped) RavanGreen else RavanTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (milestone.isShipped) "SHIPPED" else "${milestone.doneCount}/${milestone.totalCount}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = if (milestone.isShipped) RavanGreen else RavanCyan
                )
            }
            LinearProgressIndicator(
                progress = { milestone.completionFraction },
                color = if (milestone.isShipped) RavanGreen else RavanCyan,
                trackColor = RavanBgDeep,
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )
        }
    }
}

@Composable
private fun TaskChecklistRow(
    task: GsdTaskItem,
    onToggle: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Surface(
        color = RavanSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (task.blocker.isNotBlank()) RavanAmber.copy(alpha = 0.55f) else RavanBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = task.isDone,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = RavanGreen,
                    uncheckedColor = RavanTextMuted
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (task.isDone) RavanTextMuted else RavanTextPrimary
                )
                if (task.blocker.isNotBlank()) {
                    Text(
                        text = "Blocker: ${task.blocker}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanAmber
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete task", tint = RavanTextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun ExecutePanel(
    state: GsdProjectState,
    onToggleTask: (milestoneId: String, taskId: String) -> Unit,
    onUpdateBlocker: (milestoneId: String, taskId: String, blocker: String) -> Unit,
    onOpenRagLookup: () -> Unit,
    onAdvanceToVerify: () -> Unit
) {
    val activeMs = state.activeMilestone
    var blockerInput by remember { mutableStateOf("") }
    var editingBlockerTaskId by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (activeMs == null || activeMs.tasks.isEmpty()) {
            GsdCard(title = "No Active Tasks", badge = "EXECUTE") {
                Text(
                    "Switch to Plan and add tasks (or generate a starter plan) to execute step by step.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RavanTextSecondary
                )
            }
        } else {
            GsdCard(title = activeMs.title, badge = "${activeMs.doneCount}/${activeMs.totalCount} DONE") {
                LinearProgressIndicator(
                    progress = { activeMs.completionFraction },
                    color = if (activeMs.completionFraction >= 1f) RavanGreen else RavanCyan,
                    trackColor = RavanBgDeep,
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
                val nextTask = activeMs.tasks.firstOrNull { !it.isDone }
                if (nextTask != null) {
                    Text(
                        text = "Current focus: ${nextTask.title}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = RavanCyan
                    )
                } else {
                    Text(
                        text = "All tasks in this milestone are checked off — ready to Verify.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RavanGreen
                    )
                }

                activeMs.tasks.forEach { task ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TaskChecklistRow(
                            task = task,
                            onToggle = { onToggleTask(activeMs.id, task.id) }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (editingBlockerTaskId == task.id) {
                                        editingBlockerTaskId = null
                                    } else {
                                        blockerInput = task.blocker
                                        editingBlockerTaskId = task.id
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    if (task.blocker.isBlank()) "Note Blocker" else "Edit Blocker",
                                    color = RavanAmber,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        if (editingBlockerTaskId == task.id) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = blockerInput,
                                    onValueChange = { blockerInput = it },
                                    label = { Text("Blocker note (empty clears)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        onUpdateBlocker(activeMs.id, task.id, blockerInput.trim())
                                        editingBlockerTaskId = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RavanAmber),
                                    modifier = Modifier.height(52.dp)
                                ) {
                                    Text("Save", color = RavanBgDeep)
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenRagLookup,
                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_execute_rag_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Refresh RAG Context Hits", color = RavanCyan)
                }
            }
        }

        Button(
            onClick = onAdvanceToVerify,
            colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_next_verify_button")
        ) {
            Text("Proceed to Verify →", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun VerifyPanel(
    state: GsdProjectState,
    onGenerateChecks: () -> Unit,
    onAddVerifyItem: (criterion: String) -> Unit,
    onUpdateVerifyStatus: (id: String, status: GsdVerifyStatus, evidence: String) -> Unit,
    onDeleteVerifyItem: (String) -> Unit,
    onAdvanceToShip: () -> Unit
) {
    var newCheck by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GsdCard(
            title = "Verification Checks",
            badge = "${state.passedVerifyCount}/${state.verifyItems.size} PASS"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newCheck,
                    onValueChange = { newCheck = it },
                    label = { Text("Add acceptance check") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("gsd_verify_input")
                )
                Button(
                    onClick = {
                        if (newCheck.isNotBlank()) {
                            onAddVerifyItem(newCheck.trim())
                            newCheck = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp).testTag("gsd_add_verify_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add check", tint = Color.White)
                }
            }

            OutlinedButton(
                onClick = onGenerateChecks,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_seed_verify_button")
            ) {
                Text("Generate Checks from Active Plan", color = RavanCyan)
            }

            if (state.verifyItems.isEmpty()) {
                Text(
                    "No checks yet. Add acceptance items or generate them from your active milestone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RavanTextMuted
                )
            } else {
                state.verifyItems.forEach { item ->
                    VerifyRow(
                        item = item,
                        onUpdate = { st, ev -> onUpdateVerifyStatus(item.id, st, ev) },
                        onDelete = { onDeleteVerifyItem(item.id) }
                    )
                }
            }
        }

        Button(
            onClick = onAdvanceToShip,
            colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_next_ship_button")
        ) {
            Text("Review & Ship →", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun VerifyRow(
    item: GsdVerifyItem,
    onUpdate: (GsdVerifyStatus, String) -> Unit,
    onDelete: () -> Unit
) {
    var evidence by remember(item.id, item.evidence) { mutableStateOf(item.evidence) }
    val borderColor = when (item.status) {
        GsdVerifyStatus.PASS -> RavanGreen.copy(alpha = 0.55f)
        GsdVerifyStatus.FAIL -> RavanRed.copy(alpha = 0.65f)
        GsdVerifyStatus.PENDING -> RavanBorderSubtle
    }
    Surface(
        color = RavanSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.criterion,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RavanTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete check", tint = RavanTextMuted, modifier = Modifier.size(18.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                GsdVerifyStatus.entries.forEach { st ->
                    val selected = item.status == st
                    val accent = when (st) {
                        GsdVerifyStatus.PASS -> RavanGreen
                        GsdVerifyStatus.FAIL -> RavanRed
                        GsdVerifyStatus.PENDING -> RavanCyan
                    }
                    OutlinedButton(
                        onClick = { onUpdate(st, evidence) },
                        border = BorderStroke(1.dp, if (selected) accent else RavanBorderSubtle),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(st.label, color = if (selected) accent else RavanTextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            OutlinedTextField(
                value = evidence,
                onValueChange = { evidence = it },
                label = { Text("Proof / note (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (evidence != item.evidence) {
                OutlinedButton(
                    onClick = { onUpdate(item.status, evidence.trim()) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.align(Alignment.End).height(48.dp)
                ) {
                    Text("Save Note", color = RavanCyan)
                }
            }
        }
    }
}

@Composable
internal fun ShipPanel(
    state: GsdProjectState,
    onShipMilestone: () -> Unit
) {
    val summary = remember(state) { GsdWorkflowEngine.buildShipSummary(state) }
    val hasFailures = state.failedVerifyCount > 0

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (hasFailures) {
            Surface(
                color = RavanAmberBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RavanAmber.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = RavanAmber)
                    Text(
                        "${state.failedVerifyCount} verification check(s) marked Fail. Fix them or note exceptions before shipping.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanAmber
                    )
                }
            }
        }

        GsdCard(title = "Release Snapshot", badge = "SHIPPED #${state.shippedCount}") {
            Surface(
                color = RavanBgDeep,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = RavanTextPrimary,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Text(
                "Archiving saves a permanent encrypted snapshot in Memory Notes, updates your project's Built So Far summary, and marks the active milestone shipped.",
                style = MaterialTheme.typography.bodySmall,
                color = RavanTextSecondary
            )
            Button(
                onClick = onShipMilestone,
                colors = ButtonDefaults.buttonColors(containerColor = if (hasFailures) RavanAmber else RavanGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("gsd_ship_milestone_button")
            ) {
                Icon(
                    if (hasFailures) Icons.Rounded.RocketLaunch else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = RavanBgDeep,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    if (hasFailures) "Archive Milestone Anyway" else "Complete & Archive Milestone",
                    color = RavanBgDeep,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun GsdCard(
    title: String,
    badge: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RavanTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = RavanCyan
                )
            }
            content()
        }
    }
}
