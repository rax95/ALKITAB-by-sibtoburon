package com.example.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Combines a two-finger vertical swipe (up or down) fullscreen toggle with smooth
 * two-finger pinch-to-zoom font scaling while keeping single-finger horizontal
 * chapter swiping, vertical scrolling, and verse taps uninterrupted.
 */
@Composable
fun Modifier.bibleReaderGestures(
    onTwoFingerVerticalSwipe: () -> Unit,
    onPinchZoomStep: (zoomFactor: Float) -> Unit,
    onPinchStart: () -> Unit = {},
    onPinchEnd: () -> Unit = {}
): Modifier {
    val latestTwoFingerSwipe by rememberUpdatedState(onTwoFingerVerticalSwipe)
    val latestPinchStep by rememberUpdatedState(onPinchZoomStep)
    val latestPinchStart by rememberUpdatedState(onPinchStart)
    val latestPinchEnd by rememberUpdatedState(onPinchEnd)

    return this.pointerInput(Unit) {
        val touchSlop = viewConfiguration.touchSlop
        val swipeThresholdPx = maxOf(touchSlop * 4f, 48.dp.toPx())
        val pinchActivationThreshold = 0.08f
        val maxZoomDriftForSwipe = 0.14f
        val verticalDominanceRatio = 1.35f

        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

            var maxPointersSeen = 1
            var cumulativeZoom = 1f
            var cumulativePanX = 0f
            var cumulativePanY = 0f
            var pinchingThisGesture = false
            var swipeTriggeredThisGesture = false

            do {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val activeChanges = event.changes.filter { it.pressed }
                if (activeChanges.size > maxPointersSeen) {
                    maxPointersSeen = activeChanges.size
                }

                if (activeChanges.size >= 2) {
                    if (swipeTriggeredThisGesture) {
                        event.changes.forEach { it.consume() }
                        continue
                    }

                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    cumulativeZoom *= zoom
                    cumulativePanX += pan.x
                    cumulativePanY += pan.y

                    val absPanX = abs(cumulativePanX)
                    val absPanY = abs(cumulativePanY)
                    val zoomDelta = abs(cumulativeZoom - 1f)

                    val isVerticalSwipe = !pinchingThisGesture &&
                        maxPointersSeen == 2 &&
                        absPanY >= swipeThresholdPx &&
                        absPanY > absPanX * verticalDominanceRatio &&
                        zoomDelta < maxZoomDriftForSwipe

                    if (isVerticalSwipe) {
                        swipeTriggeredThisGesture = true
                        event.changes.forEach { it.consume() }
                        latestTwoFingerSwipe()
                        continue
                    }

                    if (!pinchingThisGesture && zoomDelta > pinchActivationThreshold && absPanY < swipeThresholdPx) {
                        pinchingThisGesture = true
                        latestPinchStart()
                    }

                    if (pinchingThisGesture) {
                        if (abs(zoom - 1f) > 0.004f) {
                            latestPinchStep(zoom)
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })

            if (pinchingThisGesture) {
                latestPinchEnd()
            }
        }
    }
}
