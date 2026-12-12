package app.irouse.android

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

enum class ChallengeKind { MATH, ORDER, MEMORY, RANDOM }
enum class Difficulty { EASY, STANDARD, HARD }
enum class RingPhase { QUEUED, RINGING, SNOOZED, CHECK_WAIT, CHECK_OPEN, DONE }

data class AlarmOptions(
    val tone: String = "dawn",
    val gradual: Boolean = true,
    val vibrate: Boolean = true,
    val challenge: ChallengeKind = ChallengeKind.MATH,
    val difficulty: Difficulty = Difficulty.STANDARD,
    val snooze: Boolean = false,
    val recheck: Boolean = false,
)

@Entity
data class WakeAlarm(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val days: Int = 0,
    val enabled: Boolean = true,
    val oneDay: Long = Long.MIN_VALUE,
    val nextAt: Long = 0,
    val nextDay: Long = Long.MIN_VALUE,
    val skippedDay: Long = Long.MIN_VALUE,
    val lastDay: Long = Long.MIN_VALUE,
    @Embedded(prefix = "option_") val options: AlarmOptions = AlarmOptions(),
)

@Entity
data class AlarmLabel(@PrimaryKey val id: Long, val text: String)

@Entity
data class ImportedTone(@PrimaryKey val key: String, val name: String)

@Entity
data class WakeRun(
    @PrimaryKey val id: String,
    val alarmId: Long,
    val dueAt: Long,
    val phase: RingPhase = RingPhase.QUEUED,
    val actionAt: Long = 0,
    val startedAt: Long = 0,
    val completedAt: Long = 0,
    val challengeMillis: Long = 0,
    val soundedAt: Long = 0,
    val soundingMillis: Long = 0,
    val snoozes: Int = 0,
    val verification: Boolean = false,
    val seed: Long,
    @Embedded(prefix = "option_") val options: AlarmOptions,
    @Embedded(prefix = "challenge_") val progress: ChallengeProgress = ChallengeProgress(),
)

data class ChallengeProgress(
    val step: Int = 0,
    val offset: Int = 0,
    val showing: Boolean = true,
    val mistakes: Int = 0,
)

data class Problem(val expression: String, val answer: Int)

class Challenge(val options: AlarmOptions, seed: Long) {
    val kind = when (options.challenge) {
        ChallengeKind.RANDOM -> listOf(ChallengeKind.MATH, ChallengeKind.ORDER, ChallengeKind.MEMORY)
            .random(Random(seed xor 0x5024))
        else -> options.challenge
    }
    val size = if (kind == ChallengeKind.ORDER) 6 else 3
    val order = (1..6).shuffled(Random(seed xor 0x9315))
    private val random = Random(seed)
    private val problems = List(3) {
        when (options.difficulty) {
            Difficulty.EASY -> {
                val a = random.nextInt(4, 19)
                val b = random.nextInt(1, a)
                if (random.nextBoolean()) Problem("$a + $b", a + b) else Problem("$a − $b", a - b)
            }
            Difficulty.STANDARD -> {
                val a = random.nextInt(2, 10)
                val b = random.nextInt(2, 10)
                if (random.nextBoolean()) Problem("$a × $b", a * b) else Problem("${a * 3} + $b", a * 3 + b)
            }
            Difficulty.HARD -> {
                val a = random.nextInt(4, 12)
                val b = random.nextInt(3, 10)
                val c = random.nextInt(2, 13)
                Problem("($a × $b) + $c", a * b + c)
            }
        }
    }
    private val sequences = List(3) { index -> List(index + 3) { random.nextInt(1, 7) } }

    fun problem(step: Int) = problems[step.coerceIn(0, 2)]
    fun sequence(step: Int) = sequences[step.coerceIn(0, 2)]

    fun hideSequence(progress: ChallengeProgress): ChallengeProgress =
        if (kind == ChallengeKind.MEMORY && progress.step < size) progress.copy(showing = false) else progress

