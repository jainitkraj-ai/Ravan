package com.example.ui.screens

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.RavanStatus
import com.example.data.RavanSettingsState
import com.example.data.TaskResponsibilityEntity
import com.example.ui.components.RavanAsyncDrawable
import com.example.ui.components.RavanTopBar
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
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onNavigate: (RavanDestination) -> Unit,
    onSendPrompt: (String, String?, String?) -> Unit,
    onOpenFloatingPanel: () -> Unit,
    onBeforeSystemPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var promptText by remember { mutableStateOf("") }
    var attachedLabel by remember { mutableStateOf<String?>(null) }
    var attachedUri by remember { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }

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

    fun submitHomePrompt() {
        if (promptText.isNotBlank() || attachedLabel != null) {
            onSendPrompt(promptText, attachedLabel, attachedUri)
            promptText = ""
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

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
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

                // Pro Analysis Lab Workbench Shortcut
                Surface(
                    color = Color(0xFF061624),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.42f)),
                    onClick = { onNavigate(RavanDestination.ANALYSIS_STUDIO) },
                    modifier = Modifier.fillMaxWidth().testTag("home_analysis_lab_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(RavanBlue.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Hub, null, tint = RavanCyan, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Analysis Lab Workbench",
                                style = MaterialTheme.typography.titleMedium,
                                color = RavanTextPrimary
                            )
                            Text(
                                text = "TF-IDF summarizer • CSV stats • JSON/Logs • Diff • Graph",
                                style = MaterialTheme.typography.bodySmall,
                                color = RavanCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Analysis Lab",
                            tint = RavanCyan,
                            modifier = Modifier.size(18.dp)
                        )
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

                Surface(
                    color = RavanSurfaceElevated,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            IconButton(
                                onClick = { showAttachMenu = true },
                                modifier = Modifier.testTag("home_attach_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AttachFile,
                                    contentDescription = "Attach photo or file",
                                    tint = RavanTextSecondary
                                )
                            }
                            DropdownMenu(
                                expanded = showAttachMenu,
                                onDismissRequest = { showAttachMenu = false },
                                modifier = Modifier.background(RavanSurfaceElevated)
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null, tint = RavanCyan) },
                                    text = { Text("Photo / Screenshot", color = RavanTextPrimary) },
                                    onClick = {
                                        showAttachMenu = false
                                        onBeforeSystemPicker()
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Rounded.Description, contentDescription = null, tint = RavanBlueSoft) },
                                    text = { Text("File / PDF / Code", color = RavanTextPrimary) },
                                    onClick = {
                                        showAttachMenu = false
                                        onBeforeSystemPicker()
                                        filePicker.launch(arrayOf("text/*", "application/json", "application/pdf", "*/*"))
                                    }
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (promptText.isEmpty()) {
                                Text(
                                    text = "Ask RAVAN...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = RavanTextMuted
                                )
                            }
                            BasicTextField(
                                value = promptText,
                                onValueChange = { promptText = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = RavanTextPrimary),
                                cursorBrush = SolidColor(RavanCyan),
                                maxLines = 2,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { submitHomePrompt() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown &&
                                            (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                                            !event.isShiftPressed
                                        ) {
                                            submitHomePrompt()
                                            true
                                        } else false
                                    }
                                    .testTag("home_prompt_input")
                            )
                        }

                        IconButton(
                            onClick = { onNavigate(RavanDestination.LIVE) },
                            modifier = Modifier.testTag("home_mic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Voice conversation",
                                tint = RavanTextSecondary
                            )
                        }

                        IconButton(
                            onClick = { onNavigate(RavanDestination.REAL_WORLD) },
                            modifier = Modifier.testTag("home_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Camera understanding",
                                tint = RavanTextSecondary
                            )
                        }

                        Spacer(modifier = Modifier.width(2.dp))

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(listOf(RavanCyan, RavanBlue))
                                )
                                .clickable { submitHomePrompt() }
                                .testTag("home_send_button"),
                            contentAlignment = Alignment.Center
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
