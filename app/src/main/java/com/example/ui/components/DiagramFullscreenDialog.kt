package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.LabelOff
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.Diagram3DRenderer
import com.example.core.DiagramEdge3D
import com.example.core.DiagramNode3D
import com.example.core.DiagramViewMode
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary

/**
 * Full-screen interactive 3D viewer with pinch-to-zoom, 360° drag orbit,
 * camera angle presets, roof/layers cutaway toggle, label toggle, and PNG/JSON download.
 */
@Composable
fun DiagramFullscreenDialog(
    title: String,
    nodes: List<DiagramNode3D>,
    edges: List<DiagramEdge3D>,
    yaw: Float,
    pitch: Float,
    zoom: Float,
    autoSpin: Boolean,
    showLayers: Boolean,
    showLabels: Boolean,
    viewMode: DiagramViewMode = DiagramViewMode.EXTERIOR,
    isArchitectural: Boolean,
    selectedNodeId: Int?,
    onOrbitAndZoom: (newYaw: Float, newPitch: Float, newZoom: Float) -> Unit,
    onToggleSpin: () -> Unit,
    onSelectViewMode: (DiagramViewMode) -> Unit = {},
    onToggleLayers: () -> Unit,
    onToggleLabels: () -> Unit,
    onResetCamera: () -> Unit,
    onDownloadPng: () -> Unit,
    onDownloadJson: () -> Unit,
    onDismiss: () -> Unit
) {
    var showExportMenu by remember { mutableStateOf(false) }
    val curYaw by rememberUpdatedState(yaw)
    val curPitch by rememberUpdatedState(pitch)
    val curZoom by rememberUpdatedState(zoom)
    val curOnOrbitAndZoom by rememberUpdatedState(onOrbitAndZoom)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(RavanBgDeep)
                .testTag("diagram_fullscreen_dialog")
        ) {
            // Full-bleed interactive 3D canvas with pinch-to-zoom & drag-to-orbit
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val nextZoom = (curZoom * gestureZoom).coerceIn(0.45f, 2.4f)
                            val nextYaw = curYaw + pan.x * 0.0085f
                            val nextPitch = (curPitch + pan.y * 0.0075f).coerceIn(-1.15f, 1.35f)
                            curOnOrbitAndZoom(nextYaw, nextPitch, nextZoom)
                        }
                    }
                    .testTag("diagram_fullscreen_canvas")
            ) {
                Diagram3DRenderer.drawScene(
                    canvas = drawContext.canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    title = title,
                    nodes = nodes,
                    edges = edges,
                    yaw = yaw,
                    pitch = pitch,
                    zoom = zoom,
                    showLayers = showLayers,
                    showLabels = showLabels,
                    selectedNodeId = selectedNodeId,
                    isExport = false,
                    viewMode = viewMode
                )
            }

            // Top floating HUD
            Surface(
                color = RavanSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title.ifBlank { "3D Diagram" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RavanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${nodes.size} parts • ${edges.size} links • Drag & pinch to zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showExportMenu = true },
                            modifier = Modifier.testTag("diagram_fullscreen_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download diagram",
                                tint = RavanCyan
                            )
                        }
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false },
                            modifier = Modifier.background(RavanSurface)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Download PNG Image", color = RavanTextPrimary) },
                                onClick = {
                                    showExportMenu = false
                                    onDownloadPng()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Download 3D Data (.json)", color = RavanTextPrimary) },
                                onClick = {
                                    showExportMenu = false
                                    onDownloadJson()
                                }
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("diagram_fullscreen_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Exit full screen",
                            tint = RavanTextPrimary
                        )
                    }
                }
            }

            // Bottom floating HUD (Camera angles, Layers/Roof, Labels, Zoom, Orbit)
            Surface(
                color = RavanSurface.copy(alpha = 0.90f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, RavanBorderSubtle),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 4-mode outer/inner view switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiagramViewMode.entries.forEach { mode ->
                            val active = viewMode == mode
                            Surface(
                                color = if (active) RavanCyan.copy(alpha = 0.22f) else RavanBgDeep,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (active) RavanCyan else RavanBorderSubtle
                                ),
                                onClick = { onSelectViewMode(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("diagram_fs_mode_${mode.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) RavanCyan else RavanTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val presetScroll = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(presetScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val presets = listOf(
                            Triple("Iso", 0.64f, 0.36f),
                            Triple("Front", 0f, 0.10f),
                            Triple("Top", 0f, 1.28f),
                            Triple("Side", 1.57f, 0.16f)
                        )
                        presets.forEach { (label, pyaw, ppitch) ->
                            FilterChip(
                                selected = false,
                                onClick = { onOrbitAndZoom(pyaw, ppitch, zoom) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = RavanBgDeep,
                                    labelColor = RavanTextSecondary
                                ),
                                modifier = Modifier.testTag("diagram_preset_${label.lowercase()}")
                            )
                        }
                        FilterChip(
                            selected = showLabels,
                            onClick = onToggleLabels,
                            label = { Text("Labels") },
                            leadingIcon = {
                                Icon(
                                    if (showLabels) Icons.Rounded.Label else Icons.Rounded.LabelOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                                selectedLabelColor = RavanCyan,
                                selectedLeadingIconColor = RavanCyan
                            ),
                            modifier = Modifier.testTag("diagram_fullscreen_labels_toggle")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onOrbitAndZoom(yaw, pitch, (zoom - 0.16f).coerceAtLeast(0.45f)) },
                                modifier = Modifier.testTag("diagram_fullscreen_zoom_out")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = RavanTextPrimary)
                            }
                            Text(
                                text = "${(zoom * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = RavanTextMuted
                            )
                            IconButton(
                                onClick = { onOrbitAndZoom(yaw, pitch, (zoom + 0.16f).coerceAtMost(2.4f)) },
                                modifier = Modifier.testTag("diagram_fullscreen_zoom_in")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = RavanTextPrimary)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleSpin,
                                modifier = Modifier.testTag("diagram_fullscreen_spin_toggle")
                            ) {
                                Icon(
                                    if (autoSpin) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (autoSpin) "Pause orbit" else "Auto orbit",
                                    tint = if (autoSpin) RavanCyan else RavanTextSecondary
                                )
                            }
                            IconButton(
                                onClick = onResetCamera,
                                modifier = Modifier.testTag("diagram_fullscreen_reset_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Reset view", tint = RavanTextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
