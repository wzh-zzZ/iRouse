package app.irouse.android

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import java.util.Locale

internal val IntroSeen = booleanPreferencesKey("intro_seen")

@Composable
internal fun Onboarding(replaying: Boolean, active: Boolean, complete: (Int?) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableIntStateOf(0) }
    var wakeMinutes by rememberSaveable { mutableIntStateOf(7 * 60) }
    val density = LocalDensity.current
    val wideType = density.fontScale > 1.3f
    val shortScreen = with(density) { LocalWindowInfo.current.containerSize.height.toDp() < 630.dp }
    val motion = LocalMotionEnabled.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val stepOffset = with(density) { 22.dp.roundToPx() } * direction
    BackHandler(active && (step > 0 || replaying)) {
        if (step > 0) step-- else complete(null)
    }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = ContentWidth).fillMaxSize().padding(horizontal = 24.dp)) {
                Row(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sunrise(Modifier.size(26.dp))
                        Label(stringResource(R.string.app_name))
                    }
                    if (step > 0) TextButton(onClick = { step-- }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.back))
                    }
                    if (step != 2) TextButton(onClick = { complete(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.intro_skip))
                    }
                }
                AnimatedContent(
                    targetState = step,
                    modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                    transitionSpec = { pageTransition(if (targetState > initialState) stepOffset else -stepOffset, motion) },
                    contentAlignment = Alignment.Center,
                    label = "Guide page",
                ) { page ->
                    val (heading, description) = when (page) {
                        0 -> R.string.intro_welcome to R.string.intro_welcome_hint
                        1 -> R.string.intro_try to R.string.intro_try_hint
                        else -> R.string.intro_time to R.string.intro_time_hint
                    }
                    Column(
                        Modifier.fillMaxWidth().visiblePage(page == step).verticalScroll(rememberScrollState())
                            .padding(vertical = if (shortScreen) 8.dp else 16.dp),
                        verticalArrangement = Arrangement.spacedBy(if (shortScreen) 14.dp else 20.dp),
                    ) {
                        if (page == 0) DawnCard {
                            DawnHorizon(Modifier.fillMaxWidth().height(if (shortScreen) 135.dp else 238.dp), reveal = true)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text(stringResource(heading), Modifier.semantics { heading() },
                                style = MaterialTheme.typography.headlineLarge)
                            Text(stringResource(description), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        when (page) {
                            1 -> IntroPractice(answer) { answer = it }
                            2 -> {
                                val context = LocalContext.current
                                val hour = wakeMinutes / 60
                                val minute = wakeMinutes % 60
                                DawnCard(
                                    Modifier.clickable(role = Role.Button) {
                                        showTimePicker(context, hour, minute) { h, m -> wakeMinutes = h * 60 + m }
                                    },
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(20.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            TimeText(wallTime(hour, minute), compact = true)
                                            Label(stringResource(R.string.intro_change_time))
                                        }
                                        if (!wideType) DawnDial(hour, minute)
                                    }
                                }
                            }
                        }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (shortScreen) 10.dp else 16.dp),
                ) {
                    GuideProgress(step)
                    Action(
                        stringResource(if (step == 2) R.string.intro_review else R.string.intro_continue),
                        { if (step == 2) complete(wakeMinutes) else step++ }, Modifier.fillMaxWidth(),
                    )
                    AnimatedVisibility(
                        visible = step == 2,
                        enter = if (motion) expandVertically(tween(185, easing = EaseIntoPlace)) + fadeIn(tween(155))
                            else EnterTransition.None,
                        exit = if (motion) shrinkVertically(tween(160, easing = EaseIntoPlace)) + fadeOut(tween(90))
                            else ExitTransition.None,
                    ) {
                        TextButton(
                            onClick = { if (step == 2) complete(null) },
                            modifier = Modifier.visiblePage(step == 2).heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.intro_explore), textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideProgress(step: Int) {
    val location = stringResource(R.string.progress, step + 1, 3)
    val selected = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    val order = if (LocalLayoutDirection.current == LayoutDirection.Ltr) step else 2 - step
    val position = animateFloatAsState(order.toFloat(), spring(stiffness = 640f), label = "Guide progress")
    Canvas(Modifier.width(56.dp).height(6.dp).semantics { contentDescription = location }) {
        val stepGap = 17.dp.toPx()
        val left = (size.width - stepGap * 2) / 2
        val radius = size.height / 2
        for (index in 0..2) drawCircle(track, radius, Offset(left + stepGap * index, radius))
        val width = 18.dp.toPx()
        drawRoundRect(selected, Offset(left + stepGap * position.value - width / 2, 0f),
            Size(width, size.height), CornerRadius(radius))
    }
}

@Composable
private fun IntroPractice(answer: Int, select: (Int) -> Unit) {
    val correct = answer == 12
    val feedback = if (correct) R.string.intro_correct else if (answer != 0) R.string.try_again else 0
    val motion = LocalMotionEnabled.current
    val haptics = LocalHapticFeedback.current
    Group {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Text(String.format(Locale.getDefault(), "%d + %d = ?", 7, 5), Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf(10, 12, 14).forEach { choice ->
                    Action(
                        String.format(Locale.getDefault(), "%d", choice),
                        {
                            if (choice == 12 && !correct) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            select(choice)
                        },
                        Modifier.weight(1f), primary = choice == 12 && correct,
                    )
                }
            }
            AnimatedContent(
                feedback,
                Modifier.heightIn(min = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                transitionSpec = { fadeTransition(motion) },
                label = "Practice result",
            ) { message ->
                if (message != 0) Row(
                    Modifier.visiblePage(message == feedback),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ink = if (message == R.string.intro_correct) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error
                    if (message == R.string.intro_correct) Canvas(Modifier.size(16.dp)) {
                        val elbow = Offset(size.width * .41f, size.height * .68f)
                        drawLine(ink, Offset(size.width * .19f, size.height * .49f), elbow, 2.dp.toPx(), StrokeCap.Round)
                        drawLine(ink, elbow, Offset(size.width * .82f, size.height * .28f), 2.dp.toPx(), StrokeCap.Round)
                    }
                    Text(stringResource(message), style = MaterialTheme.typography.bodyMedium, color = ink)
                }
            }
        }
    }
}

internal fun showTimePicker(context: Context, hour: Int, minute: Int, change: (Int, Int) -> Unit) {
    TimePickerDialog(context, { _, h, m -> change(h, m) }, hour, minute, DateFormat.is24HourFormat(context)).show()
}
