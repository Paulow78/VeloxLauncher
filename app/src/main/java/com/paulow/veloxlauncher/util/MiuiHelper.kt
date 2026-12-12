package com.paulow.veloxlauncher.util

import android.annotation.SuppressLint
import android.app.ActivityManager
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
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import com.paulow.veloxlauncher.service.VeloxAccessibilityService
import kotlin.math.roundToInt

data class SystemStats(
    val storageFreeGb: Double,
    val storageTotalGb: Double,
    val storageUsedPercent: Int,
    val ramFreeGb: Double,
    val ramTotalGb: Double,
    val refreshRateHz: Int,
    val miuiVersion: String?,
    val deviceModel: String,
    val androidVersion: String
)

object MiuiHelper {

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

    fun openDefaultLauncherSettings(context: Context) {
        val candidates = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        )
        launchFirstAvailable(context, candidates)
    }

    fun openAccessibilitySettings(context: Context) {
        launchFirstAvailable(context, listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
    }

    /**
     * Deep-links directly into Xiaomi MIUI 14 Security Center Autostart page.
     */
    fun openMiuiAutostart(context: Context) {
        val candidates = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            ),
            Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
            appDetailsIntent(context.packageName)
        )
        launchFirstAvailable(context, candidates)
    }

    /**
     * Deep-links directly into Xiaomi MIUI 14 PowerKeeper "No restrictions" battery config.
     */
    fun openMiuiBatterySaver(context: Context) {
        val miuiBatteryIntent = Intent().apply {
            component = ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            )
            putExtra("package_name", context.packageName)
            putExtra("package_label", "Velox Launcher")
        }
        val candidates = listOf(
            miuiBatteryIntent,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            appDetailsIntent(context.packageName)
        )
        launchFirstAvailable(context, candidates)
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

    fun openClockApp(context: Context) {
        launchFirstAvailable(
            context,
            listOf(
                Intent(AlarmClock.ACTION_SHOW_ALARMS),
                context.packageManager.getLaunchIntentForPackage("com.android.deskclock"),
                context.packageManager.getLaunchIntentForPackage("com.google.android.deskclock")
            ).filterNotNull()
        )
    }

    fun openCalendarApp(context: Context) {
        val calUri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
        launchFirstAvailable(
            context,
            listOf(
                Intent(Intent.ACTION_VIEW).setData(calUri),
                context.packageManager.getLaunchIntentForPackage("com.xiaomi.calendar"),
                context.packageManager.getLaunchIntentForPackage("com.google.android.calendar")
            ).filterNotNull()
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

    fun requestUninstall(context: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
        launchFirstAvailable(context, listOf(intent))
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotificationShade(context: Context): Boolean {
        if (VeloxAccessibilityService.expandNotifications()) {
            return true
        }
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
        val gb = 1_000_000_000.0 // Match Android / MIUI decimal GB display
        val storageTotalGb = totalBytes / gb
        val storageFreeGb = availBytes / gb
        val usedPct = if (totalBytes > 0) (((totalBytes - availBytes) / totalBytes) * 100.0).roundToInt() else 0

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val gib = 1024.0 * 1024.0 * 1024.0
        val ramFreeGb = memInfo.availMem.toDouble() / gib
        val ramTotalGb = memInfo.totalMem.toDouble() / gib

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
            refreshRateHz = hz,
            miuiVersion = readMiuiVersion(),
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    @SuppressLint("PrivateApi")
    fun readMiuiVersion(): String? {
        return try {
            val sp = Class.forName("android.os.SystemProperties")
            val get = sp.getMethod("get", String::class.java)
            val versionName = (get.invoke(null, "ro.miui.ui.version.name") as? String)?.trim()
            val incremental = (get.invoke(null, "ro.build.version.incremental") as? String)?.trim()
            when {
                !versionName.isNullOrEmpty() && !incremental.isNullOrEmpty() -> "MIUI $versionName ($incremental)"
                !versionName.isNullOrEmpty() -> "MIUI $versionName"
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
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
                // Try next fallback
            }
        }
    }
}
