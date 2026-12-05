package app.irouse.android

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AlarmsHome(
    alarms: List<WakeAlarm>,
    labels: Map<Long, String>,
    needsAccess: Boolean,
    add: () -> Unit,
    edit: (WakeAlarm) -> Unit,
    permissions: () -> Unit,
    enable: (WakeAlarm, Boolean) -> Unit,
    skip: (WakeAlarm) -> Unit,
    unskip: (WakeAlarm) -> Unit,
    delete: (WakeAlarm) -> Unit,
) {
    var removing by remember { mutableStateOf<WakeAlarm?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val next = alarms.filter { it.enabled && it.nextAt > now }.minByOrNull { it.nextAt }
    val first = stringResource(R.string.alarm_default)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PageHeading(stringResource(R.string.app_name)) {
            Action(stringResource(R.string.add_alarm), add)
        }
        Group {
            Column(Modifier.padding(horizontal = 21.dp, vertical = 20.dp)) {
                Row(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Label(stringResource(R.string.next_alarm))
                    Sunrise()
                }
                Spacer(Modifier.height(8.dp))
                if (next == null) {
                    Text(stringResource(R.string.no_next), style = MaterialTheme.typography.headlineMedium)
                    Caption(stringResource(R.string.no_next_hint), Modifier.padding(top = 6.dp))
                } else {
                    TimeText(deviceTime(next.nextAt))
                    Caption("${scheduleDay(next.nextAt, now)} · ${stringResource(R.string.until_alarm, shortDuration(next.nextAt - now))}")
                    val label = labels[next.id].orEmpty()
                    if (label.isNotBlank()) Label(label)
                }
            }
        }
        if (needsAccess) Group {
            SettingRow(stringResource(R.string.readiness), onClick = permissions) {
                Text("›", color = MaterialTheme.colorScheme.primary)
            }
        }
        if (alarms.isNotEmpty()) {
            Text(stringResource(R.string.alarms_heading), style = MaterialTheme.typography.titleLarge)
            Group {
                alarms.forEachIndexed { index, alarm ->
                    if (index > 0) GroupLine()
                    val onOff = stringResource(if (alarm.enabled) R.string.disable_alarm else R.string.enable_alarm)
                    val zone = ZoneId.systemDefault()
                    val currentDay = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
                    val futureSkip = alarm.skippedDay >= currentDay
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            Modifier.weight(1f).clickable(role = Role.Button) { edit(alarm) }
                                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        ) {
                            Text(
                                wallTime(alarm.hour, alarm.minute), style = MaterialTheme.typography.headlineMedium,
                                color = if (alarm.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Label(labels[alarm.id].orEmpty().ifBlank { first })
                            Caption(repeatText(alarm.days))
                            if (futureSkip && alarm.enabled) Caption(stringResource(R.string.skipped_next))
                        }
                        Switch(
                            checked = alarm.enabled,
                            onCheckedChange = { enable(alarm, it) },
                            modifier = Modifier.semantics { contentDescription = onOff },
                        )
                        var menu by remember(alarm.id) { mutableStateOf(false) }
                        val menuName = stringResource(R.string.alarm_options)
                        Box {
                            IconButton({ menu = true }, Modifier.semantics { contentDescription = menuName }) {
                                Text("⋯", style = MaterialTheme.typography.titleLarge)
                            }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.edit_alarm)) },
                                    onClick = { menu = false; edit(alarm) },
                                )
                                if (alarm.days != 0 && alarm.enabled && alarm.nextAt > 0) {
                                    val skipLabel = if (futureSkip) R.string.undo_skip else R.string.skip_next
                                    DropdownMenuItem(text = { Text(stringResource(skipLabel)) }, onClick = {
                                        menu = false
                                        if (futureSkip) unskip(alarm) else skip(alarm)
                                    })
                                }
                                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = {
                                    menu = false
                                    removing = alarm
                                })
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    removing?.let { alarm ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.delete_alarm)) },
            confirmButton = {
                TextButton(onClick = { delete(alarm); removing = null }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun AlarmEditor(
    alarm: WakeAlarm?,
    name: String,
    tones: List<ImportedTone>,
    graph: RouseGraph,
    close: () -> Unit,
    save: (WakeAlarm, String) -> Unit,
) {
    val initial = alarm?.options ?: AlarmOptions()
    val defaultTime = remember { LocalDateTime.now().plusMinutes(1) }
    var hour by rememberSaveable { mutableIntStateOf(alarm?.hour ?: defaultTime.hour) }
    var minute by rememberSaveable { mutableIntStateOf(alarm?.minute ?: defaultTime.minute) }
    var text by rememberSaveable { mutableStateOf(name) }
    var typed by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable {
        mutableIntStateOf(when (alarm?.days ?: 0) {
            0 -> 0
            AlarmCalendar.EVERY_DAY -> 1
            else -> 2
        })
    }
    var days by rememberSaveable { mutableIntStateOf(alarm?.days?.takeIf { it in 1..126 } ?: 31) }
    var tone by rememberSaveable { mutableStateOf(initial.tone) }
    var challenge by rememberSaveable { mutableStateOf(initial.challenge.name) }
    var difficulty by rememberSaveable { mutableStateOf(initial.difficulty.name) }
    var gradual by rememberSaveable { mutableStateOf(initial.gradual) }
    var vibrate by rememberSaveable { mutableStateOf(initial.vibrate) }
    var snooze by rememberSaveable { mutableStateOf(initial.snooze) }
    var recheck by rememberSaveable { mutableStateOf(initial.recheck) }
    var sheet by rememberSaveable { mutableIntStateOf(0) }
    var seed by rememberSaveable { mutableLongStateOf(Random.nextLong()) }
    var saving by remember { mutableStateOf(false) }
    val settings = AlarmOptions(tone, gradual, vibrate, ChallengeKind.valueOf(challenge),
        Difficulty.valueOf(difficulty), snooze, recheck)
    val context = LocalContext.current
    LaunchedEffect(name) { if (!typed) text = name }
    BackHandler(sheet != 0) { sheet = 0 }
    if (sheet == 1) {
        ToneChooser(graph, tones, tone, { sheet = 0 }) {
            tone = it
            sheet = 0
        }
        return
    }
    if (sheet == 2) {
        PracticeScreen(settings, seed) { sheet = 0 }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeading(stringResource(if (alarm == null) R.string.new_alarm else R.string.edit_alarm)) {
            TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
        }
        Group {
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                    TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute,
                        DateFormat.is24HourFormat(context)).show()
                }.padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Caption(stringResource(R.string.time_label))
                TimeText(wallTime(hour, minute), compact = true)
            }
        }
        OutlinedTextField(
            text, { typed = true; text = it.take(100) }, Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.alarm_name)) }, singleLine = true,
        )
        Group {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Label(stringResource(R.string.repeat_label))
                Choices(listOf(R.string.once, R.string.daily, R.string.custom_days), mode) { mode = it }
                if (mode == 2) {
                    val locale = Locale.getDefault()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            val bit = AlarmCalendar.mask(day)
                            val full = day.getDisplayName(TextStyle.FULL, locale)
                            FilterChip(
                                selected = days and bit != 0,
                                onClick = { days = days xor bit },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                                modifier = Modifier.height(49.dp).widthIn(min = 48.dp)
                                    .semantics { contentDescription = full },
                            )
                        }
                    }
                    if (days == 0) Text(stringResource(R.string.choose_day), color = MaterialTheme.colorScheme.error)
                }
            }
            GroupLine()
            SettingRow(stringResource(R.string.tone_label), toneName(tone, tones), onClick = { sheet = 1 }) {
                Text("›", color = MaterialTheme.colorScheme.primary)
            }
            GroupLine()
            ToggleRow(R.string.gradual, gradual, { gradual = it }, R.string.gradual_hint)
            GroupLine()
            ToggleRow(R.string.vibration, vibrate, { vibrate = it })
        }
        Group {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Label(stringResource(R.string.challenge))
                Choices(ChallengeKind.entries.map(::challengeKey), ChallengeKind.valueOf(challenge).ordinal) {
                    challenge = ChallengeKind.entries[it].name
                }
                if (settings.challenge in listOf(ChallengeKind.MATH, ChallengeKind.RANDOM)) {
                    Label(stringResource(R.string.difficulty))
                    Choices(listOf(R.string.easy, R.string.standard, R.string.hard), settings.difficulty.ordinal) {
                        difficulty = Difficulty.entries[it].name
                    }
                }
                Action(stringResource(R.string.practice), { seed = Random.nextLong(); sheet = 2 }, primary = false)
            }
            GroupLine()
            ToggleRow(R.string.snooze, snooze, { snooze = it }, R.string.snooze_hint)
            GroupLine()
            ToggleRow(R.string.recheck, recheck, { recheck = it }, R.string.recheck_hint)
        }
        Action(stringResource(R.string.save), {
            saving = true
            val repeat = when (mode) { 0 -> 0; 1 -> AlarmCalendar.EVERY_DAY; else -> days }
            val updated = (alarm ?: WakeAlarm(hour = hour, minute = minute)).copy(
                hour = hour, minute = minute, days = repeat, options = settings, enabled = alarm?.enabled ?: true,
            )
            save(updated, text)
        }, Modifier.fillMaxWidth(), enabled = !saving && (mode != 2 || days != 0))
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Choices(labels: List<Int>, picked: Int, select: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = index == picked, onClick = { select(index) },
                label = { Text(stringResource(label)) },
                modifier = Modifier.height(49.dp).widthIn(min = 48.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
private fun ToggleRow(title: Int, checked: Boolean, update: (Boolean) -> Unit, detail: Int? = null) {
    val name = stringResource(title)
    SettingRow(name, detail?.let { stringResource(it) }) {
        Switch(checked, update, modifier = Modifier.semantics { contentDescription = name })
    }
}

@Composable
private fun ToneChooser(
    graph: RouseGraph, tones: List<ImportedTone>, previous: String, back: () -> Unit, save: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { TonePlayer(context, scope) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var choice by rememberSaveable { mutableStateOf(previous) }
    var preview by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    fun stop() {
        preview = null
        player.stop()
    }
    DisposableEffect(player, lifecycle) {
        val listener = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) stop()
        }
        lifecycle.addObserver(listener)
        onDispose {
            lifecycle.removeObserver(listener)
            player.stop()
        }
    }
    LaunchedEffect(preview) {
        if (preview != null) {
            delay(12_000)
            stop()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            error = null
            try {
                when (val result = graph.tones.import(uri)) {
                    is ToneResult.Success -> choice = result.tone.key
                    is ToneResult.Failed -> error = when (result.reason) {
                        ImportFailure.TOO_LARGE -> R.string.tone_limit
                        ImportFailure.UNSUPPORTED -> R.string.tone_invalid
                        ImportFailure.UNREADABLE -> R.string.tone_error
                    }
                }
            } finally {
                importing = false
            }
        }
    }
    val toggle: (String) -> Unit = { value ->
        if (preview == value) stop()
        else {
            preview = value
            player.start(value, alarm = false) { preview = null }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageHeading(stringResource(R.string.tone_label)) {
            TextButton(onClick = back) { Text(stringResource(R.string.back)) }
        }
        Text(stringResource(R.string.tone_builtins), style = MaterialTheme.typography.titleLarge)
        Group {
            listOf("dawn", "orbit", "system").forEachIndexed { index, id ->
                if (index != 0) GroupLine()
                AudioChoice(toneName(id, tones), choice == id, preview == id, { choice = id }, { toggle(id) })
            }
        }
        if (tones.isNotEmpty()) {
            Text(stringResource(R.string.tone_files), style = MaterialTheme.typography.titleLarge)
            Group {
                tones.forEachIndexed { index, tone ->
                    if (index > 0) GroupLine()
                    AudioChoice(tone.name, choice == tone.key, preview == tone.key, { choice = tone.key }, { toggle(tone.key) })
                }
            }
        }
        Action(stringResource(if (importing) R.string.tone_importing else R.string.tone_import),
            { stop(); picker.launch(arrayOf("audio/*")) }, Modifier.fillMaxWidth(), primary = false, enabled = !importing)
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        Action(stringResource(R.string.tone_use), { save(choice) }, Modifier.fillMaxWidth(), enabled = !importing)
    }
}

@Composable
private fun AudioChoice(label: String, picked: Boolean, playing: Boolean, pick: () -> Unit, toggle: () -> Unit) {
    val preview = stringResource(if (playing) R.string.tone_stop else R.string.tone_preview, label)
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(role = Role.RadioButton, onClick = pick).padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = picked, onClick = pick)
            Text(label, Modifier.padding(end = 4.dp))
        }
        IconButton(toggle, Modifier.semantics { contentDescription = preview }) {
            Text(if (playing) "■" else "▶", color = MaterialTheme.colorScheme.primary)
        }
    }
}

