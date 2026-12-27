package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MemoryNoteEntity
import com.example.data.ProjectEntity
import com.example.data.TaskResponsibilityEntity
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgDeep
import com.example.ui.theme.RavanBgNavy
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
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class BuilderTab(val label: String) {
    VISUAL("Build 3D"),
    TEXT("Text Links")
}

private enum class NodeShape3D(val label: String) {
    SPHERE("Sphere"),
    CUBE("Cube"),
    DIAMOND("Diamond"),
    PRISM("Hex")
}

private data class BuilderNode3D(
    val id: Int,
    val label: String,
    val layer: Int,
    val shape: NodeShape3D,
    val colorIndex: Int,
    val x: Float,
    val z: Float
)

private data class BuilderEdge3D(
    val fromId: Int,
    val toId: Int,
    val label: String = ""
)

private data class ProjectedPoint(val sx: Float, val sy: Float, val depth: Float, val scale: Float)

private val nodePalette = listOf(RavanCyan, RavanBlue, RavanGreen, RavanAmber, RavanBlueSoft)

/**
 * Interactive 3D Diagram Builder — starts blank so users construct their OWN
 * 3D diagrams from scratch (nodes, shapes, colors, layers, X/Z position,
 * labeled connections, and synced `A -> B` text links).
 */
