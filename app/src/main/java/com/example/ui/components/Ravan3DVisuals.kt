package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.core.RavanStatus
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private data class V3(val x: Float, val y: Float, val z: Float)
private data class P2(val x: Float, val y: Float, val z: Float, val scale: Float)

private fun normalize(v: V3): V3 {
    val len = hypot(hypot(v.x, v.y), v.z).coerceAtLeast(1e-5f)
    return V3(v.x / len, v.y / len, v.z / len)
}

private fun rotateXY(v: V3, yaw: Float, pitch: Float): V3 {
    val cy = cos(yaw)
    val sy = sin(yaw)
    val cx = cos(pitch)
    val sx = sin(pitch)
    val x1 = v.x * cy - v.z * sy
    val z1 = v.x * sy + v.z * cy
    val y2 = v.y * cx - z1 * sx
    val z2 = v.y * sx + z1 * cx
    return V3(x1, y2, z2)
}

private fun project(v: V3, cx: Float, cy: Float, radius: Float, fov: Float = 3.6f): P2 {
    val persp = fov / (fov - v.z).coerceAtLeast(1.1f)
    return P2(
        x = cx + v.x * radius * persp,
        y = cy + v.y * radius * persp,
        z = v.z,
        scale = persp
    )
}

private fun cross(a: V3, b: V3): V3 = V3(
    x = a.y * b.z - a.z * b.y,
    y = a.z * b.x - a.x * b.z,
    z = a.x * b.y - a.y * b.x
)

private fun sub(a: V3, b: V3): V3 = V3(a.x - b.x, a.y - b.y, a.z - b.z)

// Normalized icosahedron vertices & 20 triangular faces
private val IcoVertices: List<V3> = run {
    val phi = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
    listOf(
        V3(-1f, phi, 0f), V3(1f, phi, 0f), V3(-1f, -phi, 0f), V3(1f, -phi, 0f),
        V3(0f, -1f, phi), V3(0f, 1f, phi), V3(0f, -1f, -phi), V3(0f, 1f, -phi),
        V3(phi, 0f, -1f), V3(phi, 0f, 1f), V3(-phi, 0f, -1f), V3(-phi, 0f, 1f)
    ).map { normalize(it) }
}

private val IcoFaces: List<Triple<Int, Int, Int>> = listOf(
    Triple(0, 11, 5), Triple(0, 5, 1), Triple(0, 1, 7), Triple(0, 7, 10), Triple(0, 10, 11),
    Triple(1, 5, 9), Triple(5, 11, 4), Triple(11, 10, 2), Triple(10, 7, 6), Triple(7, 1, 8),
    Triple(3, 9, 4), Triple(3, 4, 2), Triple(3, 2, 6), Triple(3, 6, 8), Triple(3, 8, 9),
    Triple(4, 9, 5), Triple(2, 4, 11), Triple(6, 2, 10), Triple(8, 6, 7), Triple(9, 8, 1)
)

private val OctaVertices: List<V3> = listOf(
    V3(0f, -1f, 0f), V3(1f, 0f, 0f), V3(0f, 0f, 1f),
    V3(-1f, 0f, 0f), V3(0f, 0f, -1f), V3(0f, 1f, 0f)
)

private val OctaFaces: List<Triple<Int, Int, Int>> = listOf(
    Triple(0, 2, 1), Triple(0, 3, 2), Triple(0, 4, 3), Triple(0, 1, 4),
    Triple(5, 1, 2), Triple(5, 2, 3), Triple(5, 3, 4), Triple(5, 4, 1)
)

private val OrbitParticles: List<V3> = List(22) { idx ->
    val t = idx.toFloat() / 22f
    val theta = t * (PI.toFloat() * 2f) * 3f
    val phi = (t - 0.5f) * PI.toFloat() * 0.9f
    val r = 1.28f + (idx % 4) * 0.14f
    V3(
        x = r * cos(phi) * cos(theta),
        y = r * sin(phi) * 0.85f,
        z = r * cos(phi) * sin(theta)
    )
}

/**
 * Interactive real-time 3D holographic geodesic core powered by Compose Canvas.
 * Drag to orbit freely; animates smoothly with state energy and live audio RMS.
 */