fun challengeKey(value: ChallengeKind) = when (value) {
    ChallengeKind.MATH -> R.string.challenge_math
    ChallengeKind.ORDER -> R.string.challenge_order
    ChallengeKind.MEMORY -> R.string.challenge_memory
    ChallengeKind.RANDOM -> R.string.challenge_random
}

@Composable
private fun toneName(key: String, tones: List<ImportedTone>): String = when (key) {
    "system" -> stringResource(R.string.tone_system)
    "dawn" -> stringResource(R.string.tone_dawn)
    "orbit" -> stringResource(R.string.tone_orbit)
    else -> tones.firstOrNull { it.key == key }?.name ?: stringResource(R.string.imported_tone)
}

@Composable
fun deviceTime(at: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(Date(at))

@Composable
fun wallTime(hour: Int, minute: Int): String {
    val at = LocalDateTime.now().withHour(hour).withMinute(minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return deviceTime(at)
}

@Composable
private fun scheduleDay(at: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val date = DateFormat.getMediumDateFormat(LocalContext.current).format(Date(at))
    return when (day) {
        today -> "${stringResource(R.string.today)} · $date"
        today.plusDays(1) -> "${stringResource(R.string.tomorrow)} · $date"
        else -> "${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} · $date"
    }
}

@Composable
private fun shortDuration(ms: Long): String {
    val minutes = ((ms + 59_999) / 60_000).coerceAtLeast(1)
    return if (minutes < 60) stringResource(R.string.duration_min, minutes)
    else stringResource(R.string.duration_hour_min, minutes / 60, minutes % 60)
}

@Composable
private fun repeatText(days: Int): String = when (days) {
    0 -> stringResource(R.string.once)
    AlarmCalendar.EVERY_DAY -> stringResource(R.string.daily)
    31 -> stringResource(R.string.weekdays)
    else -> DayOfWeek.entries.filter { days and AlarmCalendar.mask(it) != 0 }.joinToString(" · ") {
        it.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
}
