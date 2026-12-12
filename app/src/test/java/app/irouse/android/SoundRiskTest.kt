package app.irouse.android

import android.app.NotificationManager.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoundRiskTest {
    @Test fun lockScreenTrialOpensOnTheSecondMinuteEvenAcrossMidnight() {
        for (minute in 0 until 1440) {
            val time = java.time.LocalTime.of(minute / 60, minute % 60, 59)
            assertEquals((minute + 2) % 1440, testDraftTime(time))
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