@Composable
fun RavanHoloCore3D(
    status: RavanStatus,
    rmsLevel: Float = 0f,
    isOnlineMode: Boolean = false,
    interactive: Boolean = true,
    modifier: Modifier = Modifier
) {
    var userYaw by remember { mutableFloatStateOf(0f) }
    var userPitch by remember { mutableFloatStateOf(0.28f) }

    val transition = rememberInfiniteTransition(label = "holo_core_3d")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "core_spin"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val speedMul = when (status) {
        RavanStatus.THINKING -> 2.1f
        RavanStatus.LISTENING -> 1.5f
        RavanStatus.SEEING_SCREEN, RavanStatus.DOING_TASK -> 1.35f
        else -> 1f
    }
    val energyColor = when {
        status == RavanStatus.THINKING -> RavanCyan
        status == RavanStatus.LISTENING -> RavanBlueSoft
        status == RavanStatus.DOING_TASK || status == RavanStatus.SEEING_SCREEN -> RavanGreen
        isOnlineMode -> RavanBlueSoft
        else -> RavanCyan
    }
    val audioBoost = (rmsLevel.coerceIn(0f, 1f)) * 0.16f

    val dragModifier = if (interactive) {
        Modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                userYaw += dragAmount.x * 0.012f
                userPitch = (userPitch + dragAmount.y * 0.012f).coerceIn(-1.25f, 1.25f)
            }
        }
    } else Modifier

    Canvas(modifier = modifier.then(dragModifier)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val minDim = min(w, h)
        val baseRadius = minDim * 0.30f * (pulse * 0.96f + audioBoost)
        val yaw = spin * speedMul + userYaw
        val pitch = userPitch + sin(spin) * 0.14f

        // 1. Volumetric radial aura behind the core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    energyColor.copy(alpha = 0.32f + audioBoost * 0.4f),
                    RavanBlue.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = minDim * 0.56f
            ),
            radius = minDim * 0.56f,
            center = Offset(cx, cy)
        )

        // 2. Depth-sorted ambient 3D particles
        val projectedParticles = OrbitParticles.mapIndexed { idx, v ->
            val rot = rotateXY(v, -yaw * 0.55f + idx * 0.03f, pitch * 0.6f)
            project(rot, cx, cy, baseRadius * 1.15f)
        }.sortedBy { it.z }
        for (p in projectedParticles) {
            val depthAlpha = ((p.z + 1.6f) / 3.2f).coerceIn(0.18f, 0.92f)
            drawCircle(
                color = energyColor.copy(alpha = depthAlpha * 0.72f),
                radius = (1.6f * p.scale).coerceIn(1f, 3.4f),
                center = Offset(p.x, p.y)
            )
        }

        // 3. Back halves of 3 gyroscopic orbital rings
        drawGyroRing3D(cx, cy, baseRadius * 1.24f, yaw * 0.9f, 0.55f, energyColor, 0.34f, frontOnly = false)
        drawGyroRing3D(cx, cy, baseRadius * 1.42f, -yaw * 0.6f, -0.82f, RavanBlueSoft, 0.25f, frontOnly = false)
        drawGyroRing3D(cx, cy, baseRadius * 1.08f, yaw * 1.3f, 1.15f, RavanGreen, 0.28f, frontOnly = false)

        // 4. Inner counter-rotating octahedron nucleus
        val lightDir = normalize(V3(-0.45f, -0.65f, 0.78f))
        val innerTransformed = OctaVertices.map { rotateXY(it, -yaw * 1.6f, -pitch * 1.2f) }
        val innerProjected = innerTransformed.map { project(it, cx, cy, baseRadius * 0.50f) }
        val innerSorted = OctaFaces.map { face ->
            val v0 = innerTransformed[face.first]
            val v1 = innerTransformed[face.second]
            val v2 = innerTransformed[face.third]
            val n = normalize(cross(sub(v1, v0), sub(v2, v0)))
            val avgZ = (v0.z + v1.z + v2.z) / 3f
            Triple(face, n, avgZ)
        }.sortedBy { it.third }

        val path = Path()
        for ((face, n, _) in innerSorted) {
            val p0 = innerProjected[face.first]
            val p1 = innerProjected[face.second]
            val p2 = innerProjected[face.third]
            val lambert = (n.x * lightDir.x + n.y * lightDir.y + n.z * lightDir.z).coerceIn(0f, 1f)
            path.reset()
            path.moveTo(p0.x, p0.y)
            path.lineTo(p1.x, p1.y)
            path.lineTo(p2.x, p2.y)
            path.close()
            drawPath(
                path = path,
                color = energyColor.copy(alpha = 0.28f + lambert * 0.42f)
            )
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.16f + lambert * 0.35f),
                style = Stroke(width = 1.1f)
            )
        }

        // 5. Outer glass-shaded geodesic icosahedron
        val outerTransformed = IcoVertices.map { rotateXY(it, yaw, pitch) }
        val outerProjected = outerTransformed.map { project(it, cx, cy, baseRadius) }
        val outerSorted = IcoFaces.map { face ->
            val v0 = outerTransformed[face.first]
            val v1 = outerTransformed[face.second]
            val v2 = outerTransformed[face.third]
            val n = normalize(cross(sub(v1, v0), sub(v2, v0)))
            val avgZ = (v0.z + v1.z + v2.z) / 3f
            Triple(face, n, avgZ)
        }.sortedBy { it.third }

        for ((face, n, avgZ) in outerSorted) {
            val p0 = outerProjected[face.first]
            val p1 = outerProjected[face.second]
            val p2 = outerProjected[face.third]
            val lambert = (n.x * lightDir.x + n.y * lightDir.y + n.z * lightDir.z).coerceIn(0f, 1f)
            val isFront = avgZ >= 0f
            val fillAlpha = if (isFront) 0.14f + lambert * 0.26f else 0.05f
            val edgeAlpha = if (isFront) 0.42f + lambert * 0.48f else 0.16f
            path.reset()
            path.moveTo(p0.x, p0.y)
            path.lineTo(p1.x, p1.y)
            path.lineTo(p2.x, p2.y)
            path.close()
            drawPath(
                path = path,
                color = (if (lambert > 0.55f) Color(0xFF7CEEFF) else RavanBlue).copy(alpha = fillAlpha)
            )
            drawPath(
                path = path,
                color = energyColor.copy(alpha = edgeAlpha),
                style = Stroke(width = if (isFront) 1.55f else 0.85f)
            )
        }

        // 6. Specular glowing vertices on front hemisphere
        for (i in outerTransformed.indices) {
            val v = outerTransformed[i]
            if (v.z > 0.12f) {
                val p = outerProjected[i]
                drawCircle(
                    color = Color.White.copy(alpha = (v.z * 0.85f).coerceIn(0.25f, 0.92f)),
                    radius = (2.1f * p.scale).coerceIn(1.5f, 3.6f),
                    center = Offset(p.x, p.y)
                )
            }
        }

        // 7. Front halves of gyroscopic orbital rings + bright photon satellites
        drawGyroRing3D(cx, cy, baseRadius * 1.24f, yaw * 0.9f, 0.55f, energyColor, 0.78f, frontOnly = true)
        drawGyroRing3D(cx, cy, baseRadius * 1.42f, -yaw * 0.6f, -0.82f, RavanBlueSoft, 0.62f, frontOnly = true)
        drawGyroRing3D(cx, cy, baseRadius * 1.08f, yaw * 1.3f, 1.15f, RavanGreen, 0.65f, frontOnly = true)
    }
}

