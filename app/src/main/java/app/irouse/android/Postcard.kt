package app.irouse.android

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun DawnFinish(lastLight: Float, completedAt: Long = 0L, elapsed: Long = 0L, postmarks: Postmarks? = null) {
    val practice = postmarks == null
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(completedAt) {
        Instant.ofEpochMilli(if (practice) System.currentTimeMillis() else completedAt).atZone(ZoneId.systemDefault())
    }
    val edition = MorningEdition(time.toLocalDate())
    val title = when {
        practice -> stringResource(R.string.practice_done)
        time.hour < 12 -> stringResource(R.string.hello_morning, time.dayOfWeek.getDisplayName(TextStyle.FULL, locale))
        else -> stringResource(R.string.completed_challenge)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        PageHeading(title)
        if (!practice) Caption(stringResource(R.string.challenge_time) + "  " + formatPrecision(elapsed))
    }
    Postcard(edition, postmarks, lastLight)
}

@Composable
private fun printDate(day: LocalDate, pattern: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(day, locale, pattern) {
        day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, pattern), locale))
    }
}

@Composable
internal fun MorningGallery(editions: List<MorningEdition>, postmarks: Postmarks) {
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = editions.firstOrNull { it.key == picked } ?: editions.firstOrNull() ?: return
    val colors = MaterialTheme.colorScheme
    val motion = LocalMotionEnabled.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.morning_prints), Modifier.padding(top = 8.dp))
        if (editions.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(editions, key = { it.key }) { edition ->
                val current = selected == edition
                val fullDate = printDate(edition.day, "yMMMd")
                Box(Modifier.clip(CircleShape).background(if (current) colors.primaryContainer else colors.surface)
                    .selectable(current, role = Role.Tab) { picked = edition.key }
                    .semantics { contentDescription = fullDate }.size(52.dp), contentAlignment = Alignment.Center) {
                    Text(printDate(edition.day, "d"), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium,
                        color = if (current) colors.onPrimaryContainer else colors.onSurfaceVariant)
                }
            }
        }
        AnimatedContent(selected, transitionSpec = { fadeTransition(motion) }, label = "Open postcard") { edition ->
            Box(Modifier.visiblePage(edition == selected)) { Postcard(edition, postmarks) }
        }
    }
}

@Composable
private fun Postcard(edition: MorningEdition, postmarks: Postmarks?, lastLight: Float? = null) {
    val motion = LocalMotionEnabled.current
    val haptic = LocalHapticFeedback.current
    val large = LocalConfiguration.current.fontScale > 1.32f
    val colors = MaterialTheme.colorScheme
    val notes = stringArrayResource(R.array.morning_messages)
    val stored = postmarks?.dates?.collectAsStateWithLifecycle()?.value
    var previewInk by rememberSaveable(edition.key) { mutableStateOf(false) }
    var replay by remember { mutableIntStateOf(0) }
    var flight by remember { mutableIntStateOf(0) }
    val inked = if (postmarks == null) previewInk else stored?.contains(edition.key.toString()) == true
    val animation = remember { Animatable(1f) }
    LaunchedEffect(flight, motion) {
        if (flight > 0 && motion) {
            animation.snapTo(0f)
            animation.animateTo(1f, tween(1480, easing = LinearEasing))
        } else animation.snapTo(1f)
    }
    val placeStamp: () -> Unit = {
        if (!inked) {
            if (postmarks == null) previewInk = true else postmarks.stamp(edition.key)
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        }
        flight++
    }
    val replayLabel = stringResource(R.string.replay_dawn)
    Group(Modifier.entrance(edition.key, rise = 12)) {
        val height = if (lastLight != null) 248.dp else 168.dp
        val scene = if (motion) Modifier.clickable(role = Role.Button) { replay++ }
            .semantics { contentDescription = replayLabel } else Modifier
        Box(Modifier.fillMaxWidth().height(height).then(scene).clip(androidx.compose.ui.graphics.RectangleShape)) {
            MorningSky(Modifier.matchParentSize(), height, reveal = lastLight != null || replay > 0,
                inset = true, replay = replay, progress = lastLight ?: 1f, motif = edition.motif)
            Canvas(Modifier.matchParentSize()) {
                paperFlight(((animation.value - .12f) / .88f).coerceIn(0f, 1f))
            }
            if (motion) ReplayMark(Modifier.align(Alignment.TopEnd))
        }
        val divider = colors.outlineVariant
        val stampLabel = stringResource(when {
            !inked -> R.string.postmark
            motion -> R.string.postmark_again
            else -> R.string.postmark_done
        })
        val action = if (inked && motion) stringResource(R.string.send_plane) else stampLabel
        val caption: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Sunrise(Modifier.size(18.dp))
                    Caption(printDate(edition.day, "yMMMd"))
                }
                MorningNote(notes[edition.message])
                if (large) Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Postage(edition.day, inked) { animation.value }
                    Text(stampLabel, style = MaterialTheme.typography.titleMedium, color = colors.primary)
                }
            }
        }
        val stampAction = if (motion || !inked) Modifier.clickable(role = Role.Button,
            onClickLabel = action, onClick = placeStamp) else Modifier
        Row(Modifier.fillMaxWidth().drawBehind {
            val gap = 9.dp.toPx()
            for (n in 0 until (size.width / gap).toInt()) drawLine(divider, Offset(n * gap, 0f),
                Offset(n * gap + gap * .55f, 0f), 1.dp.toPx())
        }.then(stampAction).padding(horizontal = 18.dp, vertical = 17.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            caption(Modifier.weight(1f))
            if (!large) Column(Modifier.widthIn(max = 100.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Postage(edition.day, inked) { animation.value }
                Text(stampLabel, style = MaterialTheme.typography.labelMedium, color = colors.primary)
            }
        }
    }
}

