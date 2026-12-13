package app.irouse.android

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.DateFormatSymbols
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun hourOnDial(hour: Int, fullDay: Boolean): Int =
    if (fullDay) hour else (hour + 11) % 12 + 1

internal fun parseTime(hour: String, minute: String, fullDay: Boolean, pm: Boolean): Int? {
    val h = hour.toIntOrNull() ?: return null
    val m = minute.toIntOrNull() ?: return null
    if (m !in 0..59 || h !in (if (fullDay) 0..23 else 1..12)) return null
    return (if (fullDay) h else h % 12 + if (pm) 12 else 0) * 60 + m
}

private fun digits(value: Int) = value.toString().padStart(2, '0')

@Composable
internal fun WakeTimeDialog(hour: Int, minute: Int, close: () -> Unit, change: (Int, Int) -> Unit) {
    val fullDay = DateFormat.is24HourFormat(LocalContext.current)
    val locale = LocalConfiguration.current.locales[0]
    var h by rememberSaveable(fullDay) { mutableStateOf(digits(hourOnDial(hour, fullDay))) }
    var m by rememberSaveable { mutableStateOf(digits(minute)) }
    var pm by rememberSaveable { mutableStateOf(hour >= 12) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var movingHour by remember { mutableStateOf(false) }
    var movingMinute by remember { mutableStateOf(false) }
    val still = !movingHour && !movingMinute
    val minutes = parseTime(h, m, fullDay, pm)
    val valid = minutes != null && still
    val apply = {
        if (minutes != null) {
            change(minutes / 60, minutes % 60)
            close()
        }
    }
    val hourLabel = stringResource(R.string.time_hours)
    val minuteLabel = stringResource(R.string.time_minutes)
    val density = LocalDensity.current
    val row = with(density) { (MaterialTheme.typography.headlineMedium.lineHeight.toDp() + 12.dp).coerceAtLeast(48.dp) }
    val window = LocalWindowInfo.current.containerSize
    val screenHeight = with(density) { window.height.toDp() }
    val split = !typing && screenHeight < 480.dp && with(density) { window.width.toDp() } >= 480.dp
    val visible = if (density.fontScale > 1.3f || screenHeight < 580.dp) 3 else 5
    val colors = MaterialTheme.colorScheme
    val wheels: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface)
            .padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(row).background(colors.primaryContainer.copy(alpha = .72f),
                RoundedCornerShape(15.dp)))
            Row(Modifier.widthIn(max = 268.dp), verticalAlignment = Alignment.CenterVertically) {
                ClockWheel(h.toInt(), if (fullDay) 0 else 1, if (fullDay) 24 else 12, hourLabel,
                    visible, row, Modifier.weight(1f), { movingHour = it }) { h = digits(it) }
                Text(":", style = MaterialTheme.typography.headlineMedium, color = colors.primary)
                ClockWheel(m.toInt(), 0, 60, minuteLabel,
                    visible, row, Modifier.weight(1f), { movingMinute = it }) { m = digits(it) }
            }
        }
    }
    RousePanel(stringResource(R.string.intro_change_time), close, stringResource(R.string.finish_practice),
        enabled = valid, submit = apply, leadingPane = if (split) wheels else null) { exit ->
        if (!fullDay) {
            val periods = remember(locale) { DateFormatSymbols.getInstance(locale).amPmStrings.toList() }
            Segments(periods, if (pm) 1 else 0) { pm = it == 1 }
        }
        if (typing) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                PanelField(h, { h = it.filter(Char::isDigit).take(2) }, hourLabel, Modifier.weight(1f),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                Text(":", style = MaterialTheme.typography.headlineMedium)
                PanelField(m, { m = it.filter(Char::isDigit).take(2) }, minuteLabel, Modifier.weight(1f),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    actions = KeyboardActions(onDone = { if (valid) exit(apply) }))
            }
            Text(stringResource(R.string.invalid_time,
                if (fullDay) "00–23" else "01–12"), color = if (minutes == null) colors.error else colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        } else if (!split) {
            wheels()
        }
        TextButton(onClick = {
            if (typing) {
                h = digits(h.toInt())
                m = digits(m.toInt())
            }
            typing = !typing
        }, enabled = valid, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (typing) R.string.time_wheel else R.string.time_keyboard),
                style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ClockWheel(
    initial: Int, minimum: Int, count: Int, label: String, visible: Int, height: Dp,
    modifier: Modifier, moving: (Boolean) -> Unit, update: (Int) -> Unit,
) {
    val radius = visible / 2
    val step = with(LocalDensity.current) { height.roundToPx() }
    val state = remember(count, radius, step) { LazyListState(count * 500 + initial - minimum - radius) }
    val scope = rememberCoroutineScope()
    val feedback = LocalHapticFeedback.current
    val motion = LocalMotionEnabled.current
    val current by remember(state) { derivedStateOf {
        state.firstVisibleItemIndex + radius + if (state.firstVisibleItemScrollOffset * 2 >= step) 1 else 0
    } }
    val selected = current % count + minimum
    val onValue by rememberUpdatedState(update)
    val onMoving by rememberUpdatedState(moving)
    LaunchedEffect(state) {
        var previous = selected
        // Read the derived scroll position inside the flow. Capturing the plain
        // Int computed during composition would keep returning the opening time.
        snapshotFlow { (current % count + minimum) to state.isScrollInProgress }.collect { (value, scrolling) ->
            if (previous != value) {
                onValue(value)
                feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            onMoving(scrolling)
            previous = value
        }
    }
    fun scrollTo(index: Int) {
        scope.launch {
            if (motion) state.animateScrollToItem(index - radius) else state.scrollToItem(index - radius)
        }
    }
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier.height(height * visible).clearAndSetSemantics {
            contentDescription = label
            stateDescription = digits(selected)
            progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(),
                minimum.toFloat()..(minimum + count - 1).toFloat(), count - 2)
            setProgress { next ->
                scrollTo(current + next.roundToInt().coerceIn(minimum, minimum + count - 1) - selected)
                true
            }
        },
        state = state, flingBehavior = rememberSnapFlingBehavior(state),
    ) {
        items(count * 1000) { index ->
            val active = index == current
            Box(Modifier.height(height).fillMaxWidth()
                .clickable(interactionSource = null, indication = null) { scrollTo(index.coerceIn(radius, count * 1000 - 1 - radius)) },
                contentAlignment = Alignment.Center) {
                Text(digits(index % count + minimum), Modifier.graphicsLayer {
                    val d = index - state.firstVisibleItemIndex - radius - state.firstVisibleItemScrollOffset.toFloat() / step
                    val distance = abs(d).coerceAtMost(2.5f)
                    alpha = (1f - .36f * distance).coerceAtLeast(.12f)
                    val ratio = 1f - .115f * distance
                    scaleX = ratio
                    scaleY = ratio
                    rotationX = if (motion) -d.coerceIn(-2f, 2f) * 13f else 0f
                    cameraDistance = 25f * density
                }, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Medium),
                    color = if (active) colors.primary else colors.onSurface)
            }
        }
    }
}
