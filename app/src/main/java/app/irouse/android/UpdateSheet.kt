package app.irouse.android

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.net.toUri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed

@Composable
internal fun UpdateRow(updates: AppUpdates) {
    Group {
        SettingRow(stringResource(R.string.update_check),
            stringResource(R.string.update_detail, updates.version),
            onClick = updates::check, symbol = R.drawable.ic_update) { Chevron() }
    }
}

@Composable
internal fun UpdateSheet(updates: AppUpdates) {
    val state by updates.state.collectAsStateWithLifecycle()
    val current = state
    var request by rememberSaveable { mutableStateOf<Bundle?>(null) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val saved = request
        request = null
        updates.returnedFromSettings(saved)
    }
    if (current == UpdateState.Idle) return
    LaunchedEffect(current) {
        lifecycle.withResumed {
            when (current) {
                is UpdateState.Ready -> if (updates.beginAccess()) {
                    request = current.request
                    try {
                        permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            "package:${context.packageName}".toUri()))
                    } catch (_: RuntimeException) { request = null; updates.returnedFromSettings(null) }
                }
                is UpdateState.Confirm -> {
                    updates.confirmed()
                    try { context.startActivity(current.intent) }
                    catch (_: RuntimeException) { updates.cannotOpenInstaller() }
                }
                else -> Unit
            }
        }
    }
    val result = current as? UpdateState.Result
    val committed = current == UpdateState.Installing || current is UpdateState.Confirm
    RousePanel(stringResource(R.string.update_check), updates::dismissed,
        closeLabel = if (result != null) R.string.close else R.string.cancel,
        allowClose = !committed) {
        DawnCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RowSymbol(R.drawable.ic_update)
                    val number = when {
                        current is UpdateState.Progress -> current.version
                        result != null -> updates.version
                        else -> updates.targetVersion ?: updates.version
                    }
                    Label("iRouse  $number")
                }
                if (current is UpdateState.Progress) {
                    LinearProgressIndicator(progress = { current.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    Caption(stringResource(R.string.update_progress, current.percent))
                } else {
                    val text = when (current) {
                        is UpdateState.Result -> current.message
                        UpdateState.Checking -> R.string.update_checking
                        UpdateState.Access -> R.string.update_permission
                        else -> R.string.update_installing
                    }
                    Caption(stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    if (result == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
        if (result != null) CopyrightLine()
    }
}