private fun DrawScope.drawGyroRing3D(
    cx: Float,
    cy: Float,
    radius: Float,
    yaw: Float,
    tiltX: Float,
    color: Color,
    alpha: Float,
    frontOnly: Boolean
) {
    val segments = 48
    var prev: P2? = null
    for (i in 0..segments) {
        val ang = (i.toFloat() / segments) * (PI.toFloat() * 2f)
        val raw = V3(cos(ang), 0f, sin(ang))
        val rotated = rotateXY(raw, yaw, tiltX)
        val pt = project(rotated, cx, cy, radius)
        if (prev != null) {
            val midZ = (prev.z + pt.z) * 0.5f
            if ((frontOnly && midZ >= 0f) || (!frontOnly && midZ < 0f)) {
                drawLine(
                    color = color.copy(alpha = alpha),
                    start = Offset(prev.x, prev.y),
                    end = Offset(pt.x, pt.y),
                    strokeWidth = if (frontOnly) 1.9f else 1.1f,
                    cap = StrokeCap.Round
                )
            }
        }
        prev = pt
    }
    // Bright orbiting satellite dot
    val satAngle = yaw * 1.6f
    val satRotated = rotateXY(V3(cos(satAngle), 0f, sin(satAngle)), yaw, tiltX)
    if ((frontOnly && satRotated.z >= 0f) || (!frontOnly && satRotated.z < 0f)) {
        val sat = project(satRotated, cx, cy, radius)
        drawCircle(
            color = color.copy(alpha = if (frontOnly) 0.35f else 0.16f),
            radius = 7.5f * sat.scale,
            center = Offset(sat.x, sat.y)
        )
        drawCircle(
            color = Color.White.copy(alpha = if (frontOnly) 0.95f else 0.45f),
            radius = 2.6f * sat.scale,
            center = Offset(sat.x, sat.y)
        )
    }
}