@Composable
fun SpatialEngineInspectorCard(
    projects: List<ProjectEntity> = emptyList(),
    notes: List<MemoryNoteEntity> = emptyList(),
    tasks: List<TaskResponsibilityEntity> = emptyList(),
    onSaveDiagramNote: (title: String, body: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(BuilderTab.VISUAL) }
    var showLayers by remember { mutableStateOf(true) }
    var autoSpin by remember { mutableStateOf(false) }
    var yaw by remember { mutableFloatStateOf(0.55f) }
    var pitch by remember { mutableFloatStateOf(0.32f) }
    var spread by remember { mutableFloatStateOf(0.62f) }

    var nextNodeId by remember { mutableIntStateOf(1) }
    val nodes = remember { mutableStateListOf<BuilderNode3D>() }
    val edges = remember { mutableStateListOf<BuilderEdge3D>() }

    var selectedNodeId by remember { mutableStateOf<Int?>(null) }
    var newNodeName by remember { mutableStateOf("") }
    var newNodeShape by remember { mutableStateOf(NodeShape3D.CUBE) }
    var connectFromId by remember { mutableStateOf<Int?>(null) }
    var connectToId by remember { mutableStateOf<Int?>(null) }
    var connectLabel by remember { mutableStateOf("") }
    var textDraft by remember { mutableStateOf("") }
    var actionNotice by remember { mutableStateOf<String?>(null) }

    fun syncTextFromGraph() {
        val byId = nodes.associateBy { it.id }
        val lines = mutableListOf<String>()
        val linkedIds = mutableSetOf<Int>()
        edges.forEach { e ->
            val from = byId[e.fromId]?.label ?: return@forEach
            val to = byId[e.toId]?.label ?: return@forEach
            linkedIds += e.fromId
            linkedIds += e.toId
            if (e.label.isNotBlank()) {
                lines += "$from -> $to : ${e.label}"
            } else {
                lines += "$from -> $to"
            }
        }
        nodes.filter { it.id !in linkedIds }.forEach { n ->
            lines += n.label
        }
        textDraft = lines.joinToString("\n")
    }

    fun autoArrangePositions() {
        if (nodes.isEmpty()) return
        val grouped = nodes.groupBy { it.layer }
        val updated = nodes.map { n ->
            val group = grouped[n.layer].orEmpty()
            val pos = group.indexOfFirst { it.id == n.id }.coerceAtLeast(0)
            val count = group.size.coerceAtLeast(1)
            if (count == 1) {
                n.copy(x = 0f, z = 0f)
            } else {
                val angle = (2.0 * PI * pos.toDouble()) / count + n.layer * 0.55
                val radius = 0.85f
                n.copy(
                    x = (cos(angle) * radius).toFloat().coerceIn(-1.2f, 1.2f),
                    z = (sin(angle) * radius).toFloat().coerceIn(-1.2f, 1.2f)
                )
            }
        }
        nodes.clear()
        nodes.addAll(updated)
    }

    fun addNode(rawName: String, layer: Int = 0, shape: NodeShape3D = newNodeShape, colorIdx: Int? = null): Int? {
        val name = rawName.trim()
        if (name.isEmpty()) return null
        val id = nextNodeId++
        val count = nodes.size
        val angle = count * 1.15
        val radius = if (count == 0) 0f else 0.78f
        val node = BuilderNode3D(
            id = id,
            label = name,
            layer = layer.coerceIn(0, 4),
            shape = shape,
            colorIndex = colorIdx ?: (count % nodePalette.size),
            x = (cos(angle) * radius).toFloat().coerceIn(-1.2f, 1.2f),
            z = (sin(angle) * radius).toFloat().coerceIn(-1.2f, 1.2f)
        )
        nodes += node
        selectedNodeId = id
        if (connectFromId == null) connectFromId = id
        else if (connectToId == null && connectFromId != id) connectToId = id
        syncTextFromGraph()
        actionNotice = "Added \"$name\"."
        return id
    }

    fun removeNode(id: Int) {
        val target = nodes.firstOrNull { it.id == id } ?: return
        nodes.removeAll { it.id == id }
        edges.removeAll { it.fromId == id || it.toId == id }
        if (selectedNodeId == id) selectedNodeId = nodes.firstOrNull()?.id
        if (connectFromId == id) connectFromId = nodes.firstOrNull()?.id
        if (connectToId == id) connectToId = nodes.firstOrNull { it.id != connectFromId }?.id
        syncTextFromGraph()
        actionNotice = "Removed \"${target.label}\"."
    }

    fun addConnection(fromId: Int?, toId: Int?, label: String) {
        if (fromId == null || toId == null || fromId == toId) {
            actionNotice = "Pick two different nodes to connect."
            return
        }
        val exists = edges.any { it.fromId == fromId && it.toId == toId }
        if (exists) {
            actionNotice = "Those nodes are already connected."
            return
        }
        edges += BuilderEdge3D(fromId, toId, label.trim())
        connectLabel = ""
        syncTextFromGraph()
        actionNotice = "Connected nodes."
    }

    fun applyTextToGraph(source: String) {
        val arrowRegex = Regex("""->|=>|→""")
        val byName = LinkedHashMap<String, BuilderNode3D>()
        val existingByName = nodes.associateBy { it.label.lowercase() }
        val newEdges = mutableListOf<BuilderEdge3D>()
        var idCursor = nextNodeId

        fun ensureNode(name: String): BuilderNode3D {
            val key = name.lowercase()
            byName[key]?.let { return it }
            existingByName[key]?.let {
                byName[key] = it
                return it
            }
            val n = BuilderNode3D(
                id = idCursor++,
                label = name,
                layer = 0,
                shape = NodeShape3D.CUBE,
                colorIndex = byName.size % nodePalette.size,
                x = 0f,
                z = 0f
            )
            byName[key] = n
            return n
        }

        source.lines().forEach { line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@forEach
            val edgeLabelPart = clean.substringAfter(" : ", "").trim()
            val body = clean.substringBefore(" : ").trim()
            val parts = body.split(arrowRegex).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) return@forEach
            val created = parts.map { ensureNode(it) }
            for (i in 0 until created.lastIndex) {
                if (created[i].id != created[i + 1].id) {
                    val lbl = if (i == created.lastIndex - 1) edgeLabelPart else ""
                    newEdges += BuilderEdge3D(created[i].id, created[i + 1].id, lbl)
                }
            }
        }

        nextNodeId = idCursor
        nodes.clear()
        nodes.addAll(byName.values)
        edges.clear()
        edges.addAll(newEdges.distinctBy { it.fromId to it.toId })

        // Compute clean layers from connections
        val layerById = nodes.associate { it.id to 0 }.toMutableMap()
        repeat(nodes.size) {
            edges.forEach { e ->
                val fl = layerById[e.fromId] ?: 0
                val tl = layerById[e.toId] ?: 0
                if (tl <= fl && fl < 4) layerById[e.toId] = fl + 1
            }
        }
        val layeredNodes = nodes.map { n -> n.copy(layer = layerById[n.id] ?: n.layer) }
        nodes.clear()
        nodes.addAll(layeredNodes)
        autoArrangePositions()
        selectedNodeId = nodes.firstOrNull()?.id
        connectFromId = nodes.firstOrNull()?.id
        connectToId = nodes.getOrNull(1)?.id
        actionNotice = "Built ${nodes.size} node(s) and ${edges.size} link(s)."
    }

    fun importFromVault() {
        val vaultProjects = projects.take(4)
        val vaultNotes = notes.take(4)
        val vaultTasks = tasks.take(3)
        if (vaultProjects.isEmpty() && vaultNotes.isEmpty() && vaultTasks.isEmpty()) {
            actionNotice = "No vault items yet — add your own nodes above."
            return
        }
        nodes.clear()
        edges.clear()
        nextNodeId = 1
        val hubId = addNode("My Vault", layer = 0, shape = NodeShape3D.DIAMOND, colorIdx = 0) ?: return
        vaultProjects.forEach { p ->
            val pid = addNode(p.name.take(22), layer = 1, shape = NodeShape3D.CUBE, colorIdx = 1)
            if (pid != null) edges += BuilderEdge3D(hubId, pid)
        }
        vaultNotes.forEach { n ->
            val nid = addNode(n.title.take(22), layer = 2, shape = NodeShape3D.SPHERE, colorIdx = 2)
            if (nid != null) edges += BuilderEdge3D(hubId, nid)
        }
        vaultTasks.forEach { t ->
            val tid = addNode(t.title.take(22), layer = 3, shape = NodeShape3D.PRISM, colorIdx = 3)
            if (tid != null) edges += BuilderEdge3D(hubId, tid)
        }
        autoArrangePositions()
        syncTextFromGraph()
        selectedNodeId = hubId
        actionNotice = "Imported ${nodes.size} real items from your vault."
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
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, RavanBorderGlow.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = RavanCyan)
                    Column {
                        Text("3D Diagram Builder", style = MaterialTheme.typography.titleMedium, color = RavanTextPrimary)
                        Text(
                            if (nodes.isEmpty()) "Blank canvas • build your own 3D diagram"
                            else "${nodes.size} node(s) • ${edges.size} link(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanTextSecondary
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = { autoSpin = !autoSpin },
                        modifier = Modifier.testTag("diagram_spin_toggle")
                    ) {
                        Icon(
                            if (autoSpin) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (autoSpin) "Pause orbit" else "Auto orbit",
                            tint = if (autoSpin) RavanCyan else RavanTextSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            yaw = 0.55f
                            pitch = 0.32f
                            spread = 0.62f
                            autoSpin = false
                        },
                        modifier = Modifier.testTag("diagram_reset_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset camera", tint = RavanTextSecondary)
                    }
                }
            }

            // Mode chips
            val tabScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .ravanHorizontalScrollbar(tabScroll)
                    .horizontalScroll(tabScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BuilderTab.entries.forEach { t ->
                    FilterChip(
                        selected = tab == t,
                        onClick = { tab = t },
                        label = { Text(t.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RavanBlue.copy(alpha = 0.28f),
                            selectedLabelColor = RavanCyan
                        ),
                        modifier = Modifier.testTag("diagram_tab_${t.name.lowercase()}")
                    )
                }
                FilterChip(
                    selected = showLayers,
                    onClick = { showLayers = !showLayers },
                    label = { Text("3D Layers") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RavanCyan.copy(alpha = 0.20f),
                        selectedLabelColor = RavanCyan
                    ),
                    modifier = Modifier.testTag("diagram_layers_toggle")
                )
            }

            // Interactive 3D Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(RavanBgNavy)
                    .pointerInput(Unit) {
                        detectDragGestures(onDragStart = { autoSpin = false }) { change, drag ->
                            change.consume()
                            yaw += drag.x * 0.011f
                            pitch = (pitch + drag.y * 0.009f).coerceIn(-1.15f, 1.15f)
                        }
                    }
                    .testTag("diagram_3d_canvas")
            ) {
                if (nodes.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ViewInAr,
                            contentDescription = null,
                            tint = RavanCyan.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            "Your 3D canvas is empty",
                            style = MaterialTheme.typography.titleSmall,
                            color = RavanTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            "Add nodes & connect them below to build your own 3D diagram from scratch.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RavanTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (projects.isNotEmpty() || notes.isNotEmpty() || tasks.isNotEmpty()) {
                            TextButton(
                                onClick = { importFromVault() },
                                modifier = Modifier.testTag("diagram_import_vault_button")
                            ) {
                                Text("Or import items from my Vault", color = RavanCyan)
                            }
                        }
                    }
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = size.minDimension * 0.34f
                        val spreadFactor = 0.6f + spread * 0.9f
                        val cosY = cos(yaw)
                        val sinY = sin(yaw)
                        val cosX = cos(pitch)
                        val sinX = sin(pitch)

                        fun project(x: Float, y: Float, z: Float): ProjectedPoint {
                            val sx3 = x * spreadFactor
                            val sy3 = y * spreadFactor
                            val sz3 = z * spreadFactor
                            val rx = sx3 * cosY - sz3 * sinY
                            val rz1 = sx3 * sinY + sz3 * cosY
                            val ry = sy3 * cosX - rz1 * sinX
                            val rz = sy3 * sinX + rz1 * cosX
                            val persp = 3.2f / (3.2f + rz * 0.85f).coerceAtLeast(1.1f)
                            return ProjectedPoint(
                                sx = cx + rx * radius * persp,
                                sy = cy + ry * radius * persp,
                                depth = rz,
                                scale = persp
                            )
                        }

                        val maxLayer = (nodes.maxOfOrNull { it.layer } ?: 0).coerceAtLeast(0)
                        fun layerY(layer: Int): Float =
                            if (maxLayer == 0) 0f else ((layer.toFloat() / maxLayer) - 0.5f) * 1.4f

                        // Draw subtle 3D layer planes when enabled
                        if (showLayers) {
                            val usedLayers = nodes.map { it.layer }.distinct().sorted()
                            usedLayers.forEach { layer ->
                                val ly = layerY(layer)
                                val corners = listOf(
                                    project(-1.12f, ly, -1.0f),
                                    project(1.12f, ly, -1.0f),
                                    project(1.12f, ly, 1.0f),
                                    project(-1.12f, ly, 1.0f)
                                )
                                val planePath = Path().apply {
                                    moveTo(corners[0].sx, corners[0].sy)
                                    for (i in 1..3) lineTo(corners[i].sx, corners[i].sy)
                                    close()
                                }
                                drawPath(planePath, color = RavanCyan.copy(alpha = 0.055f))
                                drawPath(
                                    planePath,
                                    color = RavanBorderGlow.copy(alpha = 0.24f),
                                    style = Stroke(width = 1.1f)
                                )
                            }
                        } else {
                            val segs = 36
                            val ring = Path()
                            for (i in 0..segs) {
                                val a = (i.toFloat() / segs) * (2f * PI.toFloat())
                                val pt = project(cos(a) * 1.05f, 0.48f, sin(a) * 1.05f)
                                if (i == 0) ring.moveTo(pt.sx, pt.sy) else ring.lineTo(pt.sx, pt.sy)
                            }
                            drawPath(ring, color = RavanBorderSubtle.copy(alpha = 0.45f), style = Stroke(1.2f))
                        }

                        val projectedById = nodes.associate { n ->
                            n.id to project(n.x, layerY(n.layer), n.z)
                        }

                        val edgePaint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            textSize = 22f
                            textAlign = android.graphics.Paint.Align.CENTER
                            color = android.graphics.Color.rgb(120, 215, 255)
                        }

                        // Connections with directional arrowheads & optional label
                        edges.forEach { edge ->
                            val p1 = projectedById[edge.fromId] ?: return@forEach
                            val p2 = projectedById[edge.toId] ?: return@forEach
                            val isHi = edge.fromId == selectedNodeId || edge.toId == selectedNodeId
                            val edgeColor = if (isHi) RavanCyan else RavanBlueSoft.copy(alpha = 0.55f)
                            drawLine(
                                color = edgeColor,
                                start = Offset(p1.sx, p1.sy),
                                end = Offset(p2.sx, p2.sy),
                                strokeWidth = if (isHi) 3.2f else 2.0f,
                                cap = StrokeCap.Round
                            )
                            val dx = p2.sx - p1.sx
                            val dy = p2.sy - p1.sy
                            val len = hypot(dx, dy)
                            if (len > 26f) {
                                val ux = dx / len
                                val uy = dy / len
                                val tipX = p2.sx - ux * 14f
                                val tipY = p2.sy - uy * 14f
                                val backX = tipX - ux * 11f
                                val backY = tipY - uy * 11f
                                val arrow = Path().apply {
                                    moveTo(tipX, tipY)
                                    lineTo(backX - uy * 5.5f, backY + ux * 5.5f)
                                    lineTo(backX + uy * 5.5f, backY - ux * 5.5f)
                                    close()
                                }
                                drawPath(arrow, color = edgeColor)
                            }
                            if (edge.label.isNotBlank()) {
                                val mx = (p1.sx + p2.sx) / 2f
                                val my = (p1.sy + p2.sy) / 2f - 8f
                                drawContext.canvas.nativeCanvas.drawText(
                                    edge.label.take(14),
                                    mx,
                                    my,
                                    edgePaint
                                )
                            }
                        }

                        // Nodes sorted far-to-near
                        val labelPaint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            textSize = 26f
                            textAlign = android.graphics.Paint.Align.CENTER
                            color = android.graphics.Color.rgb(232, 246, 255)
                        }
                        val sorted = nodes.sortedByDescending { projectedById[it.id]?.depth ?: 0f }
                        sorted.forEach { node ->
                            val pt = projectedById[node.id] ?: return@forEach
                            val color = nodePalette[node.colorIndex % nodePalette.size]
                            val isSelected = node.id == selectedNodeId
                            val r = (if (isSelected) 15f else 11.5f) * pt.scale.coerceIn(0.75f, 1.35f)
                            drawNodeShape3D(node.shape, Offset(pt.sx, pt.sy), r, color, isSelected)
                            val short = if (node.label.length > 16) node.label.take(15) + "…" else node.label
                            labelPaint.alpha = (pt.scale * 225f).toInt().coerceIn(145, 255)
                            labelPaint.isFakeBoldText = isSelected
                            drawContext.canvas.nativeCanvas.drawText(
                                short,
                                pt.sx,
                                pt.sy - r - 9f,
                                labelPaint
                            )
                        }
                    }

                    Text(
                        text = "Drag to rotate 360°",
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanTextMuted,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (nodes.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Spread", style = MaterialTheme.typography.labelMedium, color = RavanTextSecondary)
                    Slider(
                        value = spread,
                        onValueChange = { spread = it },
                        colors = SliderDefaults.colors(
                            thumbColor = RavanCyan,
                            activeTrackColor = RavanCyan,
                            inactiveTrackColor = RavanBorderSubtle
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            autoArrangePositions()
                            actionNotice = "Auto-arranged nodes in 3D."
                        },
                        modifier = Modifier.testTag("diagram_auto_layout_button")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Auto-arrange 3D layout", tint = RavanCyan)
                    }
                }
            }

            if (tab == BuilderTab.VISUAL) {
                // Step 1: Add Node
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newNodeName,
                        onValueChange = { newNodeName = it },
                        label = { Text("New node name") },
                        placeholder = { Text("e.g. Login, Database, API") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RavanCyan,
                            unfocusedBorderColor = RavanBorderSubtle,
                            focusedTextColor = RavanTextPrimary,
                            unfocusedTextColor = RavanTextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagram_new_node_input")
                    )
                    Button(
                        onClick = {
                            if (addNode(newNodeName, layer = selectedNode?.layer ?: 0) != null) {
                                newNodeName = ""
                            }
                        },
                        enabled = newNodeName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("diagram_add_node_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Add", color = Color.White)
                    }
                }

                // Default shape picker for newly added nodes
                val shapePickScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(shapePickScroll),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Shape:", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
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

                // Step 2: Connect Nodes (visible when >= 2 nodes exist)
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
                            Text("Connect two nodes", style = MaterialTheme.typography.labelLarge, color = RavanCyan)
                            val fromScroll = rememberScrollState()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth().horizontalScroll(fromScroll)
                            ) {
                                Text("From:", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
                                nodes.forEach { n ->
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
                                nodes.forEach { n ->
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
                                    colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(54.dp).testTag("diagram_connect_button")
                                ) {
                                    Icon(Icons.Rounded.Link, contentDescription = null, tint = RavanBgDeep, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Link", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Step 3: Edit Selected Node
                if (nodes.isNotEmpty()) {
                    val chipScroll = rememberScrollState()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .ravanHorizontalScrollbar(chipScroll)
                            .horizontalScroll(chipScroll),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        nodes.forEach { n ->
                            val c = nodePalette[n.colorIndex % nodePalette.size]
                            FilterChip(
                                selected = selectedNodeId == n.id,
                                onClick = { selectedNodeId = n.id },
                                label = { Text(n.label.take(16), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = c.copy(alpha = 0.24f),
                                    selectedLabelColor = RavanTextPrimary
                                )
                            )
                        }
                    }
                }

                selectedNode?.let { node ->
                    val nodeColor = nodePalette[node.colorIndex % nodePalette.size]
                    val nodeEdges = edges.filter { it.fromId == node.id }
                    Surface(
                        color = RavanSurfaceElevated,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, nodeColor.copy(alpha = 0.5f)),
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
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = nodeColor,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { removeNode(node.id) },
                                    modifier = Modifier.testTag("diagram_delete_node_button")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete node", tint = RavanRed)
                                }
                            }
                            // Layer selector
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                Text("Layer:", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
                                (0..4).forEach { layer ->
                                    FilterChip(
                                        selected = node.layer == layer,
                                        onClick = {
                                            val idx = nodes.indexOfFirst { it.id == node.id }
                                            if (idx >= 0) nodes[idx] = node.copy(layer = layer)
                                        },
                                        label = { Text("L${layer + 1}") }
                                    )
                                }
                            }
                            // Shape & Color selector
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                NodeShape3D.entries.forEach { sh ->
                                    FilterChip(
                                        selected = node.shape == sh,
                                        onClick = {
                                            val idx = nodes.indexOfFirst { it.id == node.id }
                                            if (idx >= 0) nodes[idx] = node.copy(shape = sh)
                                        },
                                        label = { Text(sh.label) }
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Color:", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted)
                                nodePalette.forEachIndexed { cIdx, color ->
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val idx = nodes.indexOfFirst { it.id == node.id }
                                                if (idx >= 0) nodes[idx] = node.copy(colorIndex = cIdx)
                                            },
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
                            // Position nudges (X & Z)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("X", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted, modifier = Modifier.padding(end = 6.dp))
                                Slider(
                                    value = node.x,
                                    onValueChange = { nx ->
                                        val idx = nodes.indexOfFirst { it.id == node.id }
                                        if (idx >= 0) nodes[idx] = node.copy(x = nx)
                                    },
                                    valueRange = -1.2f..1.2f,
                                    colors = SliderDefaults.colors(thumbColor = nodeColor, activeTrackColor = nodeColor),
                                    modifier = Modifier.weight(1f)
                                )
                                Text("Z", style = MaterialTheme.typography.labelSmall, color = RavanTextMuted, modifier = Modifier.padding(horizontal = 6.dp))
                                Slider(
                                    value = node.z,
                                    onValueChange = { nz ->
                                        val idx = nodes.indexOfFirst { it.id == node.id }
                                        if (idx >= 0) nodes[idx] = node.copy(z = nz)
                                    },
                                    valueRange = -1.2f..1.2f,
                                    colors = SliderDefaults.colors(thumbColor = nodeColor, activeTrackColor = nodeColor),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            // Outgoing links removal chips
                            if (nodeEdges.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    nodeEdges.forEach { edge ->
                                        val toName = nodes.firstOrNull { it.id == edge.toId }?.label ?: "Node"
                                        Surface(
                                            color = RavanBgDeep,
                                            shape = RoundedCornerShape(50.dp),
                                            border = BorderStroke(1.dp, RavanBorderSubtle),
                                            onClick = {
                                                edges.removeAll { it.fromId == edge.fromId && it.toId == edge.toId }
                                                syncTextFromGraph()
                                                actionNotice = "Removed link to $toName."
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
            } else {
                // Text Links mode (synced `A -> B` editor)
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Write links (one per line)") },
                    placeholder = { Text("Idea -> Design\nDesign -> Prototype : v1\nPrototype -> Launch") },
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
                    onClick = { applyTextToGraph(textDraft) },
                    enabled = textDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = RavanCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("diagram_build_from_text_button")
                ) {
                    Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = RavanBgDeep, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Build 3D Diagram", color = RavanBgDeep, fontWeight = FontWeight.SemiBold)
                }
            }

            if (nodes.isNotEmpty()) {
                HorizontalDivider(color = RavanBorderSubtle.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            nodes.clear()
                            edges.clear()
                            textDraft = ""
                            selectedNodeId = null
                            connectFromId = null
                            connectToId = null
                            actionNotice = "Cleared canvas."
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("diagram_clear_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear diagram", tint = RavanRed, modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(
                        onClick = {
                            syncTextFromGraph()
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("RAVAN 3D Diagram", textDraft))
                            actionNotice = "Copied diagram links."
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = RavanCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Copy", color = RavanCyan)
                    }
                    Button(
                        onClick = {
                            syncTextFromGraph()
                            onSaveDiagramNote("3D Diagram (${nodes.size} nodes)", textDraft.trim())
                            actionNotice = "Saved to encrypted Memory Notes."
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RavanBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("diagram_save_note_button")
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Save Note", color = Color.White)
                    }
                }
            }

            actionNotice?.let { msg ->
                Text(msg, style = MaterialTheme.typography.labelSmall, color = RavanGreen)
            }
        }
    }
}

private fun DrawScope.drawNodeShape3D(
    shape: NodeShape3D,
    center: Offset,
    radius: Float,
    color: Color,
    isSelected: Boolean
) {
    if (isSelected) {
        drawCircle(
            color = RavanCyan.copy(alpha = 0.24f),
            radius = radius * 1.75f,
            center = center
        )
    }
    val strokeColor = if (isSelected) Color.White else RavanBgDeep
    val strokeWidth = if (isSelected) 2.6f else 1.5f

    when (shape) {
        NodeShape3D.SPHERE -> {
            drawCircle(color = color, radius = radius, center = center)
            drawCircle(color = Color.White.copy(alpha = 0.35f), radius = radius * 0.32f, center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f))
            drawCircle(color = strokeColor, radius = radius, center = center, style = Stroke(strokeWidth))
        }
        NodeShape3D.CUBE -> {
            val d = radius * 0.85f
            val lift = radius * 0.36f
            // Isometric 3D cube faces
            val topFace = Path().apply {
                moveTo(center.x, center.y - d - lift * 0.5f)
                lineTo(center.x + d, center.y - lift * 0.5f)
                lineTo(center.x, center.y + lift * 0.9f)
                lineTo(center.x - d, center.y - lift * 0.5f)
                close()
            }
            val leftFace = Path().apply {
                moveTo(center.x - d, center.y - lift * 0.5f)
                lineTo(center.x, center.y + lift * 0.9f)
                lineTo(center.x, center.y + d + lift * 0.45f)
                lineTo(center.x - d, center.y + d - lift * 0.55f)
                close()
            }
            val rightFace = Path().apply {
                moveTo(center.x + d, center.y - lift * 0.5f)
                lineTo(center.x, center.y + lift * 0.9f)
                lineTo(center.x, center.y + d + lift * 0.45f)
                lineTo(center.x + d, center.y + d - lift * 0.55f)
                close()
            }
            drawPath(leftFace, color = color.copy(alpha = 0.72f))
            drawPath(rightFace, color = color.copy(alpha = 0.90f))
            drawPath(topFace, color = Color.White.copy(alpha = 0.22f))
            drawPath(topFace, color = color.copy(alpha = 0.95f))
            drawPath(leftFace, color = strokeColor, style = Stroke(strokeWidth * 0.85f))
            drawPath(rightFace, color = strokeColor, style = Stroke(strokeWidth * 0.85f))
            drawPath(topFace, color = strokeColor, style = Stroke(strokeWidth * 0.85f))
        }
        NodeShape3D.DIAMOND -> {
            val path = Path().apply {
                moveTo(center.x, center.y - radius * 1.18f)
                lineTo(center.x + radius * 1.0f, center.y)
                lineTo(center.x, center.y + radius * 1.18f)
                lineTo(center.x - radius * 1.0f, center.y)
                close()
            }
            drawPath(path, color = color)
            drawPath(path, color = strokeColor, style = Stroke(strokeWidth))
            drawLine(strokeColor.copy(alpha = 0.45f), Offset(center.x - radius * 1.0f, center.y), Offset(center.x + radius * 1.0f, center.y), strokeWidth = 1.2f)
        }
        NodeShape3D.PRISM -> {
            val path = Path().apply {
                for (i in 0..5) {
                    val a = (PI / 3.0 * i - PI / 6.0)
                    val px = center.x + (cos(a) * radius * 1.05).toFloat()
                    val py = center.y + (sin(a) * radius * 1.05).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(path, color = color)
            drawPath(path, color = strokeColor, style = Stroke(strokeWidth))
        }
    }
}
