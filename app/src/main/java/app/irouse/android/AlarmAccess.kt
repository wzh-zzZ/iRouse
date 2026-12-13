package app.irouse.android

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri

internal enum class Access(val label: Int, val hint: Int) {
    EXACT(R.string.exact_access, R.string.exact_required),
    NOTIFY(R.string.notification_access, R.string.notification_reason),
    CHANNEL(R.string.channel_access, R.string.channel_hint),
    FULLSCREEN(R.string.fullscreen_access, R.string.readiness_note),
    RECHECK(R.string.recheck_alerts, R.string.recheck_channel_hint),
    BACKGROUND(R.string.background_access, R.string.background_hint),
    BATTERY(R.string.battery_access, R.string.battery_hint),
    POWER(R.string.power_access, R.string.power_hint),
    VOLUME(R.string.bedtime_volume, R.string.bedtime_volume_hint),
    DND(R.string.bedtime_modes, R.string.bedtime_modes_hint),
    AUTOSTART(R.string.oppo_start, R.string.oppo_start_hint),
    OPPO_BACKGROUND(R.string.oppo_background, R.string.oppo_background_hint),
    OPPO_SLEEP(R.string.oppo_sleep, R.string.oppo_sleep_hint),
    LOCKSCREEN(R.string.lock_notifications, R.string.lock_notifications_hint),
}

// null means the OS cannot confirm the setting. Opening Settings is never a grant.
internal data class AccessCheck(val access: Access, val ready: Boolean?)

internal fun isOppo(manufacturer: String, brand: String) =
    manufacturer.equals("oppo", ignoreCase = true) || brand.equals("oppo", ignoreCase = true)

internal val onOppo get() = isOppo(Build.MANUFACTURER, Build.BRAND)

internal fun RouseGraph.alarmChecks(context: Context): List<AccessCheck> = buildList {
    val power = context.getSystemService(PowerManager::class.java)
    val activity = context.getSystemService(ActivityManager::class.java)
    fun check(access: Access, read: () -> Boolean) {
        add(AccessCheck(access, runCatching(read).getOrNull()))
    }
    check(Access.EXACT) { clock.canSchedule }
    check(Access.NOTIFY) { notifications.canNotify }
    if (last().ready == true) {
        check(Access.CHANNEL) { notifications.channelImportance("ringing") >= NotificationManager.IMPORTANCE_HIGH }
        check(Access.RECHECK) { notifications.channelImportance("wake_check") >= NotificationManager.IMPORTANCE_DEFAULT }
    }
    check(Access.FULLSCREEN) { notifications.canShowFullScreen }
    check(Access.BACKGROUND) { !activity.isBackgroundRestricted }
    check(Access.BATTERY) { power.isIgnoringBatteryOptimizations(context.packageName) }
    check(Access.POWER) { !power.isPowerSaveMode }
}

internal fun Context.openAlarmSetting(access: Access) {
    val uri = "package:$packageName".toUri()
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
    val notifications = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    val batteryList = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    fun alreadyExempt() = runCatching {
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
    }.getOrDefault(true)
    val target = when (access) {
        Access.EXACT -> if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, uri) else details
        Access.FULLSCREEN -> if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, uri)
            else notifications
        Access.NOTIFY, Access.LOCKSCREEN -> notifications
        Access.CHANNEL, Access.RECHECK -> Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, if (access == Access.CHANNEL) "ringing" else "wake_check")
        Access.BACKGROUND, Access.OPPO_BACKGROUND -> details
        Access.BATTERY -> if (alreadyExempt()) {
            batteryList
        } else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, uri)
        Access.POWER -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        Access.AUTOSTART, Access.OPPO_SLEEP -> Intent(Settings.ACTION_SETTINGS)
        Access.DND -> Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS)
        Access.VOLUME -> Intent(Settings.ACTION_SOUND_SETTINGS)
    }
    val fallback = when (access) {
        Access.BATTERY -> batteryList
        Access.CHANNEL, Access.RECHECK, Access.FULLSCREEN -> notifications
        Access.DND -> Intent(Settings.ACTION_SOUND_SETTINGS)
        else -> details
    }
    for (intent in listOf(target, fallback, details, Intent(Settings.ACTION_SETTINGS)).distinct()) {
        if (runCatching { startActivity(intent) }.isSuccess) return
    }
}
