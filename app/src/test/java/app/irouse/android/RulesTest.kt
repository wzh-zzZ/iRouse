package app.irouse.android

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Test
    fun oneTimeAlarmStaysOnChosenDate() {
        val now = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, shanghai).toInstant().toEpochMilli()
        val alarm = WakeAlarm(hour = 7, minute = 30)
        val day = AlarmCalendar.oneTimeDay(alarm, now, shanghai)
        assertEquals(LocalDate.of(2026, 12, 4).toEpochDay(), day)
        val saved = alarm.copy(oneDay = day)
        val next = AlarmCalendar.next(saved, now, shanghai)
        assertNotNull(next)
        assertEquals(day, next!!.day)
        assertNull(AlarmCalendar.next(saved, next.at + 1, shanghai))
    }

    @Test
    fun skippingAndAlreadyFiredDatesDoNotRepeatAfterClockChange() {
        val monday = ZonedDateTime.of(2026, 12, 7, 6, 0, 0, 0, shanghai)
        val now = monday.toInstant().toEpochMilli()
        val alarm = WakeAlarm(
            hour = 7, minute = 0,
            days = AlarmCalendar.mask(DayOfWeek.MONDAY) or AlarmCalendar.mask(DayOfWeek.TUESDAY),
            skippedDay = monday.toLocalDate().toEpochDay(),
            lastDay = monday.plusDays(1).toLocalDate().toEpochDay(),
        )
        assertEquals(monday.plusDays(7).toLocalDate().toEpochDay(), AlarmCalendar.next(alarm, now, shanghai)?.day)
    }

    @Test
    fun skippedAlarmCanOnlyBeUndoneBeforeItsLocalTime() {
        val scheduled = ZonedDateTime.of(2026, 12, 7, 7, 15, 0, 0, shanghai)
        val due = scheduled.toInstant().toEpochMilli()
        val alarm = WakeAlarm(hour = 7, minute = 15, days = AlarmCalendar.EVERY_DAY,
            skippedDay = scheduled.toLocalDate().toEpochDay())
        assertTrue(AlarmCalendar.hasPendingSkip(alarm, due - 1, shanghai))
        assertFalse(AlarmCalendar.hasPendingSkip(alarm, due, shanghai))
        assertFalse(AlarmCalendar.hasPendingSkip(alarm.copy(enabled = false), due - 1, shanghai))
        assertFalse(AlarmCalendar.hasPendingSkip(alarm.copy(skippedDay = Long.MIN_VALUE), due - 1, shanghai))
    }

    @Test
    fun weeklyAlarmSurvivesRollbackAcrossTwoExcludedMondays() {
        val monday = ZonedDateTime.of(2026, 12, 7, 7, 0, 0, 0, shanghai)
        val alarm = WakeAlarm(hour = 7, minute = 0, days = AlarmCalendar.mask(DayOfWeek.MONDAY),
            lastDay = monday.plusWeeks(1).toLocalDate().toEpochDay(),
            skippedDay = monday.plusWeeks(2).toLocalDate().toEpochDay())
        val after = monday.plusMinutes(1).toInstant().toEpochMilli()
        assertEquals(monday.plusWeeks(3).toInstant().toEpochMilli(), AlarmCalendar.next(alarm, after, shanghai)?.at)
    }

    @Test
    fun daylightSavingGapStillHasAnOccurrence() {
        val zone = ZoneId.of("Europe/Berlin")
        val now = ZonedDateTime.of(2026, 3, 29, 1, 0, 0, 0, zone)
        val alarm = WakeAlarm(hour = 2, minute = 30, days = AlarmCalendar.EVERY_DAY)
        val next = AlarmCalendar.next(alarm, now.toInstant().toEpochMilli(), zone)!!
        val scheduled = java.time.Instant.ofEpochMilli(next.at).atZone(zone)
        assertEquals(3, scheduled.hour)
        assertEquals(30, scheduled.minute)
    }

    @Test
    fun mathRetainsProgressAndProblemOnWrongAnswer() {
        val challenge = Challenge(AlarmOptions(difficulty = Difficulty.HARD), 10)
        val first = challenge.problem(0)
        val wrong = challenge.respond(ChallengeProgress(), first.answer + 1)
        assertEquals(0, wrong.step)
        assertEquals(1, wrong.mistakes)
        assertEquals(first, Challenge(challenge.options, 10).problem(0))
        val done = (0..2).fold(wrong) { state, _ -> challenge.respond(state, challenge.problem(state.step).answer) }
        assertEquals(3, done.step)
        assertEquals(0, done.mistakes)
    }

    @Test
    fun memoryShowsTheSameSequenceAgainAndRequiresThreeRounds() {
        val challenge = Challenge(AlarmOptions(challenge = ChallengeKind.MEMORY), 321)
        var state = challenge.hideSequence(ChallengeProgress())
        assertFalse(state.showing)
        state = challenge.respond(state, challenge.sequence(0).first() % 6 + 1)
        assertTrue(state.showing)
        assertEquals(0, state.offset)
        assertEquals(0, state.step)
        repeat(3) { round ->
            state = challenge.hideSequence(state)
            challenge.sequence(round).forEach { state = challenge.respond(state, it) }
            assertEquals(round + 1, state.step)
        }
        assertEquals(challenge.size, state.step)
    }

    @Test
    fun orderAndRandomAreDeterministic() {
        val options = AlarmOptions(challenge = ChallengeKind.RANDOM)
        assertEquals(Challenge(options, 42).kind, Challenge(options, 42).kind)
        val challenge = Challenge(options.copy(challenge = ChallengeKind.ORDER), 42)
        assertEquals((1..6).toList(), challenge.order.sorted())
        val done = (1..6).fold(ChallengeProgress()) { state, digit -> challenge.respond(state, digit) }
        assertEquals(6, done.step)
    }

    @Test
    fun focusSegmentsAreAttributedAcrossDayBoundariesWithoutCountingThePause() {
        val slices = FocusSlice.parse("8000,3000\n17000,2000\n")
        assertEquals(2000L, slices.sumOf { it.inRange(0, 10_000) })
        assertEquals(3000L, slices.sumOf { it.inRange(10_000, 20_000) })
        assertEquals(0L, slices.sumOf { it.inRange(11_000, 17_000) })
    }
}
