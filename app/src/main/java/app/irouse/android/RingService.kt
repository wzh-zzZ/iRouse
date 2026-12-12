package app.irouse.android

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
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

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
    private var started = false
    private var commands = 0
    private var latestStartId = 0
    private var observer: Job? = null
    private var audioId: Pair<String, Long>? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!started) {
            startForeground(Alerts.PREPARING_NOTIFICATION, graph.notifications.preparing(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            started = true
        }
        observer?.cancel()
        latestStartId = startId
        commands++
        scope.launch {
            try {
                val type = Event.entries.firstOrNull { it.name == intent?.getStringExtra("event") }
                val id = intent?.getStringExtra("id")
                if (type != null && id != null) {
                    graph.wake.fire(AlarmEvent(type, id, intent.getLongExtra("stamp", 0)))
                }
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
        return START_STICKY
    }

    private fun show(run: WakeRun?) {
        if (run == null) {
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
        if (audioId == key) return
        audioId = key
        startForeground(Alerts.RING_NOTIFICATION, graph.notifications.ringing(run.verification, true), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        vibrator.cancel()
        player.start(run.options.tone, alarm = true, gradual = run.options.gradual)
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

    override fun onDestroy() {
        scope.cancel()
        player.stop()
        vibrator.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context, event: AlarmEvent? = null) {
            context.startForegroundService(Intent(context, RingService::class.java).apply {
                if (event != null) {
                    putExtra("event", event.kind.name)
                    putExtra("id", event.id)
                    putExtra("stamp", event.stamp)
                }
            })
        }
    }
}
