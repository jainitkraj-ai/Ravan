package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.LabelOff
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BuilderTab
import com.example.core.Diagram3DRenderer
import com.example.core.DiagramEdge3D
import com.example.core.DiagramNode3D
import com.example.core.DiagramViewMode
import com.example.core.NodeShape3D
import com.example.core.Smart3DBlueprintBuilder
import com.example.core.diagram3DPalette
import com.example.data.MemoryNoteEntity
import com.example.data.ProjectEntity
import com.example.data.TaskResponsibilityEntity
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * Professional 3D Diagram Studio:
 * - True shaded 3D perspective engine (Box, Roof, Sphere, Cylinder, Diamond, Hex).
 * - Smart Build turns descriptions like "make a home design" or "app architecture"
 *   into full, multi-part, properly scaled 3D models (never a microscopic dot).
 * - Full-screen interactive 3D viewer with pinch-to-zoom, 360° orbit, presets, and cutaway view.
 * - Real PNG image (1600×1200) and JSON data downloads via zero-permission SAF picker.
 */
@Composable
fun SpatialEngineInspectorCard(
    projects: List<ProjectEntity> = emptyList(),
    notes: List<MemoryNoteEntity> = emptyList(),
    tasks: List<TaskResponsibilityEntity> = emptyList(),
    onSaveDiagramNote: (title: String, body: String) -> Unit = { _, _ -> },
    onBeforeSystemPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(BuilderTab.BUILD) }
    var diagramTitle by remember { mutableStateOf("3D Diagram Studio") }
    var isArchitectural by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(true) }
    var showLabels by remember { mutableStateOf(true) }
    var viewMode by remember { mutableStateOf(DiagramViewMode.EXTERIOR) }
    var autoSpin by remember { mutableStateOf(false) }
    var showFullscreen by remember { mutableStateOf(false) }
    var showDownloadMenu by remember { mutableStateOf(false) }

    var yaw by remember { mutableFloatStateOf(0.62f) }
    var pitch by remember { mutableFloatStateOf(0.34f) }
    var zoom by remember { mutableFloatStateOf(0.96f) }
    var defaultYaw by remember { mutableFloatStateOf(0.62f) }
    var defaultPitch by remember { mutableFloatStateOf(0.34f) }
    var defaultZoom by remember { mutableFloatStateOf(0.96f) }

    var nextNodeId by remember { mutableIntStateOf(1) }
    val nodes = remember { mutableStateListOf<DiagramNode3D>() }
    val edges = remember { mutableStateListOf<DiagramEdge3D>() }

    var selectedNodeId by remember { mutableStateOf<Int?>(null) }
    var inputPrompt by remember { mutableStateOf("") }
    var newNodeShape by remember { mutableStateOf(NodeShape3D.CUBE) }
    var connectFromId by remember { mutableStateOf<Int?>(null) }
    var connectToId by remember { mutableStateOf<Int?>(null) }
    var connectLabel by remember { mutableStateOf("") }
    var textDraft by remember { mutableStateOf("") }
    var actionNotice by remember { mutableStateOf<String?>(null) }

    fun syncText() {
        textDraft = Smart3DBlueprintBuilder.exportToLinksText(nodes, edges)
    }

    fun safeFileName(ext: String): String {
        val base = diagramTitle.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "ravan_3d_diagram" }
        return "$base.$ext"
    }

    // Zero-permission SAF launchers for downloading PNG and JSON
    val pngExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val snapshotNodes = nodes.toList()
        val snapshotEdges = edges.toList()
        val curTitle = diagramTitle
        val curYaw = yaw
        val curPitch = pitch
        val curZoom = zoom
        val curLayers = showLayers
        val curLabels = showLabels
        val curViewMode = viewMode
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = Diagram3DRenderer.renderToBitmap(
                        title = curTitle,
                        nodes = snapshotNodes,
                        edges = snapshotEdges,
                        yaw = curYaw,
                        pitch = curPitch,
                        zoom = curZoom,
                        showLayers = curLayers,
                        showLabels = curLabels,
                        viewMode = curViewMode,
                        width = 1600,
                        height = 1200
                    )
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } ?: false
                }.getOrDefault(false)
            }
            actionNotice = if (ok) "Downloaded high-res PNG image." else "Could not save PNG image."
        }
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val json = Smart3DBlueprintBuilder.exportToJson(diagramTitle, nodes.toList(), edges.toList())
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            actionNotice = if (ok) "Downloaded 3D data (.json)." else "Could not save JSON file."
        }
    }

    fun launchPngDownload() {
        if (nodes.isEmpty()) {
            actionNotice = "Build or add a 3D diagram before downloading."
            return
        }
        onBeforeSystemPicker()
        pngExportLauncher.launch(safeFileName("png"))
    }

    fun launchJsonDownload() {
        if (nodes.isEmpty()) {
            actionNotice = "Build or add a 3D diagram before downloading."
            return
        }
        onBeforeSystemPicker()
        jsonExportLauncher.launch(safeFileName("json"))
    }

    fun runSmartBuild(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        val result = Smart3DBlueprintBuilder.buildFromPrompt(clean, startId = 1)
        nodes.clear()
        nodes.addAll(result.nodes)
        edges.clear()
        edges.addAll(result.edges)
        nextNodeId = result.nextId
        diagramTitle = result.title
        isArchitectural = result.isArchitectural
        defaultYaw = result.defaultYaw
        defaultPitch = result.defaultPitch
        defaultZoom = result.defaultZoom
        yaw = result.defaultYaw
        pitch = result.defaultPitch
        zoom = result.defaultZoom
        showLayers = true
        showLabels = true
        selectedNodeId = result.nodes.firstOrNull { it.showLabel }?.id ?: result.nodes.firstOrNull()?.id
        connectFromId = nodes.firstOrNull()?.id
        connectToId = nodes.getOrNull(1)?.id
        syncText()
        inputPrompt = ""
        actionNotice = "Built \"${result.title}\" (${result.nodes.size} 3D parts). Tap Full Screen to explore!"
    }

    fun addSinglePart(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        // Smart-guard: if user types a full design request like "made a home design" and hits + Part,
        // automatically build the real 3D model instead of making a tiny single dot!
        if (Smart3DBlueprintBuilder.shouldSmartBuild(clean)) {
            runSmartBuild(clean)
            return
        }
        val id = nextNodeId++
        val count = nodes.size
        val angle = count * 1.15
        val radius = if (count == 0) 0f else 1.05f
        val selLayer = nodes.firstOrNull { it.id == selectedNodeId }?.layer ?: 0
        val node = DiagramNode3D(
            id = id,
            label = clean,
            layer = selLayer,
            shape = newNodeShape,
            colorIndex = count % 5,
            x = (cos(angle) * radius).toFloat().coerceIn(-1.6f, 1.6f),
            y = selLayer * 0.45f,
            z = (sin(angle) * radius).toFloat().coerceIn(-1.6f, 1.6f),
            scaleX = 0.72f,
            scaleY = if (newNodeShape == NodeShape3D.ROOF) 0.56f else 0.52f,
            scaleZ = 0.66f,
            showLabel = true
        )
        nodes += node
        selectedNodeId = id
        if (nodes.size == 1) diagramTitle = clean.take(28)
        if (connectFromId == null) connectFromId = id
        else if (connectToId == null && connectFromId != id) connectToId = id
        syncText()
        inputPrompt = ""
        actionNotice = "Added 3D ${newNodeShape.label}: \"$clean\"."
    }

    fun removeNode(id: Int) {
        val target = nodes.firstOrNull { it.id == id } ?: return
        nodes.removeAll { it.id == id }
        edges.removeAll { it.fromId == id || it.toId == id }
        if (selectedNodeId == id) selectedNodeId = nodes.firstOrNull()?.id
        if (connectFromId == id) connectFromId = nodes.firstOrNull()?.id
        if (connectToId == id) connectToId = nodes.firstOrNull { it.id != connectFromId }?.id
        syncText()
        actionNotice = "Removed \"${target.label}\"."
    }

    fun addConnection(fromId: Int?, toId: Int?, label: String) {
        if (fromId == null || toId == null || fromId == toId) {
            actionNotice = "Pick two different parts to connect."
            return
        }
        if (edges.any { it.fromId == fromId && it.toId == toId }) {
            actionNotice = "Those parts are already linked."
            return
        }
        edges += DiagramEdge3D(fromId, toId, label.trim())
        connectLabel = ""
        syncText()
        actionNotice = "Connected parts."
    }

    fun importFromVault() {
        val vaultProjects = projects.take(4)
        val vaultNotes = notes.take(4)
        val vaultTasks = tasks.take(3)
        if (vaultProjects.isEmpty() && vaultNotes.isEmpty() && vaultTasks.isEmpty()) {
            actionNotice = "No vault items yet — type a design above."
            return
        }
        nodes.clear()
        edges.clear()
        var id = 1
        val hubId = id++
        nodes += DiagramNode3D(hubId, "My Vault", 1, NodeShape3D.DIAMOND, 0, 0f, 0.25f, 0f, 0.78f, 0.68f, 0.78f)
        vaultProjects.forEach { p ->
            val pid = id++
            nodes += DiagramNode3D(pid, p.name.take(18), 2, NodeShape3D.CUBE, 1, 0f, 0f, 0f, 0.70f, 0.44f, 0.54f)
            edges += DiagramEdge3D(hubId, pid)
        }
        vaultNotes.forEach { n ->
            val nid = id++
            nodes += DiagramNode3D(nid, n.title.take(18), 0, NodeShape3D.SPHERE, 2, 0f, 0f, 0f, 0.52f, 0.52f, 0.52f)
            edges += DiagramEdge3D(hubId, nid)
        }
        vaultTasks.forEach { t ->
            val tid = id++
            nodes += DiagramNode3D(tid, t.title.take(18), 3, NodeShape3D.PRISM, 3, 0f, 0f, 0f, 0.62f, 0.44f, 0.62f)
            edges += DiagramEdge3D(hubId, tid)
        }
        val arranged = Smart3DBlueprintBuilder.autoArrange(nodes)
        nodes.clear()
        nodes.addAll(arranged)
        nextNodeId = id
        diagramTitle = "My Vault 3D Map"
        isArchitectural = false
        selectedNodeId = hubId
        syncText()
        actionNotice = "Imported ${nodes.size} items from your vault."
    }

    val selectedNode = nodes.firstOrNull { it.id == selectedNodeId }

    LaunchedEffect(autoSpin, nodes.size) {
        while (autoSpin && nodes.isNotEmpty()) {
            delay(32L)
            yaw += 0.011f
        }
    }

    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(RavanBlue.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(22.dp))
                    }
                    Column {
                        Text(
                            text = if (nodes.isEmpty()) "3D Diagram Studio" else diagramTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = RavanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (nodes.isEmpty()) "Describe any 3D model or build part by part"
                            else "${nodes.size} part(s) • ${edges.size} link(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextSecondary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (nodes.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { showDownloadMenu = true },
                                modifier = Modifier.testTag("diagram_download_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = "Download diagram", tint = RavanCyan)
                            }
                            DropdownMenu(
                                expanded = showDownloadMenu,
                                onDismissRequest = { showDownloadMenu = false },
                                modifier = Modifier.background(RavanSurfaceElevated)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Download PNG Image", color = RavanTextPrimary) },
                                    onClick = { showDownloadMenu = false; launchPngDownload() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Download 3D Data (.json)", color = RavanTextPrimary) },
                                    onClick = { showDownloadMenu = false; launchJsonDownload() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Copy Text Links", color = RavanTextPrimary) },
                                    onClick = {
                                        showDownloadMenu = false
                                        syncText()
                                        val cm = context.getSystemService(ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("RAVAN 3D Diagram", textDraft))
                                        actionNotice = "Copied diagram links."
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = { showFullscreen = true },
                            modifier = Modifier.testTag("diagram_fullscreen_open_button")
                        ) {
                            Icon(Icons.Rounded.Fullscreen, contentDescription = "Open full screen", tint = RavanTextPrimary)
                        }
                    }
                    IconButton(
                        onClick = {
                            yaw = defaultYaw
                            pitch = defaultPitch
                            zoom = defaultZoom
                            autoSpin = false
                        },
                        modifier = Modifier.testTag("diagram_reset_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset camera", tint = RavanTextSecondary)
                    }
                }
            }

            // Large, crisp true-3D Viewport with pinch-to-zoom & 360° drag orbit
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF060E1D))
                    .border(1.dp, RavanBorderSubtle, RoundedCornerShape(16.dp))
                    .pointerInput(nodes.isNotEmpty()) {
                        if (nodes.isNotEmpty()) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                autoSpin = false
                                zoom = (zoom * gestureZoom).coerceIn(0.45f, 2.4f)
                                yaw += pan.x * 0.009f
                                pitch = (pitch + pan.y * 0.008f).coerceIn(-1.15f, 1.35f)
                            }
                        }
                    }
                    .testTag("diagram_3d_canvas")
            ) {
                if (nodes.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ViewInAr,
                            contentDescription = null,
                            tint = RavanCyan.copy(alpha = 0.65f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            "Your 3D studio is ready",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RavanTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Type \"make a home design\", \"app architecture\", \"solar system\", or \"Login -> API -> DB\" below to generate a full, rotatable 3D model.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (projects.isNotEmpty() || notes.isNotEmpty() || tasks.isNotEmpty()) {
                            TextButton(
                                onClick = { importFromVault() },
                                modifier = Modifier.testTag("diagram_import_vault_button")
                            ) {
                                Text("Or map items from my Vault", color = RavanCyan)
                            }
                        }
                    }
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        Diagram3DRenderer.drawScene(
                            canvas = drawContext.canvas.nativeCanvas,
                            width = size.width,
                            height = size.height,
                            title = diagramTitle,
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

                    // Compact floating overlay controls (Orbit & Labels only; view modes live cleanly below!)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(RavanBgDeep.copy(alpha = 0.80f)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { autoSpin = !autoSpin },
                            modifier = Modifier.testTag("diagram_spin_toggle")
                        ) {
                            Icon(
                                if (autoSpin) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (autoSpin) "Pause orbit" else "Auto orbit",
                                tint = if (autoSpin) RavanCyan else RavanTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { showLabels = !showLabels },
                            modifier = Modifier.testTag("diagram_labels_toggle")
                        ) {
                            Icon(
                                if (showLabels) Icons.Rounded.Label else Icons.Rounded.LabelOff,
                                contentDescription = "Toggle labels",
                                tint = if (showLabels) RavanCyan else RavanTextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        color = RavanBgDeep.copy(alpha = 0.82f),
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = when (viewMode) {
                                DiagramViewMode.EXTERIOR -> "Exterior • Drag 360° & pinch"
                                DiagramViewMode.INTERIOR -> "Interior cutaway • Drag & zoom"
                                DiagramViewMode.XRAY -> "X-Ray inside view • Drag & zoom"
                                DiagramViewMode.EXPLODED -> "Exploded layers • Drag & zoom"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Prominent 4-Mode Outer / Inner View Switcher
            if (nodes.isNotEmpty()) {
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
                            onClick = {
                                viewMode = mode
                                actionNotice = when (mode) {
                                    DiagramViewMode.EXTERIOR -> "Showing full outer 3D view."
                                    DiagramViewMode.INTERIOR -> "Showing inner cutaway view — rotate 360° inside!"
                                    DiagramViewMode.XRAY -> "Showing see-through X-Ray with inner parts solid."
                                    DiagramViewMode.EXPLODED -> "Showing exploded layer-by-layer view."
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("diagram_mode_${mode.name.lowercase()}")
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
            }

            // Clean Mode Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BuilderTab.entries.forEach { t ->
                    val active = tab == t
                    Surface(
                        color = if (active) RavanBlue.copy(alpha = 0.25f) else RavanBgDeep,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (active) RavanCyan.copy(alpha = 0.75f) else RavanBorderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { tab = t }
                            .testTag("diagram_tab_${t.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = t.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) RavanCyan else RavanTextSecondary,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            when (tab) {
                BuilderTab.BUILD -> {
                    // Clean Smart Build + Add Part bar
                    OutlinedTextField(
                        value = inputPrompt,
                        onValueChange = { inputPrompt = it },
                        label = { Text("Describe a 3D model or part name") },
                        placeholder = { Text("e.g. make a home design, app architecture, or Garage") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (inputPrompt.isNotBlank()) {
                                if (Smart3DBlueprintBuilder.shouldSmartBuild(inputPrompt)) runSmartBuild(inputPrompt)
                                else addSinglePart(inputPrompt)
                            }
                        }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RavanCyan,
                            unfocusedBorderColor = RavanBorderSubtle,
                            focusedTextColor = RavanTextPrimary,
                            unfocusedTextColor = RavanTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diagram_new_node_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { runSmartBuild(inputPrompt) },
                            enabled = inputPrompt.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("diagram_smart_build_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RavanBgDeep, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Smart Build 3D", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { addSinglePart(inputPrompt) },
                            enabled = inputPrompt.isNotBlank(),
                            border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(48.dp)
                                .testTag("diagram_add_node_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Part", color = RavanTextPrimary)
                        }
                    }

                    // Shape selector for manual parts
                    val shapeScroll = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .ravanHorizontalScrollbar(shapeScroll)
                            .horizontalScroll(shapeScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Part shape:", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
                        NodeShape3D.entries.forEach { sh ->
                            FilterChip(
                                selected = newNodeShape == sh,
                                onClick = { newNodeShape = sh },
                                label = { Text(sh.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RavanCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = RavanCyan
                                ),
                                modifier = Modifier.testTag("diagram_new_shape_${sh.name.lowercase()}")
                            )
                        }
                    }

                    // Connect two parts
                    if (nodes.size >= 2) {
                        Surface(
                            color = RavanSurfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RavanBorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Connect parts", style = MaterialTheme.typography.labelLarge, color = RavanCyan)
                                    TextButton(
                                        onClick = {
                                            val arranged = Smart3DBlueprintBuilder.autoArrange(nodes)
                                            nodes.clear()
                                            nodes.addAll(arranged)
                                            isArchitectural = false
                                            actionNotice = "Auto-arranged 3D layout."
                                        },
                                        modifier = Modifier.testTag("diagram_auto_layout_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Auto Layout", color = RavanCyan)
                                    }
                                }
                                val labelable = nodes.filter { it.showLabel }.ifEmpty { nodes }
                                val fromScroll = rememberScrollState()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(fromScroll)
                                ) {
                                    Text("From:", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
                                    labelable.forEach { n ->
                                        FilterChip(
                                            selected = connectFromId == n.id,
                                            onClick = { connectFromId = n.id },
                                            label = { Text(n.label.take(14), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                    }
                                }
                                val toScroll = rememberScrollState()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(toScroll)
                                ) {
                                    Text("To:    ", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
                                    labelable.forEach { n ->
                                        FilterChip(
                                            selected = connectToId == n.id,
                                            onClick = { connectToId = n.id },
                                            label = { Text(n.label.take(14), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = connectLabel,
                                        onValueChange = { connectLabel = it },
                                        label = { Text("Link label (optional)") },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = RavanCyan,
                                            unfocusedBorderColor = RavanBorderSubtle,
                                            focusedTextColor = RavanTextPrimary,
                                            unfocusedTextColor = RavanTextPrimary
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = { addConnection(connectFromId, connectToId, connectLabel) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(52.dp).testTag("diagram_connect_button")
                                    ) {
                                        Icon(Icons.Rounded.Link, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Link", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                BuilderTab.EDIT -> {
                    if (nodes.isEmpty()) {
                        Text(
                            "Add or Smart Build a 3D model first to sculpt sizes, positions, layers, and colors.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextMuted,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        val chipScroll = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .ravanHorizontalScrollbar(chipScroll)
                                .horizontalScroll(chipScroll),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            nodes.forEach { n ->
                                val c = diagram3DPalette[n.colorIndex.mod(diagram3DPalette.size)]
                                FilterChip(
                                    selected = selectedNodeId == n.id,
                                    onClick = { selectedNodeId = n.id },
                                    label = { Text(n.label.take(16), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = c.copy(alpha = 0.28f),
                                        selectedLabelColor = RavanTextPrimary
                                    )
                                )
                            }
                        }

                        selectedNode?.let { node ->
                            val nodeColor = diagram3DPalette[node.colorIndex.mod(diagram3DPalette.size)]
                            val updateNode: (DiagramNode3D) -> Unit = { updated ->
                                val idx = nodes.indexOfFirst { it.id == node.id }
                                if (idx >= 0) nodes[idx] = updated
                            }
                            Surface(
                                color = RavanSurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, nodeColor.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Edit: ${node.label}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = nodeColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { removeNode(node.id) },
                                            modifier = Modifier.testTag("diagram_delete_node_button")
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete part", tint = RavanRed)
                                        }
                                    }

                                    // Layer selector
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        Text("Layer:", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
                                        (0..3).forEach { layer ->
                                            FilterChip(
                                                selected = node.layer == layer,
                                                onClick = { updateNode(node.copy(layer = layer)) },
                                                label = { Text("L${layer + 1}") }
                                            )
                                        }
                                    }

                                    // Shape selector
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        NodeShape3D.entries.forEach { sh ->
                                            FilterChip(
                                                selected = node.shape == sh,
                                                onClick = { updateNode(node.copy(shape = sh)) },
                                                label = { Text(sh.label) }
                                            )
                                        }
                                    }

                                    // Color swatches (48dp touch targets)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        diagram3DPalette.forEachIndexed { cIdx, color ->
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(CircleShape)
                                                    .clickable { updateNode(node.copy(colorIndex = cIdx)) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .background(color)
                                                        .border(
                                                            width = if (node.colorIndex == cIdx) 2.5.dp else 1.dp,
                                                            color = if (node.colorIndex == cIdx) Color.White else RavanBgDeep,
                                                            shape = CircleShape
                                                        )
                                                )
                                            }
                                        }
                                    }

                                    // Size sliders (W / H / D)
                                    CompactAxisSlider("W", node.scaleX, 0.08f..3.6f, nodeColor) { updateNode(node.copy(scaleX = it)) }
                                    CompactAxisSlider("H", node.scaleY, 0.08f..2.2f, nodeColor) { updateNode(node.copy(scaleY = it)) }
                                    CompactAxisSlider("D", node.scaleZ, 0.08f..3.2f, nodeColor) { updateNode(node.copy(scaleZ = it)) }

                                    // Position sliders (X / Y / Z)
                                    CompactAxisSlider("X", node.x, -2.0f..2.0f, RavanCyan) { updateNode(node.copy(x = it)) }
                                    CompactAxisSlider("Y", node.y, -1.2f..1.6f, RavanGreen) { updateNode(node.copy(y = it)) }
                                    CompactAxisSlider("Z", node.z, -2.0f..2.0f, RavanBlueSoft) { updateNode(node.copy(z = it)) }

                                    // Outgoing links removal chips
                                    val nodeEdges = edges.filter { it.fromId == node.id }
                                    if (nodeEdges.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            nodeEdges.forEach { edge ->
                                                val toName = nodes.firstOrNull { it.id == edge.toId }?.label ?: "Part"
                                                Surface(
                                                    color = RavanBgDeep,
                                                    shape = RoundedCornerShape(50.dp),
                                                    border = BorderStroke(1.dp, RavanBorderSubtle),
                                                    onClick = {
                                                        edges.removeAll { it.fromId == edge.fromId && it.toId == edge.toId }
                                                        syncText()
                                                    }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Text("→ ${toName.take(12)}", style = MaterialTheme.typography.labelSmall, color = RavanTextSecondary)
                                                        Icon(Icons.Rounded.Close, contentDescription = "Remove link", tint = RavanRed, modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                BuilderTab.TEXT -> {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = { textDraft = it },
                        label = { Text("Links (one per line)") },
                        placeholder = { Text("Client -> API : HTTPS\nAPI -> Auth\nAPI -> Database : SQL") },
                        minLines = 4,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RavanCyan,
                            unfocusedBorderColor = RavanBorderSubtle,
                            focusedTextColor = RavanTextPrimary,
                            unfocusedTextColor = RavanTextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diagram_source_input")
                    )
                    Button(
                        onClick = { runSmartBuild(textDraft) },
                        enabled = textDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("diagram_build_from_text_button")
                    ) {
                        Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = RavanBgDeep, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Build 3D from Links", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Clean Bottom Action Bar
            if (nodes.isNotEmpty()) {
                HorizontalDivider(color = RavanBorderSubtle.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            nodes.clear()
                            edges.clear()
                            textDraft = ""
                            diagramTitle = "3D Diagram Studio"
                            isArchitectural = false
                            selectedNodeId = null
                            connectFromId = null
                            connectToId = null
                            actionNotice = "Cleared canvas."
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("diagram_clear_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear diagram", tint = RavanRed, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = { launchPngDownload() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("diagram_download_png_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PNG", color = RavanCyan, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showFullscreen = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("diagram_fullscreen_button")
                    ) {
                        Icon(Icons.Rounded.Fullscreen, contentDescription = null, tint = RavanTextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Expand", color = RavanTextPrimary, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            syncText()
                            onSaveDiagramNote(diagramTitle, textDraft.ifBlank { "${nodes.size} 3D parts" })
                            actionNotice = "Saved to Memory Notes."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("diagram_save_note_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", color = Color.White, maxLines = 1)
                    }
                }
            }

            actionNotice?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = RavanGreen
                )
            }
        }
    }

    if (showFullscreen && nodes.isNotEmpty()) {
        DiagramFullscreenDialog(
            title = diagramTitle,
            nodes = nodes.toList(),
            edges = edges.toList(),
            yaw = yaw,
            pitch = pitch,
            zoom = zoom,
            autoSpin = autoSpin,
            showLayers = showLayers,
            showLabels = showLabels,
            viewMode = viewMode,
            isArchitectural = isArchitectural,
            selectedNodeId = selectedNodeId,
            onOrbitAndZoom = { ny, np, nz ->
                autoSpin = false
                yaw = ny
                pitch = np
                zoom = nz
            },
            onToggleSpin = { autoSpin = !autoSpin },
            onSelectViewMode = { viewMode = it },
            onToggleLayers = { showLayers = !showLayers },
            onToggleLabels = { showLabels = !showLabels },
            onResetCamera = {
                yaw = defaultYaw
                pitch = defaultPitch
                zoom = defaultZoom
                autoSpin = false
            },
            onDownloadPng = { launchPngDownload() },
            onDownloadJson = { launchJsonDownload() },
            onDismiss = { showFullscreen = false }
        )
    }
}

@Composable
private fun CompactAxisSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    tint: Color,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(20.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = tint,
                activeTrackColor = tint,
                inactiveTrackColor = RavanBorderSubtle
            ),
            modifier = Modifier.weight(1f)
        )
    }
}
