package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.screen.LiveShareState
import com.example.screen.OfflineImageLabeler
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary

/**
 * Compact active Live Screen Share strip shown directly inside the unified Chat screen.
 * Lets users view, pinch-zoom fullscreen, rescan, or stop sharing without leaving their chat.
 */
@Composable
fun LiveScreenChatBar(
    shareState: LiveShareState,
    onScanNow: () -> Unit,
    onStopShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!shareState.isSharing) return
    var showFullscreen by remember { mutableStateOf(false) }

    Surface(
        color = Color(0xFF06212E),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, RavanCyan.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("chat_live_screen_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val bmp = shareState.latestBitmap
            if (bmp != null) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                        .clickable { showFullscreen = true }
                        .testTag("chat_live_screen_thumb")
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Live screen thumbnail — tap to zoom",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(RavanGreen)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Screen Live in this chat",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RavanCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        shareState.isOcrRunning -> "Scanning text + objects…"
                        shareState.lastOcrError != null && shareState.lastImageLabels.isEmpty() ->
                            "Scan unavailable • tap Scan"
                        else -> {
                            val tagPreview = OfflineImageLabeler.formatShortTags(shareState.lastImageLabels, maxTags = 2)
                            buildString {
                                append("Auto 2s")
                                if (shareState.lastOcrText.isNotBlank()) append(" • ${shareState.lastOcrText.length} chars")
                                if (tagPreview.isNotBlank()) append(" • $tagPreview")
                                if (shareState.lastOcrText.isBlank() && tagPreview.isBlank()) append(" • waiting…")
                            }
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (shareState.lastOcrError != null && shareState.lastImageLabels.isEmpty()) RavanRed else RavanTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onScanNow,
                modifier = Modifier.testTag("chat_live_screen_scan")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Camera,
                    contentDescription = "Scan screen now",
                    tint = RavanCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            TextButton(
                onClick = onStopShare,
                modifier = Modifier.testTag("chat_live_screen_stop")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    tint = RavanRed,
                    modifier = Modifier.size(16.dp)
                )
                Text("Stop", color = RavanRed, style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    if (showFullscreen) {
        val bmp = shareState.latestBitmap
        if (bmp != null) {
            var zoomScale by remember { mutableFloatStateOf(1f) }
            var panOffset by remember { mutableStateOf(Offset.Zero) }
            Dialog(
                onDismissRequest = { showFullscreen = false },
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
                        contentDescription = "Fullscreen live shared screen",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                    zoomScale = nextScale
                                    panOffset = if (nextScale > 1f) panOffset + pan else Offset.Zero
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
                            color = RavanTextPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    IconButton(
                        onClick = { showFullscreen = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f))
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
}
