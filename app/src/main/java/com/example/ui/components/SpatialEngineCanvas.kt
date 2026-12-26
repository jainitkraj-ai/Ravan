package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.RavanBgNavy
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderGlow
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

data class SpatialPart(
    val name: String,
    val note: String,
    val spec: String,
    val zOffset: Float,
    val radiusFactor: Float,
    val color: Color,
    val segs: Int = 20
)

enum class SpatialModelType(val label: String, val parts: List<SpatialPart>) {
    ELECTRIC_MOTOR(
        label = "Motor",
        parts = listOf(
            SpatialPart("Outer Casing", "Protective aluminum stator housing with cooling fins.", "6061-T6 Alloy • IP54", -1.4f, 0.94f, RavanBorderGlow, 24),
            SpatialPart("Stator Coils", "3-phase copper windings creating rotating magnetic flux.", "380V AC • 4-Pole", -0.5f, 0.72f, RavanBlue, 18),
            SpatialPart("Rotor Core", "Laminated shaft core spinning inside the magnetic field.", "1,800 RPM nominal", 0.4f, 0.48f, RavanCyan, 16),
            SpatialPart("Drive Gear", "Planetary reduction ring converting RPM into torque.", "Ratio 4.5:1 • Steel", 1.3f, 0.62f, RavanBlueSoft, 12)
        )
    ),
    QUANTUM_CORE(
        label = "Atom",
        parts = listOf(
            SpatialPart("Nucleus Core", "Dense cluster of protons and neutrons at center.", "Strong nuclear force", 0f, 0.24f, RavanCyan, 14),
            SpatialPart("Inner Shell", "First electron energy orbital ring (1s/2s).", "Max 2 e⁻", -0.55f, 0.56f, RavanGreen, 28),
            SpatialPart("Mid Shell", "Tilted orbital valence shell driving bonding.", "Max 8 e⁻", 0.1f, 0.80f, RavanBlueSoft, 32),
            SpatialPart("Outer Field", "Outer probability shell interacting with photons.", "Excited state", 0.65f, 1.02f, RavanBorderGlow, 36)
        )
    ),
    TURBO_FAN(
        label = "Turbine",
        parts = listOf(
            SpatialPart("Intake Cowling", "Aerodynamic nacelle funneling airflow smoothly.", "CF-composite ring", -1.4f, 0.96f, RavanBorderGlow, 24),
            SpatialPart("Fan Blades", "High-bypass swept blades accelerating cold air.", "Titanium • 22 blades", -0.6f, 0.84f, RavanCyan, 22),
            SpatialPart("Compressor", "Multi-stage ring increasing core air pressure.", "Ratio 28:1", 0.35f, 0.58f, RavanBlue, 16),
            SpatialPart("Exhaust Cone", "Nozzle directing thrust along central axis.", "Inconel heat shield", 1.3f, 0.38f, RavanBlueSoft, 14)
        )
    )
}

/**
 * On-Demand 3D Spatial Breakdown Canvas (Requirement 11).
 * Honest hardware note: renders interactive 3D models on phone screen — not free-air holograms.
 */
