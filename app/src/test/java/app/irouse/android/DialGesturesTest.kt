package app.irouse.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialGesturesTest {
    @Test fun scrubbingKeepsAnExactMinuteAndWrapsBothWays() {
        assertEquals(2, shiftedMinutes(1437, 1))
        assertEquals(1437, shiftedMinutes(2, -1))
        val time = 6 * 60 + 53
        assertEquals(time, shiftedMinutes(shiftedMinutes(time, 16), -16))
        assertEquals(0, skyNotches(6f, 13f))
        assertEquals(1, skyNotches(6.5f, 13f))
        assertEquals(-1, skyNotches(-6.5f, 13f))
    }

    @Test fun twilightIsContinuousAtMidnight() {
        assertEquals(daylight(0), daylight(1439))
        assertTrue(daylight(330) > daylight(300))
        assertEquals(1f, daylight(420))
        assertTrue(daylight(1080) > daylight(1140))
    }

    @Test fun aClockwiseTurnCrossesSixAndReturnsToTwelve() {
        val dial = Winding()
        listOf(0f to -1f, 1f to -1f, 1f to 0f, 1f to 1f, 0f to 1f, -1f to 1f,
            -1f to 0f, -1f to -1f).forEach { (x, y) ->
            assertTrue(dial.move(angleFromTop(x, y)))
            assertFalse(dial.complete)
        }
        assertTrue(dial.move(0f))
        assertTrue(dial.complete)
        assertTrue(dial.move(-.13f))
        assertFalse(dial.complete)
    }

    @Test fun reverseMotionOrJumpingTheCenterCannotStartFocus() {
        val dial = Winding()
        for (angle in listOf(-.1f, -.2f, -.3f, -.4f, -.5f, .4f, .3f, .2f, .1f, 0f)) {
            assertTrue(dial.move(angle))
            assertFalse(dial.complete)
        }
        assertFalse(dial.move(.48f))
        assertFalse(dial.complete)
    }

    @Test fun longBreakHoldsFourSunsUntilTheNextWorkSession() {
        assertEquals(0, litSuns(0, true))
        for (round in 1..12) {
            assertEquals((round - 1) % 4 + 1, litSuns(round, true))
            assertEquals(round % 4, litSuns(round, false))
        }
    }
}
