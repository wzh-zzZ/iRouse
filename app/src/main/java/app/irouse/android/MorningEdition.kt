package app.irouse.android

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal enum class Motif { BALLOONS, SAILS, KITE, LIGHTHOUSE, WHALE, RAINBOW, CRANES }

/** A local calendar day has a single print even if several alarms or a recheck ring. */
internal data class MorningEdition(val day: LocalDate) {
    val key = day.toEpochDay()
    // Shift by a day every week so next Sunday has a different view.
    val motif = Motif.entries[Math.floorMod(key + Math.floorDiv(key, 7L) + 1L, 7)]
    val message = Math.floorMod(key, 14)
}

internal fun morningArchive(runs: List<WakeRun>, zone: ZoneId): List<MorningEdition> =
    runs.asSequence().filter { it.completedAt > 0L }
        .map { Instant.ofEpochMilli(it.completedAt).atZone(zone).toLocalDate() }
        .distinct().sortedDescending().map(::MorningEdition).toList()
