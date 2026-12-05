package app.irouse.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
                val running by remember { graph.wake.dao.watchRinging() }.collectAsStateWithLifecycle(null)
                val scope = rememberCoroutineScope()
                var complete by rememberSaveable { mutableStateOf(false) }
                var lastId by rememberSaveable { mutableStateOf("") }
                var busy by remember { mutableStateOf(false) }
                var snoozeError by remember { mutableStateOf(false) }
                val run = running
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
                                if (lastId != run.id) LaunchedEffect(run.id) {
                                    lastId = run.id
                                    complete = false
                                    snoozeError = false
                                }
                                var label by remember(run.id) { mutableStateOf("") }
                                LaunchedEffect(run.id) { label = graph.wake.label(run.alarmId) }
                                var now by remember { mutableStateOf(System.currentTimeMillis()) }
                                LaunchedEffect(Unit) {
                                    while (true) {
                                        now = System.currentTimeMillis()
                                        delay(1_000)
                                    }
                                }
                                DawnCard {
                                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Sunrise()
                                            Label(stringResource(R.string.app_name))
                                        }
                                        TimeText(deviceTime(now))
                                        SectionTitle(
                                            if (run.verification) stringResource(R.string.recheck_alarm)
                                            else label.ifBlank { stringResource(R.string.alarm_default) },
                                        )
                                    }
                                }
                                androidx.compose.runtime.key(run.id, run.seed) {
                                    ChallengeBody(run.options, run.seed, run.progress, busy) { answer ->
                                        if (!busy) {
                                            busy = true
                                            scope.launch {
                                                try { if (graph.wake.answer(run.id, run.progress, answer)) complete = true }
                                                finally { busy = false }
                                            }
                                        }
                                    }
                                }
                                if (run.options.snooze && run.snoozes == 0 && !run.verification) {
                                    Action(stringResource(R.string.snooze_button), {
                                        if (!busy) {
                                            busy = true
                                            scope.launch {
                                                try {
                                                    if (graph.wake.snooze(run.id)) finish() else snoozeError = true
                                                } finally { busy = false }
                                            }
                                        }
                                    }, Modifier.fillMaxWidth(), primary = false)
                                    if (snoozeError) Caption(stringResource(R.string.snooze_error))
                                }
                            } else if (complete) {
                                DawnCard {
                                    Column(Modifier.padding(20.dp)) {
                                        DawnHorizon(Modifier.fillMaxWidth().height(140.dp), reveal = true)
                                        PageHeading(stringResource(R.string.completed_challenge))
                                    }
                                }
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
fun PracticeScreen(options: AlarmOptions, seed: Long, close: () -> Unit) {
    var step by rememberSaveable(seed) { mutableStateOf(0) }
    var offset by rememberSaveable(seed) { mutableStateOf(0) }
    var visible by rememberSaveable(seed) { mutableStateOf(true) }
    var mistakes by rememberSaveable(seed) { mutableStateOf(0) }
    val progress = ChallengeProgress(step, offset, visible, mistakes)
    val challenge = remember(options, seed) { Challenge(options, seed) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageHeading(stringResource(R.string.practice)) {
            Action(stringResource(R.string.back), close, primary = false)
        }
        if (step >= challenge.size) {
            Text(stringResource(R.string.practice_done), style = MaterialTheme.typography.headlineMedium)
            Action(stringResource(R.string.finish_practice), close, Modifier.fillMaxWidth())
        } else {
            ChallengeBody(options, seed, progress) { value ->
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
    pending: Boolean = false, onInput: (Int?) -> Unit,
) {
    val challenge = remember(options, seed) { Challenge(options, seed) }
    var answer by rememberSaveable(seed, progress.step) { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val motion = LocalMotionEnabled.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val questionOffset = with(LocalDensity.current) { 12.dp.roundToPx() } * direction
    val completion = animateFloatAsState(progress.step.toFloat() / challenge.size,
        tween(190, easing = EaseIntoPlace), label = "Challenge progress")
    Group {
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
                modifier = Modifier.fillMaxWidth(),
            )
            when (challenge.kind) {
                ChallengeKind.MATH -> {
                    Caption(stringResource(R.string.math_hint))
                    AnimatedContent(
                        progress.step, Modifier.fillMaxWidth(),
                        transitionSpec = { pageTransition(questionOffset, motion) },
                        label = "Math problem",
                    ) { step ->
                        Text(challenge.problem(step).expression, Modifier.visiblePage(step == progress.step),
                            style = MaterialTheme.typography.headlineLarge)
                    }
                    fun submit() {
                        val parsed = answer.toIntOrNull() ?: return
                        if (!pending) {
                            keyboard?.hide()
                            onInput(parsed)
                            answer = ""
                        }
                    }
                    OutlinedTextField(
                        answer, { value -> answer = value.filter(Char::isDigit).take(6) },
                        Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.answer)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }), singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Action(stringResource(R.string.check_answer), ::submit, Modifier.fillMaxWidth(),
                        enabled = !pending && answer.toIntOrNull() != null)
                }
                ChallengeKind.ORDER -> {
                    Caption(stringResource(R.string.order_hint))
                    NumberPad(challenge.order, pending) { onInput(it) }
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
                    NumberPad((1..6).toList(), pending) { onInput(it) }
                }
                ChallengeKind.RANDOM -> Unit
            }
            if (progress.mistakes > 0) Text(
                stringResource(R.string.try_again), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun NumberPad(digits: List<Int>, pending: Boolean, press: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        digits.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { number ->
                    Action(String.format(Locale.getDefault(), "%d", number), { press(number) },
                        Modifier.weight(1f), primary = false, enabled = !pending)
                }
            }
        }
    }
}
