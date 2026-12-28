package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.RavanCyan

/**
 * Draws a sleek, non-overlapping vertical scrollbar thumb on any [ScrollState]
 * container. Automatically hides when the content fits without scrolling, and
 * smoothly brightens while actively scrolling.
 */
fun Modifier.ravanVerticalScrollbar(
    state: ScrollState,
    color: Color = RavanCyan,
    width: Dp = 4.dp,
    endPadding: Dp = 4.dp
): Modifier = composed {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 0.78f else 0.34f,
        animationSpec = tween(durationMillis = if (state.isScrollInProgress) 120 else 500),
        label = "v_scrollbar_alpha"
    )
    drawWithContent {
        drawContent()
        val maxVal = state.maxValue
        if (maxVal <= 0 || size.height <= 0f) return@drawWithContent

        val strokePx = width.toPx()
        val padPx = endPadding.toPx()
        val trackHeight = size.height - 12.dp.toPx()
        if (trackHeight <= 24f) return@drawWithContent

        val topPad = 6.dp.toPx()
        val totalContent = maxVal + size.height
        val rawThumb = (size.height / totalContent) * trackHeight
        val minThumb = 30.dp.toPx().coerceAtMost(trackHeight * 0.5f)
        val thumbHeight = rawThumb.coerceIn(minThumb, trackHeight)
        val fraction = (state.value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
        val thumbTop = topPad + fraction * (trackHeight - thumbHeight)
        val x = size.width - strokePx - padPx
        val corner = CornerRadius(strokePx / 2f, strokePx / 2f)

        drawRoundRect(
            color = color.copy(alpha = (alpha * 0.22f)),
            topLeft = Offset(x, topPad),
            size = Size(strokePx, trackHeight),
            cornerRadius = corner
        )
        drawRoundRect(
            color = color.copy(alpha = alpha),
            topLeft = Offset(x, thumbTop),
            size = Size(strokePx, thumbHeight),
            cornerRadius = corner
        )
    }
}

/**
 * Draws a sleek, non-overlapping vertical scrollbar thumb on any [LazyListState]
 * container when items overflow the viewport.
 */
fun Modifier.ravanLazyVerticalScrollbar(
    state: LazyListState,
    color: Color = RavanCyan,
    width: Dp = 4.dp,
    endPadding: Dp = 2.dp
): Modifier = composed {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 0.78f else 0.34f,
        animationSpec = tween(durationMillis = if (state.isScrollInProgress) 120 else 500),
        label = "lazy_scrollbar_alpha"
    )
    drawWithContent {
        drawContent()
        val layoutInfo = state.layoutInfo
        val totalItems = layoutInfo.totalItemsCount
        val visibleItems = layoutInfo.visibleItemsInfo
        if (totalItems <= 0 || visibleItems.isEmpty()) return@drawWithContent

        val canScroll = state.canScrollForward || state.canScrollBackward
        if (!canScroll) return@drawWithContent

        val strokePx = width.toPx()
        val padPx = endPadding.toPx()
        val topPad = 6.dp.toPx()
        val trackHeight = size.height - 12.dp.toPx()
        if (trackHeight <= 24f) return@drawWithContent

        val visibleCount = visibleItems.size.toFloat()
        val avgItemSize = visibleItems.map { it.size }.average().toFloat().coerceAtLeast(1f)
        val estimatedFirst = state.firstVisibleItemIndex * avgItemSize + state.firstVisibleItemScrollOffset
        val estimatedTotal = (totalItems * avgItemSize).coerceAtLeast(size.height + 1f)

        val rawThumb = (visibleCount / totalItems.toFloat()) * trackHeight
        val minThumb = 30.dp.toPx().coerceAtMost(trackHeight * 0.5f)
        val thumbHeight = rawThumb.coerceIn(minThumb, trackHeight)
        val maxOffset = (estimatedTotal - size.height).coerceAtLeast(1f)
        val fraction = (estimatedFirst / maxOffset).coerceIn(0f, 1f)
        val thumbTop = topPad + fraction * (trackHeight - thumbHeight)
        val x = size.width - strokePx - padPx
        val corner = CornerRadius(strokePx / 2f, strokePx / 2f)

        drawRoundRect(
            color = color.copy(alpha = (alpha * 0.22f)),
            topLeft = Offset(x, topPad),
            size = Size(strokePx, trackHeight),
            cornerRadius = corner
        )
        drawRoundRect(
            color = color.copy(alpha = alpha),
            topLeft = Offset(x, thumbTop),
            size = Size(strokePx, thumbHeight),
            cornerRadius = corner
        )
    }
}

/**
 * Draws a subtle bottom horizontal scroll indicator for horizontally scrollable rows/tabs
 * when content overflows screen width.
 */
fun Modifier.ravanHorizontalScrollbar(
    state: ScrollState,
    color: Color = RavanCyan,
    height: Dp = 2.5.dp
): Modifier = composed {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 0.75f else 0.30f,
        animationSpec = tween(durationMillis = if (state.isScrollInProgress) 120 else 500),
        label = "h_scrollbar_alpha"
    )
    drawWithContent {
        drawContent()
        val maxVal = state.maxValue
        if (maxVal <= 0 || size.width <= 0f) return@drawWithContent

        val barH = height.toPx()
        val padH = 12.dp.toPx()
        val trackW = size.width - padH * 2f
        if (trackW <= 24f) return@drawWithContent

        val totalW = maxVal + size.width
        val thumbW = ((size.width / totalW) * trackW).coerceIn(28.dp.toPx(), trackW)
        val fraction = (state.value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
        val thumbLeft = padH + fraction * (trackW - thumbW)
        val y = size.height - barH
        val corner = CornerRadius(barH / 2f, barH / 2f)

        drawRoundRect(
            color = color.copy(alpha = alpha * 0.2f),
            topLeft = Offset(padH, y),
            size = Size(trackW, barH),
            cornerRadius = corner
        )
        drawRoundRect(
            color = color.copy(alpha = alpha),
            topLeft = Offset(thumbLeft, y),
            size = Size(thumbW, barH),
            cornerRadius = corner
        )
    }
}
