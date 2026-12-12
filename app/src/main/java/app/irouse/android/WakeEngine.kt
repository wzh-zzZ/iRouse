package app.irouse.android

import android.content.Context
import androidx.room.withTransaction
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class WakeEngine(
    private val context: Context,
    private val database: WakeDatabase,
    private val personal: () -> PersonalDao,
    private val clock: DeviceAlarm,
    private val alerts: Alerts,
) {
    val dao = database.dao()
    private val lock = Mutex()

    // Rotation may cancel a screen's coroutine. Once a change starts, finish both
    // the Room write and its matching AlarmManager operation before releasing the lock.
    private suspend fun <T> change(block: suspend () -> T): T = lock.withLock {
        withContext(NonCancellable) { block() }
    }

    suspend fun label(id: Long): String = if (context.userUnlocked) personal().label(id).orEmpty() else ""

    suspend fun save(input: WakeAlarm, title: String): Long = change {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val existing = if (input.id == 0L) null else dao.alarm(input.id) ?: return@change 0L
        val sameTime = existing?.takeIf {
            input.hour == it.hour && input.minute == it.minute && input.days == it.days
        }
        // Editing an option at the scheduled minute must neither skip a pending
        // delivery nor re-enable a one-time alarm which has already rung.
        val alarm = if (sameTime != null && sameTime.recentlyDue(now)) {
            sameTime.copy(options = input.options)
        } else input.copy(
            enabled = existing?.enabled ?: input.enabled,
            oneDay = if (input.days == 0) {
                sameTime?.oneDay ?: AlarmCalendar.oneTimeDay(input, now, zone)
            } else Long.MIN_VALUE,
            skippedDay = sameTime?.skippedDay ?: Long.MIN_VALUE,
            lastDay = sameTime?.lastDay ?: Long.MIN_VALUE,
        ).withNext(now, zone)
        val id = if (alarm.id == 0L) dao.insert(alarm) else alarm.id
        if (alarm.id != 0L) dao.update(alarm)
        schedule(alarm.copy(id = id))
        if (context.userUnlocked) personal().putLabel(AlarmLabel(id, title.trim()))
        id
    }

    suspend fun enable(alarm: WakeAlarm, enabled: Boolean) = change {
        val current = dao.alarm(alarm.id) ?: return@change
        if (current.enabled == enabled) return@change
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val next = current.copy(
            enabled = enabled,
            oneDay = if (current.days == 0 && enabled) AlarmCalendar.oneTimeDay(current, now, zone) else current.oneDay,
            skippedDay = Long.MIN_VALUE,
            lastDay = Long.MIN_VALUE,
        ).withNext(now, zone)
        dao.update(next)
        schedule(next)
    }

    suspend fun skip(alarm: WakeAlarm) = changeSkip(alarm, skip = true)

    suspend fun undoSkip(alarm: WakeAlarm) = changeSkip(alarm, skip = false)

    private suspend fun changeSkip(alarm: WakeAlarm, skip: Boolean) = change {
        val current = dao.alarm(alarm.id) ?: return@change
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        if (!current.enabled || current.days == 0 || current.nextAt <= now ||
            current.nextAt != alarm.nextAt || current.skippedDay != alarm.skippedDay ||
            AlarmCalendar.hasPendingSkip(current, now, zone) == skip) return@change
        val next = current.copy(skippedDay = if (skip) current.nextDay else Long.MIN_VALUE)
            .withNext(now, zone)
        dao.update(next)
        schedule(next)
    }

    suspend fun delete(alarm: WakeAlarm) = change {
        dao.delete(alarm)
        clock.cancel(Event.ALARM, alarm.id.toString())
        if (context.userUnlocked) personal().removeLabel(alarm.id)
    }

    suspend fun restore(restartActive: Boolean, zoneChanged: Boolean = false) = lock.withLock {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        dao.alarms().forEach { alarm ->
            if (!zoneChanged && alarm.recentlyDue(now)) {
                clock.clock(AlarmEvent(Event.ALARM, alarm.id.toString(), alarm.nextAt), now + 500)
            } else {
                val next = alarm.withNext(now, zone)
                if (alarm != next) dao.update(next)
                schedule(next)
            }
        }
        dao.delayed().forEach { run ->
            schedule(run, now)
            if (run.phase == RingPhase.CHECK_OPEN && run.actionAt > now) alerts.check(run)
        }
        if (restartActive) {
            (dao.ringing() ?: dao.queued())?.let { run ->
                clock.clock(AlarmEvent(Event.ACTIVE, run.id, run.soundedAt), now + 600)
            }
        }
    }

    suspend fun fire(event: AlarmEvent) = change {
        val now = System.currentTimeMillis()
        var nextAlarm: WakeAlarm? = null
        var expiredCheck: WakeRun? = null
        database.withTransaction {
            when (event.kind) {
                Event.ALARM -> {
                    val alarm = event.id.toLongOrNull()?.let { dao.alarm(it) }
                    if (alarm == null || !alarm.enabled || alarm.nextAt != event.stamp) return@withTransaction
                    if (event.stamp > now) {
                        // A pending broadcast can outlive a reschedule or clock rollback.
                        nextAlarm = alarm
                        return@withTransaction
                    }
                    nextAlarm = alarm.copy(
                        enabled = alarm.days != 0,
                        lastDay = alarm.nextDay,
                    ).withNext(now, ZoneId.systemDefault()).also { dao.update(it) }
                    dao.insertRun(WakeRun(
                        id = "${alarm.id}:${event.stamp}",
                        alarmId = alarm.id,
                        dueAt = event.stamp,
                        seed = Random.nextLong(),
                        options = alarm.options,
                    ))
                }
                Event.SNOOZE, Event.CHECK_END -> {
                    val run = dao.run(event.id) ?: return@withTransaction
                    val waiting = if (event.kind == Event.SNOOZE) RingPhase.SNOOZED else RingPhase.CHECK_OPEN
                    if (run.phase != waiting || run.actionAt != event.stamp) return@withTransaction
                    if (waiting == RingPhase.CHECK_OPEN) {
                        expiredCheck = run
                        dao.updateRun(run.copy(
                            phase = RingPhase.QUEUED, verification = true, actionAt = 0,
                            seed = Random.nextLong(), progress = ChallengeProgress(),
                        ))
                    } else {
                        dao.updateRun(run.copy(phase = RingPhase.QUEUED, actionAt = 0))
                    }
                }
                Event.ACTIVE -> Unit
                else -> return@withTransaction
            }
            promote(now)
        }
        nextAlarm?.let(::schedule)
        expiredCheck?.let(alerts::clearCheck)
    }

    suspend fun answer(id: String, displayed: ChallengeProgress, answer: Int?): Boolean = change {
        val now = System.currentTimeMillis()
        var newCheck: WakeRun? = null
        val completed = database.withTransaction {
            val run = dao.run(id) ?: return@withTransaction false
            if (run.phase != RingPhase.RINGING || run.progress != displayed) return@withTransaction false
            val challenge = Challenge(run.options, run.seed)
            val changed = if (answer == null) challenge.hideSequence(run.progress) else challenge.respond(run.progress, answer)
            if (changed.step < challenge.size) {
                dao.updateRun(run.copy(progress = changed))
                false
            } else {
                val recheck = !run.verification && run.options.recheck
                val latest = run.copy(
                    phase = if (recheck) RingPhase.CHECK_WAIT else RingPhase.DONE,
                    actionAt = if (recheck) now + 180_000L else 0,
                    completedAt = if (run.verification) run.completedAt else now,
                    challengeMillis = if (run.verification) run.challengeMillis
                        else run.soundingMillis + (now - run.soundedAt).coerceAtLeast(0),
                    progress = changed,
                )
                dao.updateRun(latest)
                if (recheck) newCheck = latest
                promote(now)
                true
            }
        }
        newCheck?.let { schedule(it, now) }
        completed
    }

    suspend fun snooze(id: String): Boolean = change {
        val now = System.currentTimeMillis()
        val run = dao.run(id) ?: return@change false
        if (run.phase != RingPhase.RINGING || !run.options.snooze || run.snoozes != 0 || run.verification) {
            return@change false
        }
        val next = run.copy(
            phase = RingPhase.SNOOZED,
            actionAt = now + 300_000L,
            snoozes = 1,
            soundingMillis = run.soundingMillis + (now - run.soundedAt).coerceAtLeast(0),
        )
        if (!schedule(next, now)) return@change false
        database.withTransaction {
            dao.updateRun(next)
            promote(now)
        }
        true
    }

    suspend fun openCheck(id: String, stamp: Long) = change {
        val run = dao.run(id) ?: return@change
        if (run.phase != RingPhase.CHECK_WAIT || run.actionAt != stamp) return@change
        val now = System.currentTimeMillis()
        val next = run.copy(phase = RingPhase.CHECK_OPEN, actionAt = now + 60_000L)
        dao.updateRun(next)
        schedule(next, now)
        alerts.check(next)
    }

    suspend fun confirm(id: String, stamp: Long): Boolean = change {
        val run = dao.run(id) ?: return@change false
        if (run.phase != RingPhase.CHECK_OPEN || run.actionAt != stamp || stamp <= System.currentTimeMillis()) return@change false
        dao.updateRun(run.copy(phase = RingPhase.DONE))
        clock.cancel(Event.CHECK_END, id)
        alerts.clearCheck(run)
        true
    }

    private suspend fun promote(now: Long) {
        if (dao.ringing() != null) return
        val next = dao.queued() ?: return
        dao.updateRun(next.copy(
            phase = RingPhase.RINGING,
            startedAt = next.startedAt.takeIf { it > 0 } ?: now,
            soundedAt = now,
        ))
    }

    private fun WakeAlarm.withNext(now: Long, zone: ZoneId): WakeAlarm {
        val due = AlarmCalendar.next(this, now, zone)
        return copy(enabled = enabled && due != null, nextAt = due?.at ?: 0, nextDay = due?.day ?: Long.MIN_VALUE)
    }

    private fun WakeAlarm.recentlyDue(now: Long) = enabled && nextAt > 0 && now - nextAt in 0..300_000L

    private fun schedule(alarm: WakeAlarm) {
        if (alarm.enabled && alarm.nextAt > 0) {
            clock.clock(AlarmEvent(Event.ALARM, alarm.id.toString(), alarm.nextAt), alarm.nextAt)
        } else clock.cancel(Event.ALARM, alarm.id.toString())
    }

    private fun schedule(run: WakeRun, now: Long): Boolean {
        val kind = when (run.phase) {
            RingPhase.SNOOZED -> Event.SNOOZE
            RingPhase.CHECK_WAIT -> Event.CHECK
            RingPhase.CHECK_OPEN -> Event.CHECK_END
            else -> return false
        }
        return clock.clock(AlarmEvent(kind, run.id, run.actionAt), maxOf(now + 150, run.actionAt))
    }
}
