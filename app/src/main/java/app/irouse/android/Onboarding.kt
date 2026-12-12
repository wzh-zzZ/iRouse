package app.irouse.android

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal const val DefaultWakeMinutes = 7 * 60

/** The empty alarm tab is the guide. No preference, sample alarm or forced tour. */
@Composable
internal fun FirstAlarm(add: (Int) -> Unit) {
    var minutes by rememberSaveable { mutableIntStateOf(DefaultWakeMinutes) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = height < 700.dp
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 20.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Sunrise(Modifier.size(26.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
        }
        MorningLandscape(Modifier.fillMaxWidth().height((height * .26f).coerceIn(124.dp, 248.dp)))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.intro_time), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center)
            Text(stringResource(R.string.intro_welcome_hint), Modifier.widthIn(max = 350.dp),
                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { picking = true }
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TimeText(wallTime(minutes / 60, minutes % 60))
            Text(stringResource(R.string.intro_change_time), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
        }
        Action(stringResource(R.string.add_alarm), { add(minutes) }, Modifier.widthIn(max = 400.dp).fillMaxWidth())
    }
    if (picking) WakeTimeDialog(minutes / 60, minutes % 60, { picking = false }) { h, m ->
        minutes = h * 60 + m
    }
}

@Composable
internal fun WakeTimeDialog(hour: Int, minute: Int, close: () -> Unit, change: (Int, Int) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val dialog = TimePickerDialog(context, { _, h, m -> change(h, m) }, hour, minute,
            DateFormat.is24HourFormat(context))
        dialog.setOnDismissListener { close() }
        dialog.show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}

@Composable
private fun MorningLandscape(modifier: Modifier) {
    val dark = isSystemInDarkTheme()
    val motion = LocalMotionEnabled.current
    var seen by rememberSaveable { mutableStateOf(false) }
    val rise = remember { Animatable(if (seen || !motion) 1f else 0f) }
    LaunchedEffect(motion) {
        seen = true
        if (motion) rise.animateTo(1f, tween(680, easing = EaseIntoPlace)) else rise.snapTo(1f)
    }
    val sky = if (dark) listOf(Color(0xff252537), Color(0xff734340), Color(0xffee965a))
        else listOf(Color(0xffffebd4), Color(0xffffc188), Color(0xffff9957))
    val far = if (dark) Color(0xff673e43) else Color(0xffdd8050)
    val near = if (dark) Color(0xff392b34) else Color(0xffae5537)
    val glow = Color(0xffffe8ad)
    Canvas(modifier.clip(RoundedCornerShape(32.dp))) {
        val w = size.width
        val h = size.height
        val horizon = h * .69f
        val radius = size.minDimension * .237f
        val sun = Offset(w * .5f, horizon - radius * (.48f - (1f - rise.value) * .78f))
        drawRect(Brush.verticalGradient(sky, endY = horizon))
        clipRect(bottom = horizon) {
            drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), sun, radius * 2.7f),
                radius * 2.7f, sun)
            for (i in 1..3) {
                drawCircle(glow.copy(alpha = .52f - i * .1f), radius * (1f + i * .29f), sun,
                    style = Stroke(1.dp.toPx()))
            }
            drawCircle(Brush.verticalGradient(listOf(Color(0xfffffdf0), glow), sun.y - radius, horizon),
                radius, sun)
        }
        drawRect(Brush.verticalGradient(listOf(glow, sky[1]), horizon, h),
            topLeft = Offset(0f, horizon))
        fun bank(color: Color, left: Boolean, start: Float, end: Float, reach: Float) {
            fun x(v: Float) = if (left) w * v else w * (1f - v)
            drawPath(Path().apply {
                moveTo(x(0f), h * start)
                cubicTo(x(reach * .36f), h * start, x(reach * .5f), h * (end - .05f), x(reach), h * end)
                lineTo(x(0f), h * end)
                close()
            }, color)
        }
        bank(far, true, .44f, .69f, .49f)
        bank(far, false, .34f, .69f, .46f)
        bank(near, true, .59f, .795f, .34f)
        bank(near, false, .53f, .87f, .41f)
        for (i in 0..6) {
            val y = horizon + h * (.021f + i * .044f)
            val half = radius * (.83f - i * .076f)
            val mid = center.x + (i % 3 - 1) * radius * .09f
            drawLine(Color.White.copy(alpha = .74f - i * .08f), Offset(mid - half, y), Offset(mid + half, y),
                1.8.dp.toPx(), StrokeCap.Round)
        }
    }
}
