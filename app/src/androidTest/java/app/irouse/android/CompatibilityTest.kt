package app.irouse.android

import android.content.res.Configuration
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompatibilityTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun vendorChecksStaySeparateFromSystemResults() {
        val graph = (context.applicationContext as RouseApp).graph
        val checks = graph.alarmChecks(context)
        val manual = PhoneGuide.entries.flatMap { it.manual }.toSet()
        assertTrue(checks.none { it.access in manual })
        assertEquals(Build.VERSION.SDK_INT >= 28, checks.any { it.access == Access.BACKGROUND })
        assertEquals(1, checks.count { it.access == Access.EXACT })
        assertEquals(1, checks.count { it.access == Access.BATTERY })
    }

    @Test fun everyGuideHasInstructionsForEverySupportedLanguage() {
        for (tag in listOf("zh-CN", "zh-TW", "en", "ja", "ko", "fr", "de", "es")) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val localized = context.createConfigurationContext(config)
            for (guide in PhoneGuide.entries) {
                val labels = guide.manual.map { localized.getString(it.label) }
                assertEquals(labels.distinct(), labels)
                assertTrue(labels.none { it.isBlank() })
                assertTrue(guide.manual.all { localized.getString(it.hint).isNotBlank() })
            }
        }
    }
}
