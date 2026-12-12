package app.irouse.android

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Keep the horizon below the time controls even with accessibility text or a 12-hour clock. */
@Composable
internal fun MorningSky(modifier: Modifier, landscape: Dp, reveal: Boolean = false, inset: Boolean = false) {
    val palette = LocalDawn.current
    val dark = palette.dark
    val canvas = MaterialTheme.colorScheme.background
    val motion = LocalMotionEnabled.current
    var seen by rememberSaveable { mutableStateOf(false) }
    val rise = remember { Animatable(if (reveal && motion && !seen) 0f else 1f) }
    LaunchedEffect(motion) {
        seen = true
        if (motion && reveal) rise.animateTo(1f, tween(740, easing = EaseIntoPlace)) else rise.snapTo(1f)
    }
    val sky = if (dark) Color(0xFF253B7B) else Color(0xFFBCDFFF)
    val dawn = if (dark) Color(0xFF9A789F) else Color(0xFFFFD3C3)
    val horizon = if (dark) Color(0xFFFFAE78) else Color(0xFFFFE6B8)
    val distant = if (dark) Color(0xFF716DA1) else Color(0xFFB1B5ED)
    val ridge = if (dark) Color(0xFF3F5091) else Color(0xFF7898ED)
    val bank = if (dark) Color(0xFF14275C) else Color(0xFF3457BC)
    val lake = if (dark) Color(0xFF2E4282) else Color(0xFF7FB0FA)
    val haze = if (dark) Color(0xFF1B2244) else Color(0xFFC5DDFF)
    val top = if (inset) MaterialTheme.colorScheme.surface else canvas
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val depth = landscape.toPx().coerceAtMost(h)
        val water = h - depth * .37f
        val x = center.x
        val r = minOf(w * .15f, depth * .203f)
        val light = Offset(x, water - r * (.85f - 1.22f * (1f - rise.value)))
        val air = (water - depth * .52f).coerceAtLeast(0f)
        drawRect(Brush.verticalGradient(0f to top, .69f to if (dark) Color(0xff162753) else Color(0xffe1eeff),
            1f to sky, endY = (air + depth * .22f).coerceAtLeast(1f)))
        drawRect(Brush.verticalGradient(0f to sky.copy(alpha = 0f), .47f to sky, .84f to dawn, 1f to horizon,
            startY = air, endY = water), topLeft = Offset(0f, air))
        clipRect(bottom = water) {
            drawCircle(Brush.radialGradient(0f to horizon, .32f to horizon.copy(alpha = .54f),
                .68f to horizon.copy(alpha = .10f), 1f to horizon.copy(alpha = 0f),
                center = light, radius = r * 3.9f), r * 3.9f, light)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFFEEC), Color(0xFFFFE989), Color(0xFFFF9945)),
                light.y - r, light.y + r), r, light)
            drawCircle(Color.White.copy(alpha = .6f), r, light, style = Stroke(.8.dp.toPx()))
        }
        if (!inset) {
            if (dark) {
                for (i in 0..32) {
                    val sx = ((i * 137 + 45) % 313) / 313f
                    val sy = ((i * 51 + 7) % 109) / 109f
                    if (sx !in 0.23f..0.77f) drawCircle(Color.White.copy(alpha = .34f + .1f * (i % 4)),
                        (.5f + .25f * (i % 3)).dp.toPx(), Offset(sx * w, sy * air))
                }
            }
            fun bird(px: Float, py: Float, scale: Float) {
                val span = depth * scale
                val cx = w * px
                val cy = water - depth * py
                val wing = Path().apply {
                    moveTo(cx - span, cy - span * .36f)
                    quadraticTo(cx - span * .25f, cy - span * .38f, cx, cy + span * .23f)
                    quadraticTo(cx + span * .19f, cy - span * .26f, cx + span, cy - span * .43f)
                }
                drawPath(wing, (if (dark) Color.White else bank).copy(alpha = .74f), style = Stroke(width = span * .15f, cap = StrokeCap.Round))
            }
            bird(.72f, .388f, .037f)
            bird(.78f, .431f, .024f)
            bird(.82f, .373f, .017f)
        }
        drawRect(Brush.verticalGradient(0f to dawn, .32f to lake, 1f to haze, startY = water, endY = h),
            topLeft = Offset(0f, water), size = Size(w, h - water))
        clipRect(top = water) {
            val reflection = Offset(x, water)
            drawCircle(Brush.radialGradient(listOf(horizon, horizon.copy(alpha = 0f)), reflection, 1.64f * r),
                1.64f * r, reflection)
            for (i in 0..18) {
                val cy = water + depth * (.008f + i * .015f)
                val mid = x + r * (((i * 17) % 13) - 6) * .034f
                val half = r * (.69f - .025f * i) * (.73f + .12f * (i % 3))
                drawLine(Color(0xfffff9d8).copy(alpha = (.9f - i * .047f) * rise.value),
                    Offset(mid - half, cy), Offset(mid + half, cy), (1.9f - i * .064f).dp.toPx(), StrokeCap.Round)
            }
        }
        // Layered headlands are anchored to the waterline. Their overlap hides the sun as it rises.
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
        if (!inset) drawRect(Brush.verticalGradient(0f to canvas.copy(alpha = 0f), .45f to canvas.copy(alpha = .44f),
            1f to canvas, startY = water + depth * .04f, endY = h))
    }
}
