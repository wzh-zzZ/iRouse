package app.irouse.android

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
import kotlin.math.cos
import kotlin.math.sin

internal val Motif.tint: Color get() = when (this) {
    Motif.BALLOONS -> Color(0xFFFF916B)
    Motif.SAILS -> Color(0xFF27BBAE)
    Motif.KITE -> Color(0xFFFF83AE)
    Motif.LIGHTHOUSE -> Color(0xFF8974CF)
    Motif.WHALE -> Color(0xFF42B1E1)
    Motif.RAINBOW -> Color(0xFFDD8BC9)
    Motif.CRANES -> Color(0xFFFFAD64)
}

private val cream = Color(0xFFFFF8D8)
private val coral = Color(0xFFFF684C)
private val indigo = Color(0xFF264185)
private val honey = Color(0xFFFFB740)

private fun DrawScope.triangle(a: Offset, b: Offset, c: Offset, ink: Color) {
    drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() }, ink)
}

private fun DrawScope.balloon(x: Float, y: Float, r: Float, color: Color) {
    translate(x, y) {
        drawLine(indigo, Offset(-r * .28f, r), Offset(-r * .16f, r * 1.47f), r * .046f)
        drawLine(indigo, Offset(r * .28f, r), Offset(r * .16f, r * 1.47f), r * .046f)
        drawRoundRect(Color(0xFF915043), Offset(-r * .2f, r * 1.42f), Size(r * .4f, r * .28f),
            androidx.compose.ui.geometry.CornerRadius(r * .06f))
        fun panel(k: Float) = Path().apply {
            moveTo(0f, -r)
            cubicTo(r * k * 1.25f, -r, r * k * 1.32f, r * .28f, r * k * .31f, r * 1.15f)
            lineTo(-r * k * .31f, r * 1.15f)
            cubicTo(-r * k * 1.32f, r * .28f, -r * k * 1.25f, -r, 0f, -r)
            close()
        }
        drawPath(panel(1f), Brush.horizontalGradient(listOf(color, color, Color(0xFFBA4D4E)), -r, r))
        drawPath(panel(.62f), cream)
        drawPath(panel(.25f), color)
        drawPath(panel(1f), Brush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent),
            Offset(-r * .38f, -r * .55f), r * 1.1f))
    }
}

private fun DrawScope.sail(x: Float, y: Float, s: Float) {
    translate(x, y) {
        drawOval(cream.copy(alpha = .54f), Offset(-s, 0f), Size(2f * s, .08f * s))
        drawLine(indigo, Offset(0f, -s * 1.13f), Offset.Zero, .03f * s)
        triangle(Offset(-s * .04f, -s), Offset(-s * .72f, -s * .22f), Offset(-s * .04f, -s * .16f), cream)
        triangle(Offset(s * .04f, -s * .86f), Offset(s * .52f, -s * .21f), Offset(s * .04f, -s * .16f), coral)
        triangle(Offset(-s * .75f, -s * .13f), Offset(s * .64f, -s * .13f), Offset(0f, .08f * s), indigo)
    }
}

