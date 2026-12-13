package app.irouse.android

import android.app.LocaleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import java.time.DayOfWeek
import java.time.Instant
import java.util.TimeZone
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun minuteNow(): Long {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleStartEffect(context) {
        val clock = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now = System.currentTimeMillis()
            }
        }
        val events = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, clock, events, ContextCompat.RECEIVER_NOT_EXPORTED)
        now = System.currentTimeMillis()
        onStopOrDispose { context.unregisterReceiver(clock) }
    }
    return now
}

@Composable
internal fun AlarmsHome(
    alarms: List<WakeAlarm>,
    labels: Map<Long, String>,
    snooze: WakeRun?,
    checks: List<AccessCheck>,
    access: (Access) -> Unit,
    lastAlarm: LastAlarm,
    add: (Int) -> Unit,
    edit: (WakeAlarm) -> Unit,
    enable: (WakeAlarm, Boolean) -> Unit,
    skip: (WakeAlarm) -> Unit,
    unskip: (WakeAlarm) -> Unit,
) {
    var checking by rememberSaveable { mutableStateOf(false) }
    val sound = alarmSoundStatus()
    val soundRisk = sound.risk
    val needsAttention = checks.firstOrNull { it.ready == false }?.access
    if (checking) {
        BedtimePanel(sound, checks, access, lastAlarm, dismiss = { checking = false }) { longStandby ->
            checking = false
            add(testDraftTime(java.time.LocalTime.now(), longStandby))
        }
    }
    if (alarms.isEmpty() && snooze == null) {
        FirstAlarm(add, needsAttention, soundRisk) { checking = true }
        return
    }
    val now = minuteNow()
    val next = alarms.asSequence().filter { it.enabled && it.nextAt > now }.minByOrNull { it.nextAt }
    val snoozeFirst = snooze != null && snooze.actionAt <= (next?.nextAt ?: Long.MAX_VALUE)
    val featured = next.takeUnless { snoozeFirst }
    val sorted = if (featured == null) alarms else listOf(featured) + alarms.filterNot { it.id == featured.id }
    val mayRing = checks.any { it.access == Access.EXACT && it.ready == true }
    val showCheckFirst = !mayRing || soundRisk != null || needsAttention != null || deviceGuide.hasVendorSettings
    val zone = ZoneId.systemDefault()
    val defaultLabel = stringResource(R.string.alarm_default)
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        contentPadding = PaddingValues(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("title") {
            PageHeading(stringResource(R.string.nav_alarms)) {
                val addLabel = stringResource(R.string.add_alarm)
                IconButton({ add(DefaultWakeMinutes) }, Modifier.semantics { contentDescription = addLabel }) {
                    Surface(shape = RoundedCornerShape(20.dp), color = LocalDawn.current.action) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            val ink = LocalDawn.current.ink
                            Canvas(Modifier.size(17.dp)) {
                                drawLine(ink, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), StrokeCap.Round)
                                drawLine(ink, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx(), StrokeCap.Round)
                            }
                        }
                    }
                }
            }
        }
        if (showCheckFirst) item("access") {
            BedtimeEntry(needsAttention, soundRisk) { checking = true }
        }
        if (snooze != null) item("snooze") {
            DawnCard {
                Column(Modifier.padding(20.dp)) {
                    Label(stringResource(R.string.snooze))
                    TimeText(deviceTime(snooze.actionAt), compact = !snoozeFirst)
                    if (mayRing) Caption(stringResource(R.string.until_alarm, shortDuration(snooze.actionAt - now)))
                }
            }
        }
        if (next == null && snooze == null) item("idle") {
            Caption(stringResource(R.string.alarm_enable_hint))
        }
        items(sorted, key = { it.id }) { alarm ->
            val isNext = alarm.id == featured?.id
            val title = labels[alarm.id].orEmpty().ifBlank { defaultLabel }
            val time = if (isNext) deviceTime(alarm.nextAt) else wallTime(alarm.hour, alarm.minute)
            val skipped = AlarmCalendar.hasPendingSkip(alarm, now, zone)
            val toggle = stringResource(if (alarm.enabled) R.string.disable_alarm else R.string.enable_alarm)
            val editable = Modifier.fillMaxWidth().clickable(
                role = Role.Button, onClickLabel = stringResource(R.string.edit_alarm),
            ) { edit(alarm) }
            val hero = isNext && mayRing
            val landscape = if (alarms.size == 1) 158.dp else 114.dp
            Group(if (LocalMotionEnabled.current) Modifier.animateItem() else Modifier) {
                Box(editable) {
                    if (hero) MorningSky(Modifier.matchParentSize(), landscape, reveal = true, inset = true,
                        minutes = alarm.hour * 60 + alarm.minute)
                    Column(Modifier.fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = if (hero) 18.dp else 14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (hero) Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Sunrise(Modifier.size(21.dp))
                            Label(stringResource(R.string.next_alarm))
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TimeText(time, Modifier.weight(1f), compact = !isNext, muted = !alarm.enabled)
                            Switch(alarm.enabled, { enable(alarm, it) },
                                modifier = Modifier.semantics { contentDescription = "$toggle, $title, $time" })
                        }
                        if (hero) {
                            Caption(scheduleDay(alarm.nextAt, now))
                            Text(stringResource(R.string.until_alarm, shortDuration(alarm.nextAt - now)),
                                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        if (!labels[alarm.id].isNullOrBlank()) Label(title)
                        Caption(listOf(repeatText(alarm), stringResource(challengeKey(alarm.options.challenge)))
                            .joinToString(" · "))
                        if (hero) Spacer(Modifier.height(landscape - 22.dp))
                    }
                }
                if (alarm.enabled && alarm.days != 0 && alarm.nextAt > now) {
                    if (!hero) GroupLine()
                    TextButton(
                        onClick = { if (skipped) unskip(alarm) else skip(alarm) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    ) {
                        Text(stringResource(if (skipped) R.string.undo_skip else R.string.skip_next))
                    }
                }
            }
        }
        if (!showCheckFirst) item("bedtime") {
            BedtimeEntry(null, null) { checking = true }
        }
    }
}

