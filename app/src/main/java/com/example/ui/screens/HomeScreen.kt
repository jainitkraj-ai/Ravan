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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.RavanStatus
import com.example.data.RavanSettingsState
import com.example.data.TaskResponsibilityEntity
import com.example.ui.components.ComposerClipboard
import com.example.ui.components.ComposerShortcutBar
import com.example.ui.components.LiveMicBanner
import com.example.ui.components.RavanAmbientDepthBackdrop
import com.example.ui.components.RavanAsyncDrawable
import com.example.ui.components.RavanHoloCore3D
import com.example.ui.components.RavanTopBar
import com.example.ui.components.handleComposerKeyEvent
import com.example.ui.components.ravanGlassBorderBrush
import com.example.ui.components.ravanVerticalScrollbar
import com.example.ui.navigation.RavanDestination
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
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanSurfaceHigh
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import java.util.Calendar

private data class HomePromptChip(
    val label: String,
    val openTools: Boolean = false
)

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
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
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
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "orb_pulse")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.32f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    val activeTaskCount = tasks.count { it.enabled }
    val quickPrompts = remember {
        listOf(
            HomePromptChip("/Status"),
            HomePromptChip("/List"),
            HomePromptChip("/Help"),
            HomePromptChip("Build 3D diagram", openTools = true),
            HomePromptChip("Summarize my vault"),
            HomePromptChip("Generate password 16"),
            HomePromptChip("UUID")
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        // Subtle 3D perspective floor grid & volumetric corner aura
        RavanAmbientDepthBackdrop(accent = RavanCyan)
        // Subtle ambient wave backdrop faded smoothly into deep obsidian
        RavanAsyncDrawable(
            resId = R.drawable.img_home_wave_banner_1798264148078,
            contentDescription = "Header ambient waves",
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.TopCenter),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(228.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            RavanBgDeep.copy(alpha = 0.25f),
                            RavanBgDeep.copy(alpha = 0.72f),
                            RavanBgDeep
                        )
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

            // Main scrollable dashboard — centered max width for tablets/foldables
            val homeScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .ravanVerticalScrollbar(homeScroll, endPadding = 6.dp)
                        .verticalScroll(homeScroll)
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Clean Editorial Greeting
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = greeting.uppercase(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = RavanCyan
                        )
                        Text(
                            text = settings.userName,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 30.sp
                            ),
                            color = RavanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = RavanTextSecondary
                        )
                    }

                    // 2. Interactive 3D Holographic Command Core Hero
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.2.dp, ravanGlassBorderBrush(RavanCyan, alpha = glowAlpha.coerceIn(0.45f, 0.85f))),
                        onClick = onOpenFloatingPanel,
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_emblem_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFF061329),
                                            RavanSurface.copy(alpha = 0.96f),
                                            Color(0xFF0A2040)
                                        )
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFF0A274A),
                                                Color(0xFF030A16)
                                            )
                                        )
                                    )
                                    .border(
                                        width = 1.dp,
                                        brush = ravanGlassBorderBrush(RavanCyan, alpha = 0.6f),
                                        shape = RoundedCornerShape(20.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                RavanHoloCore3D(
                                    status = status,
                                    rmsLevel = rmsLevel,
                                    isOnlineMode = settings.onlineModeEnabled,
                                    interactive = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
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
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = RavanTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "\"${stringResource(R.string.quote_text)}\"",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontStyle = FontStyle.Italic
                                    ),
                                    color = RavanTextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = RavanGreenBg.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(0.6.dp, RavanGreen.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = "ARJUN ISOLATED",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.6.sp
                                            ),
                                            color = RavanGreen,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "Spin 3D core",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RavanBlueSoft,
                                        maxLines = 1
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(RavanSurfaceHigh.copy(alpha = 0.82f))
                                    .border(0.8.dp, RavanCyan.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Open floating panel",
                                    tint = RavanCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // 3. Unified Vault Snapshot Bar
                    Surface(
                        color = RavanSurface.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle.copy(alpha = 0.85f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VaultMetricCell(
                                label = "Chats",
                                value = threadCount.toString(),
                                accent = RavanCyan,
                                onClick = { onNavigate(RavanDestination.CHATS) },
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                modifier = Modifier.height(34.dp),
                                color = RavanBorderSubtle.copy(alpha = 0.6f)
                            )
                            VaultMetricCell(
                                label = "Notes",
                                value = memoryCount.toString(),
                                accent = RavanBlueSoft,
                                onClick = { onNavigate(RavanDestination.MEMORY) },
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                modifier = Modifier.height(34.dp),
                                color = RavanBorderSubtle.copy(alpha = 0.6f)
                            )
                            VaultMetricCell(
                                label = "Projects",
                                value = projectCount.toString(),
                                accent = RavanGreen,
                                onClick = { onNavigate(RavanDestination.PROJECTS) },
                                modifier = Modifier.weight(1f)
                            )
                            VerticalDivider(
                                modifier = Modifier.height(34.dp),
                                color = RavanBorderSubtle.copy(alpha = 0.6f)
                            )
                            VaultMetricCell(
                                label = if (queuedCount > 0) "Queue" else "Tasks",
                                value = if (queuedCount > 0) queuedCount.toString() else activeTaskCount.toString(),
                                accent = if (queuedCount > 0) RavanAmber else RavanTextPrimary,
                                onClick = {
                                    onNavigate(
                                        if (queuedCount > 0) RavanDestination.CHATS else RavanDestination.TASKS
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 4. Quick Access Header + 2x2 Bento Grid
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Quick Access",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = RavanTextPrimary
                            )
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onNavigate(RavanDestination.TOOLS) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "See all",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RavanCyan
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "See all tools",
                                    tint = RavanCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                QuickAccessCard(
                                    icon = Icons.Rounded.RemoveRedEye,
                                    accent = RavanCyan,
                                    title = "Live View",
                                    subtitle = "Inspect your screen",
                                    onClick = { onNavigate(RavanDestination.LIVE_VIEW) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_live_view")
                                )
                                QuickAccessCard(
                                    icon = Icons.Rounded.CameraAlt,
                                    accent = RavanBlueSoft,
                                    title = "Real World",
                                    subtitle = "Scan with camera",
                                    onClick = { onNavigate(RavanDestination.REAL_WORLD) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_real_world")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                QuickAccessCard(
                                    icon = Icons.Rounded.Folder,
                                    accent = RavanGreen,
                                    title = "My Projects",
                                    subtitle = if (pendingProposalsCount > 0) {
                                        "$pendingProposalsCount awaiting review"
                                    } else {
                                        "Plans & folders"
                                    },
                                    onClick = { onNavigate(RavanDestination.PROJECTS) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_projects")
                                )
                                QuickAccessCard(
                                    icon = Icons.Rounded.Psychology,
                                    accent = RavanAzureAccent,
                                    title = "My Memory",
                                    subtitle = "Saved notes & recall",
                                    onClick = { onNavigate(RavanDestination.MEMORY) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_memory")
                                )
                            }
                        }
                    }

                    // 5. Compact Activity Status Banner
                    Surface(
                        color = RavanSurface.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, RavanBorderSubtle.copy(alpha = 0.85f)),
                        onClick = { onNavigate(RavanDestination.TASKS) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_activity_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (activeTaskCount == 0) RavanGreenBg else RavanAmberBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (activeTaskCount == 0) Icons.Rounded.CheckCircle else Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = if (activeTaskCount == 0) RavanGreen else RavanAmber,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (activeTaskCount == 0) "All Systems Ready" else "$activeTaskCount Active Task(s)",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = RavanTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (activeTaskCount == 0) {
                                        "No pending responsibilities right now."
                                    } else {
                                        "Tap to inspect progress & activity log"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RavanTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                color = if (activeTaskCount == 0) RavanGreenBg else RavanAmberBg,
                                shape = RoundedCornerShape(50.dp),
                                border = BorderStroke(
                                    1.dp,
                                    (if (activeTaskCount == 0) RavanGreen else RavanAmber).copy(alpha = 0.4f)
                                )
                            ) {
                                Text(
                                    text = if (activeTaskCount == 0) "Ready" else "$activeTaskCount Live",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.5.sp
                                    ),
                                    color = if (activeTaskCount == 0) RavanGreen else RavanAmber,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // 6. Docked Composer Area with subtle top fade
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                RavanBgDeep.copy(alpha = 0.0f),
                                RavanBgDeep.copy(alpha = 0.94f),
                                RavanBgDeep
                            )
                        )
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (attachedLabel != null) {
                        Surface(
                            color = RavanSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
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
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = RavanTextSecondary,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            attachedLabel = null
                                            attachedUri = null
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    // Clean horizontal prompt chips (no GST)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(quickPrompts) { chip ->
                            Surface(
                                color = RavanSurface.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(50.dp),
                                border = BorderStroke(1.dp, RavanBorderSubtle.copy(alpha = 0.9f)),
                                onClick = {
                                    if (chip.openTools) {
                                        onNavigate(RavanDestination.TOOLS)
                                    } else {
                                        onSendPrompt(chip.label, null, null)
                                        onNavigate(RavanDestination.CHATS)
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RavanBlueSoft,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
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

                    // Clean floating Composer Pill
                    Surface(
                        color = RavanSurfaceElevated,
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(
                            1.dp,
                            if (showAttachMenu) RavanCyan.copy(alpha = 0.7f) else RavanBorderGlow.copy(alpha = 0.42f)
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
}

private val RavanAzureAccent = Color(0xFF7C9BFF)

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
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ravanGlassBorderBrush(accent, alpha = 0.45f)),
        shadowElevation = 6.dp,
        onClick = onClick,
        modifier = modifier.heightIn(min = 104.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            RavanSurfaceElevated.copy(alpha = 0.92f),
                            RavanSurface.copy(alpha = 0.96f),
                            Color(0xFF071429)
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.28f),
                                    accent.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .border(0.8.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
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
}

@Composable
private fun VaultMetricCell(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            ),
            color = accent,
            maxLines = 1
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
