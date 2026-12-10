package dev.zelect0r.zamr.ui

import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Vertical accent-colored scrollbar for a [LazyListState] that fades out
 * shortly after scrolling stops. Drawn manually so it works with any
 * Compose foundation version (no scrollbar API dependency).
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

    val layout = state.layoutInfo
    val viewportH = layout.viewportSize.height.toFloat()
    val items = layout.visibleItemsInfo
    val total = layout.totalItemsCount.coerceAtLeast(1)
    val avgItemH = if (items.isEmpty()) viewportH else items.sumOf { it.size }.toFloat() / items.size.toFloat()
    val totalContentH = total * avgItemH
    val thumbH = if (totalContentH > viewportH) {
        (viewportH * viewportH / totalContentH).coerceIn(48f, viewportH)
    } else {
        0f
    }
    val firstItem = items.firstOrNull()
    val progress = if (firstItem == null || thumbH == 0f) 0f else {
        val pos = (firstItem.index.toFloat() * avgItemH + firstItem.offset.toFloat()) /
            (totalContentH - viewportH)
        pos.coerceIn(0f, 1f)
    }
    val y = progress * (viewportH - thumbH)

    if (thumbH > 0f) {
        Box(
            modifier
                .fillMaxHeight()
                .width(6.dp)
                .padding(horizontal = 1.dp)
                .drawBehind {
                    if (alpha.value > 0.01f) {
                        val thickness = 4.dp.toPx()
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
}
