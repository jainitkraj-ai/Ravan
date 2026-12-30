package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.media.projection.MediaProjectionManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.RavanStatus
import com.example.data.ChatThreadEntity
import com.example.data.ProjectEntity
import com.example.data.SavedWorkflowEntity
import com.example.screen.OfflineImageLabeler
import com.example.screen.RavanScreenShareService
import com.example.screen.ScreenShareStateHolder
import com.example.ui.components.FirebaseRequiredNoticeBanner
import com.example.ui.components.RavanTopBar
import com.example.ui.components.ShareToChatDialog
import com.example.ui.components.ravanVerticalScrollbar
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import com.example.ui.viewmodel.LiveScreenSession
import kotlinx.coroutines.delay

@Composable
fun LiveViewScreen(
    status: RavanStatus,
    session: LiveScreenSession,
    workflows: List<SavedWorkflowEntity>,
    showMenuButton: Boolean,
    onMenuClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSelectSource: (String, String?, String?) -> Unit,
    onSetExtractedText: (String) -> Unit,
    onSetModes: (watchOnly: Boolean, formAssist: Boolean) -> Unit,
    onAskScreen: (String) -> Unit,
    onAddStep: (String) -> Unit,
    onSaveWorkflow: (String) -> Unit,
    onDeleteWorkflow: (Long) -> Unit,
    threads: List<ChatThreadEntity> = emptyList(),
    projects: List<ProjectEntity> = emptyList(),
    activeThreadId: Long? = null,
    pinnedThreadIds: Set<Long> = emptySet(),
    onSelectTargetChat: (targetThreadId: Long?, projectId: Long?) -> Unit = { _, _ -> },
    onOpenSelectedChat: () -> Unit = {},
    onBeforeSystemPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shareState by ScreenShareStateHolder.state.collectAsStateWithLifecycle()
    var question by remember { mutableStateOf("") }
    var newStep by remember { mutableStateOf("") }
    var workflowName by remember { mutableStateOf("") }
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var showTargetChatPicker by remember { mutableStateOf(false) }
    var showFullscreenPreview by remember { mutableStateOf(false) }
    var lastSyncedOcrTs by remember { mutableLongStateOf(0L) }

    val activeThread = remember(threads, activeThreadId) {
        activeThreadId?.let { id -> threads.firstOrNull { it.id == id } }
    }
    val activeFolderName = remember(activeThread, projects) {
        activeThread?.projectId?.let { pid -> projects.firstOrNull { it.id == pid }?.name }
    }

    LaunchedEffect(shareState.isSharing, shareState.startedAtMs) {
        while (shareState.isSharing && shareState.startedAtMs > 0L) {
            elapsedSeconds = ((System.currentTimeMillis() - shareState.startedAtMs) / 1000L).coerceAtLeast(0L)
            delay(1000)
        }
        elapsedSeconds = 0L
        if (!shareState.isSharing) showFullscreenPreview = false
    }

    // Automatically push each new offline OCR + ML Kit visual label scan (passwords/OTPs masked) into the analyzer box.
    LaunchedEffect(
        shareState.isSharing,
        shareState.lastOcrTimestampMs,
        shareState.lastOcrText,
        shareState.lastImageLabels
    ) {
        val combined = shareState.combinedScreenContext()
        if (shareState.isSharing &&
            shareState.lastOcrTimestampMs > lastSyncedOcrTs &&
            combined.isNotBlank()
        ) {
            lastSyncedOcrTs = shareState.lastOcrTimestampMs
            onSetExtractedText(combined)
        }
    }

    // Real MediaProjection screen capture approval flow (Master Rule D: asks each time!)
    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            RavanScreenShareService.start(context, result.resultCode, data)
        } else {
            ScreenShareStateHolder.markStopped("Screen share permission cancelled.")
        }
    }

    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSelectSource(uri.lastPathSegment ?: "Picked Screenshot", uri.toString(), "image/*")
    }
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val mime = context.contentResolver.getType(uri)
            onSelectSource(uri.lastPathSegment ?: "Selected Document", uri.toString(), mime)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RavanBgDeep)
    ) {
        RavanTopBar(
            title = "Live View",
            showMenu = showMenuButton,
            onMenuClick = onMenuClick,
            onSearchClick = onSearchClick,
            status = if (shareState.isSharing) RavanStatus.SEEING_SCREEN else status
        )

        val liveViewScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding()
                .imePadding()
                .ravanVerticalScrollbar(liveViewScroll)
                .verticalScroll(liveViewScroll)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Screen Share Control Card
            Surface(
                color = if (shareState.isSharing) Color(0xFF06212E) else RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.dp,
                    if (shareState.isSharing) RavanCyan else RavanBorderGlow.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (shareState.isSharing) RavanGreen else RavanTextMuted)
                            )
                            Text(
                                text = if (shareState.isSharing) "Live Screen Share Active" else "Live Screen Share",
                                style = MaterialTheme.typography.titleMedium,
                                color = RavanTextPrimary
                            )
                        }
                        if (shareState.isSharing) {
                            Surface(
                                color = RavanGreenBg,
                                shape = RoundedCornerShape(50.dp)
                            ) {
                                Text(
                                    text = "${elapsedSeconds / 60}:${(elapsedSeconds % 60).toString().padStart(2, '0')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RavanGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = shareState.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = shareState.autoCaptureEnabled,
                            onClick = { ScreenShareStateHolder.setAutoCaptureEnabled(!shareState.autoCaptureEnabled) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (shareState.autoCaptureEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(if (shareState.autoCaptureEnabled) "Auto 2s: ON" else "Auto 2s: Paused") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RavanBlue.copy(alpha = 0.25f),
                                selectedLabelColor = RavanCyan,
                                selectedLeadingIconColor = RavanCyan
                            ),
                            modifier = Modifier.testTag("live_view_auto_toggle")
                        )
                        if (shareState.isSharing) {
                            Text(
                                text = when {
                                    shareState.isOcrRunning -> "Scanning…"
                                    shareState.lastOcrError != null && shareState.lastImageLabels.isEmpty() -> "Scan unavailable"
                                    shareState.lastOcrTimestampMs > 0L -> buildString {
                                        append("Synced (${shareState.lastOcrText.length} chars")
                                        if (shareState.lastImageLabels.isNotEmpty()) {
                                            append(", ${shareState.lastImageLabels.size} tags")
                                        }
                                        append(")")
                                    }
                                    else -> "Waiting for frame…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    shareState.lastOcrError != null && shareState.lastImageLabels.isEmpty() -> RavanRed
                                    shareState.isOcrRunning -> RavanCyan
                                    else -> RavanGreen
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (shareState.isSharing && shareState.lastImageLabels.isNotEmpty()) {
                        Surface(
                            color = RavanBlueSoft.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_view_mlkit_labels")
                        ) {
                            Text(
                                text = "ML Kit Visual: ${OfflineImageLabeler.formatLabelsForDisplay(shareState.lastImageLabels)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!shareState.isSharing) {
                            Button(
                                onClick = {
                                    onBeforeSystemPicker()
                                    val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                    projectionLauncher.launch(mgr.createScreenCaptureIntent())
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("start_screen_share_button")
                            ) {
                                Icon(Icons.Rounded.ScreenShare, null, modifier = Modifier.size(18.dp), tint = Color.White)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Share Live Screen", color = Color.White)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { ScreenShareStateHolder.requestSnapshotCapture() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Camera, null, modifier = Modifier.size(16.dp), tint = RavanCyan)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Scan Now", color = RavanCyan)
                            }
                            Button(
                                onClick = { RavanScreenShareService.stop(context) },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.StopScreenShare, null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Stop Share", color = Color.White)
                            }
                        }
                    }

                    shareState.latestBitmap?.let { bmp ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black)
                                .clickable { showFullscreenPreview = true }
                                .testTag("live_view_expand_preview")
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Live screen preview — tap to expand fullscreen",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fullscreen,
                                        contentDescription = "Expand fullscreen",
                                        tint = RavanCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Tap to expand",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showFullscreenPreview) {
                val bmp = shareState.latestBitmap
                if (bmp != null) {
                    var zoomScale by remember { mutableFloatStateOf(1f) }
                    var panOffset by remember { mutableStateOf(Offset.Zero) }
                    Dialog(
                        onDismissRequest = { showFullscreenPreview = false },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Fullscreen live screen share",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                            zoomScale = nextScale
                                            panOffset = if (nextScale > 1f) {
                                                panOffset + pan
                                            } else {
                                                Offset.Zero
                                            }
                                        }
                                    }
                                    .graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = panOffset.x,
                                        translationY = panOffset.y
                                    )
                            )
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = if (shareState.autoCaptureEnabled) "Live Auto 2s • Pinch to zoom" else "Paused • Pinch to zoom",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RavanCyan,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            IconButton(
                                onClick = { showFullscreenPreview = false },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .testTag("live_view_fullscreen_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close fullscreen preview",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Selected target chat indicator (screen-share commands & replies are saved here)
            Surface(
                color = RavanSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (activeFolderName != null) Icons.Rounded.Folder else Icons.Rounded.ChatBubbleOutline,
                        contentDescription = "Target chat",
                        tint = RavanCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sending commands to",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextMuted
                        )
                        Text(
                            text = activeThread?.title ?: "New general chat (auto-created)",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeFolderName != null) {
                            Text(
                                text = "Folder: $activeFolderName",
                                style = MaterialTheme.typography.labelSmall,
                                color = RavanCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    TextButton(
                        onClick = { showTargetChatPicker = true },
                        modifier = Modifier.testTag("live_view_change_chat_button")
                    ) {
                        Text("Change", color = RavanCyan)
                    }
                    if (activeThread != null) {
                        TextButton(
                            onClick = onOpenSelectedChat,
                            modifier = Modifier.testTag("live_view_open_chat_button")
                        ) {
                            Text("Open", color = RavanBlueSoft)
                        }
                    }
                }
            }

            // Separated Permissions Rule
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Security, null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "View & control permissions stay separate. Stops automatically when your screen turns off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                }
            }

            // Mode Chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !session.watchOnly && !session.formAssistMode,
                    onClick = { onSetModes(false, false) },
                    label = { Text("Explain") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RavanBlue.copy(alpha = 0.25f),
                        selectedLabelColor = RavanCyan
                    )
                )
                FilterChip(
                    selected = session.watchOnly,
                    onClick = { onSetModes(true, false) },
                    label = { Text("Watch Only") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RavanBlue.copy(alpha = 0.25f),
                        selectedLabelColor = RavanCyan
                    )
                )
                FilterChip(
                    selected = session.formAssistMode,
                    onClick = { onSetModes(false, true) },
                    label = { Text("Form Assist") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RavanBlue.copy(alpha = 0.25f),
                        selectedLabelColor = RavanCyan
                    )
                )
            }

            // Zero-permission Pick Screenshot or Document (SAF)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onBeforeSystemPicker()
                        screenshotPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp), tint = RavanCyan)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Screenshot", color = RavanTextPrimary)
                }
                OutlinedButton(
                    onClick = {
                        onBeforeSystemPicker()
                        docPicker.launch(arrayOf("text/plain", "text/markdown", "application/json", "application/pdf"))
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(16.dp), tint = RavanBlueSoft)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("File / PDF", color = RavanTextPrimary)
                }
            }

            if (session.sourceLabel.isNotBlank()) {
                Surface(
                    color = RavanSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Active source: ${session.sourceLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            color = RavanCyan
                        )
                        if (session.sourceUri != null && !session.sourceLabel.endsWith(".pdf", true) && !session.sourceLabel.endsWith(".txt", true)) {
                            AsyncImage(
                                model = Uri.parse(session.sourceUri),
                                contentDescription = "Selected screen capture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }
            }

            // Shared / Pasted Text Analyzer Box (auto-filled when sharing from another app!)
            OutlinedTextField(
                value = session.extractedText,
                onValueChange = onSetExtractedText,
                label = { Text("Visible or shared text") },
                minLines = 3,
                maxLines = 7,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RavanBlue,
                    unfocusedBorderColor = RavanBorderSubtle,
                    focusedTextColor = RavanTextPrimary,
                    unfocusedTextColor = RavanTextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = {
                    Text(
                        when {
                            session.watchOnly -> "Note what you're showing RAVAN…"
                            session.formAssistMode -> "Which form fields need help?"
                            else -> "Ask about this screen, link, or document…"
                        }
                    )
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RavanBlue,
                    unfocusedBorderColor = RavanBorderSubtle,
                    focusedTextColor = RavanTextPrimary,
                    unfocusedTextColor = RavanTextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onAskScreen(question.ifBlank { "Explain this screen clearly." }) },
                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (session.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text(
                        text = when {
                            session.watchOnly -> "Observe"
                            session.formAssistMode -> "Scan Form Fields"
                            else -> "Analyze"
                        },
                        color = Color.White
                    )
                }
            }

            if (session.reply != null) {
                Surface(
                    color = RavanSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, RavanBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = session.reply.sourceRef ?: "Live View",
                                style = MaterialTheme.typography.labelLarge,
                                color = RavanCyan,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = onOpenSelectedChat,
                                modifier = Modifier.testTag("live_view_reply_open_chat_button")
                            ) {
                                Text("View in Chat", color = RavanBlueSoft)
                            }
                        }
                        Text(session.reply.text, style = MaterialTheme.typography.bodyMedium, color = RavanTextPrimary)
                    }
                }
            }

            // Watch-Only Named Steps Recorder
            Surface(
                color = RavanSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Remember These Steps (Workflows)", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                    Text(
                        "Passwords and OTPs are automatically stripped before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newStep,
                            onValueChange = { newStep = it },
                            placeholder = { Text("Add step…", color = RavanTextMuted) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (newStep.isNotBlank()) {
                                    onAddStep(newStep)
                                    newStep = ""
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add step", tint = RavanCyan)
                        }
                    }

                    if (session.recordedSteps.isNotEmpty()) {
                        session.recordedSteps.forEachIndexed { idx, step ->
                            Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall, color = RavanTextPrimary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = workflowName,
                                onValueChange = { workflowName = it },
                                placeholder = { Text("Workflow name", color = RavanTextMuted) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    onSaveWorkflow(workflowName.ifBlank { "Saved Workflow" })
                                    workflowName = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RavanBlue)
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Save", color = Color.White)
                            }
                        }
                    }

                    workflows.forEach { wf ->
                        Surface(
                            color = RavanSurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(wf.name, style = MaterialTheme.typography.labelLarge, color = RavanCyan)
                                    Text(wf.stepsJoined, style = MaterialTheme.typography.bodySmall, color = RavanTextSecondary)
                                }
                                IconButton(onClick = { onDeleteWorkflow(wf.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete workflow", tint = RavanTextMuted)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showTargetChatPicker) {
        ShareToChatDialog(
            pendingShare = null,
            threads = threads,
            projects = projects,
            activeThreadId = activeThreadId,
            pinnedThreadIds = pinnedThreadIds,
            onSelectDestination = { targetThreadId, projectId, _ ->
                showTargetChatPicker = false
                onSelectTargetChat(targetThreadId, projectId)
            },
            onDismiss = { showTargetChatPicker = false }
        )
    }
}
