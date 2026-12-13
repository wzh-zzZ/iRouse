package app.irouse.android

import android.content.Context
import android.os.PowerManager
import android.util.Log
import androidx.core.content.edit

/** Main thread only. AlarmManager stops keeping the CPU awake when onReceive returns.
 * MediaPlayer takes over only after start(). Cover the handoff, including cold Room opens.
 */
internal class AlarmStartup(context: Context) {
    private val cpu = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "iRouse:alarm-start")
        .apply { setReferenceCounted(false) }
    private var generation = 0L

    fun hold(): Long {
        try {
            cpu.acquire(30_000L)
        } catch (denied: SecurityException) {
            Log.w("iRouse", "CPU wake lock unavailable", denied)
        }
        return ++generation
    }

    fun release(ticket: Long) {
        if (ticket == generation && cpu.isHeld) cpu.release()
    }
}

internal data class AlarmTiming(val due: Long, val received: Long, val playback: Long)

/** One local record. Reopening the challenge or recovering a service must preserve the first start. */
internal class LastAlarm(context: Context) {
    private val data = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("last_alarm", Context.MODE_PRIVATE)

    fun received(event: AlarmEvent, now: Long) {
        if (event.kind == Event.ACTIVE || event.stamp <= 0 || event.stamp > now) return
        val runId = if (event.kind == Event.ALARM) "${event.id}:${event.stamp}" else event.id
        if (data.getString("run", null) == runId && data.getLong("due", 0) == event.stamp) return
        data.edit {
            clear()
            putString("run", runId)
            putLong("due", event.stamp)
            putLong("received", now)
        }
        Log.i("iRouse", "Alarm delivered after ${now - event.stamp} ms")
    }

    fun playing(run: WakeRun, now: Long) {
        if (data.getString("run", null) != run.id || data.contains("playback")) return
        if (run.soundedAt < data.getLong("due", 0)) return
        data.edit { putLong("playback", now) }
    }

    fun read(): AlarmTiming? {
        val due = data.getLong("due", 0)
        if (due == 0L) return null
        return AlarmTiming(due, data.getLong("received", 0), data.getLong("playback", 0))
    }
}
