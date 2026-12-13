package app.irouse.android

import android.app.NotificationManager
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.border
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

internal enum class SoundRisk(val text: Int, val access: Access) {
    BLOCKED(R.string.dnd_blocked, Access.DND),
    UNKNOWN(R.string.dnd_unknown, Access.DND),
    MUTED(R.string.alarm_muted, Access.VOLUME),
    LOW(R.string.alarm_quiet, Access.VOLUME),
}

// Ringer mode describes calls. Alarm audio has its own stream and interruption policy.
internal fun soundStatus(filter: Int, allowsAlarms: Boolean?, muted: Boolean, volume: Int, max: Int): SoundStatus {
    val modes = when {
        filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && allowsAlarms == false -> SoundRisk.BLOCKED
        filter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN ||
            filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && allowsAlarms == null -> SoundRisk.UNKNOWN
        else -> null
    }
    val level = when {
        muted || volume == 0 -> SoundRisk.MUTED
        volume * 5 <= max -> SoundRisk.LOW
        else -> null
    }
    return SoundStatus(modes, level)
}

internal data class SoundStatus(val modes: SoundRisk?, val volume: SoundRisk?) {
    val risk get() = when {
        modes == SoundRisk.BLOCKED -> modes
        volume == SoundRisk.MUTED -> volume
        else -> modes ?: volume
    }
}

private fun Context.alarmStatus(): SoundStatus {
    val audio = getSystemService(AudioManager::class.java)
    val notifications = getSystemService(NotificationManager::class.java)
    val filter = notifications.currentInterruptionFilter
    val allowed = if (Build.VERSION.SDK_INT >= 30 && filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
        try {
            val policy = notifications.consolidatedNotificationPolicy
            policy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0
        } catch (_: SecurityException) { null }
    } else null
    return soundStatus(filter, allowed, audio.isStreamMute(AudioManager.STREAM_ALARM),
        audio.getStreamVolume(AudioManager.STREAM_ALARM), audio.getStreamMaxVolume(AudioManager.STREAM_ALARM))
}

@Composable
internal fun alarmSoundStatus(): SoundStatus {
    val context = LocalContext.current
    var status by remember(context) { mutableStateOf(context.alarmStatus()) }
    LifecycleResumeEffect(context) {
        val handler = Handler(Looper.getMainLooper())
        val update = Runnable { status = context.alarmStatus() }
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
    return status
}

@Composable
internal fun SoundNotice(risk: SoundRisk) {
    val context = LocalContext.current
    val urgent = risk == SoundRisk.BLOCKED || risk == SoundRisk.MUTED
    val outline = MaterialTheme.colorScheme.error.copy(alpha = if (urgent) .52f else .24f)
    Group(Modifier.border(1.dp, outline, RoundedCornerShape(22.dp))
        .semantics { liveRegion = LiveRegionMode.Polite }) {
        val detail = when {
            risk == SoundRisk.BLOCKED || risk == SoundRisk.UNKNOWN -> R.string.bedtime_modes_hint
            else -> R.string.check_alarm_sound
        }
        SettingRow(stringResource(risk.text), stringResource(detail), symbol = R.drawable.ic_tone,
            onClick = { context.openAlarmSetting(risk.access) }) { Chevron() }
    }
}

// Only Save in the regular editor schedules this one-time alarm.
internal fun testDraftTime(now: LocalTime, longStandby: Boolean = false): Int =
    now.plusMinutes(if (longStandby) 20 else 2).toSecondOfDay() / 60