    fun respond(progress: ChallengeProgress, answer: Int): ChallengeProgress {
        if (progress.step >= size) return progress
        val wrong = progress.copy(mistakes = progress.mistakes + 1)
        return when (kind) {
            ChallengeKind.MATH -> if (answer == problem(progress.step).answer) {
                progress.copy(step = progress.step + 1, mistakes = 0)
            } else wrong
            ChallengeKind.ORDER -> if (answer == progress.step + 1) {
                progress.copy(step = progress.step + 1, mistakes = 0)
            } else wrong
            ChallengeKind.MEMORY -> {
                if (progress.showing) return progress
                val digits = sequence(progress.step)
                when {
                    answer != digits[progress.offset] -> wrong.copy(offset = 0, showing = true)
                    progress.offset + 1 == digits.size -> progress.copy(step = progress.step + 1, offset = 0, showing = true, mistakes = 0)
                    else -> progress.copy(offset = progress.offset + 1, mistakes = 0)
                }
            }
            ChallengeKind.RANDOM -> error("Resolved when the challenge starts")
        }
    }
}

data class Occurrence(val at: Long, val day: Long)

object AlarmCalendar {
    const val EVERY_DAY = 127
    // Values 1..127 are weekday masks. This separate mode never changes a saved mask.
    const val CHINA_WORKDAYS = 1 shl 7
    fun mask(day: DayOfWeek): Int = 1 shl (day.value - 1)
    private fun time(alarm: WakeAlarm) = LocalTime.of(alarm.hour, alarm.minute)
    private fun occurrence(alarm: WakeAlarm, date: LocalDate, zone: ZoneId) =
        Occurrence(date.atTime(time(alarm)).atZone(zone).toInstant().toEpochMilli(), date.toEpochDay())

    fun oneTimeDay(alarm: WakeAlarm, now: Long, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return if (occurrence(alarm, today, zone).at > now) today.toEpochDay() else today.plusDays(1).toEpochDay()
    }

    fun hasPendingSkip(alarm: WakeAlarm, now: Long, zone: ZoneId): Boolean =
        alarm.enabled && alarm.days != 0 && alarm.skippedDay != Long.MIN_VALUE &&
            occurrence(alarm, LocalDate.ofEpochDay(alarm.skippedDay), zone).at > now

    fun next(alarm: WakeAlarm, now: Long, zone: ZoneId): Occurrence? {
        if (!alarm.enabled) return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        if (alarm.days == 0) {
            val day = if (alarm.oneDay == Long.MIN_VALUE) oneTimeDay(alarm, now, zone) else alarm.oneDay
            return occurrence(alarm, LocalDate.ofEpochDay(day), zone).takeIf { it.at > now }
        }
        // A clock rollback can put both the last and skipped dates ahead of us.
        // Even a weekly alarm must always reach a third candidate.
        return (0L..21L).asSequence().map { today.plusDays(it) }
            .filter { day ->
                if (alarm.days == CHINA_WORKDAYS) ChinaWorkdays.includes(day)
                else alarm.days and mask(day.dayOfWeek) != 0
            }
            .filter { it.toEpochDay() != alarm.skippedDay && it.toEpochDay() != alarm.lastDay }
            .map { occurrence(alarm, it, zone) }
            .firstOrNull { it.at > now }
    }
}

@Entity
data class FocusTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val rank: Long,
    val done: Boolean = false,
)

enum class FocusKind { WORK, REST }
enum class FocusPhase { READY, RUNNING, PAUSED }

@Entity
data class FocusSession(
    @PrimaryKey val row: Int = 0,
    val token: String,
    val kind: FocusKind,
    val phase: FocusPhase,
    val targetMs: Long,
    val elapsedMs: Long = 0,
    val segmentWallAt: Long = 0,
    val segmentElapsedAt: Long = 0,
    val bootCount: Int = 0,
    val slices: String = "",
    val taskId: Long? = null,
    val taskTitle: String = "",
    val workMinutes: Int,
    val restMinutes: Int,
    val rounds: Int = 0,
)

@Entity
data class FocusLog(
    @PrimaryKey val token: String,
    val taskTitle: String,
    val slices: String,
    val completed: Boolean,
    val endedAt: Long,
)

data class FocusSlice(val at: Long, val duration: Long) {
    fun inRange(start: Long, end: Long): Long =
        (minOf(at + duration, end) - maxOf(at, start)).coerceAtLeast(0)

    companion object {
        fun parse(value: String): List<FocusSlice> = value.lineSequence().mapNotNull { line ->
            val fields = line.split(',')
            val at = fields.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val duration = fields.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            FocusSlice(at, duration)
        }.toList()
    }
}
