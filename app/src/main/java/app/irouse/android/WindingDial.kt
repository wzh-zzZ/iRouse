package app.irouse.android

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val DialRadius = .432f

/** Capture only clockwise pulls on the orange crown. Nothing commits until lift at twelve. */
@Composable
internal fun Modifier.windToStart(onTurn: (Float?) -> Unit, start: () -> Unit): Modifier {
    val launch by rememberUpdatedState(start)
    val change by rememberUpdatedState(onTurn)
    val feedback = LocalHapticFeedback.current
    return pointerInput(feedback) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) * DialRadius
            val crown = center - Offset(0f, radius)
            if ((down.position - crown).getDistance() > 32.dp.toPx()) return@awaitEachGesture
            val pull = awaitHorizontalTouchSlopOrCancellation(down.id) { event, _ ->
                if (event.position.x > down.position.x) event.consume()
            } ?: return@awaitEachGesture
            val dial = Winding()
            fun track(position: Offset): Boolean {
                val fromCenter = position - center
                if (fromCenter.getDistance() / radius !in .55f..1.48f) return false
                val before = (dial.turn * 4).toInt()
                if (!dial.move(angleFromTop(fromCenter.x, fromCenter.y))) return false
                change(if (dial.complete) 1f else dial.turn)
                val quarter = (dial.turn * 4).toInt()
                if (quarter in 1..3 && quarter > before) {
                    feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                return true
            }
            try {
                var valid = track(pull.position)
                val released = drag(pull.id) { event ->
                    if (event.id != pull.id || !track(event.position)) valid = false
                    event.consume()
                }
                if (valid && released && dial.complete) {
                    feedback.performHapticFeedback(HapticFeedbackType.Confirm)
                    launch()
                }
            } finally {
                change(null)
            }
        }
    }
}

internal fun DrawScope.dialPoint(radius: Float, turn: Float, distance: Float = 1f): Offset {
    val angle = 2 * PI * (turn - .25f)
    return center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius * distance)
}

/** The crown lays down a warm filament. Only gesture updates or a short launch pulse redraw it. */
internal fun DrawScope.windingLight(
    radius: Float, turn: Float, strength: Float, accent: Color, pulse: Float, dark: Boolean,
) {
    val sun = if (dark) Color(0xFFFFCD6B) else Color(0xFFFF922D)
    val tip = dialPoint(radius, turn)
    val halo = radius * (.20f + .15f * strength)
    drawCircle(Brush.radialGradient(listOf(sun.copy(alpha = .47f), sun.copy(alpha = 0f)), tip, halo),
        halo, tip)
    if (strength > 0f) {
        val gold = Color(0xFFFFD66E)
        val inset = center - Offset(radius, radius)
        val diameter = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)
        drawArc(Brush.sweepGradient(listOf(sun, gold, sun, gold, sun)), -90f, turn * 360f,
            false, inset, diameter, alpha = strength, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
        for (index in 1..12) {
            val behind = index / 155f
            if (behind >= turn) break
            val spot = dialPoint(radius, turn - behind, 1f + sin(index * 2.4f) * .11f)
            drawCircle(sun.copy(alpha = strength * (1f - index / 13f)), 2.dp.toPx(), spot)
        }
    } else if (pulse > 0f) {
        drawCircle(sun.copy(alpha = pulse * .58f), radius * (1f + .11f * pulse), style = Stroke(2.dp.toPx()))
    } else {
        // A short clockwise arrow is the visual invitation to pick up the crown.
        val orbit = radius * 1.107f
        drawArc(accent, -82f, 23f, false, center - Offset(orbit, orbit),
            androidx.compose.ui.geometry.Size(orbit * 2f, orbit * 2f),
            style = Stroke(1.65.dp.toPx(), cap = StrokeCap.Round))
        val point = dialPoint(orbit, 31f / 360f)
        drawLine(accent, point, point - Offset(2.dp.toPx(), 7.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round)
        drawLine(accent, point, point - Offset(7.dp.toPx(), -1.8.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round)
    }
}

/** At the end of a work round the crown follows a curved path into the four-round counter. */
internal fun DrawScope.sunCounter(
    radius: Float, count: Int, landing: Float, ink: Color, empty: Color, face: Color,
) {
    val spacing = radius * .218f
    fun slot(index: Int) = center + Offset((index - 1.5f) * spacing, .445f * radius)
    val flying = landing < 1f && count > 0
    for (i in 0..3) {
        val point = slot(i)
        val filled = i < count && (!flying || i < count - 1)
        val r = .042f * radius
        if (filled) {
            drawCircle(ink, r, point)
            for (ray in 0..7) {
                val angle = ray * PI / 4
                val offset = Offset(cos(angle).toFloat(), sin(angle).toFloat()) * r
                drawLine(ink, point + offset * 1.35f, point + offset * 1.72f, 1.2.dp.toPx(), StrokeCap.Round)
            }
        } else {
            drawCircle(empty, r, point, style = Stroke(1.6.dp.toPx()))
        }
    }
    if (!flying) return
    val target = slot(count - 1)
    fun position(p: Float): Offset {
        // Follow the outside of the digits before curling underneath them.
        val angle = PI * p * .89f
        val orbit = center + Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * radius
        val blend = EaseIntoPlace.transform(((p - .68f) / .32f).coerceIn(0f, 1f))
        return orbit + (target - orbit) * blend
    }
    for (i in 1..9) {
        val phase = (landing - .012f * i).coerceAtLeast(0f)
        drawCircle(ink.copy(alpha = .7f - .065f * i), radius * (.035f - .003f * i), position(phase))
    }
    val spot = position(landing)
    val r = radius * (.068f - landing * .024f)
    drawCircle(face, r * 1.32f, spot)
    drawCircle(ink, r, spot)
}
