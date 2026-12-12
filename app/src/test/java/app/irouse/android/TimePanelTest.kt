package app.irouse.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimePanelTest {
    @Test fun allMinutesRoundTripInBothClockFormats() {
        for (time in 0 until 1440) for (fullDay in listOf(false, true)) {
            val h = time / 60
            val display = hourOnDial(h, fullDay)
            assertEquals(time, parseTime(display.toString(), (time % 60).toString(), fullDay, h >= 12))
        }
        assertEquals(0, parseTime("12", "00", false, false))
        assertEquals(720, parseTime("12", "00", false, true))
    }

    @Test fun invalidInputCannotCommit() {
        assertNull(parseTime("24", "00", true, false))
        assertNull(parseTime("0", "12", false, true))
        assertNull(parseTime("13", "20", false, true))
        assertNull(parseTime("06", "60", true, false))
        assertNull(parseTime("", "30", true, false))
        assertNull(parseTime("10", "", false, true))
    }
}
