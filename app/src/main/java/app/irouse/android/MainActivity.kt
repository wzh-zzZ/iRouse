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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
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
                Home(graph, revision, requested, this::openAccess) {
                    graph.focusShortcut.value = false
                }
            }
        }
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
    access: (Access) -> Unit,
    consumeRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var permissions by rememberSaveable { mutableStateOf(false) }
    val alarms by remember(graph) { graph.wake.dao.watchAlarms() }.collectAsStateWithLifecycle(emptyList())
    val labels by remember(graph) { graph.personal.dao().labels() }.collectAsStateWithLifecycle(emptyList())
    val tones by remember(graph) { graph.personal.dao().tones() }.collectAsStateWithLifecycle(emptyList())
    val active by remember(graph) { graph.wake.dao.watchRinging() }.collectAsStateWithLifecycle(null)
    val check by remember(graph) { graph.wake.dao.watchCheck() }.collectAsStateWithLifecycle(null)
    val selected = alarms.firstOrNull { it.id == editId }
    val context = androidx.compose.ui.platform.LocalContext.current
    val preset by remember(graph) { graph.focus.presets }.collectAsStateWithLifecycle(FocusPreset())
    val needsAccess = remember(revision) {
        !graph.clock.canSchedule || !graph.notifications.canNotify ||
            !graph.notifications.canShowFullScreen || !graph.notifications.alarmChannelEnabled
    }
    val appResume = remember { { context.startActivity(Intent(context, RingActivity::class.java)) } }
    LaunchedEffect(active?.id) { if (active != null && context is MainActivity &&
        context.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) appResume() }
    LaunchedEffect(requested) {
        if (requested) {
            tab = 1
            editId = null
            graph.focus.start(preset.work, preset.rest, chooseFirst = true)
            consumeRequest()
        }
    }
    BackHandler(editId != null) { editId = null }
    Scaffold(
        modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (editId == null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    val keys = listOf(R.string.nav_alarms, R.string.nav_focus, R.string.nav_records)
                    keys.forEachIndexed { index, key ->
                        val picked = index == tab
                        NavigationBarItem(
                            selected = picked,
                            onClick = { tab = index },
                            label = { Text(stringResource(key)) },
                            icon = { TabSymbol(index, if (picked) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val opened = editId
            if (opened != null) {
                if (opened == 0L || selected != null) androidx.compose.runtime.key(opened) {
                    AlarmEditor(
                        alarm = selected,
                        name = labels.firstOrNull { it.id == selected?.id }?.text.orEmpty(),
                        tones = tones,
                        graph = graph,
                        close = { editId = null },
                        save = { alarm, name ->
                            scope.launch {
                                graph.wake.save(alarm, name)
                                editId = null
                                if (!graph.clock.canSchedule || !graph.notifications.canNotify ||
                                    !graph.notifications.canShowFullScreen || !graph.notifications.alarmChannelEnabled) {
                                    permissions = true
                                }
                            }
                        },
                    )
                }
            } else {
                if (active != null || check != null) Group(Modifier.padding(horizontal = 18.dp, vertical = 5.dp)) {
                    if (active != null) SettingRow(stringResource(R.string.alarm_open), onClick = appResume) {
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
                when (tab) {
                    0 -> AlarmsHome(
                        alarms, labels.associate { it.id to it.text }, needsAccess,
                        add = { editId = 0L }, edit = { editId = it.id }, permissions = { permissions = true },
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
    if (permissions) AccessDialog(graph, revision, access, { permissions = false })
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
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
