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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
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
    val position = spring(dampingRatio = .91f, stiffness = 530f, visibilityThreshold = IntOffset(1, 1))
    val enter = fadeIn(tween(215, easing = EaseIntoPlace)) + slideInHorizontally(position) { distance }
    val exit = fadeOut(tween(105)) + slideOutHorizontally(position) { -distance / 2 }
    return ContentTransform(enter, exit, targetContentZIndex = 1f, sizeTransform = null)
}

internal fun fadeTransition(motion: Boolean): ContentTransform =
    if (motion) ContentTransform(fadeIn(tween(185, easing = EaseIntoPlace)), fadeOut(tween(90)),
        targetContentZIndex = 1f, sizeTransform = null)
    else ContentTransform(EnterTransition.None, ExitTransition.None, sizeTransform = null)

@Composable
internal fun Modifier.pressFeedback(interactions: MutableInteractionSource): Modifier {
    if (!LocalMotionEnabled.current) return this
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) .964f else 1f,
        spring(dampingRatio = if (pressed) 1f else .73f, stiffness = if (pressed) 1150f else 540f,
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

/** A brief lift on insertion. The final layout and its actions are live from the first frame. */
@Composable
internal fun Modifier.entrance(key: Any, rise: Int = 7): Modifier {
    if (!LocalMotionEnabled.current) return this
    val phase = androidx.compose.runtime.remember(key) { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(key) {
        phase.animateTo(1f, tween(340, easing = EaseIntoPlace))
    }
    return graphicsLayer {
        alpha = .25f + phase.value * .75f
        translationY = (1f - phase.value) * rise * density
        scaleX = .981f + .019f * phase.value
        scaleY = scaleX
    }
}

/** The window motion scale may arrive after the first frame, especially on Android 11. */
@Composable
internal fun animationsAllowed(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val key = android.provider.Settings.Global.ANIMATOR_DURATION_SCALE
    fun enabled() = android.provider.Settings.Global.getFloat(resolver, key, 1f) > 0f
    val allowed = remember(resolver) { mutableStateOf(enabled()) }
    LifecycleResumeEffect(resolver) {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { allowed.value = enabled() }
        }
        resolver.registerContentObserver(android.provider.Settings.Global.getUriFor(key), false, observer)
        allowed.value = enabled()
        onPauseOrDispose { resolver.unregisterContentObserver(observer) }
    }
    return allowed.value
}
