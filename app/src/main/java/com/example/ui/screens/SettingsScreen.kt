package com.example.ui.screens

import android.Manifest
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.RavanLanguage
import com.example.core.RavanStatus
import com.example.data.RavanSettingsState
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

@Composable
fun SettingsScreen(
    status: RavanStatus,
    settings: RavanSettingsState,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onSetSafeMode: (Boolean) -> Unit,
    onSetOnlineMode: (Boolean) -> Unit,
    onSetSaveOwnChats: (Boolean) -> Unit,
    onSetLearnFromVisibleChats: (Boolean) -> Unit,
    onSetArjunAutoSaveSummaries: (Boolean) -> Unit = {},
    onSetLowRamMode: (Boolean) -> Unit = {},
    onSetWakeListening: (Boolean) -> Unit,
    onSetWakePhrase: (String) -> Unit = {},
    onTestWakePhraseMic: ((String) -> Unit, (String) -> Unit) -> Unit = { _, _ -> },
    onSetTheftMode: (Boolean, String?) -> Unit = { _, _ -> },
    onSetLockScreenCalls: (Boolean) -> Unit,
    onSetFingerprintLock: (Boolean) -> Unit,
    onSetLanguage: (RavanLanguage) -> Unit,
    onSetVoiceAutoSpeak: (Boolean) -> Unit,
    isSystemOverlayRunning: Boolean = false,
    onToggleSystemOverlay: () -> Unit = {},
    isBackgroundWorkRunning: Boolean = false,
    backgroundWorkDetail: String = "",
    onToggleBackgroundWork: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var nameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }
    var subtitleDraft by remember(settings.userSubtitle) { mutableStateOf(settings.userSubtitle) }
    var wakeDraft by remember(settings.wakePhrase) { mutableStateOf(settings.wakePhrase) }
    var wakeTestStatus by remember { mutableStateOf<String?>(null) }
    var theftDraft by remember(settings.theftPhrase) { mutableStateOf(settings.theftPhrase) }
    var theftSavedNotice by remember { mutableStateOf<String?>(null) }

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var camGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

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

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }
    val wakeTestMicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        if (granted) startVoiceWakeTest()
        else wakeTestStatus = "Microphone permission is needed to test your phrase by voice."
    }
    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camGranted = it }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "Settings",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = status
        )

        val settingsScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .ravanVerticalScrollbar(settingsScroll)
                .verticalScroll(settingsScroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Profile Settings
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Profile", style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subtitleDraft,
                        onValueChange = { subtitleDraft = it },
                        label = { Text("Subtitle") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onUpdateProfile(nameDraft, subtitleDraft) },
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        modifier = Modifier.height(48.dp)
                    ) { Text("Save Profile", color = Color.White) }
                }
            }

            // Wake Phrase Control (moved from Tools)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = RavanCyan)
                            Text("Wake Phrase Control", style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                        }
                        Switch(
                            checked = settings.wakeListeningEnabled,
                            onCheckedChange = onSetWakeListening,
                            colors = SwitchDefaults.colors(checkedTrackColor = RavanBlue)
                        )
                    }
                    Text(
                        "Choose a unique wake phrase to avoid accidental triggers. Stops automatically when the screen turns off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = wakeDraft,
                            onValueChange = { wakeDraft = it },
                            label = { Text("Wake phrase") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RavanCyan,
                                unfocusedBorderColor = RavanBorderSubtle,
                                focusedTextColor = RavanTextPrimary,
                                unfocusedTextColor = RavanTextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_wake_phrase_input")
                        )
                        Button(
                            onClick = { onSetWakePhrase(wakeDraft) },
                            colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("settings_wake_phrase_save")
                        ) { Text("Save", color = Color.White) }
                    }
                    OutlinedButton(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) startVoiceWakeTest()
                            else wakeTestMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_wake_phrase_test")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp), tint = RavanCyan)
                        Spacer(modifier = Modifier.width(6.dp))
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

            // Theft Mode (moved from Tools)
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.dp,
                    if (settings.theftModeEnabled) RavanAmber.copy(alpha = 0.5f) else RavanBorderSubtle
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = RavanAmber)
                            Text("Theft Mode", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                        }
                        Switch(
                            checked = settings.theftModeEnabled,
                            onCheckedChange = { enabled ->
                                theftSavedNotice = null
                                onSetTheftMode(enabled, theftDraft.trim().ifBlank { null })
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = RavanAmber),
                            modifier = Modifier.testTag("settings_theft_switch")
                        )
                    }
                    Text(
                        "Anti-theft trigger: when you enter your secret phrase (or /theft), RAVAN captures and encrypts a camera photo on this device. Android's camera indicator stays visible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = theftDraft,
                            onValueChange = {
                                theftDraft = it
                                theftSavedNotice = null
                            },
                            label = { Text("Secret trigger phrase (/theft)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RavanAmber,
                                unfocusedBorderColor = RavanBorderSubtle,
                                focusedTextColor = RavanTextPrimary,
                                unfocusedTextColor = RavanTextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_theft_phrase_input")
                        )
                        Button(
                            onClick = {
                                onSetTheftMode(settings.theftModeEnabled, theftDraft.trim().ifBlank { null })
                                theftSavedNotice = "Secret phrase saved."
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RavanAmber),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("settings_theft_phrase_save")
                        ) { Text("Save", color = RavanBgDeep) }
                    }
                    if (theftSavedNotice != null) {
                        Text(
                            text = theftSavedNotice.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanGreen
                        )
                    }
                }
            }

            // Safe Mode & Privacy Toggles (Requirement 13)
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Safe Mode & Privacy", style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                    SettingToggle(
                        title = "Safe Mode",
                        subtitle = "Keeps visible chat learning & lock screen calls off.",
                        checked = settings.safeModeEnabled,
                        onCheckedChange = onSetSafeMode
                    )
                    SettingToggle(
                        title = "Cloud Mode (Off)",
                        subtitle = "Disabled — all data stays on this device.",
                        checked = false,
                        onCheckedChange = onSetOnlineMode
                    )
                    SettingToggle(
                        title = "Save Chats",
                        subtitle = "Encrypted locally with sensitive details masked first.",
                        checked = settings.saveOwnChats,
                        onCheckedChange = onSetSaveOwnChats
                    )
                    SettingToggle(
                        title = "Learn from Visible Chats",
                        subtitle = "Never saves passwords or OTPs.",
                        checked = settings.learnFromVisibleChats,
                        onCheckedChange = onSetLearnFromVisibleChats
                    )
                    SettingToggle(
                        title = "Auto-Save Summaries to ARJUN",
                        subtitle = "Opt-in: saves compact masked takeaways (never into model weights).",
                        checked = settings.arjunAutoSaveSummaries,
                        onCheckedChange = onSetArjunAutoSaveSummaries
                    )
                    SettingToggle(
                        title = "1 GB Low-RAM Safe Mode",
                        subtitle = "Caps context window (768), threads (2), and reply chunks (192) to avoid crashes.",
                        checked = settings.lowRamModeEnabled,
                        onCheckedChange = onSetLowRamMode
                    )
                    SettingToggle(
                        title = "Wake Phrase Listening",
                        subtitle = "Phrase: \"${settings.wakePhrase}\". Stops when screen turns off.",
                        checked = settings.wakeListeningEnabled,
                        onCheckedChange = onSetWakeListening
                    )
                    SettingToggle(
                        title = "Floating Panel Over Other Apps",
                        subtitle = "Shows the resizable panel when you say \"${settings.wakePhrase}\".",
                        checked = isSystemOverlayRunning,
                        onCheckedChange = { onToggleSystemOverlay() }
                    )
                    SettingToggle(
                        title = "Lock Screen Calls & Questions",
                        subtitle = "Only alarms are allowed while locked when off.",
                        checked = settings.lockScreenCallsEnabled,
                        onCheckedChange = onSetLockScreenCalls
                    )
                    SettingToggle(
                        title = "Fingerprint Lock",
                        subtitle = "Require fingerprint whenever RAVAN opens.",
                        checked = settings.fingerprintLockEnabled,
                        onCheckedChange = onSetFingerprintLock
                    )
                    SettingToggle(
                        title = "Auto-Speak Replies",
                        subtitle = "Reads short replies aloud in voice mode.",
                        checked = settings.voiceAutoSpeak,
                        onCheckedChange = onSetVoiceAutoSpeak
                    )
                }
            }

            // Language Preference
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Language (Text & Voice)", style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RavanLanguage.entries.take(2).forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                                    selectedLabelColor = RavanCyan
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        RavanLanguage.entries.drop(2).forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { onSetLanguage(lang) },
                                label = { Text(lang.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                                    selectedLabelColor = RavanCyan
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Permissions Dashboard
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Permissions & Control", style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                    PermissionRow("Microphone", micGranted) { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    PermissionRow("Camera", camGranted) { camPermLauncher.launch(Manifest.permission.CAMERA) }
                    Text(
                        "System permissions are managed in Android Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextMuted
                    )
                    if (settings.chatPermissionsGranted.isNotBlank()) {
                        Text(
                            "Last chat consent note: ${settings.chatPermissionsGranted}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanCyan
                        )
                    }
                }
            }
            // Background Work & Screen-Off Companion Card
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, if (isBackgroundWorkRunning) RavanGreen.copy(alpha = 0.5f) else RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Background Work", style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                        Text(
                            if (isBackgroundWorkRunning) "ACTIVE" else "IDLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isBackgroundWorkRunning) RavanGreen else RavanTextMuted
                        )
                    }
                    Text(
                        if (isBackgroundWorkRunning && backgroundWorkDetail.isNotBlank()) backgroundWorkDetail
                        else "Keeps RAVAN active with the screen off/locked and while switching to Claude, ChatGPT, or Gemini, then notifies you when done. (Android cannot run apps while the phone is completely powered off.)",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                    OutlinedButton(
                        onClick = onToggleBackgroundWork,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("toggle_background_work_button")
                    ) {
                        Text(
                            if (isBackgroundWorkRunning) "Stop Background Service" else "Keep Running in Background",
                            color = if (isBackgroundWorkRunning) RavanCyan else RavanTextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = RavanTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RavanTextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = RavanBlue)
        )
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = RavanTextPrimary)
            Text(
                if (granted) "Granted" else "Not granted",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) RavanGreen else RavanTextMuted
            )
        }
        if (!granted) {
            OutlinedButton(onClick = onRequest) {
                Text("Grant", color = RavanCyan)
            }
        }
    }
}
