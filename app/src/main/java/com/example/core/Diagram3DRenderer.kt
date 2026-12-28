package com.example.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)
private data class ProjPt(val sx: Float, val sy: Float, val depth: Float, val scale: Float)

private data class ShadedFace(
    val points: List<ProjPt>,
    val avgDepth: Float,
    val fillArgb: Int,
    val strokeArgb: Int,
    val strokeWidth: Float
)

/**
 * Shared true-3D perspective renderer using Android Canvas.
 * Used identically for the live viewport, full-screen viewer, and high-res PNG downloads.
 */
object Diagram3DRenderer {

    fun drawScene(
        canvas: Canvas,
        width: Float,
        height: Float,
        title: String,
        nodes: List<DiagramNode3D>,
        edges: List<DiagramEdge3D>,
        yaw: Float,
        pitch: Float,
        zoom: Float,
        showLayers: Boolean,
        showLabels: Boolean,
        selectedNodeId: Int? = null,
        isExport: Boolean = false,
        viewMode: DiagramViewMode = if (showLayers) DiagramViewMode.EXTERIOR else DiagramViewMode.INTERIOR
    ) {
        if (width <= 2f || height <= 2f) return

        // Background gradient (deep studio obsidian navy)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, height,
                android.graphics.Color.rgb(8, 18, 36),
                android.graphics.Color.rgb(3, 7, 15),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width, height, bgPaint)

        val minDim = min(width, height)
        val cx = width / 2f
        val cy = height * (if (isExport) 0.55f else 0.53f)
        val effectiveZoom = if (viewMode == DiagramViewMode.EXPLODED) zoom * 0.84f else zoom
        val unitScale = minDim * 0.25f * effectiveZoom.coerceIn(0.42f, 2.4f)

        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosX = cos(pitch)
        val sinX = sin(pitch)

        // World Y is UP (+Y higher), +Z is toward viewer (closer), screen Y is DOWN
        fun project(v: Vec3): ProjPt {
            val rx = v.x * cosY - v.z * sinY
            val rz1 = v.x * sinY + v.z * cosY
            val wy = -v.y // flip so +Y renders higher on screen
            val ry = wy * cosX + rz1 * sinX   // positive pitch looks down from above
            val rz = -wy * sinX + rz1 * cosX  // +rz is closer to the camera
            val dist = 5.6f
            val persp = dist / (dist - rz).coerceAtLeast(1.4f)
            return ProjPt(
                sx = cx + rx * unitScale * persp,
                sy = cy + ry * unitScale * persp,
                depth = -rz, // larger depth = farther away (sorted far-to-near)
                scale = persp
            )
        }

        // Key light direction
        val lx = 0.48f
        val ly = 0.78f
        val lz = 0.40f

        fun shadeColor(
            baseArgb: Int,
            nx: Float,
            ny: Float,
            nz: Float,
            isSelected: Boolean,
            isAccent: Boolean,
            alphaOverride: Int? = null
        ): Int {
            val nLen = hypot(hypot(nx, ny), nz).coerceAtLeast(0.001f)
            val ux = nx / nLen
            val uy = ny / nLen
            val uz = nz / nLen
            val dot = (ux * lx + uy * ly + uz * lz).coerceIn(-1f, 1f)
            val brightness = (if (isAccent) 0.85f else 0.58f) + dot * 0.36f + (if (isSelected) 0.14f else 0f)
            val r = (android.graphics.Color.red(baseArgb) * brightness).toInt().coerceIn(0, 255)
            val g = (android.graphics.Color.green(baseArgb) * brightness).toInt().coerceIn(0, 255)
            val b = (android.graphics.Color.blue(baseArgb) * brightness).toInt().coerceIn(0, 255)
            return android.graphics.Color.argb(alphaOverride ?: android.graphics.Color.alpha(baseArgb), r, g, b)
        }

