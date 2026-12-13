package app.irouse.android

import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

@Composable
internal fun BedtimeEntry(needsAttention: Access?, risk: SoundRisk?, open: () -> Unit) {
    val hint = when {
        needsAttention == Access.EXACT -> R.string.exact_required
        risk != null -> risk.text
        needsAttention == Access.POWER -> R.string.power_hint
        needsAttention != null -> needsAttention.label
        onOppo -> R.string.oppo_guide
        else -> R.string.check_hint_summary
    }
    Group {
        SettingRow(stringResource(R.string.bedtime_check), stringResource(hint), onClick = open,
            symbol = R.drawable.ic_bedtime) {
            if (needsAttention != null || risk != null && risk != SoundRisk.UNKNOWN) StatusMark(false)
            Chevron()
        }
    }
}

@Composable
private fun StatusMark(ready: Boolean?) {
    val colors = MaterialTheme.colorScheme
    val ink by animateColorAsState(when (ready) {
        true -> if (colors.surface.luminance() > .5f) Color(0xFF128247) else Color(0xFF54DA8A)
        false -> colors.error
        null -> colors.onSurfaceVariant
    }, label = "Alarm setting status")
    Canvas(Modifier.size(23.dp)) {
        drawCircle(ink.copy(alpha = .13f))
        val w = size.width
        fun line(x: Float, y: Float, endX: Float, endY: Float) {
            drawLine(ink, Offset(w * x, w * y), Offset(w * endX, w * endY), w * .095f, StrokeCap.Round)
        }
        when (ready) {
            true -> {
                line(.26f, .51f, .43f, .68f)
                line(.43f, .68f, .75f, .32f)
            }
            false -> {
                line(.5f, .26f, .5f, .55f)
                line(.5f, .73f, .5f, .74f)
            }
            null -> line(.3f, .5f, .7f, .5f)
        }
    }
}

@Composable
private fun CheckRow(item: AccessCheck, open: (Access) -> Unit, hint: Int? = null) {
    val (access, ready) = item
    val colors = MaterialTheme.colorScheme
    val label = if (access == Access.POWER && ready != true) R.string.power_saver else access.label
    val status = stringResource(when (ready) {
        true -> R.string.check_ok
        false -> R.string.check_action
        null -> R.string.check_manual
    })
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(role = Role.Button) { open(access) }
        .semantics { stateDescription = status }.padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        StatusMark(ready)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium,
                color = if (ready == false) colors.error else colors.onSurface)
            if (ready != true || hint != null) Caption(stringResource(hint ?: access.hint))
        }
        Chevron()
    }
}

@Composable
private fun Heading(label: String) {
    Text(label, Modifier.fillMaxWidth().padding(horizontal = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun LastAlarmTimes(times: AlarmTiming) {
    val date = DateFormat.format("MM/dd", times.due)
    Heading(stringResource(R.string.delivery_title, date))
    Group {
        val steps = listOf(R.string.delivery_due to times.due, R.string.delivery_received to times.received,
            R.string.delivery_played to times.playback)
        steps.forEachIndexed { index, (title, time) ->
            if (index > 0) GroupLine()
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Caption(stringResource(title), Modifier.weight(1f))
                Label(if (time > 0) DateFormat.format("HH:mm:ss", time).toString() else "—")
            }
        }
    }
    Caption(stringResource(R.string.delivery_note))
}

@Composable
internal fun BedtimePanel(
    sound: SoundStatus, checks: List<AccessCheck>, access: (Access) -> Unit, lastAlarm: LastAlarm,
    dismiss: () -> Unit, draft: (Boolean) -> Unit,
) {
    var longStandby by rememberSaveable { mutableStateOf(false) }
    val canTry = checks.any { it.access == Access.EXACT && it.ready == true } &&
        sound.modes != SoundRisk.BLOCKED && sound.volume != SoundRisk.MUTED
    RousePanel(stringResource(R.string.bedtime_check), dismiss, stringResource(R.string.bedtime_try),
        closeLabel = R.string.close, enabled = canTry, submit = { draft(longStandby) }) {
        Heading(stringResource(R.string.check_system))
        Group {
            checks.forEachIndexed { index, item ->
                if (index > 0) GroupLine()
                CheckRow(item, access)
            }
        }
        Heading(stringResource(if (onOppo) R.string.oppo_guide else R.string.check_manual))
        Group {
            if (onOppo) {
                for (kind in listOf(Access.AUTOSTART, Access.OPPO_BACKGROUND, Access.OPPO_SLEEP)) {
                    CheckRow(AccessCheck(kind, null), access)
                    GroupLine()
                }
            }
            CheckRow(AccessCheck(Access.LOCKSCREEN, null), access)
        }
        Heading(stringResource(R.string.check_sound))
        Group {
            CheckRow(AccessCheck(Access.VOLUME, sound.volume == null), access, sound.volume?.text)
            GroupLine()
            val modesAllowed = if (sound.modes == SoundRisk.UNKNOWN) null else sound.modes == null
            CheckRow(AccessCheck(Access.DND, modesAllowed), access, sound.modes?.text ?: R.string.bedtime_modes_hint)
        }
        lastAlarm.read()?.let { LastAlarmTimes(it) }
        Heading(stringResource(R.string.trial_title))
        Segments(listOf(stringResource(R.string.trial_short), stringResource(R.string.trial_long)),
            if (longStandby) 1 else 0) { longStandby = it == 1 }
        Caption(stringResource(if (longStandby) R.string.standby_hint else R.string.bedtime_trial_hint))
    }
}
