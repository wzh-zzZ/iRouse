package app.irouse.android

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val FEEDBACK_ADDRESS = "iam_wzh@qq.com"

internal enum class FeedbackTopic(val title: Int, val template: Int) {
    ALARM(R.string.feedback_alarm, R.string.template_alarm),
    ISSUE(R.string.feedback_issue, R.string.template_issue),
    IDEA(R.string.feedback_idea, R.string.template_idea),
}

internal data class FeedbackDraft(val subject: String, val body: String) {
    fun emailIntent(): Intent {
        // Some mail clients read only the mailto URI, others read Android extras.
        val query = "subject=${Uri.encode(subject)}&body=${Uri.encode(body.replace("\n", "\r\n"))}"
        return Intent(Intent.ACTION_SENDTO, "mailto:$FEEDBACK_ADDRESS?$query".toUri())
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_ADDRESS))
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, body)
    }
}

internal fun Context.feedbackDraft(
    topic: FeedbackTopic, version: String, includeDetails: Boolean, timing: AlarmTiming?,
): FeedbackDraft {
    val subject = "iRouse $version · ${getString(topic.title)}"
    val body = buildString {
        append(getString(topic.template))
        if (includeDetails && topic != FeedbackTopic.IDEA) {
            val model = if (Build.MODEL.startsWith(Build.BRAND, ignoreCase = true)) Build.MODEL
                else "${Build.BRAND} ${Build.MODEL}"
            append("\n\n$model · Android ${Build.VERSION.RELEASE}")
            if (topic == FeedbackTopic.ALARM && timing != null) {
                val format = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.ROOT).withZone(ZoneId.systemDefault())
                fun stamp(millis: Long) = if (millis > 0) format.format(Instant.ofEpochMilli(millis)) else "—"
                append("\n${getString(R.string.delivery_due)}  ${stamp(timing.due)}")
                append("\n${getString(R.string.delivery_received)}  ${stamp(timing.received)}")
                append("\n${getString(R.string.delivery_played)}  ${stamp(timing.playback)}")
            }
        }
    }
    return FeedbackDraft(subject, body)
}

private fun Context.copyFeedback(text: String, sensitive: Boolean) {
    val clip = ClipData.newPlainText("iRouse", text)
    if (sensitive && Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.feedback_copied, Toast.LENGTH_SHORT).show()
}

@Composable
private fun CopyButton(label: Int, copy: () -> Unit) {
    IconButton(copy, Modifier.size(48.dp)) {
        Icon(painterResource(R.drawable.ic_copy), stringResource(label),
            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun EmailFeedback(version: String, lastAlarm: LastAlarm, dismiss: () -> Unit) {
    val context = LocalContext.current
    var topic by rememberSaveable { mutableStateOf(FeedbackTopic.ALARM) }
    var includeDetails by rememberSaveable { mutableStateOf(true) }
    var unavailable by rememberSaveable { mutableStateOf(false) }
    val timing = remember(lastAlarm) { lastAlarm.read() }
    val draft = context.feedbackDraft(topic, version, includeDetails, timing)
    RousePanel(
        stringResource(R.string.feedback_title), dismiss, stringResource(R.string.feedback_open),
        closeLabel = R.string.close, dismissOnSubmit = false,
        submit = {
            unavailable = try {
                context.startActivity(draft.emailIntent())
                false
            } catch (_: ActivityNotFoundException) {
                true
            } catch (_: SecurityException) {
                true
            }
        },
    ) {
        Segments(FeedbackTopic.entries.map { stringResource(it.title) }, topic.ordinal) {
            topic = FeedbackTopic.entries[it]
        }
        Group {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                RowSymbol(R.drawable.ic_mail)
                Text(FEEDBACK_ADDRESS, Modifier.weight(1f).padding(start = 9.dp),
                    style = MaterialTheme.typography.titleMedium)
                CopyButton(R.string.feedback_copy_address) {
                    context.copyFeedback(FEEDBACK_ADDRESS, sensitive = false)
                }
            }
            GroupLine()
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(draft.subject, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                CopyButton(R.string.feedback_copy_template) {
                    context.copyFeedback(draft.subject + "\n\n" + draft.body, sensitive = true)
                }
            }
            SelectionContainer {
                Caption(draft.body, Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 14.dp))
            }
            if (topic != FeedbackTopic.IDEA) {
                GroupLine()
                val label = if (topic == FeedbackTopic.ALARM && timing != null) R.string.feedback_timing
                    else R.string.feedback_device
                ToggleRow(label, includeDetails, { includeDetails = it })
            }
        }
        if (unavailable) {
            Text(stringResource(R.string.feedback_unavailable),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        } else Caption(stringResource(R.string.feedback_hint))
    }
}
