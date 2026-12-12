package com.paulow.veloxlauncher.data

import android.content.Context
import android.content.SharedPreferences

class LauncherPrefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var amoledMode: Boolean
        get() = sp.getBoolean(KEY_AMOLED_MODE, false)
        set(value) = sp.edit().putBoolean(KEY_AMOLED_MODE, value).apply()

    var monochromeIcons: Boolean
        get() = sp.getBoolean(KEY_MONOCHROME_ICONS, false)
        set(value) = sp.edit().putBoolean(KEY_MONOCHROME_ICONS, value).apply()

    var showHomeLabels: Boolean
        get() = sp.getBoolean(KEY_SHOW_HOME_LABELS, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_HOME_LABELS, value).apply()

    var showSystemStats: Boolean
        get() = sp.getBoolean(KEY_SHOW_SYSTEM_STATS, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_SYSTEM_STATS, value).apply()

    var gridColumns: Int
        get() = sp.getInt(KEY_GRID_COLUMNS, 5).coerceIn(4, 5)
        set(value) = sp.edit().putInt(KEY_GRID_COLUMNS, value.coerceIn(4, 5)).apply()

    var autoKeyboard: Boolean
        get() = sp.getBoolean(KEY_AUTO_KEYBOARD, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_KEYBOARD, value).apply()

    var autoLaunchSingle: Boolean
        get() = sp.getBoolean(KEY_AUTO_LAUNCH_SINGLE, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_LAUNCH_SINGLE, value).apply()

    var doubleTapLock: Boolean
        get() = sp.getBoolean(KEY_DOUBLE_TAP_LOCK, true)
        set(value) = sp.edit().putBoolean(KEY_DOUBLE_TAP_LOCK, value).apply()

    var swipeDownNotifications: Boolean
        get() = sp.getBoolean(KEY_SWIPE_DOWN_NOTIF, true)
        set(value) = sp.edit().putBoolean(KEY_SWIPE_DOWN_NOTIF, value).apply()

    var initializedDefaults: Boolean
        get() = sp.getBoolean(KEY_INIT_DEFAULTS, false)
        set(value) = sp.edit().putBoolean(KEY_INIT_DEFAULTS, value).apply()

    fun getPinnedHomeKeys(): List<String> = readOrderedList(KEY_PINNED_HOME)

    fun setPinnedHomeKeys(keys: List<String>) = writeOrderedList(KEY_PINNED_HOME, keys.distinct())

    fun getDockKeys(): List<String> = readOrderedList(KEY_DOCK_KEYS).take(MAX_DOCK_ITEMS)

    fun setDockKeys(keys: List<String>) =
        writeOrderedList(KEY_DOCK_KEYS, keys.distinct().take(MAX_DOCK_ITEMS))

    fun getHiddenKeys(): Set<String> =
        sp.getStringSet(KEY_HIDDEN_KEYS, emptySet())?.toSet() ?: emptySet()

    fun setHiddenKeys(keys: Set<String>) {
        sp.edit().putStringSet(KEY_HIDDEN_KEYS, keys.toSet()).apply()
    }

    fun incrementLaunchCount(componentKey: String) {
        val counts = getLaunchCounts().toMutableMap()
        counts[componentKey] = (counts[componentKey] ?: 0) + 1
        // Keep storage compact on 64GB devices: store top 60 entries max
        val serialized = counts.entries
            .sortedByDescending { it.value }
            .take(60)
            .joinToString(SEP) { "${it.key}=$${it.value}" }
        sp.edit().putString(KEY_LAUNCH_COUNTS, serialized).apply()
    }

    fun getLaunchCounts(): Map<String, Int> {
        val raw = sp.getString(KEY_LAUNCH_COUNTS, "") ?: ""
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, Int>()
        raw.split(SEP).forEach { entry ->
            val splitIdx = entry.lastIndexOf("=$")
            if (splitIdx > 0) {
                val key = entry.substring(0, splitIdx)
                val count = entry.substring(splitIdx + 2).toIntOrNull()
                if (count != null) result[key] = count
            }
        }
        return result
    }

    fun resetHomeAndDock() {
        sp.edit()
            .remove(KEY_PINNED_HOME)
            .remove(KEY_DOCK_KEYS)
            .putBoolean(KEY_INIT_DEFAULTS, false)
            .apply()
    }

    private fun readOrderedList(key: String): List<String> {
        val raw = sp.getString(key, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(SEP).filter { it.isNotBlank() }
    }

    private fun writeOrderedList(key: String, values: List<String>) {
        sp.edit().putString(key, values.joinToString(SEP)).apply()
    }

    companion object {
        const val MAX_DOCK_ITEMS = 5
        private const val PREFS_NAME = "velox_launcher_prefs"
        private const val SEP = "|||"

        private const val KEY_AMOLED_MODE = "amoled_mode"
        private const val KEY_MONOCHROME_ICONS = "monochrome_icons"
        private const val KEY_SHOW_HOME_LABELS = "show_home_labels"
        private const val KEY_SHOW_SYSTEM_STATS = "show_system_stats"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_AUTO_KEYBOARD = "auto_keyboard"
        private const val KEY_AUTO_LAUNCH_SINGLE = "auto_launch_single"
        private const val KEY_DOUBLE_TAP_LOCK = "double_tap_lock"
        private const val KEY_SWIPE_DOWN_NOTIF = "swipe_down_notif"
        private const val KEY_INIT_DEFAULTS = "init_defaults"
        private const val KEY_PINNED_HOME = "pinned_home"
        private const val KEY_DOCK_KEYS = "dock_keys"
        private const val KEY_HIDDEN_KEYS = "hidden_keys"
        private const val KEY_LAUNCH_COUNTS = "launch_counts"
    }
}
