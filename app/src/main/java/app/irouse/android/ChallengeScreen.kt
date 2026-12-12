package app.irouse.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// A null emission means the queue is empty. Before Room's first emission we don't know yet.
private data class RingSnapshot(val run: WakeRun?)

class RingActivity : ComponentActivity() {
    private val graph by lazy { (application as RouseApp).graph }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        RingService.start(this)
        setContent {
            RouseTheme {
                val snapshot by remember {
                    graph.wake.dao.watchRinging().map(::RingSnapshot)
                }.collectAsStateWithLifecycle(null)
                val scope = rememberCoroutineScope()
                var complete by rememberSaveable { mutableStateOf(false) }
                var lastLight by rememberSaveable { mutableFloatStateOf(0f) }
                // Keep the last question on screen until the transaction returns its outcome.
                var pending by remember { mutableStateOf<WakeRun?>(null) }
                val run = snapshot?.run ?: pending
                Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
                    Box(
                        Modifier.fillMaxSize().safeDrawingPadding(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            Modifier.widthIn(max = ContentWidth).fillMaxSize().verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (run != null) {
                                var snoozeError by remember(run.id) { mutableStateOf(false) }
                                var label by remember(run.id) { mutableStateOf("") }
                                LaunchedEffect(run.id, run.seed) {
                                    complete = false
                                    if (!run.verification) label = graph.wake.label(run.alarmId)
                                }
                                RingHeader(
                                    if (run.verification) stringResource(R.string.recheck_alarm)
                                    else label.ifBlank { stringResource(R.string.alarm_default) },
                                )
                                key(run.id, run.seed) {
                                    ChallengeBody(run.options, run.seed, run.progress, pending != null) { answer, light ->
                                        if (pending == null) {
                                            pending = run
                                            scope.launch {
                                                try {
                                                    if (graph.wake.answer(run.id, run.progress, answer)) {
                                                        lastLight = light
                                                        complete = true
                                                    }
                                                } finally { pending = null }
                                            }
                                        }
                                    }
                                }
                                if (run.options.snooze && run.snoozes == 0 && !run.verification) {
                                    Action(stringResource(R.string.snooze_button), {
                                        if (pending == null) {
                                            pending = run
                                            scope.launch {
                                                try {
                                                    if (!graph.wake.snooze(run.id)) snoozeError = true
                                                    else if (graph.wake.dao.ringing() == null) finish()
                                                } finally { pending = null }
                                            }
                                        }
                                    }, Modifier.fillMaxWidth(), primary = false)
                                    if (snoozeError) Caption(stringResource(R.string.snooze_error))
                                }
                            } else if (snapshot == null) {
                                RingHeader(stringResource(R.string.alarm_starting))
                            } else if (complete) {
                                DawnFinish(stringResource(R.string.completed_challenge), lastLight)
                                if (userUnlocked) {
                                    Action(stringResource(R.string.go_focus), {
                                        graph.focusShortcut.value = true
                                        startActivity(Intent(this@RingActivity, MainActivity::class.java)
                                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                                        finish()
                                    }, Modifier.fillMaxWidth())
                                }
                                Action(stringResource(R.string.close), { finish() }, Modifier.fillMaxWidth(), primary = false)
                            } else {
                                PageHeading(stringResource(R.string.app_name))
                                Caption(stringResource(R.string.alarm_idle))
                                Action(stringResource(R.string.close), { finish() }, Modifier.fillMaxWidth(), primary = false)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DawnFinish(title: String, lastLight: Float) {
    var replay by remember { mutableIntStateOf(0) }
    val motion = LocalMotionEnabled.current
    val description = stringResource(R.string.replay_dawn)
    Group {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            PageHeading(title)
        }
        val trigger = if (!motion) Modifier else Modifier.clickable(role = Role.Button) { replay++ }
            .semantics { contentDescription = description }
        Box(Modifier.fillMaxWidth().then(trigger)) {
            MorningSky(Modifier.fillMaxWidth().height(245.dp), 234.dp, reveal = true, inset = true,
                progress = lastLight, replay = replay)
            if (motion) {
                val ink = MaterialTheme.colorScheme.primary
                Canvas(Modifier.align(Alignment.TopEnd).size(52.dp).padding(16.dp)) {
                    val w = size.width
                    drawArc(ink, -135f, 287f, false, Offset(w * .12f, w * .12f), size * .76f,
                        style = Stroke(w * .09f, cap = StrokeCap.Round))
                    val corner = Offset(w * .18f, w * .28f)
                    drawLine(ink, corner, corner - Offset(0f, w * .23f), w * .09f, StrokeCap.Round)
                    drawLine(ink, corner, corner + Offset(w * .23f, 0f), w * .09f, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun RingHeader(title: String) {
    val now = minuteNow()
    DawnCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Sunrise()
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            TimeText(deviceTime(now))
        }
    }
}

@Composable
fun PracticeScreen(options: AlarmOptions, seed: Long, close: () -> Unit) {
    var step by rememberSaveable(seed) { mutableIntStateOf(0) }
    var offset by rememberSaveable(seed) { mutableIntStateOf(0) }
    var visible by rememberSaveable(seed) { mutableStateOf(true) }
    var mistakes by rememberSaveable(seed) { mutableIntStateOf(0) }
    var lastLight by rememberSaveable(seed) { mutableFloatStateOf(0f) }
    val progress = ChallengeProgress(step, offset, visible, mistakes)
    val challenge = remember(options, seed) { Challenge(options, seed) }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (step >= challenge.size) {
            DawnFinish(stringResource(R.string.practice_done), lastLight)
            Action(stringResource(R.string.finish_practice), close, Modifier.fillMaxWidth())
        } else {
            PageHeading(stringResource(R.string.practice)) {
                Action(stringResource(R.string.back), close, primary = false)
            }
            ChallengeBody(options, seed, progress) { value, light ->
                lastLight = light
                val next = if (value == null) challenge.hideSequence(progress) else challenge.respond(progress, value)
                step = next.step
                offset = next.offset
                visible = next.showing
                mistakes = next.mistakes
            }
        }
    }
}

@Composable
private fun ChallengeBody(
    options: AlarmOptions, seed: Long, progress: ChallengeProgress,
    pending: Boolean = false, submitAnswer: (Int?, Float) -> Unit,
) {
    val challenge = remember(options, seed) { Challenge(options, seed) }
    var answer by rememberSaveable(seed, progress.step) { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    val motion = LocalMotionEnabled.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val questionOffset = with(LocalDensity.current) { 12.dp.roundToPx() } * direction
    val partial = if (challenge.kind == ChallengeKind.MEMORY && !progress.showing) {
        progress.offset.toFloat() / challenge.sequence(progress.step).size
    } else 0f
    val fraction = (progress.step + partial) / challenge.size
    fun onInput(value: Int?) = submitAnswer(value, fraction)
    val completion = animateFloatAsState(fraction,
        tween(190, easing = EaseIntoPlace), label = "Challenge progress")
    var previous by remember(seed) { mutableStateOf(progress) }
    LaunchedEffect(progress) {
        if (options.vibrate) {
            when {
                progress.mistakes > previous.mistakes -> haptics.performHapticFeedback(HapticFeedbackType.Reject)
                progress.step > previous.step -> haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        }
        previous = progress
    }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Group {
        val height = if (typing) 60.dp else 106.dp
        MorningSky(Modifier.fillMaxWidth().height(height), height, inset = true, progress = fraction)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(stringResource(challengeKey(challenge.kind)), Modifier.weight(1f))
                Caption(stringResource(R.string.progress, progress.step, challenge.size),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            LinearProgressIndicator(
                progress = { completion.value },
                // The adjacent live text already announces the exact count.
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            )
            when (challenge.kind) {
                ChallengeKind.MATH -> {
                    val retry = progress.mistakes > 0 && answer.isEmpty()
                    if (retry) RetryHint() else Caption(stringResource(R.string.math_hint))
                    AnimatedContent(
                        progress.step, Modifier.fillMaxWidth(),
                        transitionSpec = { pageTransition(questionOffset, motion) },
                        label = "Math problem",
                    ) { step ->
                        Text(challenge.problem(step).expression, Modifier.visiblePage(step == progress.step)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.headlineLarge)
                    }
                    fun submit() {
                        val parsed = answer.toIntOrNull() ?: return
                        if (!pending) {
                            onInput(parsed)
                            answer = ""
                        }
                    }
                    OutlinedTextField(
                        answer, { value -> answer = value.filter(Char::isDigit).take(6) },
                        Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.answer)) },
                        isError = retry,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }), singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Action(stringResource(R.string.check_answer), ::submit, Modifier.fillMaxWidth(),
                        enabled = !pending && answer.toIntOrNull() != null)
                }
                ChallengeKind.ORDER -> {
                    Caption(stringResource(R.string.order_hint))
                    NumberPad(challenge.order, completed = progress.step) { if (!pending) onInput(it) }
                }
                ChallengeKind.MEMORY -> if (progress.showing) {
                    Caption(stringResource(R.string.memory_hint))
                    Text(
                        challenge.sequence(progress.step).joinToString("  ") { String.format(Locale.getDefault(), "%d", it) },
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Action(stringResource(R.string.memory_reveal), { onInput(null) },
                        Modifier.fillMaxWidth(), enabled = !pending)
                } else {
                    Caption(stringResource(R.string.memory_enter))
                    Caption(stringResource(R.string.progress, progress.offset, challenge.sequence(progress.step).size),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    NumberPad((1..6).toList()) { if (!pending) onInput(it) }
                }
                ChallengeKind.RANDOM -> Unit
            }
            if (challenge.kind != ChallengeKind.MATH && progress.mistakes > 0) RetryHint()
        }
    }
}

@Composable
private fun RetryHint() {
    Text(stringResource(R.string.try_again), color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun NumberPad(digits: List<Int>, completed: Int = 0, press: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        digits.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { number ->
                    Action(String.format(Locale.getDefault(), "%d", number), { press(number) },
                        Modifier.weight(1f).heightIn(min = 64.dp), primary = false, enabled = number > completed)
                }
            }
        }
    }
}
