package app.irouse.android

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sin

/** A tap has no effect on the alarm draft. The animation is idle until the next tap. */
@Composable
internal fun LakeVisitor(id: Int, night: Boolean, modifier: Modifier) {
    if (id == 0) return
    val motion = LocalMotionEnabled.current
    val phase = remember { Animatable(1f) }
    LaunchedEffect(id, motion) {
        phase.snapTo(if (motion) 0f else if (id % 2 == 1) .41f else 1f)
        if (motion) phase.animateTo(1f, tween(1540, easing = LinearEasing))
    }
    Canvas(modifier) {
        val t = phase.value
        if (t >= 1f) return@Canvas
        for (i in 0..2) {
            val p = (t - .125f * i) / .73f
            if (p <= 0f || p >= 1f) continue
            if (night) meteor(p, i) else goldfish(p, i)
        }
    }
}

private fun DrawScope.meteor(p: Float, index: Int) {
    val head = Offset(size.width * (.95f - p * .85f - .085f * index), size.height * (.1f + p * .33f + index * .064f))
    val tail = head + Offset(size.width * .21f, -size.height * .082f)
    val strength = sin(p * PI).toFloat()
    val shine = Color(0xFFFFFAE3).copy(alpha = strength)
    drawLine(Brush.linearGradient(listOf(shine, shine.copy(alpha = 0f)), head, tail), head, tail,
        2.dp.toPx(), StrokeCap.Round)
    drawCircle(Brush.radialGradient(listOf(shine, shine.copy(alpha = 0f)), head, 15.dp.toPx()), 15.dp.toPx(), head)
    val r = 5.dp.toPx() * strength
    drawLine(shine, head - Offset(0f, r), head + Offset(0f, r), 1.6.dp.toPx())
    drawLine(shine, head - Offset(r, 0f), head + Offset(r, 0f), 1.6.dp.toPx())
}

private fun DrawScope.goldfish(p: Float, index: Int) {
    val w = size.width
    val h = size.height
    val scale = 1f - index * .18f
    val water = h * (.738f + index * .028f)
    val u = (p / .76f).coerceAtMost(1f)
    val r = h * .056f * scale
    val x = w * (.295f + .41f * u)
    val y = water - 4f * u * (1f - u) * h * .34f * scale
    val angle = atan2(1.36f * h * scale * (2f * u - 1f), w * .41f)
    if (u < 1f) translate(x, y) {
        rotate(Math.toDegrees(angle.toDouble()).toFloat(), Offset.Zero) {
            val orange = Color(0xFFFF7929)
            val fin = sin(10f * PI * u).toFloat() * r * .38f
            drawPath(Path().apply {
                moveTo(-r * .5f, 0f)
                lineTo(-r * 1.82f, fin - .72f * r)
                lineTo(-r * 1.51f, fin)
                lineTo(-r * 1.82f, fin + .72f * r)
                close()
            }, orange)
            drawOval(Brush.verticalGradient(listOf(orange, Color(0xFFFFAF34), Color(0xFFFFF4C3)), -r * .64f, r * .64f),
                Offset(-r, -r * .62f), Size(2f * r, r * 1.24f))
            drawCircle(Color.White, r * .19f, Offset(.5f * r, -.13f * r))
            drawCircle(Color(0xFF363660), r * .10f, Offset(.55f * r, -.12f * r))
        }
    }
    for (launch in listOf(true, false)) {
        val s = if (launch) p * 2.5f else (p - .73f) * 3.7f
        if (s !in 0f..1f) continue
        val splash = Offset(w * if (launch) .295f else .705f, water)
        val reach = r * (.5f + 2.3f * s)
        val foam = Color.White.copy(alpha = 1f - s)
        drawOval(foam, splash - Offset(reach, reach * .2f), Size(reach * 2, reach * .4f),
            style = Stroke(1.45.dp.toPx()))
        for (i in -2..2) drawCircle(foam, 1.95.dp.toPx() * (1f - s),
            splash + Offset(i * r * s, -s * (1f - s) * 6f * r * (1 + .32f * (i % 2))))
    }
}
