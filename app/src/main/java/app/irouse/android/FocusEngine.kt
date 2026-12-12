package app.irouse.android

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal val Context.preferences by preferencesDataStore(name = "focus_preferences")

data class FocusPreset(val work: Int = 25, val rest: Int = 5) {
    fun normalized() = FocusPreset(work.coerceIn(1, 240), rest.coerceIn(1, 120))
}

class FocusEngine(
    private val context: Context,
    private val database: PersonalDatabase,
    private val clock: DeviceAlarm,
    private val alerts: Alerts,
) {
    val dao = database.dao()
    private val lock = Mutex()
    private val workKey = intPreferencesKey("work_minutes")
    private val restKey = intPreferencesKey("rest_minutes")
    val presets = context.preferences.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { FocusPreset(it[workKey] ?: 25, it[restKey] ?: 5).normalized() }
    private val bootCount by lazy {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    }

    suspend fun savePreset(work: Int, rest: Int) = lock.withLock {
        val preset = FocusPreset(work, rest).normalized()
        context.preferences.edit {
            it[workKey] = preset.work
            it[restKey] = preset.rest
        }
    }

    suspend fun startFirstTask() = start(chooseFirst = true)

    suspend fun start(taskId: Long? = null, chooseFirst: Boolean = false) = lock.withLock {
        val previous = dao.focus()
        if (previous != null && previous.phase != FocusPhase.READY) return@withLock
        val task = if (chooseFirst) dao.openTasks().firstOrNull() else taskId?.let { dao.task(it) }?.takeUnless { it.done }
        // Read after any pending selection write, even if the UI hasn't observed it yet.
        val preset = presets.first()
        val value = FocusSession(
            token = UUID.randomUUID().toString(),
            kind = FocusKind.WORK,
            phase = FocusPhase.READY,
            targetMs = preset.work * 60_000L,
            taskId = task?.id,
            taskTitle = task?.title.orEmpty(),
            workMinutes = preset.work,
            restMinutes = preset.rest,
            rounds = previous?.rounds ?: 0,
        )
        begin(value)
    }

    suspend fun chooseBreak(token: String, skip: Boolean) = lock.withLock {
        val value = dao.focus() ?: return@withLock
        if (value.token != token || value.phase != FocusPhase.READY || value.kind != FocusKind.REST) return@withLock
        if (skip) {
            finish(value, complete = false)
            alerts.clearFocusNotice()
        } else begin(value)
    }

    suspend fun toggle(token: String, stamp: Long) = lock.withLock {
        val value = dao.focus() ?: return@withLock
        if (value.token != token || value.segmentWallAt != stamp) return@withLock
        when (value.phase) {
            FocusPhase.RUNNING -> pause(value)
            FocusPhase.PAUSED -> begin(value)
            FocusPhase.READY -> Unit
        }
    }

    suspend fun pauseForAlarm() = lock.withLock {
        val value = dao.focus() ?: return@withLock
        if (value.phase == FocusPhase.RUNNING) pause(value)
    }

    suspend fun endEarly(token: String) = lock.withLock {
        val value = dao.focus() ?: return@withLock
        if (value.token != token || value.phase == FocusPhase.READY) return@withLock
        val done = accumulate(value)
        finish(done, done.elapsedMs >= done.targetMs)
    }

    suspend fun finishIfDue(token: String, stamp: Long) = lock.withLock {
        val value = dao.focus() ?: return@withLock
        if (value.token != token || value.segmentWallAt != stamp || value.phase != FocusPhase.RUNNING) return@withLock
        val remaining = remaining(value)
        if (remaining > 0) schedule(value) else finish(accumulate(value), true)
    }

    suspend fun restore() = lock.withLock {
        val value = dao.focus() ?: return@withLock
        if (value.phase == FocusPhase.RUNNING && remaining(value) <= 0) {
            finish(accumulate(value), true)
        } else if (value.phase == FocusPhase.RUNNING && value.bootCount != bootCount) {
            begin(accumulate(value))
        } else {
            schedule(value)
        }
    }

    suspend fun putTask(task: FocusTask?, name: String) = lock.withLock {
        val clean = name.trim().take(100)
        if (clean.isEmpty()) return@withLock
        if (task == null) dao.addTask(FocusTask(title = clean, rank = dao.lastRank() + 1))
        else database.withTransaction {
            val saved = dao.task(task.id) ?: return@withTransaction
            dao.updateTask(saved.copy(title = clean))
            // The current round follows renames. Already recorded rounds retain their original titles.
            dao.focus()?.takeIf { it.taskId == task.id }?.let { dao.putFocus(it.copy(taskTitle = clean)) }
        }
    }

    suspend fun checkTask(task: FocusTask) = lock.withLock {
        dao.task(task.id)?.let { dao.updateTask(it.copy(done = !task.done)) }
    }

    suspend fun moveTask(task: FocusTask, offset: Int) = lock.withLock {
        val tasks = dao.openTasks()
        val index = tasks.indexOfFirst { it.id == task.id }
        if (index < 0) return@withLock
        val other = tasks.getOrNull(index + offset) ?: return@withLock
        val current = tasks[index]
        database.withTransaction {
            dao.updateTask(other.copy(rank = current.rank))
            dao.updateTask(current.copy(rank = other.rank))
        }
    }

    suspend fun deleteTask(task: FocusTask) = lock.withLock { dao.deleteTask(task) }

    fun remaining(value: FocusSession): Long = (value.targetMs - value.elapsedMs - segmentDuration(value)).coerceAtLeast(0)

    private fun segmentDuration(value: FocusSession): Long {
        if (value.phase != FocusPhase.RUNNING) return 0
        val duration = if (value.bootCount == bootCount) {
            SystemClock.elapsedRealtime() - value.segmentElapsedAt
        } else {
            System.currentTimeMillis() - value.segmentWallAt
        }
        return duration.coerceIn(0, (value.targetMs - value.elapsedMs).coerceAtLeast(0))
    }

    private fun accumulate(value: FocusSession): FocusSession {
        val delta = segmentDuration(value)
        if (delta <= 0) return value
        return value.copy(
            elapsedMs = value.elapsedMs + delta,
            slices = value.slices + "${value.segmentWallAt},$delta\n",
        )
    }

    private suspend fun begin(value: FocusSession) {
        val running = value.copy(
            phase = FocusPhase.RUNNING,
            segmentWallAt = System.currentTimeMillis(),
            segmentElapsedAt = SystemClock.elapsedRealtime(),
            bootCount = bootCount,
        )
        dao.putFocus(running)
        alerts.clearFocusNotice()
        schedule(running)
    }

    private suspend fun pause(value: FocusSession) {
        val saved = accumulate(value)
        if (saved.elapsedMs >= saved.targetMs) {
            finish(saved, true)
            return
        }
        val paused = saved.copy(phase = FocusPhase.PAUSED, segmentWallAt = System.currentTimeMillis())
        dao.putFocus(paused)
        schedule(paused)
    }

    private suspend fun finish(value: FocusSession, complete: Boolean) {
        val next = value.afterSession(complete)
        database.withTransaction {
            if (value.kind == FocusKind.WORK && (value.elapsedMs > 0 || complete)) {
                val end = FocusSlice.parse(value.slices).lastOrNull()?.let { it.at + it.duration } ?: System.currentTimeMillis()
                dao.addFocusLog(FocusLog(value.token, value.taskTitle, value.slices, complete, end))
            }
            dao.putFocus(next)
        }
        clock.cancel(Event.FOCUS_END, value.token)
        if (complete) alerts.focusEnded(value.kind) else alerts.focus(next, next.targetMs)
    }

    private fun schedule(value: FocusSession) {
        val remaining = remaining(value)
        if (value.phase == FocusPhase.RUNNING) {
            clock.focus(AlarmEvent(Event.FOCUS_END, value.token, value.segmentWallAt), remaining)
        } else {
            clock.cancel(Event.FOCUS_END, value.token)
        }
        alerts.focus(value, remaining)
    }
}

