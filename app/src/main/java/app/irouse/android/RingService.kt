package app.irouse.android

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

// A rejected launch must leave a way back into the challenge. Retry once through
// the system clock. ACTIVE never creates a new run, including after dismissal.
internal suspend fun RouseGraph.recoverBlockedAlarm(event: AlarmEvent) {
    wake.fire(event)
    val run = wake.dao.ringing() ?: return
    if (event.kind != Event.ACTIVE) {
        clock.clock(AlarmEvent(Event.ACTIVE, run.id, run.soundedAt), System.currentTimeMillis() + 15_000)
    }
    notifications.postUnavailableService(run)
}

private inline fun tryForeground(start: () -> Unit): Boolean {
    try {
        start()
        return true
    } catch (failure: RuntimeException) {
        if (failure !is IllegalStateException && failure !is SecurityException) throw failure
        Log.w("iRouse", "Alarm service restricted", failure)
        return false
    }
}

class RingService : Service() {
    private val scope = MainScope()
    private val graph by lazy { (application as RouseApp).graph }
    private val player by lazy { TonePlayer(this, scope) }
    private val vibrator by lazy {
        if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
        else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
    }
    private var startupTicket = 0L
    private var preparingAudio = false
    private var started = false
    private var commands = 0
    private var latestStartId = 0
    private var observer: Job? = null
    private var audioId: Pair<String, Long>? = null

    private fun showForeground(id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(id, notification)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startupTicket = graph.startup.hold()
        val type = Event.entries.firstOrNull { it.name == intent?.getStringExtra("event") }
        val id = intent?.getStringExtra("id")
        val event = if (type != null && id != null) AlarmEvent(type, id, intent.getLongExtra("stamp", 0)) else null
        if (!started) {
            started = tryForeground {
                showForeground(Alerts.PREPARING_NOTIFICATION, graph.notifications.preparing())
            }
            if (!started) {
                scope.launch {
                    try {
                        if (event != null) graph.recoverBlockedAlarm(event)
                    } finally {
                        if (stopSelfResult(startId)) graph.startup.release(startupTicket)
                    }
                }
                return START_NOT_STICKY
            }
        }
        observer?.cancel()
        latestStartId = startId
        commands++
        scope.launch {
            try {
                if (event != null) graph.wake.fire(event)
            } finally {
                commands--
                // Subscribe after the last command. A separate snapshot plus a
                // filtered observer can drop a snooze or dismissal between reads.
                if (commands == 0) observer = scope.launch {
                    graph.wake.dao.watchRinging().collect { run ->
                        show(run)
                        if (run == null) cancel()
                    }
                }
            }
        }
        // Room rejects repeated deliveries after a run has been persisted.
        return START_REDELIVER_INTENT
    }

    private fun show(run: WakeRun?) {
        if (run == null) {
            preparingAudio = false
            graph.startup.release(startupTicket)
            player.stop()
            vibrator.cancel()
            audioId = null
            if (stopSelfResult(latestStartId)) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                started = false
            }
            return
        }
        val key = run.id to run.soundedAt
        if (audioId == key) {
            if (!preparingAudio) graph.startup.release(startupTicket)
            return
        }
        startupTicket = graph.startup.hold()
        audioId = key
        // The preparing notification already put us in the foreground. An OEM
        // rejecting the full-screen notification must not prevent audio playback.
        tryForeground {
            showForeground(Alerts.RING_NOTIFICATION, graph.notifications.ringing(run.verification, true))
        }
        vibrator.cancel()
        preparingAudio = true
        player.start(run.options.tone, alarm = true, gradual = run.options.gradual,
            started = {
                finishPreparation()
                graph.lastAlarm.playing(run, System.currentTimeMillis())
                graph.clock.cancel(Event.ACTIVE, run.id)
            },
            ended = { finishPreparation() },
        )
        if (run.options.vibrate && vibrator.hasVibrator()) {
            val pattern = VibrationEffect.createWaveform(longArrayOf(0, 420, 250, 420, 1200), 0)
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(pattern, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            }
        }
        if (userUnlocked) scope.launch { graph.focus.pauseForAlarm() }
    }

    private fun finishPreparation() {
        preparingAudio = false
        if (commands == 0) graph.startup.release(startupTicket)
    }

    override fun onDestroy() {
        graph.startup.release(startupTicket)
        scope.cancel()
        player.stop()
        vibrator.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context, event: AlarmEvent? = null) = tryForeground {
            checkNotNull(context.startForegroundService(Intent(context, RingService::class.java).apply {
                if (event != null) {
                    putExtra("event", event.kind.name)
                    putExtra("id", event.id)
                    putExtra("stamp", event.stamp)
                }
            }))
        }
    }
}
