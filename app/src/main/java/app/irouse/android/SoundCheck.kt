package app.irouse.android

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalTime
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect

internal enum class SoundRisk(val text: Int, val settings: String) {
    BLOCKED(R.string.dnd_blocked, Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS),
    UNKNOWN(R.string.dnd_unknown, Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS),
    MUTED(R.string.alarm_muted, Settings.ACTION_SOUND_SETTINGS),
    LOW(R.string.alarm_quiet, Settings.ACTION_SOUND_SETTINGS),
}

// Ringer mode describes calls. Alarm audio has its own stream and interruption policy.
internal fun soundRisk(filter: Int, allowsAlarms: Boolean?, muted: Boolean, volume: Int, max: Int): SoundRisk? =
    when {
        filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && allowsAlarms == false -> SoundRisk.BLOCKED
        muted || volume == 0 -> SoundRisk.MUTED
        filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && allowsAlarms == null -> SoundRisk.UNKNOWN
        volume * 5 <= max -> SoundRisk.LOW
        else -> null
    }

private fun Context.alarmRisk(): SoundRisk? {
    val audio = getSystemService(AudioManager::class.java)
    val notifications = getSystemService(NotificationManager::class.java)
    val filter = notifications.currentInterruptionFilter
    val allowed = if (filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
        try {
            val policy = notifications.consolidatedNotificationPolicy
            policy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0
        } catch (_: SecurityException) { null }
    } else null
    return soundRisk(filter, allowed, audio.isStreamMute(AudioManager.STREAM_ALARM),
        audio.getStreamVolume(AudioManager.STREAM_ALARM), audio.getStreamMaxVolume(AudioManager.STREAM_ALARM))
}

@Composable
internal fun alarmSoundRisk(): SoundRisk? {
    val context = LocalContext.current
    var risk by remember(context) { mutableStateOf<SoundRisk?>(null) }
    LifecycleResumeEffect(context) {
        val handler = Handler(Looper.getMainLooper())
        val update = Runnable { risk = context.alarmRisk() }
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                handler.removeCallbacks(update)
                handler.postDelayed(update, 250L)
            }
        }
        val resolver = context.contentResolver
        resolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        resolver.registerContentObserver(Settings.Global.getUriFor("zen_mode"), false, observer)
        update.run()
        onPauseOrDispose {
            resolver.unregisterContentObserver(observer)
            handler.removeCallbacks(update)
        }
    }
    return risk
}

@Composable
internal fun SoundNotice(risk: SoundRisk, check: (() -> Unit)? = null) {
    val context = LocalContext.current
    val urgent = risk == SoundRisk.BLOCKED || risk == SoundRisk.MUTED
    val outline = MaterialTheme.colorScheme.error.copy(alpha = if (urgent) .52f else .24f)
    Group(Modifier.border(1.dp, outline, RoundedCornerShape(22.dp))
        .semantics { liveRegion = LiveRegionMode.Polite }) {
        val detail = when {
            check != null -> R.string.bedtime_check
            risk == SoundRisk.BLOCKED || risk == SoundRisk.UNKNOWN -> R.string.bedtime_modes_hint
            else -> R.string.check_alarm_sound
        }
        SettingRow(stringResource(risk.text), stringResource(detail), symbol = R.drawable.ic_tone,
            onClick = check ?: { context.openSoundSettings(risk.settings) }) { Chevron() }
    }
}

private fun Context.openSoundSettings(action: String) {
    for (target in listOf(action, Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS).distinct()) {
        if (runCatching { startActivity(Intent(target)) }.isSuccess) return
    }
}

// This pre-fills the regular one-time editor. Only the user's Save schedules an alarm.
internal fun testDraftTime(now: LocalTime): Int = now.plusMinutes(2).toSecondOfDay() / 60

@Composable
internal fun BedtimeEntry(open: () -> Unit) {
    TextButton(onClick = open, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(R.string.bedtime_check), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun AccessRows(missing: List<Access>, access: (Access) -> Unit) {
    if (missing.isEmpty()) return
    Group {
        missing.forEachIndexed { index, kind ->
            if (index != 0) GroupLine()
            val hint = when (kind) {
                Access.EXACT -> R.string.exact_required
                Access.FULLSCREEN -> R.string.readiness_note
                else -> R.string.notification_reason
            }
            SettingRow(stringResource(kind.label), stringResource(hint), onClick = { access(kind) }) { Chevron() }
        }
    }
}

@Composable
internal fun BedtimePanel(
    risk: SoundRisk?, missing: List<Access>, access: (Access) -> Unit,
    dismiss: () -> Unit, draft: () -> Unit,
) {
    val context = LocalContext.current
    RousePanel(stringResource(R.string.bedtime_check), dismiss, stringResource(R.string.bedtime_try),
        enabled = Access.EXACT !in missing && risk != SoundRisk.MUTED && risk != SoundRisk.BLOCKED,
        submit = draft) {
        if (risk != null) {
            Text(stringResource(risk.text), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.error)
        }
        Group {
            SettingRow(stringResource(R.string.bedtime_modes), stringResource(R.string.bedtime_modes_hint),
                symbol = R.drawable.ic_bedtime, onClick = {
                    context.openSoundSettings(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)
                }) { Chevron() }
            GroupLine()
            SettingRow(stringResource(R.string.bedtime_volume), stringResource(R.string.bedtime_volume_hint),
                symbol = R.drawable.ic_tone, onClick = {
                    context.openSoundSettings(Settings.ACTION_SOUND_SETTINGS)
                }) { Chevron() }
        }
        AccessRows(missing, access)
        Caption(stringResource(R.string.bedtime_trial_hint))
    }
}