        // Draw subtle studio floor grid
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(38, 56, 189, 248)
            strokeWidth = (minDim * 0.0022f).coerceIn(1f, 2.2f)
        }
        val gridY = if (viewMode == DiagramViewMode.EXPLODED) -0.96f else -0.64f
        val gridExtent = 2.2f
        val steps = 6
        for (i in 0..steps) {
            val t = -gridExtent + (2f * gridExtent * i / steps)
            val pA = project(Vec3(t, gridY, -gridExtent))
            val pB = project(Vec3(t, gridY, gridExtent))
            canvas.drawLine(pA.sx, pA.sy, pB.sx, pB.sy, gridPaint)
            val pC = project(Vec3(-gridExtent, gridY, t))
            val pD = project(Vec3(gridExtent, gridY, t))
            canvas.drawLine(pC.sx, pC.sy, pD.sx, pD.sy, gridPaint)
        }

        val hasInteriorParts = nodes.any { it.role == PartRole3D.INTERIOR }
        val maxLayer = nodes.maxOfOrNull { it.layer } ?: 0

        // Choose which parts are visible per view mode
        val visibleNodes = when (viewMode) {
            DiagramViewMode.EXTERIOR -> {
                if (hasInteriorParts) nodes.filter { it.role != PartRole3D.INTERIOR } else nodes
            }
            DiagramViewMode.INTERIOR -> {
                if (hasInteriorParts) {
                    // Show site + all interior rooms, walls & furniture; hide outer opaque shell & roof!
                    nodes.filter { it.role == PartRole3D.SITE || it.role == PartRole3D.INTERIOR }
                } else if (maxLayer >= 2) {
                    nodes.filter { it.layer < maxLayer }
                } else {
                    nodes
                }
            }
            DiagramViewMode.XRAY -> nodes
            DiagramViewMode.EXPLODED -> nodes
        }
        val visibleIds = visibleNodes.map { it.id }.toSet()

        fun explodeOffset(node: DiagramNode3D): Float {
            if (viewMode != DiagramViewMode.EXPLODED) return 0f
            return when {
                hasInteriorParts -> when (node.role) {
                    PartRole3D.SITE -> -0.34f
                    PartRole3D.INTERIOR -> 0.14f
                    PartRole3D.STRUCTURE, PartRole3D.DETAIL -> 0.88f
                    PartRole3D.ROOF -> 1.48f
                }
                else -> (node.layer - maxLayer / 2f) * 0.42f
            }
        }

        val faces = mutableListOf<ShadedFace>()
        val labelTargets = mutableListOf<Triple<ProjPt, DiagramNode3D, Boolean>>()

        val strokeBase = android.graphics.Color.argb(145, 5, 14, 28)
        val strokeXray = android.graphics.Color.argb(165, 56, 189, 248)
        val strokeSel = android.graphics.Color.rgb(255, 255, 255)
        val strokeThin = (minDim * 0.0028f).coerceIn(1.2f, 3.0f)

        fun pushFace(
            verts: List<Vec3>,
            normal: Vec3,
            baseArgb: Int,
            isSelected: Boolean,
            isAccent: Boolean,
            isGhost: Boolean
        ) {
            val pts = verts.map(::project)
            val avgDepth = pts.sumOf { it.depth.toDouble() }.toFloat() / pts.size
            faces += ShadedFace(
                points = pts,
                avgDepth = avgDepth,
                fillArgb = shadeColor(
                    baseArgb,
                    normal.x,
                    normal.y,
                    normal.z,
                    isSelected,
                    isAccent,
                    alphaOverride = if (isGhost) 34 else null
                ),
                strokeArgb = when {
                    isSelected -> strokeSel
                    isGhost -> strokeXray
                    else -> strokeBase
                },
                strokeWidth = when {
                    isSelected -> strokeThin * 1.9f
                    isGhost -> strokeThin * 0.85f
                    else -> strokeThin
                }
            )
        }

        data class SphereDraw(val center: ProjPt, val radius: Float, val argb: Int, val isSelected: Boolean)
        val spheres = mutableListOf<SphereDraw>()

        visibleNodes.forEach { node ->
            val baseColor = diagram3DPalette[node.colorIndex.mod(diagram3DPalette.size)].toArgb()
            val sel = node.id == selectedNodeId
            val isGhost = viewMode == DiagramViewMode.XRAY && (
                (hasInteriorParts && (node.role == PartRole3D.STRUCTURE || node.role == PartRole3D.ROOF || node.role == PartRole3D.DETAIL)) ||
                (!hasInteriorParts)
            )
            val hx = node.scaleX / 2f
            val hy = node.scaleY / 2f
            val hz = node.scaleZ / 2f
            val x = node.x
            val y = node.y + explodeOffset(node)
            val z = node.z

            val centerPt = project(Vec3(x, y + hy * 0.4f, z))
            if (node.showLabel && (!isGhost || !hasInteriorParts)) {
                labelTargets += Triple(centerPt, node, sel)
            }

            when (node.shape) {
                NodeShape3D.CUBE -> {
                    val v000 = Vec3(x - hx, y - hy, z - hz)
                    val v100 = Vec3(x + hx, y - hy, z - hz)
                    val v110 = Vec3(x + hx, y + hy, z - hz)
                    val v010 = Vec3(x - hx, y + hy, z - hz)
                    val v001 = Vec3(x - hx, y - hy, z + hz)
                    val v101 = Vec3(x + hx, y - hy, z + hz)
                    val v111 = Vec3(x + hx, y + hy, z + hz)
                    val v011 = Vec3(x - hx, y + hy, z + hz)

                    pushFace(listOf(v010, v110, v111, v011), Vec3(0f, 1f, 0f), baseColor, sel, node.isAccent, isGhost)
                    pushFace(listOf(v000, v001, v101, v100), Vec3(0f, -1f, 0f), baseColor, sel, node.isAccent, isGhost)
                    pushFace(listOf(v001, v101, v111, v011), Vec3(0f, 0f, 1f), baseColor, sel, node.isAccent, isGhost)
                    pushFace(listOf(v100, v000, v010, v110), Vec3(0f, 0f, -1f), baseColor, sel, node.isAccent, isGhost)
                    pushFace(listOf(v101, v100, v110, v111), Vec3(1f, 0f, 0f), baseColor, sel, node.isAccent, isGhost)
                    pushFace(listOf(v000, v001, v011, v010), Vec3(-1f, 0f, 0f), baseColor, sel, node.isAccent, isGhost)
                }

                NodeShape3D.ROOF -> {
                    val b00 = Vec3(x - hx, y - hy, z - hz)
                    val b10 = Vec3(x + hx, y - hy, z - hz)
                    val b11 = Vec3(x + hx, y - hy, z + hz)
                    val b01 = Vec3(x - hx, y - hy, z + hz)
                    val ridgeL = Vec3(x - hx * 0.45f, y + hy, z)
                    val ridgeR = Vec3(x + hx * 0.45f, y + hy, z)
                    pushFace(listOf(b01, b11, ridgeR, ridgeL), Vec3(0f, 0.7f, 0.7f), baseColor, sel, false, isGhost)
                    pushFace(listOf(b10, b00, ridgeL, ridgeR), Vec3(0f, 0.7f, -0.7f), baseColor, sel, false, isGhost)
                    pushFace(listOf(b00, b01, ridgeL), Vec3(-0.8f, 0.5f, 0f), baseColor, sel, false, isGhost)
                    pushFace(listOf(b11, b10, ridgeR), Vec3(0.8f, 0.5f, 0f), baseColor, sel, false, isGhost)
                }

                NodeShape3D.DIAMOND -> {
                    val top = Vec3(x, y + hy * 1.15f, z)
                    val bot = Vec3(x, y - hy * 1.15f, z)
                    val e0 = Vec3(x + hx, y, z)
                    val e1 = Vec3(x, y, z + hz)
                    val e2 = Vec3(x - hx, y, z)
                    val e3 = Vec3(x, y, z - hz)
                    val ring = listOf(e0, e1, e2, e3)
                    for (i in 0..3) {
                        val a = ring[i]
                        val b = ring[(i + 1) % 4]
                        val mx = (a.x + b.x) / 2f - x
                        val mz = (a.z + b.z) / 2f - z
                        pushFace(listOf(a, b, top), Vec3(mx, 0.65f, mz), baseColor, sel, false, isGhost)
                        pushFace(listOf(b, a, bot), Vec3(mx, -0.65f, mz), baseColor, sel, false, isGhost)
                    }
                }

                NodeShape3D.PRISM, NodeShape3D.CYLINDER -> {
                    val sides = if (node.shape == NodeShape3D.PRISM) 6 else 12
                    val topRing = mutableListOf<Vec3>()
                    val botRing = mutableListOf<Vec3>()
                    for (i in 0 until sides) {
                        val ang = (2.0 * PI * i / sides)
                        val px = x + (cos(ang) * hx).toFloat()
                        val pz = z + (sin(ang) * hz).toFloat()
                        topRing += Vec3(px, y + hy, pz)
                        botRing += Vec3(px, y - hy, pz)
                    }
                    pushFace(topRing, Vec3(0f, 1f, 0f), baseColor, sel, false, isGhost)
                    pushFace(botRing.reversed(), Vec3(0f, -1f, 0f), baseColor, sel, false, isGhost)
                    for (i in 0 until sides) {
                        val j = (i + 1) % sides
                        val ang = (2.0 * PI * (i + 0.5) / sides)
                        pushFace(
                            listOf(botRing[i], botRing[j], topRing[j], topRing[i]),
                            Vec3(cos(ang).toFloat(), 0.1f, sin(ang).toFloat()),
                            baseColor,
                            sel,
                            false,
                            isGhost
                        )
                    }
                }

                NodeShape3D.SPHERE -> {
                    val c = project(Vec3(x, y, z))
                    val r = max(max(node.scaleX, node.scaleY), node.scaleZ) * 0.48f * unitScale * c.scale
                    spheres += SphereDraw(c, r.coerceAtLeast(8f), baseColor, sel)
                }
            }
        }

        // Depth-sort & draw all solid faces (far-to-near) + spheres interleaved smoothly
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()

        val sortedFaces = faces.sortedByDescending { it.avgDepth }
        val sortedSpheres = spheres.sortedByDescending { it.center.depth }
        var sIdx = 0

        for (face in sortedFaces) {
            while (sIdx < sortedSpheres.size && sortedSpheres[sIdx].center.depth >= face.avgDepth) {
                drawShadedSphere(canvas, sortedSpheres[sIdx].center, sortedSpheres[sIdx].radius, sortedSpheres[sIdx].argb, sortedSpheres[sIdx].isSelected)
                sIdx++
            }
            path.reset()
            path.moveTo(face.points[0].sx, face.points[0].sy)
            for (i in 1 until face.points.size) {
                path.lineTo(face.points[i].sx, face.points[i].sy)
            }
            path.close()
            fillPaint.color = face.fillArgb
            canvas.drawPath(path, fillPaint)
            strokePaint.color = face.strokeArgb
            strokePaint.strokeWidth = face.strokeWidth
            canvas.drawPath(path, strokePaint)
        }
        while (sIdx < sortedSpheres.size) {
            drawShadedSphere(canvas, sortedSpheres[sIdx].center, sortedSpheres[sIdx].radius, sortedSpheres[sIdx].argb, sortedSpheres[sIdx].isSelected)
            sIdx++
        }

        // Draw connecting 3D arrows on top so architecture & flows are super readable
        val nodeById = visibleNodes.associateBy { it.id }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val edgeTextSize = (minDim * 0.032f).coerceIn(18f, 34f)
        val edgeLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = edgeTextSize
            textAlign = Paint.Align.CENTER
            color = android.graphics.Color.rgb(125, 226, 255)
            isFakeBoldText = true
        }

        edges.forEach { edge ->
            if (edge.fromId !in visibleIds || edge.toId !in visibleIds) return@forEach
            val n1 = nodeById[edge.fromId] ?: return@forEach
            val n2 = nodeById[edge.toId] ?: return@forEach
            val p1 = project(Vec3(n1.x, n1.y + explodeOffset(n1), n1.z))
            val p2 = project(Vec3(n2.x, n2.y + explodeOffset(n2), n2.z))
            val hi = edge.fromId == selectedNodeId || edge.toId == selectedNodeId
            val color = if (hi) android.graphics.Color.rgb(34, 211, 238) else android.graphics.Color.argb(185, 96, 165, 250)
            linePaint.color = color
            linePaint.strokeWidth = (minDim * (if (hi) 0.008f else 0.005f)).coerceIn(2.5f, 7f)
            canvas.drawLine(p1.sx, p1.sy, p2.sx, p2.sy, linePaint)

            val dx = p2.sx - p1.sx
            val dy = p2.sy - p1.sy
            val len = hypot(dx, dy)
            if (len > 30f) {
                val ux = dx / len
                val uy = dy / len
                val tipX = (p1.sx + p2.sx) * 0.5f + ux * len * 0.16f
                val tipY = (p1.sy + p2.sy) * 0.5f + uy * len * 0.16f
                val head = (minDim * 0.022f).coerceIn(10f, 22f)
                val bx = tipX - ux * head
                val by = tipY - uy * head
                arrowPaint.color = color
                path.reset()
                path.moveTo(tipX, tipY)
                path.lineTo(bx - uy * head * 0.55f, by + ux * head * 0.55f)
                path.lineTo(bx + uy * head * 0.55f, by - ux * head * 0.55f)
                path.close()
                canvas.drawPath(path, arrowPaint)
            }
            if (edge.label.isNotBlank() && showLabels) {
                val mx = (p1.sx + p2.sx) / 2f
                val my = (p1.sy + p2.sy) / 2f - edgeTextSize * 0.35f
                canvas.drawText(edge.label.take(12), mx, my, edgeLabelPaint)
            }
        }

        // Crisp pill-backed labels
        if (showLabels) {
            val fontSize = (minDim * 0.036f).coerceIn(20f, 40f)
            val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = fontSize
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }

            val placedRects = mutableListOf<RectF>()
            val orderedLabels = labelTargets.sortedWith(
                compareByDescending<Triple<ProjPt, DiagramNode3D, Boolean>> { it.third }
                    .thenBy { it.first.depth }
            )
            orderedLabels.forEach { (pt, node, sel) ->
                val short = if (node.label.length > 16) node.label.take(15) + "…" else node.label
                val tw = txtPaint.measureText(short)
                val padX = fontSize * 0.45f
                val padY = fontSize * 0.25f
                val labelY = pt.sy - (node.scaleY * unitScale * 0.22f).coerceIn(10f, 48f) - fontSize * 0.4f
                val rect = RectF(
                    pt.sx - tw / 2f - padX,
                    labelY - fontSize - padY * 0.3f,
                    pt.sx + tw / 2f + padX,
                    labelY + padY
                )
                // Avoid stacking overlapping labels unless selected
                if (!sel && placedRects.any { RectF.intersects(it, rect) }) return@forEach
                placedRects += rect
                pillPaint.color = if (sel) android.graphics.Color.argb(230, 8, 52, 74) else android.graphics.Color.argb(195, 7, 14, 28)
                pillBorder.color = if (sel) android.graphics.Color.rgb(34, 211, 238) else android.graphics.Color.argb(115, 100, 116, 139)
                canvas.drawRoundRect(rect, fontSize * 0.4f, fontSize * 0.4f, pillPaint)
                canvas.drawRoundRect(rect, fontSize * 0.4f, fontSize * 0.4f, pillBorder)
                txtPaint.color = if (sel) android.graphics.Color.rgb(165, 243, 252) else android.graphics.Color.rgb(241, 245, 249)
                canvas.drawText(short, pt.sx, labelY - padY * 0.25f, txtPaint)
            }
        }

        // Subtle axis indicator in corner
        val axOrigin = OffsetPt(minDim * 0.085f, height - minDim * 0.085f)
        val axLen = minDim * 0.055f
        val axPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = (minDim * 0.005f).coerceIn(2f, 4.5f)
            strokeCap = Paint.Cap.ROUND
            textSize = (minDim * 0.028f).coerceIn(16f, 28f)
            isFakeBoldText = true
        }
        fun projAxis(v: Vec3): OffsetPt {
            val rx = v.x * cosY - v.z * sinY
            val rz1 = v.x * sinY + v.z * cosY
            val wy = -v.y
            val ry = wy * cosX + rz1 * sinX
            return OffsetPt(axOrigin.x + rx * axLen, axOrigin.y + ry * axLen)
        }
        val px = projAxis(Vec3(1f, 0f, 0f))
        val py = projAxis(Vec3(0f, 1f, 0f))
        val pz = projAxis(Vec3(0f, 0f, 1f))
        axPaint.color = android.graphics.Color.rgb(248, 113, 113)
        canvas.drawLine(axOrigin.x, axOrigin.y, px.x, px.y, axPaint)
        axPaint.color = android.graphics.Color.rgb(52, 211, 153)
        canvas.drawLine(axOrigin.x, axOrigin.y, py.x, py.y, axPaint)
        axPaint.color = android.graphics.Color.rgb(56, 189, 248)
        canvas.drawLine(axOrigin.x, axOrigin.y, pz.x, pz.y, axPaint)

        // Export header & footer when saving PNG
        if (isExport) {
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 48f
                isFakeBoldText = true
                color = android.graphics.Color.rgb(241, 245, 249)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 26f
                color = android.graphics.Color.rgb(125, 211, 252)
            }
            canvas.drawText(title.ifBlank { "RAVAN 3D Diagram" }, 56f, 76f, titlePaint)
            canvas.drawText("${nodes.size} parts  •  ${edges.size} links", 56f, 112f, subPaint)

            val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 22f
                textAlign = Paint.Align.RIGHT
                color = android.graphics.Color.argb(165, 148, 163, 184)
            }
            canvas.drawText("RAVAN 3D Studio", width - 48f, height - 38f, footPaint)
        }
    }

    private data class OffsetPt(val x: Float, val y: Float)

    private fun drawShadedSphere(
        canvas: Canvas,
        center: ProjPt,
        radius: Float,
        baseArgb: Int,
        isSelected: Boolean
    ) {
        val hiR = (android.graphics.Color.red(baseArgb) + 75).coerceAtMost(255)
        val hiG = (android.graphics.Color.green(baseArgb) + 75).coerceAtMost(255)
        val hiB = (android.graphics.Color.blue(baseArgb) + 75).coerceAtMost(255)
        val loR = (android.graphics.Color.red(baseArgb) * 0.42f).toInt()
        val loG = (android.graphics.Color.green(baseArgb) * 0.42f).toInt()
        val loB = (android.graphics.Color.blue(baseArgb) * 0.42f).toInt()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(
                center.sx - radius * 0.30f,
                center.sy - radius * 0.30f,
                radius * 1.35f,
                intArrayOf(
                    android.graphics.Color.rgb(hiR, hiG, hiB),
                    baseArgb,
                    android.graphics.Color.rgb(loR, loG, loB)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(center.sx, center.sy, radius, paint)
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = if (isSelected) android.graphics.Color.WHITE else android.graphics.Color.argb(110, 5, 14, 28)
            strokeWidth = if (isSelected) 4.5f else 2f
        }
        canvas.drawCircle(center.sx, center.sy, radius, outline)
    }

    fun renderToBitmap(
        title: String,
        nodes: List<DiagramNode3D>,
        edges: List<DiagramEdge3D>,
        yaw: Float,
        pitch: Float,
        zoom: Float,
        showLayers: Boolean,
        showLabels: Boolean,
        viewMode: DiagramViewMode = DiagramViewMode.EXTERIOR,
        width: Int = 1600,
        height: Int = 1200
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawScene(
            canvas = canvas,
            width = width.toFloat(),
            height = height.toFloat(),
            title = title,
            nodes = nodes,
            edges = edges,
            yaw = yaw,
            pitch = pitch,
            zoom = zoom,
            showLayers = showLayers,
            showLabels = showLabels,
            selectedNodeId = null,
            isExport = true,
            viewMode = viewMode
        )
        return bitmap
    }
}
