package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.RavanStatus
import com.example.data.MemoryNoteEntity
import com.example.data.ProjectEntity
import com.example.data.RavanSettingsState
import com.example.data.TaskResponsibilityEntity
import com.example.ui.components.FirebaseRequiredNoticeBanner
import com.example.ui.components.RavanTopBar
import com.example.ui.components.SpatialEngineInspectorCard
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import com.example.ui.viewmodel.CodeHelperState
import kotlinx.coroutines.launch

@Composable
fun ToolsScreen(
    settings: RavanSettingsState,
    status: RavanStatus,
    codeState: CodeHelperState,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onAnalyzeCode: (String, String) -> Unit,
    onSetWakePhrase: (String) -> Unit,
    onTestWakePhraseMic: ((String) -> Unit, (String) -> Unit) -> Unit,
    onSetWakeListening: (Boolean) -> Unit,
    onSetTheftMode: (Boolean, String?) -> Unit,
    onExportBackup: suspend (String) -> Result<String>,
    onImportBackup: suspend (String, String) -> Result<Int>,
    projects: List<ProjectEntity> = emptyList(),
    notes: List<MemoryNoteEntity> = emptyList(),
    tasks: List<TaskResponsibilityEntity> = emptyList(),
    onSaveDiagramNote: (title: String, body: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var codeInput by remember { mutableStateOf(codeState.codeInput) }
    var errorInput by remember { mutableStateOf(codeState.errorInput) }
    var wakeDraft by remember { mutableStateOf(settings.wakePhrase) }
    var wakeTestStatus by remember { mutableStateOf<String?>(null) }
    var theftDraft by remember { mutableStateOf(settings.theftPhrase) }
    var backupPass by remember { mutableStateOf("") }
    var backupBundle by remember { mutableStateOf("") }
    var backupStatus by remember { mutableStateOf<String?>(null) }

    val startVoiceWakeTest: () -> Unit = {
        wakeTestStatus = "Listening… say \"${wakeDraft.trim()}\""
        onTestWakePhraseMic(
            { heard ->
                val expected = wakeDraft.trim().lowercase()
                val actual = heard.trim().lowercase()
                wakeTestStatus = if (actual.contains(expected) && expected.isNotEmpty()) {
                    "Matched! Heard: \"$heard\""
                } else {
                    "Didn't match \"$wakeDraft\". Heard: \"$heard\""
                }
            },
            { err ->
                wakeTestStatus = "Voice test error: $err"
            }
        )
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceWakeTest()
        else wakeTestStatus = "Microphone permission is needed to test your phrase by voice."
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "Tools",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        val toolsScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .ravanVerticalScrollbar(toolsScroll)
                .verticalScroll(toolsScroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Real Interactive 3D Diagram Studio
            SpatialEngineInspectorCard(
                projects = projects,
                notes = notes,
                tasks = tasks,
                onSaveDiagramNote = onSaveDiagramNote
            )

            // 2. Wake Phrase Trainer (Master Rule C)
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Mic, null, tint = RavanCyan)
                            Text("Wake Phrase Control", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                        }
                        Switch(
                            checked = settings.wakeListeningEnabled,
                            onCheckedChange = onSetWakeListening,
                            colors = SwitchDefaults.colors(checkedTrackColor = RavanBlue)
                        )
                    }
                    Text(
                        "Choose a unique wake phrase to avoid accidental triggers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = wakeDraft,
                            onValueChange = { wakeDraft = it },
                            label = { Text("Wake phrase") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onSetWakePhrase(wakeDraft) },
                            colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                        ) { Text("Save", color = Color.White) }
                    }
                    OutlinedButton(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) startVoiceWakeTest()
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Mic, null, modifier = Modifier.size(16.dp), tint = RavanCyan)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Test by Voice", color = RavanCyan)
                    }
                    if (wakeTestStatus != null) {
                        Text(
                            text = wakeTestStatus.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (wakeTestStatus!!.startsWith("Matched")) RavanGreen else RavanAmber
                        )
                    }
                }
            }

            // 3. Theft Mode Manager (Requirement 13)
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, null, tint = RavanAmber)
                            Text("Theft Mode", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                        }
                        Switch(
                            checked = settings.theftModeEnabled,
                            onCheckedChange = { onSetTheftMode(it, theftDraft.ifBlank { null }) },
                            colors = SwitchDefaults.colors(checkedTrackColor = RavanAmber)
                        )
                    }
                    Text(
                        "Captures an encrypted photo when triggered. Android's camera indicator stays visible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    OutlinedTextField(
                        value = theftDraft,
                        onValueChange = { theftDraft = it },
                        label = { Text("Secret trigger phrase (/theft)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 4. Coding & Error Helper (Requirement 9)
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Code, null, tint = RavanCyan)
                        Text("Code & Error Helper", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                    }
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text("Paste code to explain or study") },
                        minLines = 3,
                        maxLines = 6,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RavanBlue,
                            unfocusedBorderColor = RavanBorderSubtle,
                            focusedTextColor = RavanTextPrimary,
                            unfocusedTextColor = RavanTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = errorInput,
                        onValueChange = { errorInput = it },
                        label = { Text("Error message / stack trace (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onAnalyzeCode(codeInput, errorInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (codeState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text("Explain Code", color = Color.White)
                        }
                    }
                    if (codeState.reply != null) {
                        Surface(color = RavanSurfaceElevated, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = codeState.reply.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanTextPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // 5. Encrypted Backup & Restore (Requirement 14 — separate passphrase, NOT app PIN)
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Key, null, tint = RavanGreen)
                        Text("Encrypted Backup & Restore", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                    }
                    Text(
                        "Protected with your backup passphrase (separate from fingerprint lock).",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    OutlinedTextField(
                        value = backupPass,
                        onValueChange = { backupPass = it },
                        label = { Text("Backup passphrase (min 6 chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = backupBundle,
                        onValueChange = { backupBundle = it },
                        label = { Text("Encrypted bundle (exported or paste to restore)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    onExportBackup(backupPass)
                                        .onSuccess {
                                            backupBundle = it
                                            backupStatus = "Encrypted backup generated (${it.length} chars)."
                                        }
                                        .onFailure { backupStatus = it.localizedMessage }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                            modifier = Modifier.weight(1f)
                        ) { Text("Export", color = Color.White) }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    onImportBackup(backupBundle, backupPass)
                                        .onSuccess { backupStatus = "Restored $it memory note(s) & answer(s)!" }
                                        .onFailure { backupStatus = it.localizedMessage }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Restore", color = RavanCyan) }
                    }
                    if (backupBundle.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("RAVAN Encrypted Backup", backupBundle))
                                backupStatus = "Encrypted bundle copied to clipboard."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp), tint = RavanCyan)
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Copy Bundle", color = RavanCyan)
                        }
                    }
                    if (backupStatus != null) {
                        Text(backupStatus.orEmpty(), style = MaterialTheme.typography.bodySmall, color = RavanGreen)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
