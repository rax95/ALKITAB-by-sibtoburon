package com.example.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Android 17 / Material 3 Expressive motion physics tokens.
 * Spatial springs govern bounds, scale, and position with subtle physical bounce;
 * Effects springs govern opacity, color, and tonal shifts without overshoot.
 */
object ExpressiveMotion {
    const val DAMPING_SPATIAL_FAST = 0.72f
    const val DAMPING_SPATIAL_DEFAULT = 0.78f
    const val DAMPING_SPATIAL_GENTLE = 0.85f

    fun <T> spatialFast(): FiniteAnimationSpec<T> = spring(
        dampingRatio = DAMPING_SPATIAL_FAST,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> spatialDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = DAMPING_SPATIAL_DEFAULT,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> spatialGentle(): FiniteAnimationSpec<T> = spring(
        dampingRatio = DAMPING_SPATIAL_GENTLE,
        stiffness = Spring.StiffnessLow
    )

    fun <T> effectsDefault(): FiniteAnimationSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
}

/**
 * Tactile spring compression feedback on pointer down that never consumes clicks from children.
 */
fun Modifier.expressivePressScale(
    enabled: Boolean = true,
    pressedScale: Float = 0.975f
): Modifier = composed {
    if (!enabled) return@composed this
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = ExpressiveMotion.spatialFast(),
        label = "expressive_press_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                isPressed = true
                waitForUpOrCancellation(pass = PointerEventPass.Initial)
                isPressed = false
            }
        }
}
