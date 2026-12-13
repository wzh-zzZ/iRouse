package app.irouse.android

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.net.toUri
import java.util.Locale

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
    OPPO_BACKGROUND(R.string.vendor_background, R.string.oppo_background_hint),
    OPPO_SLEEP(R.string.oppo_sleep, R.string.oppo_sleep_hint),
    STARTUP(R.string.startup, R.string.startup_hint),
    XIAOMI_BATTERY(R.string.vendor_background, R.string.xiaomi_hint),
    VIVO_BATTERY(R.string.vendor_background, R.string.vivo_hint),
    LAUNCH_MANAGER(R.string.launch_manager, R.string.launch_hint),
    SLEEPING_APPS(R.string.sleeping_apps, R.string.sleeping_hint),
    APP_BATTERY(R.string.vendor_background, R.string.app_battery_hint),
    LOCKSCREEN(R.string.lock_notifications, R.string.lock_notifications_hint),
}

// null means the OS cannot confirm the setting. Opening Settings is never a grant.
internal data class AccessCheck(val access: Access, val ready: Boolean?)

// Match the product brand before the parent manufacturer. A brand identifies
// relevant instructions only. Android does not report vendor policy changes.
internal enum class PhoneGuide(vararg checks: Access) {
    OPPO(Access.AUTOSTART, Access.OPPO_BACKGROUND, Access.OPPO_SLEEP),
    XIAOMI(Access.STARTUP, Access.XIAOMI_BATTERY),
    VIVO(Access.STARTUP, Access.VIVO_BATTERY),
    LAUNCH(Access.LAUNCH_MANAGER),
    SAMSUNG(Access.SLEEPING_APPS),
    ANDROID(Access.APP_BATTERY),
    GENERIC(Access.STARTUP, Access.APP_BATTERY);

    val manual = checks.toList() + Access.LOCKSCREEN
    val hasVendorSettings get() = this != ANDROID && this != GENERIC
}

internal fun phoneGuide(manufacturer: String, brand: String): PhoneGuide {
    for (name in listOf(brand, manufacturer)) {
        when (name.trim().lowercase(Locale.ROOT)) {
            "oppo", "realme", "oneplus", "oneplus technology (shenzhen) co., ltd." -> return PhoneGuide.OPPO
            "xiaomi", "redmi", "poco", "blackshark", "black shark" -> return PhoneGuide.XIAOMI
            "vivo", "iqoo" -> return PhoneGuide.VIVO
            "huawei", "honor" -> return PhoneGuide.LAUNCH
            "samsung" -> return PhoneGuide.SAMSUNG
            "google", "motorola", "sony", "nothing", "hmd", "nokia" -> return PhoneGuide.ANDROID
        }
    }
    return PhoneGuide.GENERIC
}

internal val deviceGuide by lazy { phoneGuide(Build.MANUFACTURER, Build.BRAND) }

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
    if (Build.VERSION.SDK_INT >= 28) check(Access.BACKGROUND) { !activity.isBackgroundRestricted }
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
        Access.BACKGROUND, Access.OPPO_BACKGROUND, Access.XIAOMI_BATTERY,
        Access.VIVO_BATTERY, Access.APP_BATTERY -> details
        Access.BATTERY -> if (alreadyExempt()) {
            batteryList
        } else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, uri)
        Access.POWER -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        Access.AUTOSTART, Access.OPPO_SLEEP, Access.STARTUP,
        Access.LAUNCH_MANAGER, Access.SLEEPING_APPS -> Intent(Settings.ACTION_SETTINGS)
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