@Composable
private fun ReplayMark(modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.primary
    Canvas(modifier.size(52.dp).padding(17.dp)) {
        val w = size.width
        drawArc(ink, -135f, 287f, false, Offset(w * .12f, w * .12f), size * .76f,
            style = Stroke(w * .09f, cap = StrokeCap.Round))
        val corner = Offset(w * .18f, w * .28f)
        drawLine(ink, corner, corner - Offset(0f, w * .23f), w * .09f, StrokeCap.Round)
        drawLine(ink, corner, corner + Offset(w * .23f, 0f), w * .09f, StrokeCap.Round)
    }
}

@Composable
private fun Postage(day: LocalDate, stamped: Boolean, phase: () -> Float) {
    val color = if (!stamped) MaterialTheme.colorScheme.primary else
        if (LocalDawn.current.dark) Color(0xFFFFAC8F) else Color(0xFFCB4937)
    Box(Modifier.size(72.dp).clearAndSetSemantics {}.graphicsLayer {
        val p = (phase() * 4f).coerceAtMost(1f)
        val size = 1f + .46f * (1f - EaseIntoPlace.transform(p)) - .086f * sin(PI * p).toFloat()
        scaleX = size
        scaleY = size
        rotationZ = if (stamped) -12f + 20f * (1f - p) else 0f
    }.drawBehind {
        val r = size.minDimension * .464f
        drawCircle(color.copy(alpha = .07f), r)
        if (stamped) drawCircle(color, r, style = Stroke(1.9.dp.toPx()))
        for (i in 0..47) {
            val ray = Offset(cos(PI * i / 24).toFloat(), sin(PI * i / 24).toFloat())
            drawCircle(color, .78.dp.toPx(), center + ray * r * if (stamped) .88f else 1f)
        }
        if (stamped) for (i in -1..1) {
            val left = center - Offset(r * 1.25f, i * 4.dp.toPx())
            drawLine(color.copy(alpha = .74f), left, left + Offset(r * .50f, 0f), 1.dp.toPx(), StrokeCap.Round)
        }
    }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Sunrise(Modifier.size(if (stamped) 24.dp else 31.dp), color)
            if (stamped) androidx.compose.foundation.text.BasicText(
                String.format(Locale.ROOT, "%02d.%02d", day.monthValue, day.dayOfMonth),
                Modifier.widthIn(max = 45.dp), maxLines = 1,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                    minFontSize = 6.sp, maxFontSize = 13.sp, stepSize = 1.sp),
                style = androidx.compose.ui.text.TextStyle(color = color, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun MorningNote(note: String) {
    val style = MaterialTheme.typography.titleLarge
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val width = constraints.maxWidth
        val typeset = remember(note, width, style, measurer) {
            fun fits(s: String) = measurer.measure(s, style, maxLines = 1).size.width <= width
            val clause = note.indexOf('，') + 1
            if (clause > 0 && !fits(note) && fits(note.take(clause)) && fits(note.drop(clause)))
                note.take(clause) + "\n" + note.drop(clause)
            else note
        }
        Text(typeset, style = style)
    }
}
