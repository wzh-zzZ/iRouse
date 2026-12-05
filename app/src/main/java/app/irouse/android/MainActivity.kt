package app.irouse.android

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val graph by lazy { (application as RouseApp).graph }
    private val introSeen by lazy {
        preferences.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }.map { it[IntroSeen] == true }
    }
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
                val seen by introSeen.collectAsStateWithLifecycle(initialValue = null)
                val active by remember(graph) { graph.wake.dao.watchRinging() }.collectAsStateWithLifecycle(null)
                var replay by rememberSaveable { mutableStateOf(false) }
                var dismissed by rememberSaveable { mutableStateOf(false) }
                var fromWakeResult by rememberSaveable { mutableStateOf(false) }
                var setupTime by rememberSaveable { mutableStateOf<Int?>(null) }
                LaunchedEffect(active?.id) {
                    if (active != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) openRing()
                }
                when {
                    (replay || seen == false && !dismissed && !fromWakeResult) && !requested -> Onboarding(replay) { minutes ->
                        setupTime = minutes
                        replay = false
                        dismissed = true
                        if (seen != true) {
                            lifecycleScope.launch {
                                try {
                                    preferences.edit { it[IntroSeen] = true }
                                } catch (error: IOException) {
                                    android.util.Log.w("iRouse", "Could not persist onboarding completion", error)
                                }
                            }
                        }
                    }
                    seen == null && !requested -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
                    else -> Home(
                        graph = graph,
                        revision = revision,
                        requested = requested,
                        active = active != null,
                        setupTime = setupTime,
                        clearSetup = { setupTime = null },
                        access = this::openAccess,
                        appResume = this::openRing,
                        showGuide = { replay = true },
                        consumeRequest = {
                            fromWakeResult = true
                            replay = false
                            graph.focusShortcut.value = false
                        },
                    )
                }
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
        val uri = Uri.parse("package:$packageName")
        if (access == Access.NOTIFY && Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            val denied = getPreferences(MODE_PRIVATE).getBoolean("requested_notifications", false)
            if (!denied || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                getPreferences(MODE_PRIVATE).edit().putBoolean("requested_notifications", true).apply()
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

enum class Access { EXACT, NOTIFY, FULLSCREEN, CHANNEL }

@Composable
private fun Home(
    graph: RouseGraph,
    revision: Int,
    requested: Boolean,
    active: Boolean,
    setupTime: Int?,
    clearSetup: () -> Unit,
    access: (Access) -> Unit,
    appResume: () -> Unit,
    showGuide: () -> Unit,
    consumeRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editId by rememberSaveable { mutableStateOf(if (setupTime != null) 0L else null) }
    var permissions by rememberSaveable { mutableStateOf(false) }
    val alarms by remember(graph) { graph.wake.dao.watchAlarms() }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(graph) { graph.personal.dao().labels() }.collectAsStateWithLifecycle(emptyList())
    val tones by remember(graph) { graph.personal.dao().tones() }.collectAsStateWithLifecycle(emptyList())
    val check by remember(graph) { graph.wake.dao.watchCheck() }.collectAsStateWithLifecycle(null)
    val selected = alarms.firstOrNull { it.id == editId }
    val needsAccess = remember(revision) {
        !graph.clock.canSchedule || !graph.notifications.canNotify ||
            !graph.notifications.canShowFullScreen || !graph.notifications.alarmChannelEnabled
    }
    fun closeEditor() {
        editId = null
        clearSetup()
    }
    LaunchedEffect(requested) {
        if (requested) {
            tab = 1
            closeEditor()
            graph.focus.startFirstTask()
            consumeRequest()
        }
    }
    BackHandler(editId != null, ::closeEditor)
    val tabState = rememberSaveableStateHolder()
    Scaffold(
        modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { if (editId == null) TabDock(tab) { tab = it } },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = ContentWidth).fillMaxSize()) {
                val opened = editId
                if (opened != null) {
                    if (opened == 0L || selected != null) androidx.compose.runtime.key(opened) {
                        AlarmEditor(
                            alarm = selected,
                            name = labels.firstOrNull { it.id == selected?.id }?.text.orEmpty(),
                            tones = tones,
                            graph = graph,
                            setupTime = setupTime,
                            close = ::closeEditor,
                            save = { alarm, name ->
                                scope.launch {
                                    graph.wake.save(alarm, name)
                                    closeEditor()
                                    if (!graph.clock.canSchedule || !graph.notifications.canNotify ||
                                        !graph.notifications.canShowFullScreen || !graph.notifications.alarmChannelEnabled) {
                                        permissions = true
                                    }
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
                    tabState.SaveableStateProvider(tab) {
                        when (tab) {
                            0 -> AlarmsHome(
                                alarms, labels.associate { it.id to it.text }, needsAccess,
                                add = { editId = 0L }, edit = { editId = it.id }, permissions = { permissions = true },
                                guide = showGuide,
                                enable = { item, flag ->
                                    scope.launch {
                                        graph.wake.enable(item, flag)
                                        if (flag && needsAccess) permissions = true
                                    }
                                },
                                skip = { scope.launch { graph.wake.skip(it) } },
                                unskip = { item ->
                                    scope.launch { graph.wake.save(item.copy(skippedDay = Long.MIN_VALUE),
                                        labels.firstOrNull { it.id == item.id }?.text.orEmpty(), clearSkip = true) }
                                },
                                delete = { scope.launch { graph.wake.delete(it) } },
                            )
                            1 -> FocusHome(graph.focus)
                            2 -> HistoryHome(graph)
                        }
                    }
                }
            }
        }
    }
    if (permissions) AccessDialog(graph, revision, access, { permissions = false })
}

@Composable
private fun TabDock(tab: Int, select: (Int) -> Unit) {
    val titles = listOf(stringResource(R.string.nav_alarms), stringResource(R.string.nav_focus), stringResource(R.string.nav_records))
    val labelStyle = MaterialTheme.typography.labelMedium
    val density = LocalDensity.current
    val largeType = density.fontScale > 1.3f
    val measurer = rememberTextMeasurer()
    val labelPadding = with(density) { 20.dp.roundToPx() }
    Box(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 20.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.widthIn(max = if (largeType) ContentWidth else 450.dp).fillMaxWidth(),
            shape = RoundedCornerShape(27.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                Modifier.selectableGroup().padding(5.dp).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                titles.forEachIndexed { index, label ->
                    val picked = index == tab
                    val shape = RoundedCornerShape(22.dp)
                    val colors = MaterialTheme.colorScheme
                    val ink = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant
                    val widthWeight = if (largeType) {
                        (measurer.measure(label, style = labelStyle, maxLines = 1).size.width + labelPadding).toFloat()
                    } else 1f
                    Column(
                        Modifier.weight(widthWeight).fillMaxHeight().clip(shape)
                            .then(if (picked) Modifier.background(colors.primaryContainer) else Modifier)
                            .selectable(picked, role = Role.Tab, onClick = { select(index) })
                            .defaultMinSize(minHeight = 54.dp).padding(horizontal = 4.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TabSymbol(index, ink)
                        Text(label, style = labelStyle, color = ink, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessDialog(graph: RouseGraph, revision: Int, open: (Access) -> Unit, close: () -> Unit) {
    val missing = remember(revision) {
        buildList {
            if (!graph.clock.canSchedule) add(Access.EXACT to R.string.exact_access)
            if (!graph.notifications.canNotify) add(Access.NOTIFY to R.string.notification_access)
            if (!graph.notifications.canShowFullScreen) add(Access.FULLSCREEN to R.string.fullscreen_access)
            if (!graph.notifications.alarmChannelEnabled) add(Access.CHANNEL to R.string.channel_access)
        }
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.readiness)) },
        text = {
            Column(
                Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (missing.isEmpty()) Caption(stringResource(R.string.access_ready))
                missing.forEach { (kind, label) ->
                    Action(stringResource(label), { open(kind) }, Modifier.fillMaxWidth(), primary = false)
                }
                if (missing.any { it.first == Access.FULLSCREEN }) Caption(stringResource(R.string.readiness_note))
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.close)) } },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