@Composable
fun SpatialEngineInspectorCard(modifier: Modifier = Modifier) {
    var activeModel by remember { mutableStateOf(SpatialModelType.ELECTRIC_MOTOR) }
    var yaw by remember { mutableFloatStateOf(0.55f) }
    var pitch by remember { mutableFloatStateOf(0.32f) }
    var explode by remember { mutableFloatStateOf(0.45f) }
    var autoSpin by remember { mutableStateOf(true) }
    var selectedPartIndex by remember(activeModel) { mutableStateOf(1) }
    var showBlueprintPhoto by remember { mutableStateOf(false) }

    val selectedPart = activeModel.parts.getOrElse(selectedPartIndex) { activeModel.parts.first() }

    LaunchedEffect(autoSpin, showBlueprintPhoto) {
        while (autoSpin && !showBlueprintPhoto) {
            yaw += 0.016f
            delay(32)
        }
    }

    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "3D / AR Spatial Lab",
                        style = MaterialTheme.typography.titleLarge,
                        color = RavanTextPrimary
                    )
                    Text(
                        text = "Drag to spin • Switch models • Explode layers",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextSecondary
                    )
                }
                Row {
                    IconButton(
                        onClick = { autoSpin = !autoSpin },
                        modifier = Modifier.testTag("spatial_autospin_toggle")
                    ) {
                        Icon(
                            imageVector = if (autoSpin) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (autoSpin) "Pause auto-spin" else "Start auto-spin",
                            tint = RavanCyan
                        )
                    }
                    IconButton(
                        onClick = {
                            yaw = 0.55f
                            pitch = 0.32f
                            explode = 0.45f
                        },
                        modifier = Modifier.testTag("spatial_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset 3D view",
                            tint = RavanTextSecondary
                        )
                    }
                }
            }

            // Model selector + Cutaway toggle
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SpatialModelType.entries.forEach { model ->
                    FilterChip(
                        selected = !showBlueprintPhoto && activeModel == model,
                        onClick = {
                            showBlueprintPhoto = false
                            activeModel = model
                        },
                        label = { Text(model.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RavanBlue.copy(alpha = 0.25f),
                            selectedLabelColor = RavanCyan
                        )
                    )
                }
                FilterChip(
                    selected = showBlueprintPhoto,
                    onClick = { showBlueprintPhoto = true },
                    label = { Text("Cutaway") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RavanBlue.copy(alpha = 0.25f),
                        selectedLabelColor = RavanCyan
                    )
                )
            }

            if (showBlueprintPhoto) {
                RavanAsyncDrawable(
                    resId = R.drawable.img_spatial_diagram_1798264147783,
                    contentDescription = "Electric motor cutaway technical diagram",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(245.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(RavanBgNavy)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { autoSpin = false }
                            ) { change, dragAmount ->
                                change.consume()
                                yaw += dragAmount.x * 0.012f
                                pitch = (pitch + dragAmount.y * 0.01f).coerceIn(-1.05f, 1.05f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val baseR = size.minDimension * 0.31f

                        fun project(x: Float, y: Float, z: Float): Offset {
                            val cosY = cos(yaw)
                            val sinY = sin(yaw)
                            val rx = x * cosY - z * sinY
                            val rz1 = x * sinY + z * cosY
                            val cosP = cos(pitch)
                            val sinP = sin(pitch)
                            val ry = y * cosP - rz1 * sinP
                            val rz2 = y * sinP + rz1 * cosP
                            val scale = 420f / (420f + rz2 * 90f)
                            return Offset(cx + rx * scale, cy + ry * scale)
                        }

                        // Subtle horizon reference grid floor for true 3D depth
                        val gridY = baseR * 1.15f
                        val gridHalf = baseR * 1.6f
                        for (g in -3..3) {
                            val pos = (g / 3f) * gridHalf
                            drawLine(
                                color = RavanBorderSubtle.copy(alpha = 0.25f),
                                start = project(pos, gridY, -gridHalf),
                                end = project(pos, gridY, gridHalf),
                                strokeWidth = 1f
                            )
                            drawLine(
                                color = RavanBorderSubtle.copy(alpha = 0.25f),
                                start = project(-gridHalf, gridY, pos),
                                end = project(gridHalf, gridY, pos),
                                strokeWidth = 1f
                            )
                        }

                        // Central axis line
                        drawLine(
                            color = RavanCyan.copy(alpha = 0.32f),
                            start = project(0f, 0f, -baseR * 1.9f),
                            end = project(0f, 0f, baseR * 1.9f),
                            strokeWidth = 2f
                        )

                        // Render active model layers
                        activeModel.parts.forEachIndexed { idx, part ->
                            val isSelected = idx == selectedPartIndex
                            val r = baseR * part.radiusFactor
                            val ringAlpha = if (isSelected) 0.96f else 0.4f
                            val strokeW = if (isSelected) 3.4f else 1.5f
                            val segs = part.segs

                            if (activeModel == SpatialModelType.QUANTUM_CORE) {
                                // Tilted spherical-orbital rings
                                val tilt = idx * 0.85f
                                val pts = (0 until segs).map { i ->
                                    val a = (2.0 * Math.PI * i / segs).toFloat()
                                    val lx = cos(a) * r
                                    val ly = sin(a) * r * sin(tilt)
                                    val lz = sin(a) * r * cos(tilt)
                                    project(lx, ly, lz + part.zOffset * explode * baseR * 0.4f)
                                }
                                for (i in 0 until segs) {
                                    drawLine(part.color.copy(alpha = ringAlpha), pts[i], pts[(i + 1) % segs], strokeWidth = strokeW)
                                }
                                if (idx == 0) {
                                    drawCircle(
                                        color = RavanCyan.copy(alpha = 0.85f),
                                        radius = 12f,
                                        center = project(0f, 0f, 0f)
                                    )
                                } else {
                                    val electronAngle = yaw * (1.8f + idx * 0.6f)
                                    val ex = cos(electronAngle) * r
                                    val ey = sin(electronAngle) * r * sin(tilt)
                                    val ez = sin(electronAngle) * r * cos(tilt)
                                    drawCircle(
                                        color = part.color,
                                        radius = if (isSelected) 7f else 5f,
                                        center = project(ex, ey, ez + part.zOffset * explode * baseR * 0.4f)
                                    )
                                }
                            } else {
                                // Cylindrical / turbine stage wireframe
                                val zCenter = part.zOffset * baseR * (0.45f + explode * 0.9f)
                                val depth = baseR * 0.24f
                                val frontPts = (0 until segs).map { i ->
                                    val a = (2.0 * Math.PI * i / segs).toFloat()
                                    project(cos(a) * r, sin(a) * r, zCenter + depth)
                                }
                                val backPts = (0 until segs).map { i ->
                                    val a = (2.0 * Math.PI * i / segs).toFloat()
                                    project(cos(a) * r, sin(a) * r, zCenter - depth)
                                }
                                for (i in 0 until segs) {
                                    val next = (i + 1) % segs
                                    drawLine(part.color.copy(alpha = ringAlpha), frontPts[i], frontPts[next], strokeWidth = strokeW)
                                    drawLine(part.color.copy(alpha = ringAlpha * 0.62f), backPts[i], backPts[next], strokeWidth = strokeW * 0.85f)
                                    if (activeModel == SpatialModelType.TURBO_FAN && idx == 1) {
                                        // Turbine swept blade spokes
                                        val hub = project(0f, 0f, zCenter)
                                        drawLine(part.color.copy(alpha = ringAlpha * 0.78f), hub, frontPts[i], strokeWidth = 1.6f)
                                    } else if (i % 3 == 0) {
                                        drawLine(part.color.copy(alpha = ringAlpha * 0.68f), frontPts[i], backPts[i], strokeWidth = strokeW * 0.8f)
                                    }
                                }
                            }

                            // Callout marker dot & leader line on selected layer
                            if (isSelected) {
                                val targetPt = if (activeModel == SpatialModelType.QUANTUM_CORE) {
                                    project(0f, -r * 0.6f, part.zOffset * explode * baseR * 0.4f)
                                } else {
                                    project(r * 0.72f, -r * 0.72f, part.zOffset * baseR * (0.45f + explode * 0.9f))
                                }
                                val anchorPt = Offset(
                                    x = (targetPt.x + 28f).coerceAtMost(size.width - 28f),
                                    y = (targetPt.y - 22f).coerceAtLeast(24f)
                                )
                                drawCircle(
                                    color = RavanCyan.copy(alpha = 0.28f),
                                    radius = 14f,
                                    center = targetPt,
                                    style = Stroke(width = 2f)
                                )
                                drawCircle(color = RavanCyan, radius = 4f, center = targetPt)
                                drawLine(RavanCyan.copy(alpha = 0.85f), targetPt, anchorPt, strokeWidth = 2f)
                            }
                        }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = selectedPart.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = RavanCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "Phone-screen 3D • Drag to spin",
                        style = MaterialTheme.typography.labelSmall,
                        color = RavanTextMuted,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    )
                }
            }

            // Explode Slider
            Column {
                Text(
                    text = "Explode Assembly: ${(explode * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = RavanTextSecondary
                )
                Slider(
                    value = explode,
                    onValueChange = { explode = it },
                    colors = SliderDefaults.colors(
                        thumbColor = RavanCyan,
                        activeTrackColor = RavanBlue
                    )
                )
            }

            // Part selector chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                activeModel.parts.forEachIndexed { idx, part ->
                    val active = selectedPartIndex == idx
                    Surface(
                        color = if (active) RavanBlue.copy(alpha = 0.25f) else RavanSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (active) RavanCyan else RavanBorderSubtle),
                        onClick = { selectedPartIndex = idx },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = part.name.split(" ").first(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) RavanCyan else RavanTextSecondary,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        )
                    }
                }
            }

            Surface(
                color = RavanSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = selectedPart.name, style = MaterialTheme.typography.titleMedium, color = RavanCyan)
                        Text(text = selectedPart.spec, style = MaterialTheme.typography.labelSmall, color = RavanGreen)
                    }
                    Text(text = selectedPart.note, style = MaterialTheme.typography.bodySmall, color = RavanTextSecondary)
                }
            }
        }
    }
}