internal fun FocusSession.afterSession(complete: Boolean): FocusSession {
    val offerBreak = kind == FocusKind.WORK && complete
    val completedRounds = if (offerBreak) rounds + 1 else rounds
    val minutes = when {
        !offerBreak -> workMinutes
        completedRounds % 4 == 0 -> 15
        else -> restMinutes
    }
    return copy(
        token = UUID.randomUUID().toString(),
        kind = if (offerBreak) FocusKind.REST else FocusKind.WORK,
        phase = FocusPhase.READY, targetMs = minutes * 60_000L, elapsedMs = 0,
        segmentWallAt = 0, segmentElapsedAt = 0, slices = "", rounds = completedRounds,
    )
}

internal data class HistoryPeriod(val today: LocalDate, val zone: ZoneId, val week: Boolean) {
    val days = ((if (week) 6L else 0L) downTo 0L).map(today::minusDays)
    private val boundaries = (days + today.plusDays(1)).map { it.atStartOfDay(zone).toInstant().toEpochMilli() }
    val start = boundaries.first()
    val end = boundaries.last()

    fun summarize(logs: List<FocusLog>): FocusSummary {
        val daily = MutableList(days.size) { 0L }
        val tasks = mutableMapOf<String, Long>()
        var rounds = 0
        for (log in logs) {
            if (log.completed && log.endedAt in start until end) rounds++
            var duration = 0L
            for (slice in FocusSlice.parse(log.slices)) {
                // Local midnights can be 23 or 25 hours apart. Count only time spent working.
                for (index in days.indices) {
                    val amount = slice.inRange(boundaries[index], boundaries[index + 1])
                    daily[index] += amount
                    duration += amount
                }
            }
            if (duration > 0) tasks[log.taskTitle] = tasks.getOrDefault(log.taskTitle, 0L) + duration
        }
        return FocusSummary(daily, rounds, tasks.toList().sortedByDescending { it.second })
    }
}

internal data class FocusSummary(val daily: List<Long>, val rounds: Int, val tasks: List<Pair<String, Long>>) {
    val totalMs = daily.sum()
}