internal fun DrawScope.drawPrint(motif: Motif, water: Float, depth: Float, t: Float) {
    val w = size.width
    val u = minOf(w / 1.55f, depth)
    val p = EaseIntoPlace.transform(t)
    val sway = sin(t * PI).toFloat()
    when (motif) {
        Motif.BALLOONS -> {
            balloon(w * (.23f - .05f * p), water - u * (.18f + .23f * p), u * .105f, coral)
            balloon(w * .306f, water - u * (.24f + .07f * p), u * .048f, honey)
            balloon(w * .855f, water - u * (.095f + .08f * p), u * .032f, Color(0xFF755BF5))
        }
        Motif.SAILS -> {
            sail(w * (.14f + .17f * p), water + u * .205f, u * .155f)
            sail(w * (.58f + .08f * p), water + u * .094f, u * .076f)
        }
        Motif.KITE -> {
            val tip = Offset(w * (.19f + .076f * p), water - u * (.25f + .19f * p))
            val r = u * .095f
            drawPath(Path().apply {
                moveTo(tip.x, tip.y)
                cubicTo(tip.x + r, tip.y + r * 3f, -r * sway, water - r, 0f, water + r)
            }, cream, style = Stroke(1.dp.toPx()))
            rotate(23f + sway * 19f, tip) {
                val side = Offset(r, 0f)
                val head = tip - Offset(0f, r * .77f)
                val tail = tip + Offset(0f, 1.54f * r)
                triangle(tip - side, head, tail, coral)
                triangle(tip + side, head, tail, honey)
                triangle(tip, tip + side, tail, cream)
                triangle(tip, tip - side, tail, indigo)
            }
        }
        Motif.LIGHTHOUSE -> translate(w * .18f, water + u * .076f) {
            val r = u * .31f
            drawOval(indigo, Offset(-r * .53f, -r * .1f), Size(r * 1.06f, r * .23f))
            drawRect(cream, Offset(-r * .13f, -r), Size(r * .26f, r))
            for (i in 1..2) drawRect(coral, Offset(-r * .13f, -r * .33f * i), Size(r * .26f, r * .16f))
            drawRect(honey, Offset(-r * .12f, -r), Size(r * .24f, r * .19f))
            drawLine(indigo, Offset(-r * .19f, -r * .8f), Offset(r * .19f, -r * .8f), r * .06f)
            triangle(Offset(-r * .2f, -r), Offset(0f, -r * 1.19f), Offset(r * .2f, -r), coral)
            rotate(-14f + 21f * sway, Offset(0f, -r * .9f)) {
                triangle(Offset(0f, -.91f * r), Offset(r * 1.6f, -1.16f * r), Offset(r * 1.6f, -.72f * r),
                    cream.copy(alpha = .46f))
            }
        }
        Motif.WHALE -> translate(w * (.12f + .18f * p), water + u * .214f - u * .05f * sway) {
            val r = u * .106f
            drawOval(indigo, Offset(-r, -.92f * r), Size(r * 1.67f, r))
            drawOval(cream, Offset(-.91f * r, -.24f * r), Size(1.5f * r, .32f * r))
            drawCircle(cream, r * .073f, Offset(-.58f * r, -.51f * r))
            triangle(Offset(0f, 0f), Offset(1.33f * r, -.61f * r), Offset(.4f * r, -.59f * r), indigo)
            triangle(Offset(.8f * r, -r), Offset(1.61f * r, -.77f * r), Offset(1.1f * r, -.39f * r), indigo)
            for (i in -1..1) {
                val high = (1.4f + .55f * sway + if (i == 0) .28f else 0f) * r
                drawPath(Path().apply {
                    moveTo(-r * .23f, -r)
                    quadraticTo(-r * .22f, -high, r * (i * .45f - .23f), -high)
                }, cream, style = Stroke(.06f * r, cap = StrokeCap.Round))
            }
        }
        Motif.RAINBOW -> {
            val inks = listOf(coral, honey, cream, Color(0xFF5FD9BB), Color(0xFF907EE5))
            inks.forEachIndexed { i, ink ->
                val radius = u * (.32f + i * .019f)
                drawArc(ink, 182f, 176f * p, false, Offset(w * .5f - radius, water - u * .05f - radius),
                    Size(2f * radius, 2f * radius), alpha = .78f, style = Stroke(u * .017f, cap = StrokeCap.Round))
            }
        }
        Motif.CRANES -> for (i in 0..2) {
            val r = u * (.09f - .018f * i)
            val at = Offset(w * (.03f + .16f * p + i * .106f), water - u * (.395f - .057f * i + .038f * sway))
            val tail = at - Offset(r, -.36f * r)
            val beak = at + Offset(1.1f * r, -.52f * r)
            triangle(tail, beak, at + Offset(0f, r * .37f), Color(0xFFEC845C))
            triangle(tail, at, at - Offset(r * .69f, r * (1.12f - .65f * sway)), cream)
            triangle(at, beak, at + Offset(r * .04f, r * .44f), cream)
        }
    }
}

/** Arc-length is approximated by short samples. The nose follows the tangent, the trail fades away. */
internal fun DrawScope.paperFlight(t: Float) {
    if (t <= 0f || t >= 1f) return
    fun point(p: Float) = Offset(size.width * (-.12f + 1.3f * p),
        size.height * (.85f - .7f * p - .17f * sin(p * PI * 2f).toFloat()))
    val nose = point(t)
    val velocity = nose - point(t - .006f)
    val r = minOf(size.width, size.height) * .09f
    for (i in 1..27) {
        val prev = t - i * .015f
        drawLine(Color.White.copy(alpha = (28 - i) / 30f), point(prev), point(prev - .006f), 2.dp.toPx(), StrokeCap.Round)
    }
    rotate(Math.toDegrees(kotlin.math.atan2(velocity.y, velocity.x).toDouble()).toFloat(), nose) {
        val back = nose - Offset(2f * r, 0f)
        triangle(nose, back - Offset(.1f * r, .7f * r), back + Offset(.41f * r, 0f), Color.White)
        triangle(nose, back + Offset(.41f * r, 0f), back + Offset(.48f * r, .64f * r), indigo)
        triangle(nose, back + Offset(.63f * r, .17f * r), back + Offset(.17f * r, .85f * r), cream)
    }
}
