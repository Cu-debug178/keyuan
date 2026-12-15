package cn.edu.haust.campusassistant.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal fun pageSwipeDirection(dxDp: Float, dyDp: Float, elapsedMs: Long): Int = when {
    abs(dxDp) < 56f || abs(dxDp) <= abs(dyDp) * 1.45f -> 0
    elapsedMs > 650 && abs(dxDp) < 96f -> 0
    dxDp < 0 -> 1
    else -> -1
}

internal fun Modifier.tabPageSwipe(enabled: Boolean, onStep: (Int) -> Unit): Modifier =
    if (!enabled) this else pointerInput(onStep) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            var childScrolled = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if (event.changes.count { it.pressed } > 1) break
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.position != change.previousPosition && change.isConsumed && change.pressed) childScrolled = true
                if (!change.pressed) {
                    if (!childScrolled) {
                        val delta = change.position - down.position
                        val unit = 1.dp.toPx()
                        val direction = pageSwipeDirection(delta.x / unit, delta.y / unit, change.uptimeMillis - down.uptimeMillis)
                        if (direction != 0) onStep(direction)
                    }
                    break
                }
            }
        }
    }
