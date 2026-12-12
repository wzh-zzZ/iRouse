package app.irouse.android

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MorningEditionTest {
    private fun run(id: String, timestamp: Long) = WakeRun(
        id = id, alarmId = 1, dueAt = timestamp, seed = 2L, options = AlarmOptions(), completedAt = timestamp,
    )

    @Test fun localMidnightSeparatesPrintsAndRepeatAlarmsShareAPrint() {
        val at = Instant.parse("2026-12-12T15:59:59Z").toEpochMilli()
        val runs = listOf(run("first", at), run("second", at + 1000), run("third", at + 2000), run("open", 0))
        val days = morningArchive(runs, ZoneId.of("Asia/Shanghai")).map { it.day }
        assertEquals(listOf(LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 12)), days)
        assertEquals(1, morningArchive(runs, ZoneId.of("UTC")).size)
    }

    @Test fun daylightSavingOverlapHasOneCard() {
        val at = Instant.parse("2026-11-01T05:30:00Z").toEpochMilli()
        assertEquals(1, morningArchive(listOf(run("a", at), run("b", at + 3_600_000)),
            ZoneId.of("America/New_York")).size)
    }

    @Test fun collectionRotatesAcrossWeekendsLeapDaysAndYearBoundaries() {
        val start = LocalDate.of(2027, 12, 23)
        val days = (0L..400L).map { MorningEdition(start.plusDays(it)) }
        days.zipWithNext().forEach { (today, next) ->
            assertNotEquals(today.motif, next.motif)
            assertNotEquals(today.message, next.message)
            assertEquals(today, MorningEdition(LocalDate.ofEpochDay(today.key)))
        }
        assertEquals(Motif.entries.toSet(), days.map { it.motif }.toSet())
        assertEquals((0..13).toSet(), days.map { it.message }.toSet())
    }
}
