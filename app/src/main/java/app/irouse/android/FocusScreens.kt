package app.irouse.android

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private val presets = listOf(FocusPreset(25, 5), FocusPreset(50, 10))

private data class FocusState(val session: FocusSession?, val tasks: List<FocusTask>, val preset: FocusPreset)

@Composable
fun FocusHome(focus: FocusEngine, requestNotifications: () -> Unit) {
    val state by remember(focus) {
        combine(focus.dao.watchFocus(), focus.dao.watchTasks(), focus.presets, ::FocusState)
    }.collectAsStateWithLifecycle(null)
    val (session, tasks, preset) = state ?: return
    val scope = LocalLifecycleOwner.current.lifecycleScope
    val active = session?.takeUnless { it.phase == FocusPhase.READY }
    val breakOffer = session?.takeIf { it.kind == FocusKind.REST && it.phase == FocusPhase.READY }
    val ready = active == null && breakOffer == null
    val openTasks = tasks.filterNot { it.done }
    // null follows the suggested task. Zero explicitly starts a session without a task.
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = if (selectedId == 0L) null
        else openTasks.find { it.id == (selectedId ?: session?.taskId) } ?: openTasks.firstOrNull()
    var custom by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var endToken by rememberSaveable { mutableStateOf<String?>(null) }
    val motion = LocalMotionEnabled.current
    val startFocus: () -> Unit = {
        scope.launch { focus.start(selected?.id) }
        requestNotifications()
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PageHeading(stringResource(R.string.focus_title))
                Column(
                    Modifier.fillMaxWidth().animateContentSize(if (motion) spring(stiffness = 640f) else snap())
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val status = when {
                        ready -> null
                        breakOffer != null -> R.string.focus_rest
                        active?.phase == FocusPhase.PAUSED ->
                            if (active.kind == FocusKind.REST) R.string.rest_paused else R.string.focus_paused
                        active?.kind == FocusKind.REST -> R.string.rest_running
                        else -> R.string.focus_running
                    }
                    SessionClock(focus, active, breakOffer, preset.work * 60_000L,
                        wind = if (ready) startFocus else null)
                    if (status != null) {
                        AnimatedContent(status, transitionSpec = { fadeTransition(motion) }, label = "Focus status") {
                            Text(stringResource(it), Modifier.visiblePage(it == status), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    val task = when {
                        ready && openTasks.isNotEmpty() -> selected?.title ?: stringResource(R.string.no_task)
                        active?.kind == FocusKind.WORK -> active.taskTitle
                        else -> null
                    }
                    if (!task.isNullOrBlank()) {
                        Text(task, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                when {
                    active != null -> {
                        Action(stringResource(if (active.phase == FocusPhase.RUNNING) R.string.pause else R.string.resume),
                            { scope.launch { focus.toggle(active.token, active.segmentWallAt) } }, Modifier.fillMaxWidth())
                        Action(stringResource(R.string.end_session), { endToken = active.token },
                            Modifier.fillMaxWidth(), primary = false)
                    }
                    breakOffer != null -> {
                        Action(stringResource(R.string.rest_start), {
                            scope.launch { focus.chooseBreak(breakOffer.token, skip = false) }
                        }, Modifier.fillMaxWidth())
                        Action(stringResource(R.string.rest_skip), {
                            scope.launch { focus.chooseBreak(breakOffer.token, skip = true) }
                        }, Modifier.fillMaxWidth(), primary = false)
                    }
                    else -> {
                        val index = presets.indexOf(preset).takeIf { it >= 0 } ?: presets.size
                        val labels = presets.map { stringResource(R.string.focus_preset, it.work, it.rest) } +
                            stringResource(R.string.focus_custom)
                        Segments(labels, index) { i ->
                            if (i == presets.size) custom = true
                            else scope.launch { focus.savePreset(presets[i].work, presets[i].rest) }
                        }
                        Action(stringResource(R.string.focus_start), startFocus, Modifier.fillMaxWidth())
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(stringResource(R.string.tasks), Modifier.weight(1f))
                    if (tasks.isNotEmpty()) TextButton(onClick = { editingId = 0L }) {
                        Text(stringResource(R.string.add_task))
                    }
                }
                if (tasks.isEmpty()) Group {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { editingId = 0L }
                        .heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AddMark()
                        Text(stringResource(R.string.add_task), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (ready && openTasks.isNotEmpty() && selectedId == null) {
                Caption(stringResource(R.string.task_link_hint), Modifier.padding(bottom = 10.dp))
            }
        }
        itemsIndexed(tasks, key = { _, task -> task.id }) { index, task ->
            val shape = RoundedCornerShape(
                topStart = if (index == 0) 22.dp else 0.dp, topEnd = if (index == 0) 22.dp else 0.dp,
                bottomStart = if (index == tasks.lastIndex) 22.dp else 0.dp,
                bottomEnd = if (index == tasks.lastIndex) 22.dp else 0.dp,
            )
            val movement = if (motion) Modifier.animateItem() else Modifier
            Column(movement.clip(shape).background(MaterialTheme.colorScheme.surface)) {
                if (index > 0) GroupLine()
                TaskRow(
                    task, focus, editing = { editingId = task.id }, deleting = { deletingId = task.id },
                    enableUp = !task.done && index > 0, enableDown = index < openTasks.lastIndex,
                    picked = ready && selected == task,
                    select = if (!ready || task.done) null else {
                        { selectedId = if (selected == task) 0L else task.id }
                    },
                )
            }
        }
    }
    if (custom) PresetDialog(preset, close = { custom = false }) { work, rest ->
        scope.launch { focus.savePreset(work, rest) }
        custom = false
    }
    editingId?.let { id ->
        val task = tasks.find { it.id == id }
        if (id == 0L || task != null) NameDialog(task, { editingId = null }) {
            scope.launch { focus.putTask(task, it) }
            editingId = null
        }
    }
    tasks.find { it.id == deletingId }?.let { task ->
        RousePanel(stringResource(R.string.delete_task), { deletingId = null }, stringResource(R.string.delete),
            destructive = true, submit = {
                deletingId = null
                scope.launch { focus.deleteTask(task) }
            }) { Caption(task.title) }
    }
    if (active != null && endToken == active.token) {
        RousePanel(stringResource(R.string.end_confirm), { endToken = null }, stringResource(R.string.end_session),
            destructive = true, submit = {
                scope.launch { focus.endEarly(active.token) }
                endToken = null
            }) { active.taskTitle.takeIf { it.isNotBlank() }?.let { Caption(it) } }
    }
}

@Composable
private fun SessionClock(
    focus: FocusEngine, active: FocusSession?, breakOffer: FocusSession?, presetMs: Long, wind: (() -> Unit)?,
) {
    val idleMillis = breakOffer?.targetMs ?: presetMs
    val running = active?.phase == FocusPhase.RUNNING
    var remaining by remember(active, idleMillis) {
        mutableLongStateOf(active?.let(focus::remaining) ?: idleMillis)
    }
    val owner = LocalLifecycleOwner.current
    if (active != null && running) LaunchedEffect(active, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // AlarmManager owns expiry in the background. Refresh only the visible clock at second boundaries.
            while (true) {
                remaining = focus.remaining(active)
                if (remaining == 0L) break
                delay((remaining - 1L) % 1_000L + 1L)
            }
            focus.finishIfDue(active.token, active.segmentWallAt)
        }
    }
    val session = active ?: breakOffer
    val count = session?.let { litSuns(it.rounds, it.kind == FocusKind.REST) }
    TimerFace(remaining, active?.targetMs ?: idleMillis, running, active?.phase == FocusPhase.PAUSED,
        wind, count, breakOffer != null)
}

@Composable
private fun TimerFace(
    clock: Long, total: Long, running: Boolean, paused: Boolean, wind: (() -> Unit)?,
    suns: Int?, collecting: Boolean,
) {
    val fraction = (clock.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val muted = MaterialTheme.colorScheme.outlineVariant
    val base = MaterialTheme.colorScheme.primary
    val strength = animateFloatAsState(if (paused) .45f else 1f,
        tween(180, easing = EaseIntoPlace), label = "Timer color")
    val progress = animateFloatAsState(fraction,
        if (LocalMotionEnabled.current) tween(220, easing = EaseIntoPlace) else snap(), label = "Time remaining")
    val weight = animateDpAsState(if (running) 12.dp else 9.dp, spring(stiffness = 535f), label = "Timer ring")
    val seconds = (clock + 999) / 1000
    val time = if (seconds >= 3600) String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60)
    val rounds = suns?.let { stringResource(R.string.rounds) + " · " + stringResource(R.string.progress, it, 4) }
    if (LocalConfiguration.current.fontScale > 1.3f) {
        TimeText(time, compact = true)
        if (rounds != null) Caption(rounds)
        LinearProgressIndicator(progress = { progress.value }, modifier = Modifier.fillMaxWidth())
        return
    }
    val dawn = LocalDawn.current
    val face = MaterialTheme.colorScheme.surface
    val halo = MaterialTheme.colorScheme.primaryContainer
    val motion = LocalMotionEnabled.current
    var turn by remember(wind != null) { mutableStateOf<Float?>(null) }
    val winding = turn
    val rewind = animateFloatAsState(winding ?: 0f, if (winding == null && motion)
        tween(225, easing = EaseIntoPlace) else snap(), label = "Release crown")
    val landing = animateFloatAsState(if (collecting) 1f else 0f,
        if (collecting && motion) tween(990) else snap(), label = "Completed round")
    val warmth = animateFloatAsState(if (winding != null) 1f else 0f,
        if (motion) tween(165) else snap(), label = "Light on dial")
    val launch = animateFloatAsState(if (running) 1f else 0f, if (motion && running) tween(730)
        else snap(), label = "Focus sunrise")
    val dial = if (wind != null) Modifier.windToStart({ turn = it }, wind) else Modifier
    val counter = if (rounds == null) Modifier else Modifier.semantics { contentDescription = rounds }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(284.dp).then(dial).then(counter)) {
            val radius = size.minDimension * DialRadius
            val stroke = weight.value.toPx()
            val inset = center - Offset(radius, radius)
            val arcs = Size(radius * 2f, radius * 2f)
            val brush = Brush.sweepGradient(listOf(dawn.iris, base, dawn.aqua, base, dawn.iris))
            drawCircle(Brush.radialGradient(0f to halo, .83f to halo.copy(alpha = .82f),
                1f to halo.copy(alpha = 0f), radius = size.minDimension / 2))
            drawCircle(face, radius)
            drawCircle(muted, radius, style = Stroke(stroke))
            if (progress.value > 0f) {
                drawArc(brush, -90f, 360f * progress.value, false, inset, arcs, alpha = strength.value,
                    style = Stroke(stroke, cap = StrokeCap.Round))
            }
            val filled = winding ?: if (wind != null && warmth.value > 0f) rewind.value else progress.value
            val pulse = sin(PI * launch.value).toFloat().coerceIn(0f, 1f)
            for (tick in 0 until 60) {
                val major = tick % 5 == 0
                val lit = winding != null && tick / 60f < winding
                val ink = if (lit) dawn.sun else base.copy(alpha = if (major) .54f else .22f)
                val inner = (if (major) .79f else .835f) - if (lit) .055f else .037f * pulse
                drawLine(ink, dialPoint(radius, tick / 60f, inner), dialPoint(radius, tick / 60f, .865f),
                    (if (major) 1.7f else 1f).dp.toPx(), StrokeCap.Round)
            }
            if (wind != null || pulse > 0f || warmth.value > 0f) {
                windingLight(radius, filled, warmth.value, base, pulse, dawn.dark)
            }
            val tip = dialPoint(radius, filled)
            val knob = if (wind == null) stroke else stroke * (1.43f + .34f * warmth.value)
            if (!collecting || landing.value == 1f) {
                drawCircle(face, knob * .92f, tip)
                drawCircle(if (paused) muted else dawn.sun, knob * .71f, tip)
            }
            if (suns != null) sunCounter(radius, suns, if (collecting) landing.value else 1f, dawn.sun, base, face)
        }
        TimeText(time, Modifier.widthIn(max = 171.dp), compact = false)
        if (wind != null) {
            val formatter = remember(LocalConfiguration.current) { NumberFormat.getPercentInstance() }
            val hint = when (winding) {
                null -> stringResource(R.string.wind_hint)
                1f -> stringResource(R.string.wind_release)
                else -> formatter.format(winding.toDouble())
            }
            Text(hint, Modifier.padding(top = 103.dp).widthIn(max = 151.dp).clearAndSetSemantics {},
                style = MaterialTheme.typography.labelMedium, color = base, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TaskRow(
    task: FocusTask, focus: FocusEngine, editing: () -> Unit, deleting: () -> Unit,
    enableUp: Boolean, enableDown: Boolean, picked: Boolean, select: (() -> Unit)?,
) {
    val scope = LocalLifecycleOwner.current.lifecycleScope
    var actions by remember(task.id) { mutableStateOf(false) }
    val toggle = stringResource(if (task.done) R.string.task_open else R.string.task_done)
    val options = stringResource(R.string.task_options)
    val background by animateColorAsState(
        if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        tween(160, easing = EaseIntoPlace), label = "Selected task",
    )
    Row(
        Modifier.fillMaxWidth().background(background).padding(horizontal = 5.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaskSun(task.done, "$toggle, ${task.title}") { scope.launch { focus.checkTask(task) } }
        val click = if (select == null) Modifier else Modifier
            .clickable(role = Role.Button, onClickLabel = stringResource(if (picked) R.string.no_task else R.string.choose_task),
                onClick = select)
            .semantics { selected = picked }
        Row(Modifier.weight(1f).then(click).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(task.title, Modifier.weight(1f).padding(vertical = 8.dp),
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                color = when {
                    task.done -> MaterialTheme.colorScheme.onSurfaceVariant
                    picked -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                })
            if (picked) TabSymbol(1, MaterialTheme.colorScheme.primary)
        }
        Box {
            IconButton({ actions = true }, Modifier.semantics { contentDescription = "$options, ${task.title}" }) {
                Text("⋯", style = MaterialTheme.typography.titleLarge)
            }
            if (actions) RousePanel(task.title, { actions = false }) { exit ->
                Group {
                    SettingRow(stringResource(R.string.edit_task), onClick = { exit { actions = false; editing() } })
                    if (enableUp) {
                        GroupLine()
                        SettingRow(stringResource(R.string.move_up), onClick = { exit {
                            actions = false
                            scope.launch { focus.moveTask(task, -1) }
                        } })
                    }
                    if (enableDown) {
                        GroupLine()
                        SettingRow(stringResource(R.string.move_down), onClick = { exit {
                            actions = false
                            scope.launch { focus.moveTask(task, 1) }
                        } })
                    }
                    GroupLine()
                    TextButton({ exit { actions = false; deleting() } }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetDialog(preset: FocusPreset, close: () -> Unit, save: (Int, Int) -> Unit) {
    var work by rememberSaveable { mutableStateOf(preset.work.toString()) }
    var rest by rememberSaveable { mutableStateOf(preset.rest.toString()) }
    val workNumber = work.toIntOrNull()
    val restNumber = rest.toIntOrNull()
    val valid = workNumber != null && workNumber in 1..240 && restNumber != null && restNumber in 1..120
    RousePanel(stringResource(R.string.focus_custom), close, stringResource(R.string.save), valid,
        submit = { if (valid) save(workNumber!!, restNumber!!) }) {
        PanelField(work, { work = it.filter(Char::isDigit).take(3) }, stringResource(R.string.focus_work),
            Modifier.fillMaxWidth(), numeric = true, suffix = stringResource(R.string.minutes_input))
        PanelField(rest, { rest = it.filter(Char::isDigit).take(3) }, stringResource(R.string.focus_rest),
            Modifier.fillMaxWidth(), numeric = true, suffix = stringResource(R.string.minutes_input))
        if (!valid) Caption(stringResource(R.string.duration_invalid))
    }
}

@Composable
private fun NameDialog(task: FocusTask?, close: () -> Unit, save: (String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(task?.title.orEmpty()) }
    RousePanel(stringResource(if (task == null) R.string.new_task else R.string.edit_task),
        close, stringResource(R.string.save), title.isNotBlank(), submit = { save(title) }) {
        PanelField(title, { title = it.take(100) }, stringResource(R.string.task_name), Modifier.fillMaxWidth())
    }
}

@Composable
fun HistoryHome(graph: RouseGraph) {
    var writing by rememberSaveable { mutableStateOf(false) }
    if (writing) EmailFeedback(graph.updates.version, graph.lastAlarm) { writing = false }
    var week by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(minuteNow()).atZone(zone).toLocalDate()
    val fullPeriod = remember(today, zone) { HistoryPeriod(today, zone, week = true) }
    val period = remember(fullPeriod, week) { fullPeriod.copy(week = week) }
    val focus by remember(graph, fullPeriod) {
        graph.focus.dao.focusHistory(fullPeriod.start)
    }.collectAsStateWithLifecycle(emptyList())
    val alarms by remember(graph, fullPeriod) {
        graph.wake.dao.history(fullPeriod.start)
    }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(graph) { graph.personal.dao().labels() }.collectAsStateWithLifecycle(emptyList())
    val names = remember(labels) { labels.associate { it.id to it.text } }
    val summary = remember(period, focus) { period.summarize(focus) }
    val wakeUps = remember(period, alarms) { alarms.filter { it.completedAt in period.start until period.end } }
    val prints = remember(wakeUps, zone) { morningArchive(wakeUps, zone) }
    val motion = LocalMotionEnabled.current
    val dateFormat = android.text.format.DateFormat.getMediumDateFormat(LocalContext.current)
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.history_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineLarge)
                PrivacyButton()
            }
        }
        item {
            Segments(listOf(stringResource(R.string.today), stringResource(R.string.week)), if (week) 1 else 0) {
                week = it == 1
            }
        }
        item {
            Group {
                Column(Modifier.fillMaxWidth().animateContentSize(if (motion) spring(stiffness = 640f) else snap())
                    .padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Metrics(
                        formatMinutes(summary.totalMs), stringResource(R.string.focus_minutes),
                        String.format(Locale.getDefault(), "%d", summary.rounds), stringResource(R.string.rounds),
                        overview = true,
                    )
                    if (summary.totalMs == 0L && summary.rounds == 0) Caption(stringResource(R.string.no_focus_history))
                    else if (week && summary.totalMs > 0) DailyChart(period.days, summary.daily)
                }
            }
        }
        item("update") {
            Group {
                UpdateRow(graph.updates)
                GroupLine()
                SettingRow(stringResource(R.string.feedback_title), onClick = { writing = true },
                    symbol = R.drawable.ic_mail) { Chevron() }
            }
        }
        if (prints.isNotEmpty()) item("postcards") { MorningGallery(prints, graph.postmarks) }
        item { SectionTitle(stringResource(R.string.alarm_history), Modifier.padding(top = 8.dp)) }
        if (wakeUps.isEmpty()) {
            item {
                Group {
                    Caption(stringResource(R.string.no_wake_history), Modifier.padding(start = 20.dp, top = 18.dp, end = 20.dp))
                    MorningSky(Modifier.fillMaxWidth().height(130.dp), 126.dp, inset = true)
                }
            }
        }
        items(wakeUps, key = { it.id }) { run ->
            Group {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label(names[run.alarmId].orEmpty().ifBlank { stringResource(R.string.alarm_default) })
                    Caption("${dateFormat.format(Date(run.completedAt))} · ${deviceTime(run.completedAt)}")
                    Metrics(formatPrecision(run.challengeMillis), stringResource(R.string.challenge_time),
                        String.format(Locale.getDefault(), "%d", run.snoozes), stringResource(R.string.snoozes))
                }
            }
        }
        if (summary.tasks.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.task_breakdown)) }
            item {
                Group {
                    summary.tasks.forEachIndexed { index, (title, duration) ->
                        if (index > 0) GroupLine()
                        SettingRow(title.ifBlank { stringResource(R.string.no_task) }) {
                            Caption(stringResource(R.string.duration_decimal_min, formatMinutes(duration)))
                        }
                    }
                }
            }
        }
        item("copyright") { CopyrightLine() }
    }
}

@Composable
private fun DailyChart(days: List<LocalDate>, amounts: List<Long>) {
    val max = amounts.max().coerceAtLeast(1L)
    val motion = LocalMotionEnabled.current
    val show = remember { androidx.compose.animation.core.Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) show.animateTo(1f, tween(450, easing = EaseIntoPlace)) else show.snapTo(1f)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        days.forEachIndexed { index, day ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                Caption(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), Modifier.widthIn(min = 40.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant)) {
                    val gradient = Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, LocalDawn.current.aqua))
                    Canvas(Modifier.fillMaxSize()) {
                        val width = size.width * amounts[index].toFloat() / max * show.value
                        drawRoundRect(gradient, size = Size(width, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * .5f))
                    }
                }
                Caption(stringResource(R.string.duration_decimal_min, formatMinutes(amounts[index])))
            }
        }
    }
}

@Composable
private fun Metrics(left: String, leftLabel: String, right: String, rightLabel: String, overview: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val dawn = LocalDawn.current
    val stack = LocalConfiguration.current.fontScale > 1.3f
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), maxItemsInEachRow = if (stack) 1 else 2) {
        listOf(left to leftLabel, right to rightLabel).forEachIndexed { index, (number, caption) ->
            val ink = if (index == 0) colors.primary else if (dawn.dark) dawn.iris else Color(0xFF6742BD)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (overview && !stack) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(ink.copy(alpha = .11f)),
                        contentAlignment = Alignment.Center) {
                        if (index == 0) TabSymbol(1, ink) else Canvas(Modifier.size(23.dp)) {
                            val w = size.width
                            drawCircle(ink, w * .4f, style = Stroke(w * .076f))
                            val mid = Offset(w * .46f, w * .63f)
                            drawLine(ink, Offset(w * .3f, w * .48f), mid, w * .085f, StrokeCap.Round)
                            drawLine(ink, mid, Offset(w * .7f, w * .37f), w * .085f, StrokeCap.Round)
                        }
                    }
                }
                Text(number, style = if (overview) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
                    color = colors.onSurface)
                Caption(caption)
            }
        }
    }
}

private fun formatMinutes(ms: Long): String {
    val locale = Locale.getDefault()
    return if (ms % 60_000L == 0L) String.format(locale, "%d", ms / 60_000L)
    else if (ms < 6_000L) String.format(locale, "%.2f", ms / 60_000.0)
    else String.format(locale, "%.1f", ms / 60_000.0)
}

internal fun formatPrecision(ms: Long): String = String.format(Locale.getDefault(), "%d:%02d", ms / 60_000, ms / 1_000 % 60)
