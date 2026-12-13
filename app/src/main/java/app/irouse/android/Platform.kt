package app.irouse.android

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.UserManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Event { ALARM, SNOOZE, CHECK, CHECK_END, ACTIVE, FOCUS_END, FOCUS_TOGGLE, CHECK_ACCEPT }

data class AlarmEvent(val kind: Event, val id: String, val stamp: Long)

val Context.userUnlocked: Boolean
    get() = getSystemService(UserManager::class.java).isUserUnlocked

class DeviceAlarm(private val context: Context) {
    private val manager = context.getSystemService(AlarmManager::class.java)

    val canSchedule: Boolean
        get() = Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()

    private fun broadcast(event: AlarmEvent, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? {
        val intent = Intent(context, ClockReceiver::class.java).apply {
            data = Uri.Builder().scheme("irouse").authority("clock")
                .appendPath(event.kind.name).appendPath(event.id).build()
            if (event.kind in setOf(Event.ALARM, Event.SNOOZE, Event.CHECK, Event.CHECK_END, Event.ACTIVE)) {
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            }
            putExtra("stamp", event.stamp)
        }
        return PendingIntent.getBroadcast(context, 0, intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    fun clock(event: AlarmEvent, at: Long): Boolean {
        if (!canSchedule) return false
        val operation = broadcast(event) ?: return false
        return try {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, open()), operation)
            true
        } catch (exception: SecurityException) {
            Log.w("iRouse", "Clock permission changed while scheduling", exception)
            false
        }
    }

    fun focus(event: AlarmEvent, after: Long) {
        val operation = broadcast(event) ?: return
        val at = SystemClock.elapsedRealtime() + after.coerceAtLeast(100)
        if (canSchedule) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, operation)
                return
            } catch (_: SecurityException) {
                // The elapsed-time countdown remains accurate when special access changes.
            }
        }
        manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, operation)
    }

    fun cancel(kind: Event, id: String) {
        broadcast(AlarmEvent(kind, id, 0), PendingIntent.FLAG_NO_CREATE)?.let {
            manager.cancel(it)
            it.cancel()
        }
    }

    fun action(kind: Event, id: String, stamp: Long) = broadcast(AlarmEvent(kind, id, stamp))

    fun open(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun challenge(): PendingIntent = PendingIntent.getActivity(
        context, 1,
        Intent(context, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val path = intent.data?.pathSegments ?: return
        val event = Event.entries.firstOrNull { it.name == path.firstOrNull() } ?: return
        val id = path.getOrNull(1) ?: return
        val stamp = intent.getLongExtra("stamp", 0)
        val graph = (context.applicationContext as RouseApp).graph
        when (event) {
            Event.ALARM, Event.SNOOZE, Event.CHECK_END, Event.ACTIVE -> {
                val receivedAt = System.currentTimeMillis()
                val alarm = AlarmEvent(event, id, stamp)
                val ticket = graph.startup.hold()
                graph.lastAlarm.received(alarm, receivedAt)
                if (!RingService.start(context, alarm)) {
                    val result = goAsync()
                    graph.scope.launch {
                        try {
                            graph.recoverBlockedAlarm(alarm)
                        } finally {
                            withContext(Dispatchers.Main.immediate) {
                                graph.startup.release(ticket)
                            }
                            result.finish()
                        }
                    }
                }
            }
            else -> {
                val checkLock = if (event == Event.CHECK) AlarmStartup(context) else null
                val ticket = checkLock?.hold()
                val result = goAsync()
                graph.scope.launch {
                    try {
                        when (event) {
                            Event.CHECK -> graph.wake.openCheck(id, stamp)
                            Event.CHECK_ACCEPT -> graph.wake.confirm(id, stamp)
                            Event.FOCUS_END -> if (context.userUnlocked) graph.focus.finishIfDue(id, stamp)
                            Event.FOCUS_TOGGLE -> if (context.userUnlocked) graph.focus.toggle(id, stamp)
                            else -> Unit
                        }
                    } finally {
                        if (ticket != null) withContext(Dispatchers.Main.immediate) { checkLock.release(ticket) }
                        result.finish()
                    }
                }
            }
        }
    }
}

class RestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isExactAccessChange = Build.VERSION.SDK_INT >= 31 &&
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        val systemEvents = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_USER_UNLOCKED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
        if (action !in systemEvents && !isExactAccessChange) return
        val graph = (context.applicationContext as RouseApp).graph
        val result = goAsync()
        graph.scope.launch {
            try {
                graph.wake.restore(restartActive = true, zoneChanged = action == Intent.ACTION_TIMEZONE_CHANGED)
                if (context.userUnlocked) graph.focus.restore()
            } finally {
                result.finish()
            }
        }
    }
}

