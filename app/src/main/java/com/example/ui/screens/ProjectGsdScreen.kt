package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.GsdAutoRunPhaseStatus
import com.example.core.GsdAutoRunState
import com.example.core.GsdContextPacket
import com.example.core.GsdPhase
import com.example.core.GsdProjectState
import com.example.core.GsdVerifyStatus
import com.example.core.GsdWorkflowEngine
import com.example.ui.components.ravanHorizontalScrollbar
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderGlow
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
fun ProjectGsdScreen(
    state: GsdProjectState,
    packet: GsdContextPacket,
    autoRunState: GsdAutoRunState = GsdAutoRunState(),
    nativeModelReady: Boolean,
    isRunningLocalModel: Boolean,
    onBack: () -> Unit,
    onSelectPhase: (GsdPhase) -> Unit,
    onChangeTokenBudget: (Int) -> Unit,
    onSetAutoMode: (Boolean) -> Unit = {},
    onSetAutoShip: (Boolean) -> Unit = {},
    onRunAutoGsd: () -> Unit = {},
    onStopAutoGsd: () -> Unit = {},
    onUpdateDiscussFields: (objective: String, constraints: String, openQuestions: String) -> Unit,
    onAddDecision: (title: String, rationale: String) -> Unit,
    onDeleteDecision: (String) -> Unit,
    onGenerateStarterPlan: () -> Unit,
    onAddMilestone: (title: String, summary: String) -> Unit,
    onSelectMilestone: (String) -> Unit,
    onAddTask: (milestoneId: String, title: String) -> Unit,
    onToggleTask: (milestoneId: String, taskId: String) -> Unit,
    onDeleteTask: (milestoneId: String, taskId: String) -> Unit,
    onUpdateBlocker: (milestoneId: String, taskId: String, blocker: String) -> Unit,
    onGenerateVerifyChecks: () -> Unit,
    onAddVerifyItem: (criterion: String) -> Unit,
    onUpdateVerifyStatus: (id: String, status: GsdVerifyStatus, evidence: String) -> Unit,
    onDeleteVerifyItem: (String) -> Unit,
    onShipMilestone: () -> Unit,
    onRefreshRagPacket: () -> Unit,
    onSendPacketToChat: (GsdContextPacket) -> Unit,
    onRunPacketWithLocalModel: (GsdContextPacket) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val clipboard = LocalClipboardManager.current
    var showPacketDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("gsd_back_button")) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to Projects",
                    tint = RavanCyan
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.projectName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RavanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "GSD Core Offline • ${state.activePhase.shortCode}/05 ${state.activePhase.label}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = RavanCyan
                )
            }
        }

        // 5-Step Phase Stepper
        val phaseStripScroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .ravanHorizontalScrollbar(phaseStripScroll)
                .horizontalScroll(phaseStripScroll)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GsdPhase.entries.forEach { phase ->
                val selected = state.activePhase == phase
                val passed = phase.ordinal < state.activePhase.ordinal
                val accent = when {
                    selected -> RavanCyan
                    passed -> RavanGreen
                    else -> RavanTextMuted
                }
                Surface(
                    color = if (selected) RavanCyan.copy(alpha = 0.16f) else RavanSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (selected) RavanCyan else RavanBorderSubtle),
                    onClick = { onSelectPhase(phase) },
                    modifier = Modifier.height(48.dp).testTag("gsd_phase_${phase.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            phase.shortCode,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = accent
                        )
                        Text(
                            phase.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) RavanTextPrimary else accent
                        )
                    }
                }
            }
        }

        // Main Scrollable Workspace
        val gsdMainScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .ravanVerticalScrollbar(gsdMainScroll)
                .verticalScroll(gsdMainScroll)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Automatic GSD Pilot Card (runs all 5 phases offline & in background)
            AutoGsdPilotCard(
                projectId = state.projectId,
                autoMode = state.autoMode,
                autoShip = state.autoShip,
                autoRunState = autoRunState,
                nativeModelReady = nativeModelReady,
                onSetAutoMode = onSetAutoMode,
                onSetAutoShip = onSetAutoShip,
                onRunAuto = onRunAutoGsd,
                onStopAuto = onStopAutoGsd
            )

            // Compact .gguf Context Packet Bar
            ContextPacketBar(
                packet = packet,
                nativeModelReady = nativeModelReady,
                isRunningLocalModel = isRunningLocalModel,
                onChangeTokenBudget = onChangeTokenBudget,
                onPreview = { showPacketDialog = true },
                onCopy = {
                    clipboard.setText(AnnotatedString(packet.markdownBody))
                    onNotify("Copied compact GSD packet (~${packet.estimatedTokens} tok).")
                },
                onSendToChat = { onSendPacketToChat(packet) },
                onRunLocalModel = { onRunPacketWithLocalModel(packet) }
            )

            Text(
                text = state.activePhase.promptHint,
                style = MaterialTheme.typography.bodySmall,
                color = RavanTextSecondary
            )

            AnimatedContent(
                targetState = state.activePhase,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "gsd_phase_content"
            ) { phase ->
                when (phase) {
                    GsdPhase.DISCUSS -> DiscussPanel(
                        state = state,
                        onUpdateDiscussFields = onUpdateDiscussFields,
                        onAddDecision = onAddDecision,
                        onDeleteDecision = onDeleteDecision,
                        onAdvanceToPlan = { onSelectPhase(GsdPhase.PLAN) }
                    )
                    GsdPhase.PLAN -> PlanPanel(
                        state = state,
                        onGenerateStarterPlan = onGenerateStarterPlan,
                        onAddMilestone = onAddMilestone,
                        onSelectMilestone = onSelectMilestone,
                        onAddTask = onAddTask,
                        onToggleTask = onToggleTask,
                        onDeleteTask = onDeleteTask,
                        onAdvanceToExecute = { onSelectPhase(GsdPhase.EXECUTE) }
                    )
                    GsdPhase.EXECUTE -> ExecutePanel(
                        state = state,
                        onToggleTask = onToggleTask,
                        onUpdateBlocker = onUpdateBlocker,
                        onOpenRagLookup = onRefreshRagPacket,
                        onAdvanceToVerify = { onSelectPhase(GsdPhase.VERIFY) }
                    )
                    GsdPhase.VERIFY -> VerifyPanel(
                        state = state,
                        onGenerateChecks = onGenerateVerifyChecks,
                        onAddVerifyItem = onAddVerifyItem,
                        onUpdateVerifyStatus = onUpdateVerifyStatus,
                        onDeleteVerifyItem = onDeleteVerifyItem,
                        onAdvanceToShip = { onSelectPhase(GsdPhase.SHIP) }
                    )
                    GsdPhase.SHIP -> ShipPanel(
                        state = state,
                        onShipMilestone = onShipMilestone
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showPacketDialog) {
        AlertDialog(
            onDismissRequest = { showPacketDialog = false },
            containerColor = RavanSurfaceElevated,
            title = {
                Text(
                    "GSD Context Packet (~${packet.estimatedTokens} tok)",
                    color = RavanCyan
                )
            },
            text = {
                val packetScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .height(340.dp)
                        .ravanVerticalScrollbar(packetScroll)
                        .verticalScroll(packetScroll)
                        .background(RavanBgDeep, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = packet.markdownBody,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = RavanTextPrimary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(packet.markdownBody))
                        onNotify("Copied compact GSD packet.")
                        showPacketDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                ) { Text("Copy", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showPacketDialog = false }) {
                    Text("Close", color = RavanTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ContextPacketBar(
    packet: GsdContextPacket,
    nativeModelReady: Boolean,
    isRunningLocalModel: Boolean,
    onChangeTokenBudget: (Int) -> Unit,
    onPreview: () -> Unit,
    onCopy: () -> Unit,
    onSendToChat: () -> Unit,
    onRunLocalModel: () -> Unit
) {
    val ratio = (packet.estimatedTokens.toFloat() / packet.tokenBudget.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val barColor = when {
        packet.wasTrimmed || ratio >= 0.9f -> RavanAmber
        else -> RavanCyan
    }

    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = barColor, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Context Packet",
                        style = MaterialTheme.typography.labelLarge,
                        color = RavanTextPrimary
                    )
                }
                Text(
                    text = "~${packet.estimatedTokens} / ${packet.tokenBudget} tok" +
                        if (packet.ragHitCount > 0) " • ${packet.ragHitCount} RAG" else "",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = barColor
                )
            }

            LinearProgressIndicator(
                progress = { ratio },
                color = barColor,
                trackColor = RavanBgDeep,
                modifier = Modifier.fillMaxWidth().height(6.dp)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                GsdWorkflowEngine.availableTokenBudgets.forEach { cap ->
                    val active = packet.tokenBudget == cap
                    OutlinedButton(
                        onClick = { onChangeTokenBudget(cap) },
                        border = BorderStroke(1.dp, if (active) RavanCyan else RavanBorderSubtle),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (active) RavanCyan.copy(alpha = 0.14f) else Color.Transparent
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(
                            "${cap} tok",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = if (active) RavanCyan else RavanTextSecondary
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onPreview,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("gsd_preview_packet_button")
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("View", color = RavanCyan, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(
                    onClick = onCopy,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("gsd_copy_packet_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Copy", color = RavanCyan, style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = if (nativeModelReady) onRunLocalModel else onSendToChat,
                    enabled = !isRunningLocalModel,
                    colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.3f).height(48.dp).testTag("gsd_send_packet_button")
                ) {
                    if (isRunningLocalModel) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            if (nativeModelReady) "Run .gguf" else "To Chat",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoGsdPilotCard(
    projectId: Long,
    autoMode: Boolean,
    autoShip: Boolean,
    autoRunState: GsdAutoRunState,
    nativeModelReady: Boolean,
    onSetAutoMode: (Boolean) -> Unit,
    onSetAutoShip: (Boolean) -> Unit,
    onRunAuto: () -> Unit,
    onStopAuto: () -> Unit
) {
    val isThisRunning = autoRunState.isRunning && autoRunState.projectId == projectId
    val showSteps = autoRunState.projectId == projectId &&
        (autoRunState.isRunning || autoRunState.finishedAt != null)

    Surface(
        color = if (isThisRunning) Color(0xFF071F2E) else RavanSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (isThisRunning) RavanCyan else RavanBorderGlow.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-GSD Pilot",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = RavanTextPrimary
                    )
                    Text(
                        text = if (nativeModelReady) {
                            "Offline RAG + local .gguf • runs with screen off"
                        } else {
                            "Offline RAG + file/secret audit • runs with screen off"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanTextSecondary
                    )
                }
                Text(
                    text = if (isThisRunning) "RUNNING" else if (autoMode) "AUTO ON" else "MANUAL",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = if (isThisRunning || autoMode) RavanCyan else RavanTextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-advance phases", style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                    Text(
                        "Move Discuss → Plan → Execute → Verify → Ship automatically",
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanTextMuted
                    )
                }
                Switch(
                    checked = autoMode,
                    onCheckedChange = onSetAutoMode,
                    colors = SwitchDefaults.colors(checkedTrackColor = RavanBlue),
                    modifier = Modifier.testTag("gsd_auto_mode_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-ship when verified", style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                    Text(
                        "Archive snapshot automatically only if 0 checks fail",
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanTextMuted
                    )
                }
                Switch(
                    checked = autoShip,
                    onCheckedChange = onSetAutoShip,
                    colors = SwitchDefaults.colors(checkedTrackColor = RavanGreen),
                    modifier = Modifier.testTag("gsd_auto_ship_switch")
                )
            }

            if (isThisRunning) {
                Button(
                    onClick = onStopAuto,
                    colors = ButtonDefaults.buttonColors(containerColor = RavanRed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_stop_auto_button")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Stop Auto-GSD", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onRunAuto,
                    enabled = !autoRunState.isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gsd_run_auto_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = RavanBgDeep, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Run GSD Automatically", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
                }
            }

            if (showSteps) {
                if (autoRunState.statusMessage.isNotBlank()) {
                    Text(
                        text = autoRunState.statusMessage,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = if (isThisRunning) RavanCyan else RavanGreen
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    autoRunState.steps.forEach { step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (step.status) {
                                GsdAutoRunPhaseStatus.RUNNING -> CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    color = RavanCyan,
                                    strokeWidth = 2.dp
                                )
                                GsdAutoRunPhaseStatus.DONE -> Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Done",
                                    tint = RavanGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                GsdAutoRunPhaseStatus.FAILED -> Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = "Needs attention",
                                    tint = RavanRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                GsdAutoRunPhaseStatus.SKIPPED -> Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Ready",
                                    tint = RavanAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                GsdAutoRunPhaseStatus.PENDING -> Icon(
                                    Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Pending",
                                    tint = RavanTextMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = "${step.phase.shortCode} ${step.phase.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = RavanTextPrimary
                            )
                            Text(
                                text = step.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
