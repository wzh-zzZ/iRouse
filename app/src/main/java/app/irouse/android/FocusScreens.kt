package app.irouse.android

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FocusHome(focus: FocusEngine) {
    val scope = rememberCoroutineScope()
    val session by remember(focus) { focus.dao.watchFocus() }.collectAsStateWithLifecycle(null)
    val tasks by remember(focus) { focus.dao.watchTasks() }.collectAsStateWithLifecycle(emptyList())
    val default by remember(focus) { focus.presets }.collectAsStateWithLifecycle(FocusPreset())
    val value = session
    val running = value?.phase == FocusPhase.RUNNING
    val paused = value?.phase == FocusPhase.PAUSED
    val incomplete = running || paused
    val restReady = value?.kind == FocusKind.REST && value.phase == FocusPhase.READY
    var remaining by remember { mutableLongStateOf(0L) }
    LaunchedEffect(value) {
        if (value != null) {
            do {
                remaining = focus.remaining(value)
                if (!running || remaining <= 0) break
                delay(250)
            } while (true)
            if (running && remaining == 0L) focus.finishIfDue(value.token, value.segmentWallAt)
        }
    }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val openTasks = tasks.filterNot { it.done }
    val currentTask = openTasks.firstOrNull { it.id == selected } ?: openTasks.firstOrNull()
    var choice by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FocusTask?>(null) }
    var taskDialog by remember { mutableStateOf(false) }
    var endDialog by remember { mutableStateOf(false) }
    val focusText = when {
        paused -> R.string.focus_paused
        incomplete && value.kind == FocusKind.REST -> R.string.rest_running
        incomplete -> R.string.focus_running
        restReady -> R.string.rest_start
        else -> R.string.focus_ready
    }
    val displayMs = when {
        incomplete -> remaining.takeIf { it > 0L } ?: focus.remaining(value)
        restReady -> value.targetMs
        else -> default.work * 60_000L
    }
    val motion = LocalMotionEnabled.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageHeading(stringResource(R.string.focus_title))
        DawnCard {
            Column(Modifier.fillMaxWidth().animateContentSize(if (motion) spring(stiffness = 640f) else snap())
                .padding(horizontal = 20.dp, vertical = 19.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedContent(focusText, transitionSpec = { fadeTransition(motion) }, label = "Focus status") { message ->
                    Text(stringResource(message), Modifier.visiblePage(message == focusText),
                        style = MaterialTheme.typography.titleMedium)
                }
                if (incomplete && value.taskTitle.isNotBlank()) Caption(value.taskTitle)
                TimerFace(displayMs, if (incomplete) value.targetMs else displayMs, running, paused)
            }
        }
        when {
            incomplete -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action(stringResource(if (running) R.string.pause else R.string.resume),
                        { scope.launch { focus.toggle(value.token, value.segmentWallAt) } }, Modifier.fillMaxWidth())
                    Action(stringResource(R.string.end_session), { endDialog = true },
                        Modifier.fillMaxWidth(), primary = false)
                    if (paused) Caption(stringResource(R.string.focus_interrupted))
                }
            }
            restReady -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action(stringResource(R.string.rest_start), { scope.launch { focus.beginNext() } }, Modifier.fillMaxWidth())
                    Action(stringResource(R.string.rest_skip), {
                        scope.launch { focus.start(default.work, default.rest, currentTask?.id) }
                    }, Modifier.fillMaxWidth(), primary = false)
                }
            }
            else -> {
                Group {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(FocusPreset(25, 5), FocusPreset(50, 10)).forEach { preset ->
                            FilterChip(
                                default == preset, { scope.launch { focus.savePreset(preset.work, preset.rest) } },
                                label = { Text(stringResource(R.string.focus_preset, preset.work, preset.rest)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                        FilterChip(
                            default !in listOf(FocusPreset(25, 5), FocusPreset(50, 10)), { custom = true },
                            label = { Text(stringResource(R.string.focus_custom)) }, modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                    if (openTasks.isNotEmpty()) {
                        GroupLine()
                        SettingRow(
                            stringResource(R.string.choose_task),
                            if (choice) stringResource(R.string.no_task) else currentTask?.title,
                            onClick = { taskDialog = true; editing = TaskSelector },
                        ) {
                            Text("›", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Action(stringResource(R.string.focus_start), {
                    scope.launch { focus.start(default.work, default.rest, if (choice) null else currentTask?.id) }
                }, Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.tasks), Modifier.weight(1f))
            TextButton(onClick = { editing = null; taskDialog = true }) { Text(stringResource(R.string.add_task)) }
        }
        Group {
            if (tasks.isEmpty()) {
                Caption(stringResource(R.string.tasks_empty), Modifier.padding(18.dp))
            } else {
                tasks.forEachIndexed { index, task ->
                    if (index > 0) GroupLine()
                    TaskRow(task, focus, editing = { editing = task; taskDialog = true },
                        enableUp = openTasks.indexOfFirst { it.id == task.id } > 0,
                        enableDown = task in openTasks && task.id != openTasks.lastOrNull()?.id)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (custom) PresetDialog(default, close = { custom = false }) { work, rest ->
        scope.launch { focus.savePreset(work, rest) }
        custom = false
    }
    if (taskDialog) {
        if (editing == TaskSelector) {
            AlertDialog(
                onDismissRequest = { taskDialog = false },
                title = { Text(stringResource(R.string.choose_task)) },
                text = {
                    Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                        SettingRow(stringResource(R.string.no_task), onClick = {
                            choice = true
                            taskDialog = false
                        })
                        openTasks.forEach { task ->
                            GroupLine()
                            SettingRow(task.title, onClick = {
                                selected = task.id
                                choice = false
                                taskDialog = false
                            })
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { taskDialog = false }) { Text(stringResource(R.string.cancel)) } },
            )
        } else {
            val task = editing
            NameDialog(task, { taskDialog = false }) {
                scope.launch { focus.putTask(task, it) }
                taskDialog = false
            }
        }
    }
    if (endDialog && value != null) {
        AlertDialog(
            onDismissRequest = { endDialog = false },
            title = { Text(stringResource(R.string.end_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { focus.endEarly(value.token) }
                    endDialog = false
                }) { Text(stringResource(R.string.end_session)) }
            },
            dismissButton = { TextButton(onClick = { endDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private val TaskSelector = FocusTask(id = -1, title = "", rank = 0)

@Composable
private fun TimerFace(clock: Long, total: Long, running: Boolean, paused: Boolean) {
    val fraction = (clock.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val muted = MaterialTheme.colorScheme.outlineVariant
    val base = MaterialTheme.colorScheme.primary
    val accent = animateColorAsState(if (paused) base.copy(alpha = .48f) else base,
        tween(180, easing = EaseIntoPlace), label = "Timer color")
    val weight = animateDpAsState(if (running) 5.dp else 4.dp, spring(stiffness = 535f), label = "Timer ring")
    val seconds = (clock + 999) / 1000
    val time = if (seconds >= 3600) String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60)
    if (LocalConfiguration.current.fontScale > 1.3f) {
        TimeText(time, compact = true)
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        return
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(196.dp)) {
            val edge = 6.dp.toPx()
            val stroke = weight.value.toPx()
            val inset = Offset(edge, edge)
            val arcSize = Size(size.width - 2 * edge, size.height - 2 * edge)
            drawArc(muted, -90f, 360f, false, inset, arcSize, style = Stroke(4.dp.toPx()))
            drawArc(accent.value, -90f, 360f * fraction, false, inset, arcSize,
                alpha = if (fraction == 1f) .74f else 1f, style = Stroke(stroke, cap = StrokeCap.Round))
            drawCircle(base.copy(alpha = .14f), radius = size.minDimension * .425f, style = Stroke(1.dp.toPx()))
        }
        TimeText(time, compact = true)
    }
}

@Composable
private fun TaskRow(task: FocusTask, focus: FocusEngine, editing: () -> Unit, enableUp: Boolean, enableDown: Boolean) {
    val scope = rememberCoroutineScope()
    var actions by remember(task.id) { mutableStateOf(false) }
    val toggle = stringResource(if (task.done) R.string.task_open else R.string.task_done)
    val options = stringResource(R.string.task_options)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(task.done, { scope.launch { focus.checkTask(task) } },
            Modifier.semantics { contentDescription = toggle })
        Text(task.title, Modifier.weight(1f).padding(vertical = 8.dp),
            color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        Box {
            IconButton({ actions = true }, Modifier.semantics { contentDescription = options }) {
                Text("⋯", style = MaterialTheme.typography.titleLarge)
            }
            DropdownMenu(actions, { actions = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.edit_task)) }, onClick = {
                    actions = false
                    editing()
                })
                if (enableUp) DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, onClick = {
                    actions = false
                    scope.launch { focus.moveTask(task, -1) }
                })
                if (enableDown) DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, onClick = {
                    actions = false
                    scope.launch { focus.moveTask(task, 1) }
                })
                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = {
                    actions = false
                    scope.launch { focus.deleteTask(task) }
                })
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
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.focus_custom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(work, { work = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.focus_work)) },
                    suffix = { Text(stringResource(R.string.minutes_input)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(rest, { rest = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.focus_rest)) },
                    suffix = { Text(stringResource(R.string.minutes_input)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                if (!valid) Caption(stringResource(R.string.duration_invalid))
            }
        },
        confirmButton = {
            TextButton(onClick = { if (valid) save(workNumber!!, restNumber!!) }, enabled = valid) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun NameDialog(task: FocusTask?, close: () -> Unit, save: (String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(task?.title.orEmpty()) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(if (task == null) R.string.new_task else R.string.edit_task)) },
        text = { OutlinedTextField(title, { title = it.take(100) }, label = { Text(stringResource(R.string.task_name)) }, singleLine = true) },
        confirmButton = { TextButton({ save(title) }, enabled = title.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun HistoryHome(graph: RouseGraph) {
    val focus by remember(graph) { graph.focus.dao.focusHistory() }.collectAsStateWithLifecycle(emptyList())
    val alarms by remember(graph) { graph.wake.dao.history() }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(graph) { graph.personal.dao().labels() }.collectAsStateWithLifecycle(emptyList())
    val names = labels.associate { it.id to it.text }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            today = LocalDate.now()
            delay(30_000)
        }
    }
    val zone = ZoneId.systemDefault()
    val days = remember(today) { (6L downTo 0L).map(today::minusDays) }
    fun LocalDate.millis() = atStartOfDay(zone).toInstant().toEpochMilli()
    val beginning = days.first().millis()
    val end = today.plusDays(1).millis()
    val sessions = remember(focus) { focus.map { it to FocusSlice.parse(it.slices) } }
    val weekly = sessions.flatMap { it.second }.sumOf { it.inRange(beginning, end) }
    val amounts = days.map { day -> sessions.flatMap { it.second }.sumOf { it.inRange(day.millis(), day.plusDays(1).millis()) } }
    val rounds = focus.count { it.completed && it.endedAt in beginning until end }
    val todayRounds = focus.count { it.completed && it.endedAt in today.millis() until end }
    val byTask = sessions.groupBy { it.first.taskTitle }.mapValues { (_, items) ->
        items.flatMap { it.second }.sumOf { it.inRange(beginning, end) }
    }.filterValues { it > 0 }.entries.sortedByDescending { it.value }
    val wakeUps = alarms.filter { it.completedAt in beginning until end }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageHeading(stringResource(R.string.history_title))
        DawnCard {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionTitle(stringResource(R.string.today))
                Metrics(
                    formatMinutes(amounts.last()), stringResource(R.string.focus_minutes),
                    String.format(Locale.getDefault(), "%d", todayRounds), stringResource(R.string.rounds),
                )
            }
        }
        Group {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(stringResource(R.string.week))
                Metrics(
                    formatMinutes(weekly), stringResource(R.string.focus_minutes),
                    String.format(Locale.getDefault(), "%d", rounds), stringResource(R.string.rounds),
                )
                GroupLine()
                val max = amounts.max().coerceAtLeast(60_000)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    days.forEachIndexed { index, day ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                            Caption(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), Modifier.widthIn(min = 40.dp))
                            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.outlineVariant)) {
                                Box(Modifier.fillMaxWidth(amounts[index].toFloat() / max)
                                    .height(8.dp).clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary))
                            }
                            Caption(formatMinutes(amounts[index]), Modifier.widthIn(min = 30.dp))
                        }
                    }
                }
            }
        }
        SectionTitle(stringResource(R.string.task_breakdown))
        Group {
            if (byTask.isEmpty()) Caption(stringResource(R.string.no_focus_history), Modifier.padding(16.dp))
            byTask.forEachIndexed { index, task ->
                if (index > 0) GroupLine()
                SettingRow(task.key.ifBlank { stringResource(R.string.no_task) }) {
                    Caption(stringResource(R.string.duration_decimal_min, formatMinutes(task.value)))
                }
            }
        }
        SectionTitle(stringResource(R.string.alarm_history))
        Group {
            if (wakeUps.isEmpty()) Caption(stringResource(R.string.no_wake_history), Modifier.padding(16.dp))
            wakeUps.forEachIndexed { index, run ->
                if (index > 0) GroupLine()
                val date = android.text.format.DateFormat.getMediumDateFormat(LocalContext.current).format(Date(run.completedAt))
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label(names[run.alarmId].orEmpty().ifBlank { stringResource(R.string.alarm_default) })
                    Caption("$date · ${deviceTime(run.completedAt)}")
                    Metrics(formatPrecision(run.challengeMillis), stringResource(R.string.challenge_time),
                        String.format(Locale.getDefault(), "%d", run.snoozes), stringResource(R.string.snoozes))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Metrics(left: String, leftLabel: String, right: String, rightLabel: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        listOf(left to leftLabel, right to rightLabel).forEach { (number, caption) ->
            Column(Modifier.weight(1f)) {
                Text(number, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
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

private fun formatPrecision(ms: Long): String = String.format(Locale.getDefault(), "%d:%02d", ms / 60_000, ms / 1_000 % 60)
