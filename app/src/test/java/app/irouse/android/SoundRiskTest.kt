package app.irouse.android

import android.app.NotificationManager.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoundRiskTest {
    private fun soundRisk(filter: Int, allowsAlarms: Boolean?, muted: Boolean, volume: Int, max: Int) =
        soundStatus(filter, allowsAlarms, muted, volume, max).risk

    @Test fun volumeAndModesReportIndependently() {
        val blocked = soundStatus(INTERRUPTION_FILTER_NONE, null, true, 0, 7)
        assertEquals(SoundRisk.BLOCKED, blocked.modes)
        assertEquals(SoundRisk.MUTED, blocked.volume)
        val unknown = soundStatus(INTERRUPTION_FILTER_PRIORITY, null, true, 0, 7)
        assertEquals(SoundRisk.UNKNOWN, unknown.modes)
        assertEquals(SoundRisk.MUTED, unknown.risk)
    }

    @Test fun vendorInstructionsUseBrandThenManufacturer() {
        val families = mapOf(
            PhoneGuide.OPPO to listOf("OPPO", " OnePlus ", "realme"),
            PhoneGuide.XIAOMI to listOf("XIAOMI", "Redmi", "POCO", "Black Shark"),
            PhoneGuide.VIVO to listOf("Vivo", "iQOO"),
            PhoneGuide.LAUNCH to listOf("HUAWEI", "Honor"),
            PhoneGuide.SAMSUNG to listOf("samsung"),
            PhoneGuide.ANDROID to listOf("Google", "Motorola", "Sony", "Nothing", "HMD", "Nokia"),
        )
        for ((family, names) in families) for (name in names) {
            assertEquals(family, phoneGuide(name, "other"))
            assertEquals(family, phoneGuide("other", name))
        }
        assertEquals(PhoneGuide.VIVO, phoneGuide("Google", "iQOO"))
        assertEquals(PhoneGuide.GENERIC, phoneGuide("unknown", ""))
        assertEquals(PhoneGuide.GENERIC, phoneGuide("NotSamsung", "vivo-like"))
    }

    @Test fun manualSettingsAreScopedToThePhone() {
        for (guide in PhoneGuide.entries) {
            assertEquals(Access.LOCKSCREEN, guide.manual.last())
            assertEquals(guide.manual.distinct(), guide.manual)
            assertEquals(guide == PhoneGuide.OPPO, Access.OPPO_SLEEP in guide.manual)
            assertEquals(guide == PhoneGuide.SAMSUNG, Access.SLEEPING_APPS in guide.manual)
            assertEquals(false, Access.EXACT in guide.manual)
        }
    }

    @Test fun lockScreenTrialOpensOnTheSecondMinuteEvenAcrossMidnight() {
        for (minute in 0 until 1440) {
            val time = java.time.LocalTime.of(minute / 60, minute % 60, 59)
            assertEquals((minute + 2) % 1440, testDraftTime(time))
            assertEquals((minute + 20) % 1440, testDraftTime(time, longStandby = true))
        }
    }

    @Test fun onlyAlarmAudioAndAppliedPolicyDetermineTheWarning() {
        assertNull(soundRisk(INTERRUPTION_FILTER_ALL, null, false, 6, 7))
        assertNull(soundRisk(INTERRUPTION_FILTER_ALARMS, false, false, 6, 7))
        assertNull(soundRisk(INTERRUPTION_FILTER_PRIORITY, true, false, 6, 7))
        assertEquals(SoundRisk.BLOCKED, soundRisk(INTERRUPTION_FILTER_NONE, null, true, 0, 7))
        assertEquals(SoundRisk.BLOCKED, soundRisk(INTERRUPTION_FILTER_PRIORITY, false, false, 6, 7))
        assertEquals(SoundRisk.UNKNOWN, soundRisk(INTERRUPTION_FILTER_PRIORITY, null, false, 6, 7))
        assertEquals(SoundRisk.UNKNOWN, soundRisk(INTERRUPTION_FILTER_UNKNOWN, null, false, 6, 7))
    }

    @Test fun mutedZeroAndQuietAlarmLevelsAreDistinct() {
        assertEquals(SoundRisk.MUTED, soundRisk(INTERRUPTION_FILTER_ALL, null, true, 5, 7))
        assertEquals(SoundRisk.MUTED, soundRisk(INTERRUPTION_FILTER_ALARMS, null, false, 0, 7))
        assertEquals(SoundRisk.LOW, soundRisk(INTERRUPTION_FILTER_PRIORITY, true, false, 1, 7))
        assertNull(soundRisk(INTERRUPTION_FILTER_ALL, null, false, 2, 7))
    }
}
