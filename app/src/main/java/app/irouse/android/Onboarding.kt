package app.irouse.android

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal const val DefaultWakeMinutes = 7 * 60

/** The empty alarm tab is the guide. No preference, sample alarm or forced tour. */
@Composable
internal fun FirstAlarm(add: (Int) -> Unit) {
    var minutes by rememberSaveable { mutableIntStateOf(DefaultWakeMinutes) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = height < 700.dp
    val landscape = (height * .274f).coerceIn(142.dp, 282.dp)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth()) {
            MorningSky(Modifier.matchParentSize(), landscape, reveal = true)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = if (compact) 12.dp else 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Sunrise(Modifier.size(27.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(if (compact) 8.dp else 23.dp))
                Column(
                    Modifier.clip(RoundedCornerShape(26.dp)).clickable(role = Role.Button) { picking = true }
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TimeText(wallTime(minutes / 60, minutes % 60), prominent = true)
                    Row(
                        Modifier.heightIn(min = 48.dp).padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = .81f))
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val ink = MaterialTheme.colorScheme.primary
                        Canvas(Modifier.size(14.dp)) {
                            val w = size.width
                            drawLine(ink, Offset(w * .17f, w * .83f), Offset(w * .73f, w * .27f),
                                w * .22f, StrokeCap.Round)
                            drawLine(ink, Offset(w * .77f, w * .06f), Offset(w * .94f, w * .23f),
                                w * .1f, StrokeCap.Round)
                        }
                        Text(stringResource(R.string.intro_change_time), style = MaterialTheme.typography.titleMedium,
                            color = ink)
                    }
                }
                Spacer(Modifier.height(landscape))
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = if (compact) 14.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.intro_time), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineLarge.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center)
            Text(stringResource(R.string.intro_welcome_hint), Modifier.widthIn(max = 340.dp),
                style = MaterialTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(if (compact) 0.dp else 13.dp))
            Action(stringResource(R.string.add_alarm), { add(minutes) }, Modifier.widthIn(max = 400.dp).fillMaxWidth())
        }
    }
    if (picking) WakeTimeDialog(minutes / 60, minutes % 60, { picking = false }) { h, m ->
        minutes = h * 60 + m
    }
}

@Composable
internal fun WakeTimeDialog(hour: Int, minute: Int, close: () -> Unit, change: (Int, Int) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val dialog = TimePickerDialog(context, { _, h, m -> change(h, m) }, hour, minute,
            DateFormat.is24HourFormat(context))
        dialog.setOnDismissListener { close() }
        dialog.show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}
