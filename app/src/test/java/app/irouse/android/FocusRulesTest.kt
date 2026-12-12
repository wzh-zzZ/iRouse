package app.irouse.android

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FocusRulesTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 13)
    private val midnight = today.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun dailyAndWeeklyReportsSplitAtLocalMidnightAndExcludePauses() {
        val logs = listOf(
            FocusLog("1", "Read", "${midnight - 30_000},60000\n", true, midnight + 30_000),
            FocusLog("2", "Read", "${midnight + 40_000},10000\n${midnight + 60_000},5000\n", false, midnight + 65_000),
            FocusLog("3", "", "${midnight + 80_000},15000\n", false, midnight + 95_000),
            FocusLog("4", "Old", "${midnight - 700_000_000},60000\n", true, midnight - 699_940_000),
        )
        val daily = HistoryPeriod(today, zone, week = false).summarize(logs)
        assertEquals(60_000L, daily.totalMs)
        assertEquals(1, daily.rounds)
        assertEquals(listOf("Read" to 45_000L, "" to 15_000L), daily.tasks)
        val week = HistoryPeriod(today, zone, week = true).summarize(logs)
        assertEquals(90_000L, week.totalMs)
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 30_000L, 60_000L), week.daily)
        assertEquals(1, week.rounds)
    }

    @Test
    fun daylightSavingDaysIncludeTheLastMinuteAndExcludeTheNextDay() {
        val berlin = ZoneId.of("Europe/Berlin")
        for (date in listOf(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 10, 25))) {
            val period = HistoryPeriod(date, berlin, week = false)
            val next = date.plusDays(1).atStartOfDay(berlin).toInstant().toEpochMilli()
            val stats = period.summarize(listOf(FocusLog("1", "", "${next - 60_000},120000\n", true, next + 60_000)))
            assertEquals(60_000L, stats.totalMs)
            assertEquals(0, stats.rounds)
        }
    }

    @Test
    fun skippingEveryFourthBreakDoesNotStartOrCreditAnotherSession() {
        val running = FocusSession(
            token = "current", phase = FocusPhase.RUNNING, kind = FocusKind.WORK,
            targetMs = 1_800_000, workMinutes = 30, restMinutes = 7, rounds = 3,
            taskId = 42, taskTitle = "Read", elapsedMs = 60_000, slices = "0,60000\n",
        )
        val shortBreak = running.copy(rounds = 2).afterSession(complete = true)
        assertEquals(7 * 60_000L, shortBreak.targetMs)
        val longBreak = running.afterSession(complete = true)
        assertEquals(FocusKind.REST, longBreak.kind)
        assertEquals(15 * 60_000L, longBreak.targetMs)
        assertEquals(4, longBreak.rounds)
        val skipped = longBreak.afterSession(complete = false)
        assertEquals(FocusPhase.READY, skipped.phase)
        assertEquals(FocusKind.WORK, skipped.kind)
        assertEquals(4, skipped.rounds)
        assertEquals(30 * 60_000L, skipped.targetMs)
        assertEquals(42L, skipped.taskId)
        assertEquals(0L, skipped.elapsedMs)
        assertEquals("", skipped.slices)
        assertNotEquals(longBreak.token, skipped.token)
        val interrupted = running.afterSession(complete = false)
        assertEquals(FocusKind.WORK, interrupted.kind)
        assertEquals(3, interrupted.rounds)
    }
}