@Composable
fun AlarmEditor(
    alarm: WakeAlarm?,
    name: String,
    tones: List<ImportedTone>,
    graph: RouseGraph,
    setupTime: Int,
    delete: (WakeAlarm) -> Unit,
    active: Boolean,
    close: () -> Unit,
    save: (WakeAlarm, String) -> Unit,
) {
    val initial = alarm?.options ?: AlarmOptions()
    var hour by rememberSaveable { mutableIntStateOf(alarm?.hour ?: setupTime / 60) }
    var minute by rememberSaveable { mutableIntStateOf(alarm?.minute ?: setupTime % 60) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val options = remember { BringIntoViewRequester() }
    var revealOptions by remember { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf(name) }
    var typed by rememberSaveable { mutableStateOf(false) }
    var mode by rememberSaveable {
        mutableIntStateOf(when (alarm?.days ?: 0) {
            0 -> 0
            AlarmCalendar.EVERY_DAY -> 1
            AlarmCalendar.CHINA_WORKDAYS -> 3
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
    val editorScroll = rememberScrollState()
    val settings = AlarmOptions(tone, gradual, vibrate, ChallengeKind.valueOf(challenge),
        Difficulty.valueOf(difficulty), snooze, recheck)
    val repeat = when (mode) {
        0 -> 0
        1 -> AlarmCalendar.EVERY_DAY
        3 -> AlarmCalendar.CHINA_WORKDAYS
        else -> days
    }
    val draft = (alarm ?: WakeAlarm(hour = hour, minute = minute)).copy(
        hour = hour, minute = minute, days = repeat, options = settings,
    )
    val focusManager = LocalFocusManager.current
    val motion = LocalMotionEnabled.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val offset = with(LocalDensity.current) { 22.dp.roundToPx() } * direction
    LaunchedEffect(name) { if (!typed) text = name }
    BackHandler(active && sheet != 0) { sheet = 0 }
    if (picking && active) WakeTimeDialog(hour, minute, { picking = false }) { h, m ->
        hour = h
        minute = m
    }
    if (removing && alarm != null && active) {
        RousePanel(stringResource(R.string.delete_alarm), { removing = false }, stringResource(R.string.delete),
            destructive = true, submit = { removing = false; delete(alarm) }) {
            Caption(listOf(name.ifBlank { stringResource(R.string.alarm_default) },
                wallTime(alarm.hour, alarm.minute)).joinToString(" · "))
        }
    }
    fun open(page: Int) {
        focusManager.clearFocus()
        sheet = page
    }
    AnimatedContent(
        targetState = sheet,
        modifier = Modifier.fillMaxSize().clipToBounds(),
        transitionSpec = { pageTransition(if (targetState == 0) -offset else offset, motion) },
        label = "Alarm options",
    ) { page ->
        val showing = active && page == sheet
        Box(Modifier.fillMaxSize().visiblePage(showing)) {
            when (page) {
                1 -> ToneChooser(graph, tones, tone, showing, { sheet = 0 }) {
                    tone = it
                    sheet = 0
                }
                2 -> PracticeScreen(settings, seed) { sheet = 0 }
                else -> EditorPage(
                    title = stringResource(if (alarm == null) R.string.new_alarm else R.string.edit_alarm),
                    closeLabel = stringResource(R.string.cancel),
                    close = close,
                    commitLabel = stringResource(R.string.save),
                    commitEnabled = !saving && (mode != 2 || days != 0),
                    scroll = editorScroll,
                    commit = {
                        saving = true
                        save(draft, text)
                    },
                ) {
                    Group {
                        SkyTime(hour * 60 + minute, 124.dp, change = { hour = it / 60; minute = it % 60 }, inset = true) {
                            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                focusManager.clearFocus()
                                picking = true
                            }.padding(start = 19.dp, top = 15.dp, end = 19.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        TimeText(wallTime(hour, minute), compact = true)
                                        Text(stringResource(R.string.intro_change_time), style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (LocalConfiguration.current.fontScale <= 1.3f) DawnDial(hour, minute, Modifier.size(72.dp))
                                }
                                if (!draft.enabled) Caption(stringResource(R.string.disabled_note))
                                else if (mode != 2 || days != 0) {
                                    val now = minuteNow()
                                    val same = alarm != null && alarm.hour == hour && alarm.minute == minute && alarm.days == repeat
                                    val preview = if (same) draft else WakeAlarm(hour = hour, minute = minute, days = repeat)
                                    val due = AlarmCalendar.next(preview, now, ZoneId.systemDefault())
                                    if (due != null) Caption(scheduleDay(due.at, now) + " · " +
                                        stringResource(R.string.until_alarm, shortDuration(due.at - now)))
                                }
                            }
                        }
                    }
                    alarmSoundStatus().risk?.let { SoundNotice(it) }
                    OutlinedTextField(
                        text, { typed = true; text = it.take(100) }, Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.alarm_name)) }, singleLine = true,
                        leadingIcon = { RowSymbol(R.drawable.ic_label) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                    Group {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingLabel(stringResource(R.string.repeat_label), R.drawable.ic_repeat)
                            val showWorkdays = showChinaWorkdays()
                            val choices = buildList {
                                add(R.string.once)
                                add(R.string.daily)
                                add(R.string.custom_days)
                                if (showWorkdays) add(R.string.workdays_option)
                                else if (alarm?.days == AlarmCalendar.CHINA_WORKDAYS || mode == 3) {
                                    // Keep the existing selection when editing after a language change.
                                    add(R.string.saved_schedule)
                                }
                            }
                            Segments(choices.map { stringResource(it) }, mode) { mode = it }
                            AnimatedVisibility(mode == 3 && showWorkdays) {
                                Caption(stringResource(R.string.workdays_hint, ChinaWorkdays.FIRST_YEAR, ChinaWorkdays.LAST_YEAR))
                            }
                            AnimatedVisibility(mode == 2) {
                                Column {
                                    DayButtons(days) { days = days xor it }
                                    if (days == 0) Text(stringResource(R.string.choose_day), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        GroupLine()
                        SettingRow(stringResource(R.string.tone_label), toneName(tone, tones), onClick = { open(1) },
                            symbol = R.drawable.ic_tone) {
                            Chevron()
                        }
                    }
                    Group {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingLabel(stringResource(R.string.challenge), R.drawable.ic_challenge)
                            Segments(ChallengeKind.entries.map { stringResource(challengeKey(it)) },
                                settings.challenge.ordinal) { challenge = ChallengeKind.entries[it].name }
                            AnimatedVisibility(settings.challenge == ChallengeKind.MATH || settings.challenge == ChallengeKind.RANDOM) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Label(stringResource(R.string.difficulty))
                                    Segments(Difficulty.entries.map { stringResource(it.label()) },
                                        settings.difficulty.ordinal) { difficulty = Difficulty.entries[it].name }
                                }
                            }
                        }
                        GroupLine()
                        SettingRow(stringResource(R.string.practice), onClick = { seed = Random.nextLong(); open(2) }) {
                            Chevron()
                        }
                    }
                    Group(Modifier.bringIntoViewRequester(options)) {
                        val summary = listOfNotNull(
                            if (gradual) stringResource(R.string.gradual) else null,
                            if (vibrate) stringResource(R.string.vibration) else null,
                            if (snooze) stringResource(R.string.snooze) else null,
                            if (recheck) stringResource(R.string.recheck) else null,
                        )
                        SettingRow(stringResource(R.string.more_options),
                            summary.joinToString(" · ").takeIf { it.isNotBlank() && !advanced },
                            symbol = R.drawable.ic_sliders, onClick = {
                                advanced = !advanced
                                revealOptions = advanced
                            }) { Chevron(advanced) }
                        AnimatedVisibility(advanced) {
                            if (transition.currentState == EnterExitState.Visible && revealOptions) {
                                LaunchedEffect(Unit) {
                                    options.bringIntoView()
                                    revealOptions = false
                                }
                            }
                            Column {
                                GroupLine()
                                ToggleRow(R.string.gradual, gradual, { gradual = it }, R.string.gradual_hint)
                                GroupLine()
                                ToggleRow(R.string.vibration, vibrate, { vibrate = it })
                                GroupLine()
                                ToggleRow(R.string.snooze, snooze, { snooze = it }, R.string.snooze_hint)
                                GroupLine()
                                ToggleRow(R.string.recheck, recheck, { recheck = it }, R.string.recheck_hint)
                            }
                        }
                    }
                    if (alarm != null) TextButton(
                        onClick = { removing = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun DayButtons(days: Int, toggle: (Int) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium
    val measure = rememberTextMeasurer()
    val labels = remember(locale) { DayOfWeek.entries.associateWith { it.getDisplayName(TextStyle.SHORT, locale) } }
    val widest = labels.values.maxOf { measure.measure(it, style, maxLines = 1).size.width }
    // Keep Sunday with the weekend when text scaling or a narrow window needs a second row.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 2.dp
        val minimum = with(LocalDensity.current) { maxOf(48.dp, widest.toDp() + 8.dp) }
        val columns = when {
            maxWidth >= minimum * 7 + gap * 6 -> 7
            maxWidth >= 48.dp * 4 + gap * 3 -> 4
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.entries.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { day ->
                        val bit = AlarmCalendar.mask(day)
                        val checked = days and bit != 0
                        val fill by animateColorAsState(if (checked) colors.primaryContainer else colors.surfaceVariant,
                            label = "Weekday")
                        val full = day.getDisplayName(TextStyle.FULL, locale)
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(fill)
                                .toggleable(checked, role = Role.Checkbox) { toggle(bit) }
                                .semantics { contentDescription = full }
                                .heightIn(min = 48.dp).padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(labels.getValue(day), Modifier.clearAndSetSemantics {},
                                color = if (checked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                style = style)
                        }
                    }
                }
            }
        }
    }
}

private fun Difficulty.label() = when (this) {
    Difficulty.EASY -> R.string.easy
    Difficulty.STANDARD -> R.string.standard
    Difficulty.HARD -> R.string.hard
}

@Composable
internal fun ToggleRow(title: Int, checked: Boolean, update: (Boolean) -> Unit, detail: Int? = null) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = update)
            .defaultMinSize(minHeight = 56.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Label(stringResource(title))
            if (detail != null) Caption(stringResource(detail))
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun ToneChooser(
    graph: RouseGraph, tones: List<ImportedTone>, previous: String, active: Boolean, back: () -> Unit, save: (String) -> Unit,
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
    LaunchedEffect(active) { if (!active) stop() }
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
    fun importSelection(uri: android.net.Uri?) {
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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), ::importSelection)
    val alternate = rememberLauncherForActivityResult(ActivityResultContracts.GetContent(), ::importSelection)
    fun chooseAudio() {
        stop()
        // Some Android builds omit DocumentsUI. A temporary read grant is
        // sufficient because the importer makes a private copy immediately.
        try {
            picker.launch(arrayOf("audio/*"))
        } catch (failure: RuntimeException) {
            if (failure !is android.content.ActivityNotFoundException && failure !is SecurityException) throw failure
            try {
                alternate.launch("audio/*")
            } catch (fallback: RuntimeException) {
                if (fallback !is android.content.ActivityNotFoundException && fallback !is SecurityException) throw fallback
                error = R.string.no_picker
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
    EditorPage(
        title = stringResource(R.string.tone_label),
        closeLabel = stringResource(R.string.back),
        close = back,
        commitLabel = stringResource(R.string.tone_use),
        commitEnabled = !importing,
        commit = { save(choice) },
    ) {
        SectionTitle(stringResource(R.string.tone_builtins))
        Group(Modifier.selectableGroup()) {
            listOf("dawn", "orbit", "system").forEachIndexed { index, id ->
                if (index != 0) GroupLine()
                AudioChoice(toneName(id, tones), choice == id, preview == id, { choice = id }, { toggle(id) })
            }
        }
        if (tones.isNotEmpty()) {
            SectionTitle(stringResource(R.string.tone_files))
            Group(Modifier.selectableGroup()) {
                tones.forEachIndexed { index, tone ->
                    if (index > 0) GroupLine()
                    AudioChoice(tone.name, choice == tone.key, preview == tone.key, { choice = tone.key }, { toggle(tone.key) })
                }
            }
        }
        Action(stringResource(if (importing) R.string.tone_importing else R.string.tone_import),
            ::chooseAudio, Modifier.fillMaxWidth(), primary = false, enabled = !importing)
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun AudioChoice(label: String, picked: Boolean, playing: Boolean, pick: () -> Unit, toggle: () -> Unit) {
    val preview = stringResource(if (playing) R.string.tone_stop else R.string.tone_preview, label)
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).selectable(picked, role = Role.RadioButton, onClick = pick)
                .defaultMinSize(minHeight = 48.dp).padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = picked, onClick = null)
            Text(label, Modifier.padding(end = 4.dp), style = MaterialTheme.typography.bodyLarge)
        }
        IconButton(toggle, Modifier.semantics { contentDescription = preview }) {
            ListeningMark(playing)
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
    // A wall-clock label must not shift through today's daylight-saving gap.
    val format = DateFormat.getTimeFormat(LocalContext.current)
    format.timeZone = TimeZone.getTimeZone("UTC")
    return format.format(Date((hour * 60L + minute) * 60_000L))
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
    if (minutes >= 1440) {
        val locale = LocalConfiguration.current.locales[0]
        val format = remember(locale) { MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT) }
        val units = buildList {
            add(Measure(minutes / 1440, MeasureUnit.DAY))
            if (minutes / 60 % 24 != 0L) add(Measure(minutes / 60 % 24, MeasureUnit.HOUR))
            if (minutes % 60 != 0L) add(Measure(minutes % 60, MeasureUnit.MINUTE))
        }
        return format.formatMeasures(*units.toTypedArray())
    }
    return if (minutes < 60) stringResource(R.string.duration_min, minutes)
    else stringResource(R.string.duration_hour_min, minutes / 60, minutes % 60)
}

@Composable
private fun showChinaWorkdays(): Boolean {
    val locale = LocalConfiguration.current.locales[0]
    if (Build.VERSION.SDK_INT >= 33) {
        val manager = LocalContext.current.getSystemService(LocaleManager::class.java)
        if (manager != null) return ChinaWorkdays.visible(manager.systemLocales[0], manager.applicationLocales[0])
    }
    return ChinaWorkdays.visible(locale, null)
}

@Composable
private fun repeatText(alarm: WakeAlarm): String = when (val days = alarm.days) {
    0 -> stringResource(R.string.once)
    AlarmCalendar.EVERY_DAY -> stringResource(R.string.daily)
    AlarmCalendar.CHINA_WORKDAYS -> when {
        alarm.enabled && alarm.nextDay != Long.MIN_VALUE &&
            !ChinaWorkdays.covered(java.time.LocalDate.ofEpochDay(alarm.nextDay)) -> stringResource(R.string.workdays_fallback)
        showChinaWorkdays() -> stringResource(R.string.workdays_label)
        else -> stringResource(R.string.saved_schedule)
    }
    31 -> stringResource(R.string.weekdays)
    else -> DayOfWeek.entries.filter { days and AlarmCalendar.mask(it) != 0 }.joinToString(" · ") {
        it.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
}
