package com.orqen.harness.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// A file-tree path is always relative and cannot collide with this lazy-list key.
internal const val WORKSPACE_RANGE_HEADER = "/transfer-selection-actions"

private data class RangeInput(
    val ordered: List<String>,
    val selected: Set<String>,
    val onSelected: (Set<String>) -> Unit,
)

/** Keep the gesture on the list itself: the start row can scroll out of composition. */
@Composable
internal fun workspaceRangeDrag(
    enabled: Boolean,
    projectKey: Any?,
    list: LazyListState,
    ordered: List<String>,
    selected: Set<String>,
    onSelected: (Set<String>) -> Unit,
): Modifier {
    val input by rememberUpdatedState(RangeInput(ordered, selected, onSelected))
    val direction = LocalLayoutDirection.current
    if (!enabled) return Modifier
    return Modifier.pointerInput(projectKey, list, direction) {
        val far = 68.dp.toPx()
        val near = 14.dp.toPx()
        val edge = 56.dp.toPx()
        val step = 21.dp.toPx()
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val distance = if (direction == LayoutDirection.Ltr) size.width - down.position.x else down.position.x
                if (distance !in near..far) return@awaitEachGesture
                val initial = input
                val range = WorkspaceRangeSelection(initial.ordered, initial.selected)
                fun rowAt(pointer: Float, nearest: Boolean): String? {
                    val layout = list.layoutInfo
                    val y = pointer - layout.beforeContentPadding
                    val pinnedEnd = layout.visibleItemsInfo.firstOrNull { it.key == WORKSPACE_RANGE_HEADER }
                        ?.let { it.offset + it.size } ?: layout.viewportStartOffset
                    if (!nearest && y < pinnedEnd) return null
                    val rows = layout.visibleItemsInfo.filter {
                        val key = it.key as? String
                        key != null && range.selectable(key) && it.offset + it.size > pinnedEnd
                    }
                    val row = rows.firstOrNull { y >= it.offset && y < it.offset + it.size } ?: if (nearest) {
                        rows.minByOrNull { abs(y - (it.offset + it.size / 2f)) }
                    } else null
                    return row?.key as? String
                }
                val anchor = rowAt(down.position.y, nearest = false) ?: return@awaitEachGesture
                down.consume()
                var last = anchor
                var y = down.position.y
                range.range(anchor, anchor)?.let(initial.onSelected)
                fun selectAtPointer() {
                    val next = rowAt(y, nearest = true) ?: return
                    if (next != last) {
                        last = next
                        range.range(anchor, next)?.let(initial.onSelected)
                    }
                }
                val autoScroll = launch {
                    while (true) {
                        delay(16)
                        val layout = list.layoutInfo
                        val top = layout.visibleItemsInfo.firstOrNull { it.key == WORKSPACE_RANGE_HEADER }
                            ?.let { (it.offset + it.size + layout.beforeContentPadding).coerceAtLeast(0) } ?: 0
                        val bottom = size.height - edge
                        val topEdge = (top + edge).coerceAtMost(bottom)
                        val speed = when {
                            y < topEdge -> -((topEdge - y) / edge).coerceIn(0f, 1f)
                            y > bottom -> ((y - bottom) / edge).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        val moved = speed != 0f && list.scrollBy(speed * step) != 0f
                        if (moved) selectAtPointer()
                    }
                }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.isConsumed) break
                        y = change.position.y
                        change.consume()
                        selectAtPointer()
                    }
                } finally {
                    autoScroll.cancel()
                }
            }
        }
    }
}
