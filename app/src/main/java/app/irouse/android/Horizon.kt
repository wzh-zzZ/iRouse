package app.irouse.android

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Keep the horizon below the time controls even with accessibility text or a 12-hour clock. */
@Composable
internal fun MorningSky(
    modifier: Modifier, landscape: Dp, reveal: Boolean = false, inset: Boolean = false,
    minutes: Int? = null, drift: State<Float>? = null, progress: Float? = null, replay: Int? = null, motif: Motif? = null,
) {
    val palette = LocalDawn.current
    val dark = palette.dark
    val canvas = MaterialTheme.colorScheme.background
    val motion = LocalMotionEnabled.current
    var seen by rememberSaveable { mutableStateOf(false) }
    val revealTime = remember { Animatable(if (reveal && motion && !seen) 0f else 1f) }
    val finale = replay != null
    LaunchedEffect(replay, motion) {
        if (!motion || !reveal) {
            revealTime.snapTo(1f)
        } else if (!seen || replay != null && replay > 0) {
            revealTime.snapTo(0f)
            revealTime.animateTo(1f, tween(if (finale) 1850 else 1070, easing = LinearEasing))
        }
        seen = true
    }
    val stage = animateFloatAsState(progress ?: 1f, if (motion) tween(430, easing = EaseIntoPlace)
        else snap(), label = "Challenge daylight")
    val clockLight = minutes?.let { daylight(it) } ?: 1f
    val lightLevel = animateFloatAsState(clockLight, if (motion) tween(170) else snap(), label = "Sky light")
    val top = if (inset) MaterialTheme.colorScheme.surface else canvas
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val depth = landscape.toPx().coerceAtMost(h)
        val water = h - depth * .37f
        if (w <= 0f || depth <= 0f) return@Canvas
        val t = revealTime.value
        val rise = EaseIntoPlace.transform((t * 1.35f).coerceAtMost(1f))
        val flight = sin(PI * t).toFloat().coerceAtLeast(0f)
        val level = when {
            finale -> {
                val start = if (replay == 0) progress ?: 0f else 0f
                start + (1f - start) * rise
            }
            progress != null -> stage.value
            else -> lightLevel.value
        }
        // The clock is an illustration, not an astronomical forecast. Keep the text band stable.
        val night = 1f - level
        val x = w * (.5f + (drift?.value ?: 0f))
        val r = minOf(w * .15f, depth * .203f)
        val y = when {
            finale || progress != null -> -.98f + level * 2.28f
            else -> .85f - 1.22f * (1f - rise) + .55f * night
        }
        val light = Offset(x, water - r * y)
        val air = (water - depth * .52f).coerceAtLeast(0f)
        val sky = lerp(if (dark) Color(0xFF253B7B) else Color(0xFFBCDFFF), Color(0xFF17285E), night).let { if (motif == null) it else lerp(it, motif.tint, .22f * level) }
        val dawn = lerp(if (dark) Color(0xFF9A789F) else Color(0xFFFFD3C3), Color(0xFF495492), night).let { if (motif == null) it else lerp(it, motif.tint, .35f * level) }
        val horizon = lerp(if (dark) Color(0xFFFFAE78) else Color(0xFFFFE6B8), Color(0xFFEFAD97), night)
        val distant = lerp(if (dark) Color(0xFF716DA1) else Color(0xFFB1B5ED), Color(0xFF474E8B), night)
        val ridge = lerp(if (dark) Color(0xFF3F5091) else Color(0xFF7898ED), Color(0xFF283775), night).let { if (motif == null) it else lerp(it, motif.tint, .23f * level) }
        val bank = lerp(if (dark) Color(0xFF14275C) else Color(0xFF3457BC), Color(0xFF0E1D50), night)
        val lake = lerp(if (dark) Color(0xFF2E4282) else Color(0xFF7FB0FA), Color(0xFF1B3476), night).let { if (motif == null) it else lerp(it, motif.tint, .29f * level) }
        val haze = lerp(if (dark) Color(0xFF1B2244) else Color(0xFFC5DDFF), Color(0xFF344D87), night)
        drawRect(Brush.verticalGradient(0f to top, .69f to if (dark) Color(0xFF162753) else Color(0xFFE1EEFF),
            1f to if (dark) Color(0xFF253B7B) else Color(0xFFBCDFFF), endY = (air + depth * .22f).coerceAtLeast(1f)))
        val fullBleed = progress != null && !finale
        val skyStart = (air - depth * .19f).coerceAtLeast(0f)
        drawRect(Brush.verticalGradient(0f to sky.copy(alpha = if (fullBleed) 1f else 0f),
            .19f to sky.copy(alpha = if (fullBleed) 1f else .24f),
            .56f to sky, .83f to dawn, 1f to horizon, startY = skyStart, endY = water),
            topLeft = Offset(0f, skyStart))
        if (dark || night > 0f) {
            for (i in 0..48) {
                val sx = ((i * 137 + 45) % 313) / 313f
                val sy = ((i * 51 + 7) % 109) / 109f
                val inSky = i % 2 == 0
                val opacity = if (inSky) night else if (dark && !inset && sx !in .23f.. .77f) 1f else 0f
                if (opacity > 0f) drawCircle(Color.White.copy(alpha = (.4f + .13f * (i % 4)) * opacity),
                    (.5f + .25f * (i % 3)).dp.toPx(), Offset(sx * w,
                        if (inSky) air + depth * (.12f + sy * .24f) else sy * air))
            }
        }
        clipRect(bottom = water) {
            val glow = lerp(horizon, Color(0xFF90ACFF), night)
            val halo = r * (3.45f + .72f * flight)
            drawCircle(Brush.radialGradient(0f to glow, .32f to glow.copy(alpha = .54f),
                .68f to glow.copy(alpha = .10f), 1f to glow.copy(alpha = 0f),
                center = light, radius = halo), halo, light)
            val sun = if (minutes != null) level else 1f
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFFEEC), Color(0xFFFFE989), Color(0xFFFF9945)),
                light.y - r, light.y + r), r, light, alpha = sun)
            drawCircle(Color.White.copy(alpha = .6f * sun), r, light, style = Stroke(.8.dp.toPx()))
            if (minutes != null && night > 0f) moon(light, r, night)
            if (finale && t < 1f) sparks(light, r, t)
        }
        if (!inset || finale || progress != null || reveal) {
            fun bird(px: Float, py: Float, scale: Float) {
                val span = depth * scale
                val cx = w * (px - .22f * (1f - t))
                val cy = water - depth * (py - .11f * (1f - t) + flight * .049f)
                val pitch = (sin((t * 5f + px * 3f) * PI) * flight * .59f).toFloat()
                val wing = Path().apply {
                    moveTo(cx - span, cy - span * (.36f + pitch))
                    quadraticTo(cx - span * .25f, cy - span * .38f, cx, cy + span * .23f)
                    quadraticTo(cx + span * .19f, cy - span * .26f, cx + span, cy - span * (.43f + pitch))
                }
                drawPath(wing, (if (dark) Color.White else bank).copy(alpha = .78f * level * rise),
                    style = Stroke(width = span * .15f, cap = StrokeCap.Round))
            }
            bird(.72f, .388f, .037f)
            bird(.78f, .431f, .024f)
            bird(.82f, .373f, .017f)
        }
        drawRect(Brush.verticalGradient(0f to dawn, .32f to lake, 1f to haze, startY = water, endY = h),
            topLeft = Offset(0f, water), size = Size(w, h - water))
        clipRect(top = water) {
            val reflection = Offset(x, water)
            val tint = lerp(horizon, Color(0xFFA6C9FF), night)
            drawCircle(Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)), reflection, 1.64f * r),
                1.64f * r, reflection, alpha = .34f + level * .66f)
            for (i in 0..18) {
                val cy = water + depth * (.008f + i * .015f)
                val shimmer = sin((i * .43f - t * 4f) * PI).toFloat() * flight
                val mid = x + r * ((((i * 17) % 13) - 6) * .034f + shimmer * .17f)
                val half = r * (.69f - .025f * i) * (.73f + .12f * (i % 3) + .17f * shimmer)
                drawLine(lerp(Color(0xFFFFF9D8), Color(0xFFB8DAFF), night)
                    .copy(alpha = (.9f - i * .047f) * rise * (.35f + .65f * level)),
                    Offset(mid - half, cy), Offset(mid + half, cy), (1.9f - i * .064f).dp.toPx(), StrokeCap.Round)
            }
            if (t < 1f) for (i in 0..2) {
                val phase = ((t - i * .13f) / .74f).coerceIn(0f, 1f)
                val spread = r * (1f + phase * 2.25f)
                drawOval(Color.White.copy(alpha = .65f * sin(PI * phase).toFloat().coerceAtLeast(0f)),
                    Offset(x - spread, water + depth * .11f - spread * .14f),
                    Size(spread * 2f, spread * .28f), style = Stroke(1.dp.toPx()))
            }
        }
        fun headland(left: Boolean, reach: Float, height: Float, base: Float, upper: Color, lower: Color) {
            fun at(f: Float) = if (left) f * reach * w else w - f * reach * w
            val y = water - height * depth
            val foot = water + base * depth
            val ridgeHeight = foot - y
            val silhouette = Path().apply {
                moveTo(at(0f), y)
                cubicTo(at(.19f), y + .05f * ridgeHeight, at(.24f), y + .4f * ridgeHeight, at(.45f), y + .48f * ridgeHeight)
                cubicTo(at(.68f), y + .55f * ridgeHeight, at(.7f), foot - .12f * ridgeHeight, at(1f), foot)
                cubicTo(at(.74f), foot + .026f * depth, at(.25f), foot + .004f * depth, at(0f), foot + .026f * depth)
                close()
            }
            drawPath(silhouette, Brush.verticalGradient(listOf(upper, lower), startY = y, endY = foot))
        }
        headland(true, .54f, .29f, .002f, distant, dawn)
        headland(false, .48f, .24f, .008f, distant, if (dark) ridge else haze)
        headland(true, .42f, .21f, .046f, ridge, distant)
        headland(false, .385f, .16f, .071f, ridge, distant)
        headland(true, .31f, .12f, .124f, bank, ridge)
        headland(false, .29f, .084f, .157f, bank, ridge)
        if (motif != null) drawPrint(motif, water, depth, t)
        if (!inset) drawRect(Brush.verticalGradient(0f to canvas.copy(alpha = 0f), .45f to canvas.copy(alpha = .44f),
            1f to canvas, startY = water + depth * .04f, endY = h))
    }
}