class Alerts(private val context: Context, private val scheduler: DeviceAlarm) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    val canNotify: Boolean get() = manager.areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED)
    val canShowFullScreen: Boolean get() = Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
    fun channelImportance(id: String): Int {
        channels()
        return manager.getNotificationChannel(id)?.importance ?: NotificationManager.IMPORTANCE_NONE
    }

    private fun channels() {
        manager.createNotificationChannels(listOf(
            NotificationChannel("ringing", context.getString(R.string.channel_alarm), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null); lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
            NotificationChannel("wake_check", context.getString(R.string.channel_check), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel("focus_running", context.getString(R.string.channel_timer), NotificationManager.IMPORTANCE_LOW),
            NotificationChannel("focus_done", context.getString(R.string.channel_focus_end), NotificationManager.IMPORTANCE_DEFAULT),
        ))
    }

    private fun builder(channel: String): Notification.Builder {
        channels()
        return Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notice)
    }

    fun preparing(): Notification = builder("ringing")
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(context.getString(R.string.alarm_starting))
        .setCategory(Notification.CATEGORY_ALARM)
        .setContentIntent(scheduler.challenge())
        .setOngoing(true)
        .build()

    fun ringing(recheck: Boolean, fullScreen: Boolean): Notification = builder("ringing")
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(context.getString(if (recheck) R.string.recheck_alarm else R.string.ring_notification))
        .setCategory(Notification.CATEGORY_ALARM)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .setOngoing(true)
        .setContentIntent(scheduler.challenge())
        .apply {
            if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            if (fullScreen && canShowFullScreen) setFullScreenIntent(scheduler.challenge(), true)
        }
        .build()

    fun postUnavailableService(run: WakeRun) {
        if (canNotify) manager.notify(RING_NOTIFICATION, ringing(run.verification, true))
    }

    fun check(run: WakeRun) {
        if (!canNotify) return
        val notification = builder("wake_check")
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.check_notification))
            .setContentIntent(scheduler.open())
            .setCategory(Notification.CATEGORY_REMINDER)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setTimeoutAfter((run.actionAt - System.currentTimeMillis()).coerceAtLeast(1))
            .addAction(Notification.Action.Builder(
                null, context.getString(R.string.i_am_up),
                scheduler.action(Event.CHECK_ACCEPT, run.id, run.actionAt),
            ).build())
            .build()
        manager.notify(run.id, CHECK_NOTIFICATION, notification)
    }

    fun clearCheck(run: WakeRun) = manager.cancel(run.id, CHECK_NOTIFICATION)

    fun focus(session: FocusSession, remaining: Long) {
        if (!canNotify) return
        if (session.phase == FocusPhase.READY) {
            manager.cancel(TIMER_NOTIFICATION)
            return
        }
        val running = session.phase == FocusPhase.RUNNING
        val message = when {
            !running && session.kind == FocusKind.REST -> R.string.rest_paused
            !running -> R.string.focus_paused
            session.kind == FocusKind.WORK -> R.string.focus_running
            else -> R.string.rest_running
        }
        val notification = builder("focus_running")
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(message))
            .setContentIntent(scheduler.open())
            .setCategory(if (Build.VERSION.SDK_INT >= 31) Notification.CATEGORY_STOPWATCH else Notification.CATEGORY_STATUS)
            .setOngoing(running)
            .setWhen(if (running) System.currentTimeMillis() + remaining else System.currentTimeMillis())
            .setUsesChronometer(running)
            .setChronometerCountDown(running)
            .addAction(Notification.Action.Builder(
                null, context.getString(if (running) R.string.pause else R.string.resume),
                scheduler.action(Event.FOCUS_TOGGLE, session.token, session.segmentWallAt),
            ).build())
            .build()
        manager.notify(TIMER_NOTIFICATION, notification)
    }

    fun focusEnded(kind: FocusKind) {
        manager.cancel(TIMER_NOTIFICATION)
        if (canNotify) manager.notify(TIMER_END_NOTIFICATION, builder("focus_done")
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(if (kind == FocusKind.WORK) R.string.focus_finished else R.string.rest_finished))
            .setContentIntent(scheduler.open())
            .setAutoCancel(true)
            .build())
    }

    fun clearFocusNotice() = manager.cancel(TIMER_END_NOTIFICATION)

    companion object {
        // Keep the validated notification a new post. Android 11 can ignore
        // a full-screen intent added by updating a notification already on screen.
        const val PREPARING_NOTIFICATION = 1005
        const val RING_NOTIFICATION = 1001
        const val CHECK_NOTIFICATION = 1002
        const val TIMER_NOTIFICATION = 1003
        const val TIMER_END_NOTIFICATION = 1004
    }
}
