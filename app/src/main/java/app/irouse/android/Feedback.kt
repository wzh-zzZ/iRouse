package app.irouse.android

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun ChallengeKey(label: String, done: Boolean, modifier: Modifier, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalMotionEnabled.current
    val source = remember { MutableInteractionSource() }
    val light = animateFloatAsState(if (done) 1f else 0f, if (motion) tween(330) else snap(), label = "Digit earned")
    val background by animateColorAsState(if (done) colors.primaryContainer else colors.surfaceVariant,
        if (motion) tween(190) else snap(), label = "Digit background")
    Box(modifier.pressFeedback(source).clip(RoundedCornerShape(19.dp)).background(background)
        .clickable(source, null, enabled = !done, role = Role.Button, onClick = click)
        .heightIn(min = 65.dp).padding(6.dp), contentAlignment = Alignment.Center) {
        Text(label, Modifier.graphicsLayer {
            val lift = sin(light.value * PI).toFloat()
            scaleX = 1f + lift * .15f
            scaleY = scaleX
        }, style = MaterialTheme.typography.headlineMedium,
            color = if (done) colors.onPrimaryContainer else colors.onSurface)
        if (done) Canvas(Modifier.align(Alignment.TopEnd).size(16.dp)) {
            val p = light.value
            val ink = colors.primary
            drawCircle(ink, size.width * .46f * p)
            val a = Offset(size.width * .27f, center.y)
            val b = Offset(size.width * .44f, size.height * .67f)
            val c = Offset(size.width * .75f, size.height * .34f)
            drawLine(colors.onPrimary, a, a + (b - a) * (p * 2f).coerceAtMost(1f), 1.65.dp.toPx(), StrokeCap.Round)
            if (p > .5f) drawLine(colors.onPrimary, b, b + (c - b) * (2f * p - 1f), 1.65.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun TaskSun(checked: Boolean, description: String, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dawn = LocalDawn.current
    val motion = LocalMotionEnabled.current
    val haptic = LocalHapticFeedback.current
    val phase = animateFloatAsState(if (checked) 1f else 0f,
        if (motion) tween(if (checked) 440 else 175, easing = EaseIntoPlace) else snap(), label = "Task sunrise")
    val interaction = remember { MutableInteractionSource() }
    Canvas(Modifier.size(48.dp).pressFeedback(interaction).semantics { contentDescription = description }
        .toggleable(checked, interaction, null, role = Role.Checkbox) {
            if (it) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            toggle()
        }) {
        val p = phase.value
        val burst = sin(p * PI).toFloat()
        val r = size.width * (.214f + burst * .035f)
        drawCircle(colors.primary, r, style = Stroke(1.9.dp.toPx()))
        if (p <= 0f) return@Canvas
        drawCircle(colors.primary, r * p)
        for (i in 0..7) {
            val a = PI * (i / 4f + (1f - p) * .14f)
            val ray = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(dawn.sun.copy(alpha = p), center + ray * (r * 1.32f),
                center + ray * (r * (1.59f + burst * .27f)), 1.85.dp.toPx(), StrokeCap.Round)
        }
        val joint = center + Offset(-.15f, .35f) * r
        val start = center - Offset(.52f, .03f) * r
        drawLine(colors.onPrimary, start, start + (joint - start) * (p * 2f).coerceAtMost(1f),
            2.dp.toPx(), StrokeCap.Round)
        if (p > .5f) drawLine(colors.onPrimary, joint, joint + Offset(.72f, -.77f) * (r * (p * 2f - 1f)),
            2.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
internal fun ListeningMark(playing: Boolean) {
    val motion = LocalMotionEnabled.current
    val colors = MaterialTheme.colorScheme
    val phase = if (motion && playing) rememberInfiniteTransition(label = "Ringtone preview").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1180, easing = LinearEasing)), label = "Waveform") else null
    Canvas(Modifier.size(34.dp)) {
        drawCircle(colors.primaryContainer)
        val w = size.width
        if (!playing) {
            drawPath(Path().apply {
                moveTo(w * .4f, w * .29f)
                lineTo(w * .73f, w * .5f)
                lineTo(w * .4f, w * .71f)
                close()
            }, colors.onPrimaryContainer)
        } else for (i in 0..4) {
            val a = (phase?.value ?: 0f) * 2f * PI + i * 1.66
            val h = (.13f + .075f * sin(a).toFloat()) * w
            val mid = center + Offset((i - 2) * .095f * w, 0f)
            drawLine(colors.onPrimaryContainer, mid - Offset(0f, h), mid + Offset(0f, h), w * .055f, StrokeCap.Round)
        }
    }
}