private fun DrawScope.moon(at: Offset, r: Float, opacity: Float) {
    val x = at.x
    val y = at.y
    drawPath(Path().apply {
        moveTo(x + .12f * r, y - r)
        cubicTo(x - 1.28f * r, y - .96f * r, x - 1.29f * r, y + r, x, y + r)
        cubicTo(x + .49f * r, y + r, x + .86f * r, y + .69f * r, x + .98f * r, y + .31f * r)
        cubicTo(x + .16f * r, y + .62f * r, x - .42f * r, y - .42f * r, x + .12f * r, y - r)
        close()
    }, Color(0xFFFFF7D4), alpha = opacity)
}

private fun DrawScope.sparks(at: Offset, r: Float, t: Float) {
    for (i in 0..17) {
        val p = ((t - (i % 5) * .056f) * 1.32f).coerceIn(0f, 1f)
        val intensity = sin(PI * p).toFloat().coerceAtLeast(0f)
        val angle = (i + .5) * PI / 18
        val reach = r * (.84f + p * (1.8f + (i % 4) * .36f))
        val spot = at + Offset(cos(angle).toFloat() * reach, -sin(angle).toFloat() * reach * .48f)
        val length = (1.5f + (i % 3)).dp.toPx() * intensity
        val ink = if (i % 3 == 0) Color(0xFFFFBE55) else Color.White
        drawLine(ink, spot - Offset(0f, length), spot + Offset(0f, length), 1.5.dp.toPx() * intensity, StrokeCap.Round)
        drawLine(ink, spot - Offset(length, 0f), spot + Offset(length, 0f), 1.5.dp.toPx() * intensity, StrokeCap.Round)
    }
}
