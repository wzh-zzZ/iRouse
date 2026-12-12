package app.irouse.android

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class ChinaWorkdaysTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val alarm = WakeAlarm(hour = 7, minute = 0, days = AlarmCalendar.CHINA_WORKDAYS)

    private fun next(date: String, rule: WakeAlarm = alarm, hour: Int = 6): LocalDate {
        val now = LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        return LocalDate.ofEpochDay(AlarmCalendar.next(rule, now, zone)!!.day)
    }

    @Test fun compareEachDayWithTheTwoAnnualNotices() {
        // Explicit weekday exceptions, independent of the ranges in the scheduler.
        val weekdaysOff = mapOf(
            2026 to "01-01 01-02 02-16 02-17 02-18 02-19 02-20 02-23 04-06 05-01 05-04 05-05 06-19 09-25 10-01 10-02 10-05 10-06 10-07",
            2027 to "01-01 02-05 02-08 02-09 02-10 02-11 02-12 04-05 05-03 05-04 05-05 06-09 09-15 10-01 10-04 10-05 10-06 10-07",
        )
        val weekendsOn = mapOf(2026 to "01-04 02-14 02-28 05-09 09-20 10-10", 2027 to "01-31 02-14 05-08 09-26 10-09")
        for (year in 2026..2027) {
            val off = weekdaysOff.getValue(year).split(" ").map { LocalDate.parse("$year-$it") }
            val on = weekendsOn.getValue(year).split(" ").map { LocalDate.parse("$year-$it") }
            val first = LocalDate.of(year, 1, 1)
            repeat(first.lengthOfYear()) {
                val date = first.plusDays(it.toLong())
                val expected = if (date.dayOfWeek.value <= 5) date !in off else date in on
                assertEquals(date.toString(), expected, next(date.toString()) == date)
            }
        }
    }

    @Test fun skipAndRollbackAcrossSpringFestival() {
        val first = LocalDate.parse("2027-02-14")
        assertEquals(first, next("2027-02-04", hour = 7))
        val skipped = alarm.copy(skippedDay = first.toEpochDay())
        assertEquals(first.plusDays(1), next("2027-02-05", skipped))
        assertEquals(first.plusDays(2), next("2027-02-04", skipped.copy(lastDay = first.plusDays(1).toEpochDay()), 8))
        assertEquals(LocalDate.parse("2026-02-24"), next("2026-02-14", hour = 8))
    }

    @Test fun weeklyAndDailySchedulesKeepTheirOriginalMeaning() {
        assertEquals(LocalDate.parse("2027-02-05"), next("2027-02-05", alarm.copy(days = 31)))
        assertEquals(LocalDate.parse("2027-02-15"), next("2027-02-14", alarm.copy(days = 31)))
        assertEquals(LocalDate.parse("2027-02-06"), next("2027-02-06", alarm.copy(days = AlarmCalendar.EVERY_DAY)))
        assertNull(AlarmCalendar.next(alarm.copy(enabled = false), 0, zone))
    }

    @Test fun newYearAndYearsWithoutANotice() {
        assertEquals(LocalDate.parse("2027-01-04"), next("2026-12-31", hour = 8))
        assertEquals(LocalDate.parse("2028-01-03"), next("2027-12-31", hour = 7))
        assertFalse(ChinaWorkdays.covered(LocalDate.parse("2028-01-03")))
        assertEquals(LocalDate.parse("2028-05-01"), next("2028-05-01"))
    }

    @Test fun followLocalAlarmDateWhenTraveling() {
        val now = Instant.parse("2027-02-14T07:30:00Z").toEpochMilli()
        val la = ZoneId.of("America/Los_Angeles")
        assertEquals(Instant.parse("2027-02-14T15:00:00Z").toEpochMilli(), AlarmCalendar.next(alarm, now, la)?.at)
        assertEquals(Instant.parse("2027-02-14T23:00:00Z").toEpochMilli(), AlarmCalendar.next(alarm, now, zone)?.at)
    }

    @Test fun onlyTheSystemOrAppLanguageEnablesTheChoice() {
        listOf("zh-CN", "zh-SG", "zh-Hans", "zh-Hant", "zh-TW", "zh-HK", "zh-Hant-MO").forEach {
            val chinese = Locale.forLanguageTag(it)
            assertTrue(ChinaWorkdays.visible(chinese, null))
            assertTrue(ChinaWorkdays.visible(Locale.US, chinese))
            assertTrue(ChinaWorkdays.visible(chinese, Locale.GERMANY))
        }
        assertFalse(ChinaWorkdays.visible(Locale.US, null))
        assertFalse(ChinaWorkdays.visible(Locale.JAPAN, Locale.forLanguageTag("en-CN")))
        assertFalse(ChinaWorkdays.visible(Locale.forLanguageTag("zh-Latn"), Locale.FRANCE))
    }
}
