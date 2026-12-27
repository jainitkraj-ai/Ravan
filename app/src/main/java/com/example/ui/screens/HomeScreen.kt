package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.RavanStatus
import com.example.data.RavanSettingsState
import com.example.data.TaskResponsibilityEntity
import com.example.ui.components.ComposerClipboard
import com.example.ui.components.ComposerShortcutBar
import com.example.ui.components.LiveMicBanner
import com.example.ui.components.RavanAsyncDrawable
import com.example.ui.components.RavanTopBar
import com.example.ui.components.handleComposerKeyEvent
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.theme.RavanRed
import com.example.ui.navigation.RavanDestination
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanGreenBg
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import java.util.Calendar

@Composable
fun HomeScreen(
    settings: RavanSettingsState,
    status: RavanStatus,
    tasks: List<TaskResponsibilityEntity>,
    pendingProposalsCount: Int,
    threadCount: Int = 0,
    memoryCount: Int = 0,
    projectCount: Int = 0,
    queuedCount: Int = 0,
    isListening: Boolean = false,
    isSpeaking: Boolean = false,
    rmsLevel: Float = 0f,
    partialTranscript: String = "",
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onNavigate: (RavanDestination) -> Unit,
    onSendPrompt: (String, String?, String?) -> Unit,
    onDictate: ((String) -> Unit, (String) -> Unit) -> Unit = { _, _ -> },
    onStopAll: () -> Unit = {},
    onOpenFloatingPanel: () -> Unit,
    onBeforeSystemPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var promptValue by remember { mutableStateOf(TextFieldValue("")) }
    var attachedLabel by remember { mutableStateOf<String?>(null) }
    var attachedUri by remember { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var micErrorText by remember { mutableStateOf<String?>(null) }
    var shortcutFeedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(shortcutFeedback) {
        if (shortcutFeedback != null) {
            kotlinx.coroutines.delay(1800L)
            shortcutFeedback = null
        }
    }

    fun startHomeMic() {
        micErrorText = null
        onDictate(
            { spoken ->
                micErrorText = null
                val clean = spoken.trim()
                if (clean.isNotEmpty()) {
                    val cur = promptValue.text
                    val next = if (cur.isBlank()) clean else "$cur $clean"
                    promptValue = TextFieldValue(next, TextRange(next.length))
                }
            },
            { err -> micErrorText = err }
        )
    }

    val homeMicPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startHomeMic()
        else micErrorText = "Microphone permission is needed for voice."
    }

    fun resolveName(uri: android.net.Uri, fallback: String): String =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: fallback

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            attachedUri = uri.toString()
            attachedLabel = resolveName(uri, "Selected Image")
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            attachedUri = uri.toString()
            attachedLabel = resolveName(uri, "Selected File")
        }
    }

    fun copyToClipboard(text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("RAVAN", text))
    }

    fun insertAtCursor(snippet: String) {
        val text = promptValue.text
        val start = promptValue.selection.min.coerceIn(0, text.length)
        val end = promptValue.selection.max.coerceIn(start, text.length)
        val updated = text.replaceRange(start, end, snippet)
        val cursor = (start + snippet.length).coerceIn(0, updated.length)
        promptValue = TextFieldValue(updated, TextRange(cursor))
    }

    fun pasteFromClipboard() {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (pasted.isNotEmpty()) insertAtCursor(pasted)
    }

    fun copySelectedOrDraft() {
        val text = promptValue.text
        if (text.isEmpty()) return
        val start = promptValue.selection.min.coerceIn(0, text.length)
        val end = promptValue.selection.max.coerceIn(start, text.length)
        copyToClipboard(if (end > start) text.substring(start, end) else text)
    }

    fun cutSelectedOrDraft() {
        val text = promptValue.text
        if (text.isEmpty()) return
        val start = promptValue.selection.min.coerceIn(0, text.length)
        val end = promptValue.selection.max.coerceIn(start, text.length)
        if (end > start) {
            copyToClipboard(text.substring(start, end))
            promptValue = TextFieldValue(text.removeRange(start, end), TextRange(start))
        } else {
            copyToClipboard(text)
            promptValue = TextFieldValue("")
        }
    }

    fun submitHomePrompt() {
        if (promptValue.text.isNotBlank() || attachedLabel != null) {
            onSendPrompt(promptValue.text, attachedLabel, attachedUri)
            promptValue = TextFieldValue("")
            attachedLabel = null
            attachedUri = null
            onNavigate(RavanDestination.CHATS)
        } else {
            onNavigate(RavanDestination.CHATS)
        }
    }

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good Morning,"
            hour < 17 -> "Good Afternoon,"
            else -> "Good Evening,"
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "orb_pulse")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    val activeTaskCount = tasks.count { it.enabled }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        // Sweeping dark-blue wave backdrop at top matching PDF page 16
        RavanAsyncDrawable(
            resId = R.drawable.img_home_wave_banner_1798264148078,
            contentDescription = "Header ambient waves",
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .align(Alignment.TopCenter),
            contentScale = ContentScale.Crop
        )
        // Smooth vertical fade into obsidian background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(275.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, RavanBgDeep.copy(alpha = 0.65f), RavanBgDeep)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            RavanTopBar(
                showMenu = showMenuButton,
                onMenuClick = onMenuClick,
                onSearchClick = onSearchClick,
                status = status
            )

            val homeScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .ravanVerticalScrollbar(homeScroll)
                    .verticalScroll(homeScroll)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Greeting
                Column(modifier = Modifier.padding(top = 4.dp)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.headlineMedium,
                        color = RavanTextPrimary
                    )
                    Text(
                        text = settings.userName,
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 38.sp),
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.bodyLarge,
                        color = RavanTextSecondary
                    )
                }

                // Glowing Center Emblem Card (PDF page 16 & 17)
                Surface(
                    color = Color(0xFF040B18),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = RavanBorderGlow.copy(alpha = glowAlpha)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFloatingPanel() }
                        .testTag("home_emblem_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RavanAsyncDrawable(
                            resId = R.drawable.img_ravan_logo_1798264145473,
                            contentDescription = "RAVAN glowing emblem",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (settings.onlineModeEnabled) RavanBlueSoft else RavanGreen
                                    )
                            )
                            Text(
                                text = "${if (settings.onlineModeEnabled) "Online" else "Offline"} • ${status.label}",
                                style = MaterialTheme.typography.labelLarge,
                                color = RavanTextPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = RavanSurface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "\"${stringResource(R.string.quote_text)}\"",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = RavanTextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "— RAVAN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RavanTextSecondary
                                )
                            }
                        }
                    }
                }

                // Live Vault Pulse Strip (real-time encrypted local counts)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VaultPulsePill("Chats", threadCount.toString(), RavanCyan, { onNavigate(RavanDestination.CHATS) }, Modifier.weight(1f))
                    VaultPulsePill("Notes", memoryCount.toString(), RavanBlueSoft, { onNavigate(RavanDestination.MEMORY) }, Modifier.weight(1f))
                    VaultPulsePill("Projects", projectCount.toString(), RavanGreen, { onNavigate(RavanDestination.PROJECTS) }, Modifier.weight(1f))
                    if (queuedCount > 0) {
                        VaultPulsePill("Queue", queuedCount.toString(), RavanCyan, { onNavigate(RavanDestination.CHATS) }, Modifier.weight(1f))
                    } else {
                        VaultPulsePill("Network", "0", RavanGreen, { onNavigate(RavanDestination.LOCAL_MODELS) }, Modifier.weight(1f))
                    }
                }

                // Quick Access Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Quick Access",
                        style = MaterialTheme.typography.titleLarge,
                        color = RavanTextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onNavigate(RavanDestination.TOOLS) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelLarge,
                            color = RavanBlueSoft
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = RavanBlueSoft,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // 2x2 Quick Access Grid (PDF page 16 exact 4 tiles!)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickAccessCard(
                            icon = Icons.Rounded.RemoveRedEye,
                            title = "Live View",
                            subtitle = "See your screen",
                            onClick = { onNavigate(RavanDestination.LIVE_VIEW) },
                            modifier = Modifier.weight(1f).testTag("quick_live_view")
                        )
                        QuickAccessCard(
                            icon = Icons.Rounded.CameraAlt,
                            title = "Real World",
                            subtitle = "Understand more",
                            onClick = { onNavigate(RavanDestination.REAL_WORLD) },
                            modifier = Modifier.weight(1f).testTag("quick_real_world")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickAccessCard(
                            icon = Icons.Rounded.Folder,
                            title = "My Projects",
                            subtitle = if (pendingProposalsCount > 0) "$pendingProposalsCount awaiting review" else "Continue your work",
                            onClick = { onNavigate(RavanDestination.PROJECTS) },
                            modifier = Modifier.weight(1f).testTag("quick_projects")
                        )
                        QuickAccessCard(
                            icon = Icons.Rounded.Psychology,
                            title = "My Memory",
                            subtitle = "Recall & learn",
                            onClick = { onNavigate(RavanDestination.MEMORY) },
                            modifier = Modifier.weight(1f).testTag("quick_memory")
                        )
                    }
                }

                // Your Activity Card (PDF page 16!)
                Surface(
                    color = RavanSurface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    onClick = { onNavigate(RavanDestination.TASKS) },
                    modifier = Modifier.fillMaxWidth().testTag("home_activity_card")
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = RavanBlueSoft,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Your Activity",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RavanTextPrimary
                                )
                            }
                            Surface(
                                color = RavanGreenBg,
                                shape = RoundedCornerShape(50.dp),
                                border = BorderStroke(1.dp, RavanGreen.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(RavanGreen)
                                    )
                                    Text(
                                        text = if (activeTaskCount == 0) "All Systems Ready" else "$activeTaskCount Monitoring",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = RavanGreen
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = RavanGreen,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = if (activeTaskCount == 0) "No pending tasks" else "$activeTaskCount active responsibility(ies)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RavanTextPrimary
                                )
                                Text(
                                    text = if (activeTaskCount == 0) "You're all caught up!" else "Tap to review stages & activity log",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }

            // Bottom Composer Bar + Privacy Micro-footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RavanBgDeep.copy(alpha = 0.96f))
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (attachedLabel != null) {
                    Surface(
                        color = RavanSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Attached: $attachedLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Remove",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanTextSecondary,
                                modifier = Modifier
                                    .clickable {
                                        attachedLabel = null
                                        attachedUri = null
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Smart Offline Prompt Chips
                val quickPrompts = remember {
                    listOf(
                        "Summarize my vault",
                        "18% gst on 4500",
                        "Generate password 16",
                        "UUID",
                        "Status"
                    )
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(quickPrompts) { chipText ->
                        Surface(
                            color = RavanSurface.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(50.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            onClick = {
                                onSendPrompt(chipText, null, null)
                                onNavigate(RavanDestination.CHATS)
                            }
                        ) {
                            Text(
                                text = chipText,
                                style = MaterialTheme.typography.labelMedium,
                                color = RavanCyan,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                val menuScrollState = rememberScrollState()
                LiveMicBanner(
                    isListening = isListening,
                    isSpeaking = isSpeaking,
                    rmsLevel = rmsLevel,
                    partialTranscript = partialTranscript,
                    errorText = micErrorText,
                    onStop = {
                        micErrorText = null
                        onStopAll()
                    }
                )
                AnimatedVisibility(
                    visible = showAttachMenu,
                    enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
                ) {
                    Surface(
                        color = RavanSurfaceElevated,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.45f)),
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_action_sheet")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .ravanVerticalScrollbar(menuScrollState)
                                .verticalScroll(menuScrollState)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.CameraAlt,
                                iconTint = RavanCyan,
                                title = "Camera",
                                subtitle = "Capture & inspect live",
                                onClick = {
                                    showAttachMenu = false
                                    onNavigate(RavanDestination.REAL_WORLD)
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.Image,
                                iconTint = RavanCyan,
                                title = "Add photos & screenshots",
                                subtitle = "Pick from gallery",
                                onClick = {
                                    showAttachMenu = false
                                    onBeforeSystemPicker()
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.Description,
                                iconTint = RavanBlueSoft,
                                title = "Files, PDF & code",
                                subtitle = "Attach local document",
                                onClick = {
                                    showAttachMenu = false
                                    onBeforeSystemPicker()
                                    filePicker.launch(arrayOf("text/*", "application/json", "application/pdf", "*/*"))
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.Analytics,
                                iconTint = RavanCyan,
                                title = "Analyze anything",
                                subtitle = "Text, JSON, CSV, logs, vault",
                                onClick = {
                                    showAttachMenu = false
                                    val prefix = if (promptValue.text.isBlank()) "Analyze " else "Analyze:\n${promptValue.text}"
                                    promptValue = TextFieldValue(prefix, TextRange(prefix.length))
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.Psychology,
                                iconTint = RavanBlueSoft,
                                title = "Projects & GSD plan",
                                subtitle = "Open 5-step planning",
                                onClick = {
                                    showAttachMenu = false
                                    onNavigate(RavanDestination.PROJECTS)
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.ViewInAr,
                                iconTint = RavanBlueSoft,
                                title = "3D diagram studio",
                                subtitle = "Vault graph & custom flow",
                                onClick = {
                                    showAttachMenu = false
                                    onNavigate(RavanDestination.TOOLS)
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.RemoveRedEye,
                                iconTint = RavanCyan,
                                title = "Live view",
                                subtitle = "Screen & OCR helper",
                                onClick = {
                                    showAttachMenu = false
                                    onNavigate(RavanDestination.LIVE_VIEW)
                                }
                            )
                            HorizontalDivider(
                                color = RavanBorderSubtle.copy(alpha = 0.55f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.ContentPaste,
                                iconTint = RavanTextSecondary,
                                title = "Paste clipboard",
                                subtitle = "Ctrl + V",
                                onClick = {
                                    showAttachMenu = false
                                    pasteFromClipboard()
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.Rounded.ContentCopy,
                                iconTint = RavanTextSecondary,
                                title = "Copy draft",
                                subtitle = "Ctrl + C",
                                onClick = {
                                    showAttachMenu = false
                                    copySelectedOrDraft()
                                }
                            )
                            HomeComposerMenuItem(
                                icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                                iconTint = RavanTextSecondary,
                                title = "New line",
                                subtitle = "Shift + Enter",
                                onClick = {
                                    showAttachMenu = false
                                    insertAtCursor("\n")
                                }
                            )
                        }
                    }
                }

                Surface(
                    color = RavanSurfaceElevated,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(
                        1.dp,
                        if (showAttachMenu) RavanCyan.copy(alpha = 0.7f) else RavanBorderGlow.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { showAttachMenu = !showAttachMenu },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (showAttachMenu) RavanBlue.copy(alpha = 0.22f) else Color.Transparent)
                                .testTag("home_attach_button")
                        ) {
                            Icon(
                                imageVector = if (showAttachMenu) Icons.Rounded.Close else Icons.Rounded.Add,
                                contentDescription = if (showAttachMenu) "Close share menu" else "Share photo, file, camera, or tool",
                                tint = if (showAttachMenu) RavanCyan else RavanTextPrimary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (promptValue.text.isEmpty()) {
                                Text(
                                    text = "Ask RAVAN…",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = RavanTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = promptValue,
                                onValueChange = { promptValue = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = RavanTextPrimary),
                                cursorBrush = SolidColor(RavanCyan),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onPreviewKeyEvent { event ->
                                        handleComposerKeyEvent(
                                            event = event,
                                            context = context,
                                            current = promptValue,
                                            onValueChange = { promptValue = it },
                                            onSend = { submitHomePrompt() },
                                            onFeedback = { shortcutFeedback = it }
                                        )
                                    }
                                    .testTag("home_prompt_input")
                            )
                        }

                        if (isListening || isSpeaking) {
                            IconButton(
                                onClick = {
                                    micErrorText = null
                                    onStopAll()
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(RavanRed.copy(alpha = 0.2f))
                                    .testTag("home_stop_mic_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop voice",
                                    tint = RavanRed
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) startHomeMic()
                                    else {
                                        onBeforeSystemPicker()
                                        homeMicPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                modifier = Modifier.testTag("home_mic_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = "Use microphone",
                                    tint = RavanTextPrimary
                                )
                            }
                        }

                        IconButton(
                            onClick = { submitHomePrompt() },
                            modifier = Modifier
                                .padding(end = 2.dp)
                                .clip(CircleShape)
                                .background(RavanBlue)
                                .testTag("home_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send to RAVAN",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                ComposerShortcutBar(
                    hasText = promptValue.text.isNotEmpty(),
                    feedback = shortcutFeedback,
                    onPaste = {
                        val (next, msg) = ComposerClipboard.paste(context, promptValue)
                        promptValue = next
                        shortcutFeedback = msg
                    },
                    onCopy = { shortcutFeedback = ComposerClipboard.copy(context, promptValue) },
                    onCut = {
                        val (next, msg) = ComposerClipboard.cut(context, promptValue)
                        promptValue = next
                        shortcutFeedback = msg
                    },
                    onSelectAll = {
                        val (next, msg) = ComposerClipboard.selectAll(promptValue)
                        promptValue = next
                        shortcutFeedback = msg
                    },
                    onNewLine = {
                        promptValue = ComposerClipboard.insertAtCursor(promptValue, "\n")
                        shortcutFeedback = "New line"
                    },
                    tagPrefix = "home"
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = RavanBlueSoft,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = stringResource(R.string.privacy_footer),
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.4.sp,
                            fontSize = 10.5.sp
                        ),
                        color = RavanTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeComposerMenuItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("home_menu_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}")
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = RavanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = RavanTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickAccessCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RavanSurface.copy(alpha = 0.9f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        onClick = onClick,
        modifier = modifier.height(106.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = RavanBlueSoft,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = RavanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = RavanTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VaultPulsePill(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RavanSurface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        onClick = onClick,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = RavanTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
