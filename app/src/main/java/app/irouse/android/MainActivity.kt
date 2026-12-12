package app.irouse.android

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val graph by lazy { (application as RouseApp).graph }
    private val refresh = MutableStateFlow(0)
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh.value++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RouseTheme {
                val revision by refresh.collectAsStateWithLifecycle()
                val requested by graph.focusShortcut.collectAsStateWithLifecycle()
                val active by remember(graph) { graph.wake.dao.watchRinging() }.collectAsStateWithLifecycle(null)
                LaunchedEffect(active?.id) {
                    if (active != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) openRing()
                }
                if (active == null) UpdateSheet(graph.updates)
                Home(
                    graph, revision, requested, active != null, ::openAccess, ::openRing,
                    requestNotifications = {
                        if (Build.VERSION.SDK_INT >= 33 && !graph.notifications.canNotify &&
                            !getPreferences(MODE_PRIVATE).getBoolean("requested_notifications", false)) {
                            openAccess(Access.NOTIFY)
                        }
                    },
                )
            }
        }
    }

    private fun openRing() {
        startActivity(Intent(this, RingActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        refresh.value++
        lifecycleScope.launch {
            graph.wake.restore(restartActive = false)
            graph.focus.restore()
        }
    }

    private fun openAccess(access: Access) {
        val uri = "package:$packageName".toUri()
        if (access == Access.NOTIFY && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            val denied = getPreferences(MODE_PRIVATE).getBoolean("requested_notifications", false)
            if (!denied || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                getPreferences(MODE_PRIVATE).edit { putBoolean("requested_notifications", true) }
                notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        val target = when (access) {
            Access.EXACT -> if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, uri)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
            Access.FULLSCREEN -> if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, uri)
                else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            Access.NOTIFY -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            Access.CHANNEL -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName).putExtra(Settings.EXTRA_CHANNEL_ID, "ringing")
        }
        runCatching { startActivity(target) }.onFailure {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
        }
    }
}

enum class Access(val label: Int) {
    EXACT(R.string.exact_access), NOTIFY(R.string.notification_access),
    FULLSCREEN(R.string.fullscreen_access), CHANNEL(R.string.channel_access),
}

private fun RouseGraph.missingAccess() = buildList {
    if (!clock.canSchedule) add(Access.EXACT)
    if (!notifications.canNotify) add(Access.NOTIFY)
    else if (!notifications.alarmChannelEnabled) add(Access.CHANNEL)
    if (!notifications.canShowFullScreen) add(Access.FULLSCREEN)
}

