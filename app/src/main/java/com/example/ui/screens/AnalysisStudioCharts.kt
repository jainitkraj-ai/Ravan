package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DataSeriesPoint
import com.example.core.KeywordWeight
import com.example.core.KnowledgeGraphResult
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RavanAmber
import com.example.ui.theme.RavanBgNavy
import com.example.ui.theme.RavanBlue
import com.example.ui.theme.RavanBlueSoft
import com.example.ui.theme.RavanBorderSubtle
import com.example.ui.theme.RavanCyan
import com.example.ui.theme.RavanGreen
import com.example.ui.theme.RavanRed
import com.example.ui.theme.RavanSurface
import com.example.ui.theme.RavanSurfaceElevated
import com.example.ui.theme.RavanTextMuted
import com.example.ui.theme.RavanTextPrimary
import com.example.ui.theme.RavanTextSecondary
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StudioMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RavanSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.7.sp),
                color = RavanTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun KeywordWeightChart(
    keywords: List<KeywordWeight>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RavanBgNavy,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                text = "TF-IDF KEYWORD WEIGHTS",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, letterSpacing = 0.8.sp),
                color = RavanCyan
            )
            keywords.take(8).forEach { kw ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = kw.term,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = RavanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.32f)
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.54f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(RavanSurfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(kw.score.coerceIn(0.06f, 1f))
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(RavanCyan.copy(alpha = 0.85f))
                        )
                    }
                    Text(
                        text = "x${kw.count}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = RavanTextSecondary,
                        modifier = Modifier.weight(0.14f)
                    )
                }
            }
        }
    }
}

@Composable
fun DataDistributionChart(
    points: List<DataSeriesPoint>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RavanBgNavy,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SERIES & OUTLIER PLOT",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, letterSpacing = 0.8.sp),
                    color = RavanCyan
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(RavanBlueSoft, "Normal")
                    LegendDot(RavanAmber, "Outlier")
                }
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                if (points.isEmpty()) return@Canvas
                val maxV = points.maxOf { it.value }.coerceAtLeast(1.0)
                val minV = points.minOf { it.value }.coerceAtMost(0.0)
                val range = (maxV - minV).coerceAtLeast(1.0)
                val count = points.size.coerceAtLeast(1)
                val slot = size.width / count
                val barW = (slot * 0.56f).coerceAtMost(36f)
                val padTop = 14f
                val padBottom = 14f
                val chartH = size.height - padTop - padBottom

                // Horizontal grid lines
                for (g in 0..3) {
                    val y = padTop + (chartH * g / 3f)
                    drawLine(
                        color = RavanBorderSubtle.copy(alpha = 0.35f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                }

                val trendPath = Path()
                points.forEachIndexed { idx, pt ->
                    val norm = ((pt.value - minV) / range).toFloat().coerceIn(0f, 1f)
                    val barH = (chartH * norm).coerceAtLeast(6f)
                    val x = idx * slot + (slot - barW) / 2f
                    val y = padTop + (chartH - barH)
                    val barColor = if (pt.isOutlier) RavanAmber else RavanBlue
                    drawRoundRect(
                        color = barColor.copy(alpha = 0.85f),
                        topLeft = Offset(x, y),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    val cx = x + barW / 2f
                    if (idx == 0) trendPath.moveTo(cx, y) else trendPath.lineTo(cx, y)
                }

                if (points.size >= 2) {
                    drawPath(
                        path = trendPath,
                        color = RavanCyan.copy(alpha = 0.9f),
                        style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
fun KnowledgeGraphCanvas(
    graph: KnowledgeGraphResult,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RavanBgNavy,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RavanBorderSubtle),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VAULT KNOWLEDGE GRAPH",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, letterSpacing = 0.8.sp),
                    color = RavanCyan
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendDot(RavanCyan, "Note")
                    LegendDot(RavanGreen, "Project")
                    LegendDot(RavanAmber, "Task")
                }
            }
            if (graph.nodes.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(170.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Add memory notes, projects, or tasks to visualize live keyword links.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RavanTextMuted
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.minDimension * 0.37f
                    val visibleNodes = graph.nodes.take(16)
                    val positions = visibleNodes.mapIndexed { idx, node ->
                        val angle = (2.0 * Math.PI * idx / visibleNodes.size) - Math.PI / 2.0
                        val ringFactor = if (node.type == "Project") 0.55f else 1f
                        node.id to Offset(
                            x = cx + (cos(angle) * r * ringFactor).toFloat(),
                            y = cy + (sin(angle) * r * ringFactor).toFloat()
                        )
                    }.toMap()

                    // Subtle orbital ring
                    drawCircle(
                        color = RavanBorderSubtle.copy(alpha = 0.3f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1f)
                    )

                    // Draw edges
                    graph.edges.forEach { edge ->
                        val a = positions[edge.fromId] ?: return@forEach
                        val b = positions[edge.toId] ?: return@forEach
                        drawLine(
                            color = RavanCyan.copy(alpha = (0.2f + edge.strength * 0.6f).coerceIn(0.2f, 0.85f)),
                            start = a,
                            end = b,
                            strokeWidth = 1.5f + edge.strength * 3f
                        )
                    }

                    // Draw nodes
                    visibleNodes.forEach { node ->
                        val pos = positions[node.id] ?: return@forEach
                        val c = when (node.type) {
                            "Project" -> RavanGreen
                            "Task" -> RavanAmber
                            "Correction" -> RavanRed
                            "Answer" -> RavanBlueSoft
                            else -> RavanCyan
                        }
                        drawCircle(color = c.copy(alpha = 0.22f), radius = 16f, center = pos)
                        drawCircle(color = c, radius = 8f, center = pos)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = RavanTextSecondary
        )
    }
}
