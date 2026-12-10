package dev.zelect0r.zamr.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Vertical accent-colored scrollbar for a [LazyListState] that fades out
 * shortly after scrolling stops. Drawn manually so it works with any
 * Compose foundation version (no scrollbar API dependency).
 *
 * The scroll position is estimated from the visible items. Those estimates
 * change in small steps at item boundaries, so the drawn thumb chases the
 * target continuously instead of jumping — this makes it glide smoothly.
 */
@Composable
fun FadingAccentScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    val scrolling by remember { derivedStateOf { state.isScrollInProgress } }
    val alpha = remember { Animatable(0f) }
    val primary = MaterialTheme.colorScheme.primary
    LaunchedEffect(scrolling) {
        if (scrolling) {
            alpha.snapTo(1f)
        } else {
            delay(400)
            alpha.animateTo(0f, tween(durationMillis = 250))
        }
    }

    // 0..1 scroll progress and thumb height in pixels, chased smoothly.
    val progress = remember(state) { Animatable(0f) }
    val thumbHeight = remember(state) { Animatable(0f) }
    LaunchedEffect(state) {
        snapshotFlow { scrollbarTargets(state) }.collect { target ->
            launch {
                progress.animateTo(target.progress, tween(durationMillis = 70, easing = LinearEasing))
            }
            launch {
                thumbHeight.animateTo(target.thumbHeightPx, tween(durationMillis = 70, easing = LinearEasing))
            }
        }
    }

    Box(
        modifier
            .fillMaxHeight()
            .width(6.dp)
            .padding(horizontal = 1.dp)
            .drawBehind {
                val thumbH = thumbHeight.value
                if (alpha.value > 0.01f && thumbH > 0f) {
                    val thickness = 4.dp.toPx()
                    val y = progress.value * (size.height - thumbH)
                    drawRoundRect(
                        color = primary.copy(alpha = 0.65f * alpha.value),
                        topLeft = Offset(size.width / 2f - thickness / 2f, y),
                        size = Size(thickness, thumbH),
                        cornerRadius = CornerRadius(thickness / 2f),
                    )
                }
            },
    )
}

private data class ScrollbarTargets(val progress: Float, val thumbHeightPx: Float)

private fun scrollbarTargets(state: LazyListState): ScrollbarTargets {
    val layout = state.layoutInfo
    val viewportH = layout.viewportSize.height.toFloat()
    val items = layout.visibleItemsInfo
    val total = layout.totalItemsCount.coerceAtLeast(1)
    if (viewportH <= 0f || items.isEmpty()) return ScrollbarTargets(0f, 0f)
    val avgItemH = items.sumOf { it.size }.toFloat() / items.size.toFloat()
    val totalContentH = total * avgItemH
    if (totalContentH <= viewportH) return ScrollbarTargets(0f, 0f)
    val thumbH = (viewportH * viewportH / totalContentH).coerceIn(48f, viewportH)

    // firstVisibleItemScrollOffset updates for every scrolled pixel, unlike the
    // item-level offsets in layoutInfo, so the thumb can move continuously.
    val index = state.firstVisibleItemIndex
    val scrollOffset = state.firstVisibleItemScrollOffset.toFloat()
    val itemH = items.firstOrNull { it.index == index }?.size?.toFloat()?.takeIf { it > 0f }
        ?: avgItemH
    val continuousIndex = index + (scrollOffset / itemH).coerceIn(0f, 1f)
    val pos = (continuousIndex * avgItemH) / (totalContentH - viewportH)
    return ScrollbarTargets(pos.coerceIn(0f, 1f), thumbH)
}