/**
 * Compact rotating 3D octahedron badge used in Local Models & Tools hero banners.
 */
@Composable
fun RavanMiniCrystal3D(
    accent: Color = RavanCyan,
    secondary: Color = RavanBlue,
    active: Boolean = true,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "mini_crystal_3d")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 7_500 else 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mini_angle"
    )
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(size.width, size.height) * 0.38f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(cx, cy),
                radius = min(size.width, size.height) * 0.52f
            ),
            radius = min(size.width, size.height) * 0.52f,
            center = Offset(cx, cy)
        )

        val light = normalize(V3(-0.4f, -0.7f, 0.8f))
        val transformed = OctaVertices.map { rotateXY(it, angle, 0.35f + sin(angle) * 0.2f) }
        val projected = transformed.map { project(it, cx, cy, radius) }
        val sorted = OctaFaces.map { f ->
            val v0 = transformed[f.first]
            val v1 = transformed[f.second]
            val v2 = transformed[f.third]
            val n = normalize(cross(sub(v1, v0), sub(v2, v0)))
            Triple(f, n, (v0.z + v1.z + v2.z) / 3f)
        }.sortedBy { it.third }

        val path = Path()
        for ((f, n, avgZ) in sorted) {
            val p0 = projected[f.first]
            val p1 = projected[f.second]
            val p2 = projected[f.third]
            val lam = (n.x * light.x + n.y * light.y + n.z * light.z).coerceIn(0f, 1f)
            path.reset()
            path.moveTo(p0.x, p0.y)
            path.lineTo(p1.x, p1.y)
            path.lineTo(p2.x, p2.y)
            path.close()
            drawPath(
                path = path,
                color = (if (avgZ >= 0f) accent else secondary).copy(alpha = if (avgZ >= 0f) 0.25f + lam * 0.4f else 0.12f)
            )
            drawPath(
                path = path,
                color = accent.copy(alpha = if (avgZ >= 0f) 0.85f else 0.25f),
                style = Stroke(width = 1.4f)
            )
        }
    }
}

/**
 * Subtle 3D perspective horizon grid & volumetric glow backdrop for obsidian screens.
 */
@Composable
fun RavanAmbientDepthBackdrop(
    accent: Color = RavanCyan,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val horizonY = h * 0.62f

        // Volumetric corner glow pools
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.09f), Color.Transparent),
                center = Offset(w * 0.85f, h * 0.12f),
                radius = w * 0.65f
            ),
            radius = w * 0.65f,
            center = Offset(w * 0.85f, h * 0.12f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(RavanBlue.copy(alpha = 0.08f), Color.Transparent),
                center = Offset(w * 0.12f, h * 0.46f),
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = Offset(w * 0.12f, h * 0.46f)
        )

        // Subtle perspective receding floor grid near bottom half
        val vanishX = w * 0.5f
        for (i in -6..6) {
            val spread = i.toFloat() / 6f
            val endX = vanishX + spread * w * 1.15f
            drawLine(
                color = accent.copy(alpha = 0.055f),
                start = Offset(vanishX + spread * w * 0.10f, horizonY),
                end = Offset(endX, h),
                strokeWidth = 1f
            )
        }
        val rows = 8
        for (r in 1..rows) {
            val t = r.toFloat() / rows
            val y = horizonY + (h - horizonY) * (t * t)
            drawLine(
                color = accent.copy(alpha = 0.04f + t * 0.05f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }
    }
}

/**
 * Diagonal luminous specular rim brush for 3D glassmorphic cards.
 */
fun ravanGlassBorderBrush(accent: Color = RavanCyan, alpha: Float = 0.55f): Brush =
    Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = (alpha * 0.42f).coerceIn(0.08f, 0.35f)),
            accent.copy(alpha = alpha),
            RavanBlue.copy(alpha = alpha * 0.32f),
            Color.Transparent
        )
    )
