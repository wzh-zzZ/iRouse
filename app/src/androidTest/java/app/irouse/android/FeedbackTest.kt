package app.irouse.android

import android.content.Intent
import android.content.res.Configuration
import android.net.MailTo
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedbackTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val timing = AlarmTiming(1_800_000_000_000, 1_800_000_002_000, 0)

    @Test
    fun emailClientsReceiveThePreviewInTheUriAndExtras() {
        for (tag in listOf("zh-CN", "zh-TW", "en", "ja", "ko", "fr", "de", "es")) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val local = context.createConfigurationContext(config)
            for (topic in FeedbackTopic.entries) {
                val draft = local.feedbackDraft(topic, "1.9.3", true, timing)
                val intent = draft.emailIntent()
                assertEquals(Intent.ACTION_SENDTO, intent.action)
                val email = MailTo.parse(intent.dataString!!)
                assertEquals("iam_wzh@qq.com", email.to)
                assertEquals(draft.subject, email.subject)
                assertEquals(draft.body, email.body.replace("\r\n", "\n"))
                assertEquals(email.to, intent.getStringArrayExtra(Intent.EXTRA_EMAIL)!!.single())
                assertEquals(draft.subject, intent.getStringExtra(Intent.EXTRA_SUBJECT))
                assertEquals(draft.body, intent.getStringExtra(Intent.EXTRA_TEXT))
                assertTrue(draft.subject.contains(local.getString(topic.title)))
                assertTrue(draft.body.contains("\n\n"))
            }
        }
    }

    @Test
    fun lastAlarmAppearsOnlyInOptedInAlarmFeedback() {
        for (topic in FeedbackTopic.entries) {
            val template = context.getString(topic.template)
            assertEquals(template, context.feedbackDraft(topic, "1", false, timing).body)
            val body = context.feedbackDraft(topic, "1", true, timing).body
            assertEquals(topic != FeedbackTopic.IDEA, body.contains(Build.MODEL))
            assertEquals(topic == FeedbackTopic.ALARM, body.contains(context.getString(R.string.delivery_received)))
        }
        // A translated form label (e.g. "Scheduled alarm time") can contain
        // the same words as the optional timestamp. Check the actual fields.
        for (tag in listOf("zh-CN", "zh-TW", "en", "ja", "ko", "fr", "de", "es")) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val local = context.createConfigurationContext(config)
            val empty = local.feedbackDraft(FeedbackTopic.ALARM, "1", true, null).body
            val template = local.getString(R.string.template_alarm)
            val model = if (Build.MODEL.startsWith(Build.BRAND, true)) Build.MODEL else "${Build.BRAND} ${Build.MODEL}"
            assertEquals("$template\n\n$model · Android ${Build.VERSION.RELEASE}", empty)
            val full = local.feedbackDraft(FeedbackTopic.ALARM, "1", true, timing).body
            assertTrue(full.startsWith("$empty\n"))
            val fields = full.removePrefix("$empty\n").lines()
            assertEquals(3, fields.size)
            assertTrue(fields[0].startsWith(local.getString(R.string.delivery_due) + "  "))
            assertTrue(fields[1].startsWith(local.getString(R.string.delivery_received) + "  "))
            assertEquals(local.getString(R.string.delivery_played) + "  —", fields[2])
        }
    }
}