@Composable
private fun Home(
    graph: RouseGraph,
    revision: Int,
    requested: Boolean,
    active: Boolean,
    access: (Access) -> Unit,
    appResume: () -> Unit,
    requestNotifications: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var setupTime by rememberSaveable { mutableIntStateOf(DefaultWakeMinutes) }
    val alarmsState by remember(graph) { graph.wake.dao.watchAlarms() }.collectAsStateWithLifecycle(null)
    val labelsState by remember(graph) { graph.personal.dao().labels() }.collectAsStateWithLifecycle(null)
    val snooze by remember(graph) { graph.wake.dao.watchSnooze() }.collectAsStateWithLifecycle(null)
    val check by remember(graph) { graph.wake.dao.watchCheck() }.collectAsStateWithLifecycle(null)
    val missing = remember(revision) { graph.missingAccess() }
    fun closeEditor() { editId = null }
    LaunchedEffect(requested) {
        if (requested) {
            tab = 1
            closeEditor()
            graph.focus.startFirstTask()
            graph.focusShortcut.value = false
        }
    }
    BackHandler(editId != null, ::closeEditor)
    val tabState = rememberSaveableStateHolder()
    val motion = LocalMotionEnabled.current
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val editorOffset = with(LocalDensity.current) { 26.dp.roundToPx() } * direction
    Scaffold(
        modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
            AnimatedContent(
                targetState = editId,
                modifier = Modifier.widthIn(max = ContentWidth).fillMaxSize().clipToBounds(),
                transitionSpec = {
                    pageTransition(if (targetState == null) -editorOffset else editorOffset, motion)
                },
                label = "Alarm editor",
            ) { opened ->
                val isCurrent = opened == editId
                Column(Modifier.fillMaxSize().visiblePage(isCurrent)) {
                    if (opened != null) {
                        val selected = alarmsState?.firstOrNull { it.id == opened }
                        val tones by remember(graph) { graph.personal.dao().tones() }.collectAsStateWithLifecycle(emptyList())
                        LaunchedEffect(isCurrent, alarmsState) {
                            if (isCurrent && opened != 0L && alarmsState != null && selected == null) closeEditor()
                        }
                        if (opened == 0L || selected != null && labelsState != null) {
                            AlarmEditor(
                                alarm = selected,
                                name = labelsState?.firstOrNull { it.id == selected?.id }?.text.orEmpty(),
                                tones = tones,
                                graph = graph,
                                setupTime = setupTime,
                                active = isCurrent,
                                delete = { alarm ->
                                    scope.launch {
                                        graph.wake.delete(alarm)
                                        if (editId == opened) closeEditor()
                                    }
                                },
                                close = ::closeEditor,
                                save = { alarm, name ->
                                    scope.launch {
                                        graph.wake.save(alarm, name)
                                        if (editId == opened) closeEditor()
                                        if (alarm.enabled) requestNotifications()
                                    }
                                },
                            )
                        }
                    } else {
                        if (active || check != null) Group(Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) {
                            if (active) SettingRow(stringResource(R.string.alarm_open), onClick = appResume) {
                                Sunrise()
                            }
                            val validation = check
                            if (validation != null) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Label(stringResource(R.string.check_title))
                                        Caption(stringResource(R.string.check_hint))
                                    }
                                    Action(stringResource(R.string.i_am_up), {
                                        scope.launch { graph.wake.confirm(validation.id, validation.actionAt) }
                                    })
                                }
                            }
                        }
                        AnimatedContent(
                            targetState = tab,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            transitionSpec = { fadeTransition(motion) },
                            label = "Main tabs",
                        ) { displayedTab ->
                            Box(Modifier.fillMaxSize().visiblePage(displayedTab == tab)) {
                                tabState.SaveableStateProvider(displayedTab) {
                                    when (displayedTab) {
                                        0 -> alarmsState?.let { alarms ->
                                            AlarmsHome(
                                                alarms, labelsState.orEmpty().associate { it.id to it.text },
                                                snooze, missing, access,
                                                add = { setupTime = it; editId = 0L },
                                                edit = { editId = it.id },
                                                enable = { item, flag ->
                                                    scope.launch {
                                                        graph.wake.enable(item, flag)
                                                        if (flag) requestNotifications()
                                                    }
                                                },
                                                skip = { scope.launch { graph.wake.skip(it) } },
                                                unskip = { scope.launch { graph.wake.undoSkip(it) } },
                                            )
                                        }
                                        1 -> FocusHome(graph.focus, requestNotifications)
                                        2 -> HistoryHome(graph)
                                    }
                                }
                            }
                        }
                        TabDock(tab) { tab = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabDock(tab: Int, select: (Int) -> Unit) {
    val titles = listOf(stringResource(R.string.nav_alarms), stringResource(R.string.nav_focus), stringResource(R.string.nav_records))
    val density = LocalDensity.current
    val window = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val roomy = density.fontScale > 1.3f || window < 375.dp
    val margin = if (roomy) 8.dp else 23.dp
    val limit = if (roomy) ContentWidth else 450.dp
    val gap = 4.dp
    val measurer = rememberTextMeasurer()
    val standard = MaterialTheme.typography.labelMedium
    val available = with(density) { (minOf(limit, window - margin * 2) - gap * 2 - 10.dp).roundToPx() }
    val labelPadding = with(density) { 16.dp.roundToPx() }
    // Use a common size and share space by label width when translations need it.
    val (labelStyle, weights) = remember(titles, available, standard, measurer, density) {
        var style = standard
        fun measure() = titles.map { measurer.measure(it, style = style, maxLines = 1).size.width + labelPadding }
        var widths = measure()
        while (widths.sum() > available && style.fontSize.value > 10f) {
            style = style.copy(fontSize = (style.fontSize.value - .5f).sp)
            widths = measure()
        }
        val equal = widths.max() * titles.size <= available
        style to widths.map { if (equal) 1f else it.toFloat() }
    }
    val starts = weights.runningFold(0f, Float::plus)
    val total = starts.last()
    val colors = MaterialTheme.colorScheme
    val motion = LocalMotionEnabled.current
    val selection = updateTransition(tab, label = "Tab selection")
    val start = selection.animateFloat({ if (motion) spring(stiffness = 535f) else snap() }, label = "Pill start") {
        starts[it] / total
    }
    val width = selection.animateFloat({ if (motion) spring(stiffness = 535f) else snap() }, label = "Pill width") {
        weights[it] / total
    }
    val slot = selection.animateFloat({ if (motion) spring(stiffness = 535f) else snap() }, label = "Pill gap") {
        it.toFloat()
    }
    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = margin, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.widthIn(max = limit).fillMaxWidth(),
            shape = if (roomy) RoundedCornerShape(25.dp) else RoundedCornerShape(50),
            color = colors.surface,
            shadowElevation = 2.dp,
        ) {
            Row(
                Modifier.selectableGroup().padding(5.dp).drawBehind {
                    val gapPx = gap.toPx()
                    val contentWidth = (size.width - gapPx * (titles.size - 1)).coerceAtLeast(0f)
                    val plateWidth = width.value * contentWidth
                    val leading = start.value * contentWidth + slot.value * gapPx
                    val left = if (layoutDirection == LayoutDirection.Ltr) leading else size.width - leading - plateWidth
                    drawRoundRect(colors.primaryContainer, Offset(left, 0f), Size(plateWidth, size.height),
                        CornerRadius(if (roomy) 20.dp.toPx() else size.height / 2))
                },
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                titles.forEachIndexed { index, label ->
                    val picked = index == tab
                    val shape = if (roomy) RoundedCornerShape(20.dp) else RoundedCornerShape(50)
                    val ink by animateColorAsState(if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        tween(135, easing = EaseIntoPlace), label = "Tab label")
                    Column(
                        Modifier.weight(weights[index]).clip(shape)
                            .selectable(picked, role = Role.Tab, onClick = { select(index) })
                            .defaultMinSize(minHeight = 54.dp)
                            .padding(horizontal = if (roomy) 3.dp else 5.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val weight = selection.animateFloat({ if (motion) tween(295) else snap() },
                            label = "Tab symbol") { if (it == index) 1f else 0f }
                        Box(Modifier.graphicsLayer {
                            val lift = if (picked) kotlin.math.sin(weight.value * kotlin.math.PI).toFloat() else 0f
                            translationY = -2.dp.toPx() * lift
                            scaleX = 1f + .115f * lift
                            scaleY = scaleX
                            rotationZ = if (index == 1) lift * 18f else 0f
                        }) { TabSymbol(index, ink) }
                        Text(label, style = labelStyle, color = ink, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}
