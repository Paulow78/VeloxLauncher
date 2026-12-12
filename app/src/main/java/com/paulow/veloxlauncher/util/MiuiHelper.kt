package com.paulow.veloxlauncher.util

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import kotlin.math.roundToInt

data class SystemStats(
    val storageFreeGb: Double,
    val storageTotalGb: Double,
    val storageUsedPercent: Int,
    val ramFreeGb: Double,
    val ramTotalGb: Double,
    val ramUsedPercent: Int,
    val refreshRateHz: Int,
    val buildDisplay: String,
    val deviceModel: String,
    val androidVersion: String
)

object MiuiHelper {

    const val ADB_HIDE_NAVBAR_CMD = "adb shell settings put global force_fsg_nav_bar 1"
    const val ADB_RESTORE_NAVBAR_CMD = "adb shell settings put global force_fsg_nav_bar 0"

    fun isDefaultLauncher(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolveInfo?.activityInfo?.packageName == context.packageName
    }

    /**
     * Reads MIUI's global buttonless navigation flag (zero permissions required).
     * Returns true when system-wide buttonless nav bar hiding is active (e.g. via ADB / Shizuku).
     */
    fun isMiuiSystemNavHidden(context: Context): Boolean {
        return try {
            Settings.Global.getInt(context.contentResolver, "force_fsg_nav_bar", 0) == 1
        } catch (_: Throwable) {
            false
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun readClipboardText(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
    }

    fun openDefaultLauncherSettings(context: Context) {
        launchFirstAvailable(
            context,
            listOf(
                Intent(Settings.ACTION_HOME_SETTINGS),
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            )
        )
    }

    fun openMiuiAutostart(context: Context) {
        launchFirstAvailable(
            context,
            listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                ),
                Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
                appDetailsIntent(context.packageName)
            )
        )
    }

    fun openMiuiBatterySaver(context: Context) {
        val miuiBatteryIntent = Intent().apply {
            component = ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            )
            putExtra("package_name", context.packageName)
            putExtra("package_label", "Velox Launcher")
        }
        launchFirstAvailable(
            context,
            listOf(
                miuiBatteryIntent,
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                appDetailsIntent(context.packageName)
            )
        )
    }

    fun openMiuiFullscreenSettings(context: Context) {
        launchFirstAvailable(
            context,
            listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.home",
                        "com.miui.home.settings.MiuiHomeSettingActivity"
                    )
                ),
                Intent(Settings.ACTION_DISPLAY_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
        )
    }

    fun openWifiSettings(context: Context) {
        launchFirstAvailable(context, listOf(Intent(Settings.ACTION_WIFI_SETTINGS)))
    }

    fun openBluetoothSettings(context: Context) {
        launchFirstAvailable(context, listOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)))
    }

    fun openDisplaySettings(context: Context) {
        launchFirstAvailable(context, listOf(Intent(Settings.ACTION_DISPLAY_SETTINGS)))
    }

    fun openBatterySettings(context: Context) {
        launchFirstAvailable(
            context,
            listOf(
                Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
        )
    }

    fun openStorageSettings(context: Context) {
        launchFirstAvailable(
            context,
            listOf(
                Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
                Intent(Settings.ACTION_MEMORY_CARD_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
        )
    }

    fun openManageAppsSettings(context: Context) {
        launchFirstAvailable(context, listOf(Intent(Settings.ACTION_APPLICATION_SETTINGS)))
    }

    fun openCameraApp(context: Context) {
        launchFirstAvailable(
            context,
            listOfNotNull(
                context.packageManager.getLaunchIntentForPackage("com.android.camera"),
                context.packageManager.getLaunchIntentForPackage("com.google.android.GoogleCamera"),
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            )
        )
    }

    fun openClockApp(context: Context) {
        launchFirstAvailable(
            context,
            listOfNotNull(
                Intent(AlarmClock.ACTION_SHOW_ALARMS),
                context.packageManager.getLaunchIntentForPackage("com.android.deskclock"),
                context.packageManager.getLaunchIntentForPackage("com.google.android.deskclock")
            )
        )
    }

    fun openCalendarApp(context: Context) {
        val calUri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
        launchFirstAvailable(
            context,
            listOfNotNull(
                Intent(Intent.ACTION_VIEW).setData(calUri),
                context.packageManager.getLaunchIntentForPackage("com.xiaomi.calendar"),
                context.packageManager.getLaunchIntentForPackage("com.google.android.calendar")
            )
        )
    }

    fun openWallpaperPicker(context: Context) {
        launchFirstAvailable(
            context,
            listOf(
                Intent(Intent.ACTION_SET_WALLPAPER),
                Intent(Settings.ACTION_DISPLAY_SETTINGS)
            )
        )
    }

    fun openAppInfo(context: Context, packageName: String) {
        launchFirstAvailable(context, listOf(appDetailsIntent(packageName)))
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotificationShade(context: Context): Boolean {
        return try {
            val sbService = context.getSystemService("statusbar") ?: return false
            val sbManager = Class.forName("android.app.StatusBarManager")
            val expand = sbManager.getMethod("expandNotificationsPanel")
            expand.invoke(sbService)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun readSystemStats(context: Context): SystemStats {
        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalBytes = statFs.totalBytes.toDouble()
        val availBytes = statFs.availableBytes.toDouble()
        val gb = 1_000_000_000.0
        val storageTotalGb = totalBytes / gb
        val storageFreeGb = availBytes / gb
        val usedPct = if (totalBytes > 0) (((totalBytes - availBytes) / totalBytes) * 100.0).roundToInt() else 0

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val gib = 1024.0 * 1024.0 * 1024.0
        val ramFreeGb = memInfo.availMem.toDouble() / gib
        val ramTotalGb = memInfo.totalMem.toDouble() / gib
        val ramUsedPct = if (ramTotalGb > 0) (((ramTotalGb - ramFreeGb) / ramTotalGb) * 100.0).roundToInt() else 0

        val hz = try {
            val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display
            } else {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
            }
            display?.refreshRate?.roundToInt() ?: 60
        } catch (_: Throwable) {
            60
        }

        return SystemStats(
            storageFreeGb = storageFreeGb,
            storageTotalGb = storageTotalGb,
            storageUsedPercent = usedPct.coerceIn(0, 100),
            ramFreeGb = ramFreeGb,
            ramTotalGb = ramTotalGb,
            ramUsedPercent = ramUsedPct.coerceIn(0, 100),
            refreshRateHz = hz,
            buildDisplay = Build.DISPLAY.ifBlank { Build.VERSION.INCREMENTAL },
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    private fun appDetailsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }

    private fun launchFirstAvailable(context: Context, intents: List<Intent>) {
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return
            } catch (_: Throwable) {
            }
        }
    }
}
