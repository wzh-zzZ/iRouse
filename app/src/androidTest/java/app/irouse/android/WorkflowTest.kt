package app.irouse.android

import android.content.res.Configuration
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkflowTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun queueSnoozeAndWakeCheckTransitions() = runBlocking {
        val clock = DeviceAlarm(context)
        val alerts = Alerts(context, clock)
        val due = System.currentTimeMillis() - 1_000L
        val alarmId = 100_000_000L
        val otherId = alarmId + 1L
        val id = "$alarmId:$due"
        val other = "$otherId:${due + 1}"
        val wake = Room.inMemoryDatabaseBuilder(context, WakeDatabase::class.java).build()
        val personal = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        val engine = WakeEngine(context, wake, personal::dao, clock, alerts)
        try {
            val alarm = WakeAlarm(id = alarmId, hour = 7, minute = 0, nextAt = due,
                options = AlarmOptions(challenge = ChallengeKind.ORDER, snooze = true, recheck = true))
            engine.dao.insert(alarm)
            engine.dao.insert(alarm.copy(id = otherId, nextAt = due + 1, options = AlarmOptions(challenge = ChallengeKind.ORDER)))

            val first = AlarmEvent(Event.ALARM, alarmId.toString(), due)
            engine.fire(first)
            engine.fire(first)
            engine.fire(AlarmEvent(Event.ALARM, otherId.toString(), due + 1))
            assertEquals(id, engine.dao.ringing()?.id)
            assertEquals(other, engine.dao.queued()?.id)
            assertTrue(engine.snooze(id))
            val delayed = engine.dao.run(id)!!
            assertEquals(1, delayed.snoozes)
            assertTrue(delayed.actionAt - System.currentTimeMillis() in 299_500L..300_000L)
            assertEquals(other, engine.dao.ringing()?.id)
            assertFalse(engine.snooze(id))
            completeNumbers(engine, other)
            engine.fire(AlarmEvent(Event.SNOOZE, id, delayed.actionAt))
            assertEquals(id, engine.dao.ringing()?.id)
            assertFalse(engine.snooze(id))
            completeNumbers(engine, id)
            val waiting = engine.dao.run(id)!!
            assertEquals(RingPhase.CHECK_WAIT, waiting.phase)
            assertTrue(waiting.actionAt - System.currentTimeMillis() in 179_500L..180_000L)
            engine.openCheck(id, waiting.actionAt)
            val open = engine.dao.run(id)!!
            assertEquals(RingPhase.CHECK_OPEN, open.phase)
            assertTrue(open.actionAt - System.currentTimeMillis() in 59_500L..60_000L)
            engine.fire(AlarmEvent(Event.CHECK_END, id, open.actionAt))
            assertTrue(engine.dao.ringing()!!.verification)
            completeNumbers(engine, id)
            assertNull(engine.dao.ringing())
            assertEquals(RingPhase.DONE, engine.dao.run(id)?.phase)
            assertTrue((engine.dao.run(id)?.completedAt ?: 0) > 0)
        } finally {
            listOf(Event.SNOOZE, Event.CHECK, Event.CHECK_END).forEach { clock.cancel(it, id) }
            engine.dao.run(id)?.let(alerts::clearCheck)
            personal.close()
            wake.close()
        }
    }

    @Test
    fun wakeShortcutUsesSavedPresetAndFirstIncompleteTask() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        val clock = DeviceAlarm(context)
        val focus = FocusEngine(context, database, clock, Alerts(context, clock))
        val previous = focus.presets.first()
        try {
            focus.dao.addTask(FocusTask(title = "Finished", rank = 1, done = true))
            val wanted = focus.dao.addTask(FocusTask(title = "First open task", rank = 2))
            focus.dao.addTask(FocusTask(title = "Later task", rank = 3))
            focus.savePreset(17, 3)
            focus.startFirstTask()
            val running = focus.dao.focus()!!
            assertEquals(wanted, running.taskId)
            assertEquals(17 * 60_000L, running.targetMs)
            assertEquals(3, running.restMinutes)
        } finally {
            focus.dao.focus()?.let { focus.endEarly(it.token) }
            focus.savePreset(previous.work, previous.rest)
            database.close()
        }
    }

    @Test
    fun allLocalesContainFormattedStrings() {
        val cases = mapOf(
            "en" to "Alarms", "zh-CN" to "闹钟", "zh-TW" to "鬧鐘", "ja" to "アラーム",
            "ko" to "알람", "fr" to "Alarmes", "de" to "Wecker", "es" to "Alarmas",
        )
        cases.forEach { (tag, title) ->
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val localized = context.createConfigurationContext(config)
            assertEquals("iRouse", localized.getString(R.string.app_name))
            assertEquals(title, localized.getString(R.string.nav_alarms))
            assertTrue(localized.getString(R.string.progress, 2, 3).contains("2"))
            assertTrue(localized.getString(R.string.duration_decimal_min, "1.5").contains("1.5"))
        }
    }

    private suspend fun completeNumbers(engine: WakeEngine, id: String) {
        (1..6).forEach { number ->
            val progress = engine.dao.run(id)!!.progress
            assertEquals(number == 6, engine.answer(id, progress, number))
        }
    }
}
