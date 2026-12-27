package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AutomationEngine
import com.example.core.AutomationMode
import com.example.core.AutomationRun
import com.example.core.AutomationStep
import com.example.core.RavanNotifier
import com.example.core.RavanStatus
import com.example.core.StepStatus
import com.example.core.TargetExternalApp
import com.example.data.ActivityLogEntity
import com.example.data.MemoryNoteEntity
import com.example.data.RavanRepository
import com.example.data.TaskResponsibilityEntity
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ravanLazyVerticalScrollbar
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanAmberBg
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanGreenBg
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanRedBg
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TasksScreen(
    status: RavanStatus,
    tasks: List<TaskResponsibilityEntity>,
    activityLogs: List<ActivityLogEntity>,
    memoryNotes: List<MemoryNoteEntity> = emptyList(),
    repository: RavanRepository? = null,
    automationMode: AutomationMode = AutomationMode.HANDLE_YOURSELF,
    automationRun: AutomationRun? = null,
    pendingSharedResult: String? = null,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSetAutomationMode: (AutomationMode) -> Unit = {},
    onRunBlueprint: (title: String, blueprint: String, sourcePlanTitle: String) -> Unit = { _, _, _ -> },
    onResolveStep: (stepIndex: Int, newStatus: StepStatus, note: String) -> Unit = { _, _, _ -> },
    onApplyExternalResult: (stepIndex: Int, reply: String) -> Unit = { _, _ -> },
    onApplyFullOutput: (reply: String) -> Unit = {},
    onRecordHandoff: (TargetExternalApp, AutomationStep) -> Unit = { _, _ -> },
    onRecordFullHandoff: (TargetExternalApp) -> Unit = {},
    onDismissSharedResult: () -> Unit = {},
    onBeforeSystemPicker: () -> Unit = {},
    onAddTask: (title: String, boundaries: String, confirmRequired: Boolean) -> Unit,
    onToggleTask: (TaskResponsibilityEntity) -> Unit,
    onAdvanceStage: (TaskResponsibilityEntity) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(RavanNotifier.hasPermission(context)) }
    var blueprintTitle by remember { mutableStateOf("") }
    var blueprintInput by remember { mutableStateOf("") }
    var selectedPlanTitle by remember { mutableStateOf("Custom Blueprint") }
    var pasteTargetStep by remember { mutableStateOf<AutomationStep?>(null) }
    var showPasteFullDialog by remember { mutableStateOf(false) }
    var clipboardError by remember { mutableStateOf<String?>(null) }

    val planNotes = remember(memoryNotes) { memoryNotes.filter { it.category == "plan" } }
    val fmt = remember { SimpleDateFormat("HH:mm • dd MMM", Locale.getDefault()) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    fun copyPrompt(label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun launchExternalHandoff(step: AutomationStep, target: TargetExternalApp) {
        val run = automationRun ?: return
        val prompt = AutomationEngine.buildExternalHandoffPrompt(
            runTitle = run.title,
            stepIndex = step.index,
            totalSteps = run.steps.size,
            stepText = step.title,
            blueprintContext = run.blueprintRaw,
            mode = run.mode,
            targetApp = target
        )
        copyPrompt("RAVAN ${target.label} Prompt", prompt)
        onRecordHandoff(target, step)
        onBeforeSystemPicker()

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, prompt)
            if (target.packageName != null) {
                setPackage(target.packageName)
            }
        }
        val canTargetDirect = target.packageName != null &&
            sendIntent.resolveActivity(context.packageManager) != null

        runCatching {
            if (canTargetDirect) {
                context.startActivity(sendIntent)
            } else {
                val chooser = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, prompt)
                    },
                    "Send RAVAN blueprint prompt to ${target.label}"
                )
                context.startActivity(chooser)
            }
        }
    }

    fun launchFullHandoff(target: TargetExternalApp) {
        val run = automationRun ?: return
        val fullPrompt = AutomationEngine.buildFullFinalHandoffPrompt(run, target)
        copyPrompt("RAVAN Full Final Output (${target.label})", fullPrompt)
        onRecordFullHandoff(target)
        onBeforeSystemPicker()

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, fullPrompt)
            if (target.packageName != null) {
                setPackage(target.packageName)
            }
        }
        val canTargetDirect = target.packageName != null &&
            sendIntent.resolveActivity(context.packageManager) != null

        runCatching {
            if (canTargetDirect) {
                context.startActivity(sendIntent)
            } else {
                val chooser = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, fullPrompt)
                    },
                    "Get Full & Final Output from ${target.label}"
                )
                context.startActivity(chooser)
            }
        }
    }

    fun grabClipboardAsFinalOutput() {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isBlank()) {
            clipboardError = "Clipboard is empty. Copy the full reply in Gemini/ChatGPT first, then tap Grab Clipboard."
        } else {
            clipboardError = null
            onApplyFullOutput(text)
        }
    }

    Scaffold(
        containerColor = RavanBgDeep,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = RavanBlue,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_task_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Assign responsibility")
            }
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .imePadding()
        ) {
            RavanTopBar(
                title = "Tasks & Automation",
                showMenu = showMenuButton,
                onMenuClick = onMenuClick,
                onSearchClick = onSearchClick,
                status = status
            )

            val tasksListState = rememberLazyListState()
            LazyColumn(
                state = tasksListState,
                modifier = Modifier
                    .fillMaxSize()
                    .ravanLazyVerticalScrollbar(tasksListState)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Notifications & "Handle Yourself" Mode Setup Card
                item {
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Handle Yourself Mode",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = RavanCyan
                                    )
                                    Text(
                                        text = automationMode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RavanTextSecondary
                                    )
                                }
                                Switch(
                                    checked = automationMode == AutomationMode.HANDLE_YOURSELF,
                                    onCheckedChange = { checked ->
                                        onSetAutomationMode(
                                            if (checked) AutomationMode.HANDLE_YOURSELF else AutomationMode.GUIDED
                                        )
                                    },
                                    colors = SwitchDefaults.colors(checkedTrackColor = RavanBlue),
                                    modifier = Modifier.testTag("automation_handle_yourself_switch")
                                )
                            }

                            Surface(
                                color = if (notifGranted) RavanGreenBg else RavanAmberBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (notifGranted) RavanGreen.copy(alpha = 0.45f) else RavanAmber.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (notifGranted) RavanGreen else RavanAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (notifGranted) {
                                            "Alerts ON — notified on completion, serious problems, or permission needed."
                                        } else {
                                            "Enable notifications so RAVAN alerts you on completion or problems."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RavanTextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        TextButton(
                                            onClick = {
                                                onBeforeSystemPicker()
                                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                        ) {
                                            Text("Allow", color = RavanAmber)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Incoming shared reply banner (from Gemini / ChatGPT Share-to-RAVAN)
                if (!pendingSharedResult.isNullOrBlank() && automationRun != null) {
                    val waitingStep = automationRun.steps.firstOrNull {
                        it.status == StepStatus.NEEDS_HANDOFF || it.status == StepStatus.NEEDS_PERMISSION
                    }
                    if (waitingStep != null) {
                        item {
                            Surface(
                                color = Color(0xFF062534),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, RavanCyan),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "External AI Reply Received — Apply to Step ${waitingStep.index}?",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = RavanCyan
                                    )
                                    Text(
                                        text = pendingSharedResult.take(220),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RavanTextPrimary,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onApplyFullOutput(pendingSharedResult) },
                                            colors = ButtonDefaults.buttonColors(containerColor = RavanCyan)
                                        ) {
                                            Text("Apply as Final Output", color = RavanBgDeep)
                                        }
                                        OutlinedButton(
                                            onClick = { onApplyExternalResult(waitingStep.index, pendingSharedResult) }
                                        ) {
                                            Text("Step ${waitingStep.index} Only", color = RavanCyan)
                                        }
                                    }
                                    TextButton(onClick = onDismissSharedResult) {
                                        Text("Dismiss", color = RavanTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Plan / Blueprint Auto-Runner Card
                item {
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = RavanCyan, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Blueprint Auto-Runner",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = RavanTextPrimary
                                )
                            }
                            Text(
                                text = "Load a saved plan or paste steps below to run checks and prepare prompts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanTextSecondary
                            )

                            if (planNotes.isNotEmpty() && repository != null) {
                                Text(
                                    text = "Load from saved Plans:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RavanTextMuted
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(planNotes.take(8), key = { it.id }) { p ->
                                        FilterChip(
                                            selected = selectedPlanTitle == p.title,
                                            onClick = {
                                                selectedPlanTitle = p.title
                                                blueprintTitle = p.title.removePrefix("Plan: ").trim()
                                                blueprintInput = repository.decryptNoteContent(p)
                                            },
                                            label = {
                                                Text(
                                                    p.title.removePrefix("Plan: ").take(24),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                                                selectedLabelColor = RavanCyan
                                            )
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = blueprintTitle,
                                onValueChange = { blueprintTitle = it },
                                label = { Text("Task / Project Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("automation_title_input")
                            )

                            OutlinedTextField(
                                value = blueprintInput,
                                onValueChange = { blueprintInput = it },
                                label = { Text("Blueprint / Steps (one per line)") },
                                placeholder = {
                                    Text(
                                        "1. Analyze current notes\n2. Build login screen in Kotlin\n3. Deploy & notify me before publishing",
                                        color = RavanTextMuted
                                    )
                                },
                                minLines = 4,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth().testTag("automation_blueprint_input")
                            )

                            Button(
                                onClick = {
                                    onRunBlueprint(
                                        blueprintTitle.ifBlank { selectedPlanTitle },
                                        blueprintInput,
                                        selectedPlanTitle
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_blueprint_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = RavanBgDeep)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (automationMode == AutomationMode.HANDLE_YOURSELF) {
                                        "Run Blueprint (Handle Yourself)"
                                    } else {
                                        "Run Blueprint (Guided)"
                                    },
                                    color = RavanBgDeep,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            // Honest Android Platform Boundary Note
                            Surface(
                                color = RavanSurfaceElevated.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(Icons.Rounded.Shield, null, tint = RavanBlueSoft, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "Prepares ready-to-share prompts and applies replies when you share or paste them back.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RavanTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Live Execution Results & External AI Handoff Steps
                if (automationRun != null) {
                    item {
                        val progress = if (automationRun.steps.isEmpty()) 0f
                        else automationRun.completedCount.toFloat() / automationRun.steps.size.toFloat()

                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    automationRun.isComplete -> RavanGreen
                                    automationRun.needsUserAttentionReason != null -> RavanAmber
                                    else -> RavanCyan.copy(alpha = 0.65f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Execution Report: ${automationRun.title}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = RavanTextPrimary
                                )
                                Text(
                                    text = automationRun.overallSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (automationRun.isComplete) RavanGreen else RavanCyan
                                )
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = if (automationRun.isComplete) RavanGreen else RavanCyan,
                                    trackColor = RavanSurfaceElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50.dp))
                                )
                                automationRun.needsUserAttentionReason?.let { reason ->
                                    Text(
                                        text = "⚠ Attention: $reason",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RavanAmber
                                    )
                                }

                                // One-Shot "Full & Final Output" Bar — avoids step-by-step ping-pong!
                                Surface(
                                    color = Color(0xFF061E2E),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "One-Shot Full & Final Output",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = RavanCyan
                                        )
                                        Text(
                                            text = "Sends ALL steps + your saved plan in ONE prompt so Gemini or ChatGPT returns the complete final answer at once. Then bring the reply back via Share, Grab Clipboard, or Paste — offline RAVAN checks & saves it automatically.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RavanTextSecondary
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            item {
                                                Button(
                                                    onClick = { launchFullHandoff(TargetExternalApp.GEMINI) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                                                    modifier = Modifier.testTag("full_output_gemini_button")
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = RavanBgDeep)
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("Full → Gemini", color = RavanBgDeep, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            item {
                                                Button(
                                                    onClick = { launchFullHandoff(TargetExternalApp.CHATGPT) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                                    modifier = Modifier.testTag("full_output_chatgpt_button")
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = Color.White)
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("Full → ChatGPT", color = Color.White, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            item {
                                                Button(
                                                    onClick = { launchFullHandoff(TargetExternalApp.CLAUDE) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = RavanAmber),
                                                    modifier = Modifier.testTag("full_output_claude_button")
                                                ) {
                                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = RavanBgDeep)
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("Full → Claude", color = RavanBgDeep, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            item {
                                                OutlinedButton(onClick = { launchFullHandoff(TargetExternalApp.ANY_APP) }) {
                                                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp), tint = RavanTextPrimary)
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("Share All", color = RavanTextPrimary)
                                                }
                                            }
                                            item {
                                                OutlinedButton(
                                                    onClick = {
                                                        val allPrompt = AutomationEngine.buildFullFinalHandoffPrompt(automationRun, TargetExternalApp.ANY_APP)
                                                        copyPrompt("RAVAN Full Output Prompt", allPrompt)
                                                    }
                                                ) {
                                                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp), tint = RavanCyan)
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("Copy All", color = RavanCyan)
                                                }
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { grabClipboardAsFinalOutput() },
                                                modifier = Modifier.weight(1f).testTag("grab_clipboard_button")
                                            ) {
                                                Text("Grab Clipboard", color = RavanCyan, maxLines = 1)
                                            }
                                            Button(
                                                onClick = { showPasteFullDialog = true },
                                                colors = ButtonDefaults.buttonColors(containerColor = RavanGreen),
                                                modifier = Modifier.weight(1f).testTag("paste_final_output_button")
                                            ) {
                                                Text("Paste Final", color = RavanBgDeep, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                        clipboardError?.let { err ->
                                            Text(
                                                text = err,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RavanAmber
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(automationRun.steps, key = { "${automationRun.id}_${it.index}" }) { step ->
                        AutomationStepCard(
                            step = step,
                            onCopyPrompt = {
                                copyPrompt("RAVAN Step ${step.index} Prompt", step.handoffPrompt)
                            },
                            onSendToGemini = { launchExternalHandoff(step, TargetExternalApp.GEMINI) },
                            onSendToChatGpt = { launchExternalHandoff(step, TargetExternalApp.CHATGPT) },
                            onSendToClaude = { launchExternalHandoff(step, TargetExternalApp.CLAUDE) },
                            onShareAny = { launchExternalHandoff(step, TargetExternalApp.ANY_APP) },
                            onPasteResult = { pasteTargetStep = step },
                            onChooseSuggestion = { choice ->
                                when {
                                    choice.contains("Gemini", true) -> launchExternalHandoff(step, TargetExternalApp.GEMINI)
                                    choice.contains("ChatGPT", true) -> launchExternalHandoff(step, TargetExternalApp.CHATGPT)
                                    choice.contains("Claude", true) -> launchExternalHandoff(step, TargetExternalApp.CLAUDE)
                                    choice.contains("Approve", true) || choice.contains("accept", true) || choice.contains("Mark done", true) ->
                                        onResolveStep(step.index, StepStatus.DONE, "Approved & completed via user choice: $choice")
                                    choice.contains("Skip", true) ->
                                        onResolveStep(step.index, StepStatus.DONE, "Skipped per your choice.")
                                    else ->
                                        onResolveStep(step.index, StepStatus.DONE, "Continued with choice: $choice")
                                }
                            },
                            onApproveAndContinue = {
                                onResolveStep(step.index, StepStatus.DONE, "User explicitly approved & marked completed.")
                            }
                        )
                    }
                }

                // 4. Assigned Responsibilities (existing list preserved!)
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Assigned Responsibilities (${tasks.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = RavanTextPrimary
                    )
                }

                if (tasks.isEmpty()) {
                    item {
                        Surface(
                            color = RavanSurface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = RavanGreen, modifier = Modifier.size(30.dp))
                                Text("No persistent watchers yet", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                                Text(
                                    "Tap + to assign a standing responsibility or run a Blueprint above.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextSecondary
                                )
                            }
                        }
                    }
                }

                items(tasks, key = { it.id }) { task ->
                    Surface(
                        color = RavanSurface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(task.title, style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                                    Text(
                                        "Stage: ${task.stage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (task.enabled) RavanCyan else RavanTextMuted
                                    )
                                }
                                Switch(
                                    checked = task.enabled,
                                    onCheckedChange = { onToggleTask(task) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = RavanBlue)
                                )
                            }
                            Text("Boundaries: ${task.boundaries}", style = MaterialTheme.typography.bodySmall, color = RavanTextSecondary)
                            val stageOrder = listOf("Monitoring", "Detecting", "Investigating", "Action Proposed")
                            val stageIdx = stageOrder.indexOf(task.stage).coerceAtLeast(if (task.enabled) 0 else -1)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                stageOrder.forEachIndexed { idx, _ ->
                                    val filled = task.enabled && idx <= stageIdx
                                    Surface(
                                        color = if (filled) RavanCyan.copy(alpha = if (idx == stageIdx) 0.9f else 0.45f) else RavanSurfaceElevated,
                                        shape = RoundedCornerShape(50.dp),
                                        modifier = Modifier.weight(1f).height(6.dp)
                                    ) {}
                                }
                            }
                            Text(task.lastEventNote, style = MaterialTheme.typography.bodySmall, color = RavanTextMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onAdvanceStage(task) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Next Stage", color = RavanCyan)
                                }
                                IconButton(onClick = { onDeleteTask(task.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete task", tint = RavanTextMuted)
                                }
                            }
                        }
                    }
                }

                // 5. Activity History
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.History, null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                            Text("Activity History", style = MaterialTheme.typography.titleLarge, color = RavanTextPrimary)
                        }
                        if (activityLogs.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Text("Clear", color = RavanTextSecondary)
                            }
                        }
                    }
                }

                if (activityLogs.isEmpty()) {
                    item {
                        Text(
                            "No activity recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextMuted,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                items(activityLogs, key = { it.id }) { log ->
                    Surface(
                        color = RavanSurfaceElevated.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "${log.category.uppercase()} • ${fmt.format(Date(log.timestamp))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanCyan
                            )
                            Text(log.summary, style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                        }
                    }
                }
            }
        }
    }

    if (showPasteFullDialog) {
        var pastedFinal by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteFullDialog = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("Paste Full & Final Output", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste the complete reply from Gemini or ChatGPT. RAVAN will run a safety scan, mark all remaining steps DONE, save it to Memory → Plans (without deleting old plans), and notify you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    OutlinedTextField(
                        value = pastedFinal,
                        onValueChange = { pastedFinal = it },
                        label = { Text("Complete final deliverable") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pastedFinal.isNotBlank()) {
                            onApplyFullOutput(pastedFinal)
                            showPasteFullDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanGreen)
                ) { Text("Save & Complete All", color = RavanBgDeep, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showPasteFullDialog = false }) {
                    Text("Cancel", color = RavanTextSecondary)
                }
            }
        )
    }

    pasteTargetStep?.let { target ->
        var pasted by remember(target.index) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pasteTargetStep = null },
            containerColor = RavanSurfaceElevated,
            title = { Text("Paste Result for Step ${target.index}", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste the reply from Gemini, ChatGPT, or another app. RAVAN will run a safety check, mark the step complete, and notify you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it },
                        label = { Text("External AI reply / output") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pasted.isNotBlank()) {
                            onApplyExternalResult(target.index, pasted)
                            pasteTargetStep = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanCyan)
                ) { Text("Apply Result", color = RavanBgDeep) }
            },
            dismissButton = {
                TextButton(onClick = { pasteTargetStep = null }) {
                    Text("Cancel", color = RavanTextSecondary)
                }
            }
        )
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var boundaries by remember { mutableStateOf("Notify only. Ask before sending, submitting, paying, or deleting.") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = RavanSurfaceElevated,
            title = { Text("Assign Responsibility", color = RavanTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("What should RAVAN monitor?") }, singleLine = true)
                    OutlinedTextField(value = boundaries, onValueChange = { boundaries = it }, label = { Text("Boundaries & permissions") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddTask(title, boundaries, true)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Assign", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = RavanTextSecondary) }
            }
        )
    }
}

@Composable
private fun AutomationStepCard(
    step: AutomationStep,
    onCopyPrompt: () -> Unit,
    onSendToGemini: () -> Unit,
    onSendToChatGpt: () -> Unit,
    onSendToClaude: () -> Unit,
    onShareAny: () -> Unit,
    onPasteResult: () -> Unit,
    onChooseSuggestion: (String) -> Unit,
    onApproveAndContinue: () -> Unit
) {
    val badgeColor = when (step.status) {
        StepStatus.DONE -> RavanGreen
        StepStatus.NEEDS_HANDOFF -> RavanCyan
        StepStatus.NEEDS_PERMISSION -> RavanAmber
        StepStatus.PROBLEM -> RavanRed
        StepStatus.PENDING -> RavanTextMuted
    }
    val badgeIcon = when (step.status) {
        StepStatus.DONE -> Icons.Rounded.CheckCircle
        StepStatus.NEEDS_HANDOFF -> Icons.AutoMirrored.Rounded.OpenInNew
        StepStatus.NEEDS_PERMISSION -> Icons.Rounded.WarningAmber
        StepStatus.PROBLEM -> Icons.Rounded.ErrorOutline
        StepStatus.PENDING -> Icons.Rounded.AutoAwesome
    }

    Surface(
        color = when (step.status) {
            StepStatus.NEEDS_PERMISSION -> RavanAmberBg.copy(alpha = 0.55f)
            StepStatus.PROBLEM -> RavanRedBg.copy(alpha = 0.55f)
            else -> RavanSurface
        },
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(badgeIcon, contentDescription = step.status.label, tint = badgeColor, modifier = Modifier.size(18.dp))
                Text(
                    text = "Step ${step.index} • ${step.status.label}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor
                )
            }

            Text(
                text = step.title,
                style = MaterialTheme.typography.titleMedium,
                color = RavanTextPrimary
            )

            if (step.result.isNotBlank()) {
                Text(
                    text = "Result: ${step.result}",
                    style = MaterialTheme.typography.bodySmall,
                    color = RavanTextSecondary
                )
            }

            if (step.problem.isNotBlank()) {
                Text(
                    text = "Problem: ${step.problem}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (step.status == StepStatus.PROBLEM) RavanRed else RavanAmber
                )
            }

            if (step.suggestions.isNotEmpty() && step.status != StepStatus.DONE) {
                Text(
                    text = "Choices / Suggestions:",
                    style = MaterialTheme.typography.labelSmall,
                    color = RavanTextMuted
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(step.suggestions) { suggestion ->
                        FilterChip(
                            selected = false,
                            onClick = { onChooseSuggestion(suggestion) },
                            label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }

            if (step.status == StepStatus.NEEDS_PERMISSION) {
                Button(
                    onClick = onApproveAndContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = RavanAmber),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Approve & Mark Done", color = RavanBgDeep, fontWeight = FontWeight.Bold)
                }
            }

            if (step.status != StepStatus.DONE) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OutlinedButton(onClick = onSendToGemini) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = RavanCyan)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Gemini", color = RavanCyan)
                        }
                    }
                    item {
                        OutlinedButton(onClick = onSendToChatGpt) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = RavanBlueSoft)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("ChatGPT", color = RavanBlueSoft)
                        }
                    }
                    item {
                        OutlinedButton(onClick = onSendToClaude) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp), tint = RavanAmber)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Claude", color = RavanAmber)
                        }
                    }
                    item {
                        OutlinedButton(onClick = onShareAny) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp), tint = RavanTextPrimary)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Any App", color = RavanTextPrimary)
                        }
                    }
                    item {
                        OutlinedButton(onClick = onCopyPrompt) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp), tint = RavanTextSecondary)
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Copy", color = RavanTextSecondary)
                        }
                    }
                    item {
                        Button(
                            onClick = onPasteResult,
                            colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                        ) {
                            Text("Paste Result", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
