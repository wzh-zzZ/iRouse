package app.irouse.android

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.IntOffset

internal val LocalMotionEnabled = compositionLocalOf { true }
internal val EaseIntoPlace = CubicBezierEasing(.2f, .75f, .25f, 1f)

internal fun pageTransition(distance: Int, motion: Boolean): ContentTransform {
    if (!motion) return ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)
    val position = spring(stiffness = 640f, visibilityThreshold = IntOffset(1, 1))
    val enter = fadeIn(tween(190, easing = EaseIntoPlace)) + slideInHorizontally(position) { distance }
    val exit = fadeOut(tween(115)) + slideOutHorizontally(position) { -distance / 2 }
    return ContentTransform(enter, exit, targetContentZIndex = 1f, sizeTransform = null)
}

internal fun fadeTransition(motion: Boolean): ContentTransform =
    if (motion) ContentTransform(fadeIn(tween(155, easing = EaseIntoPlace)), fadeOut(tween(90)),
        targetContentZIndex = 1f, sizeTransform = null)
    else ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)

@Composable
internal fun Modifier.pressFeedback(interactions: MutableInteractionSource): Modifier {
    if (!LocalMotionEnabled.current) return this
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) .973f else 1f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh,
            visibilityThreshold = .0005f),
        label = "Press",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

internal fun Modifier.visiblePage(current: Boolean): Modifier {
    if (current) return this
    // The departing page can still be drawn, but only the destination accepts input.
    return clearAndSetSemantics { hideFromAccessibility() }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
}
