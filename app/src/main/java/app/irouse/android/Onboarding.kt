package app.irouse.android

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import java.util.Locale

internal val IntroSeen = booleanPreferencesKey("intro_seen")

@Composable
internal fun Onboarding(replaying: Boolean, complete: (Int?) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableIntStateOf(0) }
    var wakeMinutes by rememberSaveable { mutableIntStateOf(7 * 60) }
    val heading = when (step) {
        0 -> R.string.intro_welcome
        1 -> R.string.intro_try
        else -> R.string.intro_time
    }
    val description = when (step) {
        0 -> R.string.intro_welcome_hint
        1 -> R.string.intro_try_hint
        else -> R.string.intro_time_hint
    }
    val density = LocalDensity.current
    val wideType = density.fontScale > 1.3f
    val shortScreen = with(density) { LocalWindowInfo.current.containerSize.height.toDp() < 630.dp }
    BackHandler(step > 0 || replaying) {
        if (step > 0) step-- else complete(null)
    }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = ContentWidth).fillMaxSize().padding(horizontal = 24.dp)) {
                Row(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Sunrise(Modifier.size(26.dp))
                        Label(stringResource(R.string.app_name))
                    }
                    if (step > 0) TextButton(onClick = { step-- }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.back))
                    }
                    if (step != 2) TextButton(onClick = { complete(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.intro_skip))
                    }
                }
                androidx.compose.runtime.key(step) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(vertical = if (shortScreen) 8.dp else 16.dp),
                            verticalArrangement = Arrangement.spacedBy(if (shortScreen) 14.dp else 20.dp),
                        ) {
                            if (step == 0) DawnCard {
                                DawnHorizon(Modifier.fillMaxWidth().height(if (shortScreen) 135.dp else 238.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text(stringResource(heading), Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.headlineLarge)
                                Text(stringResource(description), style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            when (step) {
                                1 -> IntroPractice(answer) { answer = it }
                                2 -> {
                                    val context = LocalContext.current
                                    val hour = wakeMinutes / 60
                                    val minute = wakeMinutes % 60
                                    DawnCard(
                                        Modifier.clickable(role = Role.Button) {
                                            showTimePicker(context, hour, minute) { h, m -> wakeMinutes = h * 60 + m }
                                        },
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(20.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                TimeText(wallTime(hour, minute), compact = true)
                                                Label(stringResource(R.string.intro_change_time))
                                            }
                                            if (!wideType) DawnDial(hour, minute)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (shortScreen) 10.dp else 16.dp),
                ) {
                    val location = stringResource(R.string.progress, step + 1, 3)
                    Row(Modifier.semantics { contentDescription = location },
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (index in 0..2) {
                            Box(Modifier.width(if (index == step) 22.dp else 6.dp).height(6.dp)
                                .background(
                                    if (index == step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(8.dp),
                                ))
                        }
                    }
                    Action(
                        stringResource(if (step == 2) R.string.intro_review else R.string.intro_continue),
                        { if (step == 2) complete(wakeMinutes) else step++ }, Modifier.fillMaxWidth(),
                    )
                    if (step == 2) TextButton(onClick = { complete(null) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.intro_explore), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroPractice(answer: Int, select: (Int) -> Unit) {
    val correct = answer == 12
    Group {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Text(String.format(Locale.getDefault(), "%d + %d = ?", 7, 5), Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf(10, 12, 14).forEach { choice ->
                    Action(String.format(Locale.getDefault(), "%d", choice), { select(choice) },
                        Modifier.weight(1f), primary = choice == 12 && correct)
                }
            }
            Box(Modifier.heightIn(min = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                if (answer != 0) Text(
                    stringResource(if (correct) R.string.intro_correct else R.string.try_again),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

internal fun showTimePicker(context: Context, hour: Int, minute: Int, change: (Int, Int) -> Unit) {
    TimePickerDialog(context, { _, h, m -> change(h, m) }, hour, minute, DateFormat.is24HourFormat(context)).show()
}
