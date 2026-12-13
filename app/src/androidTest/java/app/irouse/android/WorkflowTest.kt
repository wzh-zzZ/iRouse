package app.irouse.android

import android.content.ContextWrapper
import android.content.res.Configuration
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
    fun openingTheChallengeKeepsTheFirstPlaybackTimeAndSnoozeGetsItsOwnTime() {
        val last = LastAlarm(context)
        val due = System.currentTimeMillis()
        val event = AlarmEvent(Event.ALARM, "234", due)
        val run = WakeRun(id = "234:$due", alarmId = 234, dueAt = due, soundedAt = due + 10,
            seed = 1, options = AlarmOptions())
        last.received(event, due + 5)
        last.playing(run, due + 15)
        last.received(event, due + 20)
        last.received(AlarmEvent(Event.ACTIVE, run.id, run.soundedAt), due + 30)
        last.playing(run, due + 40)
        assertEquals(AlarmTiming(due, due + 5, due + 15), last.read())

        val snooze = due + 300_000
        last.received(AlarmEvent(Event.SNOOZE, run.id, snooze), snooze + 5)
        last.playing(run, snooze + 10)
        assertEquals(AlarmTiming(snooze, snooze + 5, 0), last.read())
        last.playing(run.copy(soundedAt = snooze + 10), snooze + 20)
        assertEquals(AlarmTiming(snooze, snooze + 5, snooze + 20), last.read())
    }

    @Test
    fun concurrentImportsReuseAudioAndBadFilesLeaveTheCopyAlone() = runBlocking {
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "tone-test").toFile()
        val isolated = object : ContextWrapper(context) {
            override fun getFilesDir() = directory
        }
        val personal = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        try {
            val importer = ToneImporter(isolated, personal.dao())
            val samples = listOf("first.wav", "renamed.wav").map { File(directory, it) }
            context.resources.openRawResource(R.raw.dawn).use { source ->
                samples.first().outputStream().use { source.copyTo(it) }
            }
            samples.first().copyTo(samples.last())
            val results = samples.map { async { importer.import(Uri.fromFile(it)) } }.awaitAll()
            val imported = (results.first() as ToneResult.Success).tone
            assertEquals(results.first(), results.last())
            assertEquals(listOf(imported), personal.dao().tones().first())
            val copy = File(directory, "tones").listFiles()!!.single()
            samples.first().writeText("broken")
            assertTrue(importer.import(Uri.fromFile(samples.first())) is ToneResult.Failed)
            assertTrue(samples.last().readBytes().contentEquals(copy.readBytes()))
            assertEquals(listOf(copy), File(directory, "tones").listFiles()!!.toList())
        } finally {
            personal.close()
            directory.deleteRecursively()
        }
        Unit
    }

    @Test
    fun storedWorkdayAlarmKeepsItsScheduleThroughRestoreAndEdits() = runBlocking {
        val clock = DeviceAlarm(context)
        val wake = Room.inMemoryDatabaseBuilder(context, WakeDatabase::class.java).build()
        val personal = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        val engine = WakeEngine(context, wake, personal::dao, clock, Alerts(context, clock))
        val id = 100_000_007L
        try {
            val time = ZonedDateTime.now().plusHours(3)
            val alarm = WakeAlarm(id = id, hour = time.hour, minute = time.minute, days = AlarmCalendar.CHINA_WORKDAYS)
            engine.dao.insert(alarm)
            engine.save(alarm, "Work")
            val saved = engine.dao.alarm(id)!!
            assertTrue(saved.enabled && saved.nextAt > System.currentTimeMillis())
            assertTrue(ChinaWorkdays.includes(java.time.LocalDate.ofEpochDay(saved.nextDay)))
            engine.skip(saved)
            val skipped = engine.dao.alarm(id)!!
            assertTrue(skipped.nextAt > saved.nextAt)
            engine.restore(false, zoneChanged = true)
            assertEquals(skipped, engine.dao.alarm(id))
            engine.save(skipped, "Office")
            engine.undoSkip(skipped)
            assertEquals(saved, engine.dao.alarm(id))
            engine.enable(saved, false)
            engine.enable(saved, true)
            assertEquals(saved, engine.dao.alarm(id))
            engine.delete(saved)
            assertNull(engine.dao.alarm(id))
        } finally {
            clock.cancel(Event.ALARM, id.toString())
            personal.close()
            wake.close()
        }
    }

    @Test
    fun skipAndUndoRejectStaleCommandsAndPreserveNewerEdits() = runBlocking {
        val clock = DeviceAlarm(context)
        val wake = Room.inMemoryDatabaseBuilder(context, WakeDatabase::class.java).build()
        val personal = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        val engine = WakeEngine(context, wake, personal::dao, clock, Alerts(context, clock))
        val id = 100_000_002L
        try {
            val now = ZonedDateTime.now()
            val time = now.plusHours(2)
            val template = WakeAlarm(id = id, hour = time.hour, minute = time.minute, days = AlarmCalendar.EVERY_DAY)
            val due = AlarmCalendar.next(template, now.toInstant().toEpochMilli(), now.zone)!!
            val alarm = template.copy(nextAt = due.at, nextDay = due.day)
            engine.dao.insert(alarm)
            engine.skip(alarm)
            val skipped = engine.dao.alarm(id)!!
            assertEquals(due.day, skipped.skippedDay)
            assertTrue(skipped.nextAt > due.at)
            engine.skip(alarm)
            engine.skip(skipped)
            assertEquals(skipped, engine.dao.alarm(id))
            engine.fire(AlarmEvent(Event.ALARM, id.toString(), due.at))
            engine.fire(AlarmEvent(Event.ALARM, id.toString(), skipped.nextAt))
            assertNull(engine.dao.ringing())

            val edited = skipped.copy(options = skipped.options.copy(tone = "orbit"))
            engine.save(edited, "Weekday")
            engine.undoSkip(skipped)
            engine.undoSkip(skipped)
            assertEquals(alarm.copy(options = edited.options), engine.dao.alarm(id))
            assertEquals("Weekday", engine.label(id))
            engine.delete(alarm)
            engine.undoSkip(skipped)
            engine.save(edited, "Outdated")
            assertNull(engine.dao.alarm(id))
            assertNull(personal.dao().label(id))
        } finally {
            clock.cancel(Event.ALARM, id.toString())
            personal.close()
            wake.close()
        }
    }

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
            engine.save(alarm, "Renamed after ringing")
            assertFalse(engine.dao.alarm(alarmId)!!.enabled)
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
            clock.cancel(Event.ALARM, alarmId.toString())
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
    fun rejectOversizeAndUnwritableImportsWithoutOrphanFiles() = runBlocking {
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "limit-test").toFile()
        val isolated = object : ContextWrapper(context) {
            override fun getFilesDir() = directory
        }
        val database = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        try {
            val importer = ToneImporter(isolated, database.dao())
            val sample = File(directory, "too-big.wav")
            RandomAccessFile(sample, "rw").use { it.setLength(MAX_TONE_BYTES + 1L) }
            val uri = Uri.fromFile(sample)
            assertEquals(ToneResult.Failed(ImportFailure.TOO_LARGE), importer.import(uri))
            val tones = File(directory, "tones")
            assertTrue(tones.listFiles()!!.isEmpty())
            assertTrue(tones.delete())
            tones.writeText("not a directory")
            assertEquals(ToneResult.Failed(ImportFailure.UNREADABLE), importer.import(uri))
            assertTrue(database.dao().tones().first().isEmpty())
        } finally {
            database.close()
            directory.deleteRecursively()
        }
        Unit
    }

    @Test
    fun taskListMutationsPreserveOrderAndRejectStaleEdits() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        val clock = DeviceAlarm(context)
        val focus = FocusEngine(context, database, clock, Alerts(context, clock))
        try {
            focus.putTask(null, " ")
            focus.putTask(null, "  早餐 ")
            focus.putTask(null, "Read")
            val (first, second) = focus.dao.openTasks()
            assertEquals("早餐", first.title)
            focus.moveTask(second, -1)
            focus.putTask(second, "书单")
            assertEquals(listOf("书单", "早餐"), focus.dao.openTasks().map { it.title })
            focus.checkTask(second)
            assertEquals(listOf(first.id), focus.dao.openTasks().map { it.id })
            focus.checkTask(focus.dao.task(second.id)!!)
            assertEquals(second.id, focus.dao.openTasks().first().id)
            focus.deleteTask(first)
            focus.putTask(first, "Revived")
            assertNull(focus.dao.task(first.id))
        } finally {
            database.close()
        }
    }

    @Test
    fun confirmingOnceRejectsStaleTimeoutAndKeepsOnePrint() = runBlocking {
        val clock = DeviceAlarm(context)
        val alerts = Alerts(context, clock)
        val wake = Room.inMemoryDatabaseBuilder(context, WakeDatabase::class.java).build()
        val personal = Room.inMemoryDatabaseBuilder(context, PersonalDatabase::class.java).build()
        val engine = WakeEngine(context, wake, personal::dao, clock, alerts)
        val due = System.currentTimeMillis() - 1_000L
        val alarmId = 100_000_003L
        val id = "$alarmId:$due"
        try {
            engine.dao.insert(WakeAlarm(id = alarmId, hour = 7, minute = 0, nextAt = due,
                options = AlarmOptions(challenge = ChallengeKind.ORDER, recheck = true)))
            engine.fire(AlarmEvent(Event.ALARM, alarmId.toString(), due))
            completeNumbers(engine, id)
            val waiting = engine.dao.run(id)!!
            engine.openCheck(id, waiting.actionAt)
            val deadline = engine.dao.run(id)!!.actionAt
            assertFalse(engine.confirm(id, deadline - 1))
            assertTrue(engine.confirm(id, deadline))
            assertFalse(engine.confirm(id, deadline))
            engine.fire(AlarmEvent(Event.CHECK_END, id, deadline))
            assertNull(engine.dao.ringing())
            val done = engine.dao.run(id)!!
            assertEquals(RingPhase.DONE, done.phase)
            assertEquals(waiting.completedAt, done.completedAt)
            assertEquals(1, morningArchive(listOf(waiting, done), ZonedDateTime.now().zone).size)
        } finally {
            clock.cancel(Event.ALARM, alarmId.toString())
            listOf(Event.CHECK, Event.CHECK_END).forEach { clock.cancel(it, id) }
            engine.dao.run(id)?.let(alerts::clearCheck)
            wake.close()
            personal.close()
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
            val notes = localized.resources.getStringArray(R.array.morning_messages)
            assertEquals(14, notes.toSet().size)
            assertTrue(notes.all { it.isNotBlank() })
            assertTrue(localized.getString(R.string.hello_morning, "weekday").contains("weekday"))
            assertTrue(localized.getString(R.string.send_plane).isNotBlank())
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
