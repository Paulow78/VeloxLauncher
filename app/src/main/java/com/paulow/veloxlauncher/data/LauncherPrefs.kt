package com.paulow.veloxlauncher.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LauncherPrefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Visual & AMOLED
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

    /** 0 = Pixel Minimal (Left), 1 = HyperOS Centered, 2 = Compact */
    var clockStyle: Int
        get() = sp.getInt(KEY_CLOCK_STYLE, 0).coerceIn(0, 2)
        set(value) = sp.edit().putInt(KEY_CLOCK_STYLE, value.coerceIn(0, 2)).apply()

    /** 0 = Compact (44dp), 1 = Standard (50dp), 2 = Large (56dp) */
    var iconSizeMode: Int
        get() = sp.getInt(KEY_ICON_SIZE_MODE, 1).coerceIn(0, 2)
        set(value) = sp.edit().putInt(KEY_ICON_SIZE_MODE, value.coerceIn(0, 2)).apply()

    /** 0 = Light scrim, 1 = Balanced, 2 = Dark dim */
    var wallpaperDimLevel: Int
        get() = sp.getInt(KEY_WALLPAPER_DIM, 1).coerceIn(0, 2)
        set(value) = sp.edit().putInt(KEY_WALLPAPER_DIM, value.coerceIn(0, 2)).apply()

    var blurEnabled: Boolean
        get() = sp.getBoolean(KEY_BLUR_ENABLED, true)
        set(value) = sp.edit().putBoolean(KEY_BLUR_ENABLED, value).apply()

    // Navigation & Gestures (Buttonless Fullscreen)
    var immersiveFullscreen: Boolean
        get() = sp.getBoolean(KEY_IMMERSIVE_FULLSCREEN, true)
        set(value) = sp.edit().putBoolean(KEY_IMMERSIVE_FULLSCREEN, value).apply()

    var showGesturePill: Boolean
        get() = sp.getBoolean(KEY_SHOW_GESTURE_PILL, true)
        set(value) = sp.edit().putBoolean(KEY_SHOW_GESTURE_PILL, value).apply()

    var showDrawerCategories: Boolean
        get() = sp.getBoolean(KEY_DRAWER_CATEGORIES, true)
        set(value) = sp.edit().putBoolean(KEY_DRAWER_CATEGORIES, value).apply()

    var autoKeyboard: Boolean
        get() = sp.getBoolean(KEY_AUTO_KEYBOARD, false)
        set(value) = sp.edit().putBoolean(KEY_AUTO_KEYBOARD, value).apply()

    var autoLaunchSingle: Boolean
        get() = sp.getBoolean(KEY_AUTO_LAUNCH_SINGLE, true)
        set(value) = sp.edit().putBoolean(KEY_AUTO_LAUNCH_SINGLE, value).apply()

    /** 0 = Instant Search, 1 = AMOLED Black Sleep Screen, 2 = Notification Shade, 3 = Camera, 4 = Disabled */
    var doubleTapAction: Int
        get() = sp.getInt(KEY_DOUBLE_TAP_ACTION, 1).coerceIn(0, 4)
        set(value) = sp.edit().putInt(KEY_DOUBLE_TAP_ACTION, value.coerceIn(0, 4)).apply()

    var swipeDownNotifications: Boolean
        get() = sp.getBoolean(KEY_SWIPE_DOWN_NOTIF, true)
        set(value) = sp.edit().putBoolean(KEY_SWIPE_DOWN_NOTIF, value).apply()

    var hubQuickNote: String
        get() = sp.getString(KEY_HUB_NOTE, "") ?: ""
        set(value) = sp.edit().putString(KEY_HUB_NOTE, value).apply()

    var initializedDefaults: Boolean
        get() = sp.getBoolean(KEY_INIT_DEFAULTS, false)
        set(value) = sp.edit().putBoolean(KEY_INIT_DEFAULTS, value).apply()

    // Home, Dock, Hidden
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

    // Custom App Renames
    fun getCustomLabels(): Map<String, String> {
        val raw = sp.getString(KEY_CUSTOM_LABELS, "") ?: ""
        if (raw.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, String>()
            val iter = obj.keys()
            while (iter.hasNext()) {
                val k = iter.next()
                val v = obj.optString(k, "")
                if (v.isNotBlank()) map[k] = v
            }
            map
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun setCustomLabel(componentKey: String, customName: String?) {
        val map = getCustomLabels().toMutableMap()
        if (customName.isNullOrBlank()) {
            map.remove(componentKey)
        } else {
            map[componentKey] = customName.trim()
        }
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        sp.edit().putString(KEY_CUSTOM_LABELS, obj.toString()).apply()
    }

    // Home Folders
    fun getFolders(): List<AppFolder> {
        val raw = sp.getString(KEY_FOLDERS, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = mutableListOf<AppFolder>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optString("id")
                val name = o.optString("name")
                val keysArr = o.optJSONArray("apps") ?: JSONArray()
                val keys = mutableListOf<String>()
                for (j in 0 until keysArr.length()) {
                    val k = keysArr.optString(j)
                    if (k.isNotBlank()) keys.add(k)
                }
                if (id.isNotBlank() && name.isNotBlank()) {
                    result.add(AppFolder(id, name, keys.distinct()))
                }
            }
            result
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveFolders(folders: List<AppFolder>) {
        val arr = JSONArray()
        for (folder in folders) {
            val o = JSONObject()
            o.put("id", folder.id)
            o.put("name", folder.name)
            val keysArr = JSONArray()
            folder.appKeys.distinct().forEach { keysArr.put(it) }
            o.put("apps", keysArr)
            arr.put(o)
        }
        sp.edit().putString(KEY_FOLDERS, arr.toString()).apply()
    }

    fun createFolder(name: String, initialAppKey: String? = null): AppFolder {
        val cleanName = name.trim().ifEmpty { "Dossier" }
        val folder = AppFolder(
            id = UUID.randomUUID().toString().take(8),
            name = cleanName,
            appKeys = listOfNotNull(initialAppKey)
        )
        val all = getFolders().toMutableList()
        all.add(folder)
        saveFolders(all)
        return folder
    }

    fun addAppToFolder(folderId: String, componentKey: String) {
        val updated = getFolders().map { f ->
            if (f.id == folderId) f.copy(appKeys = (f.appKeys + componentKey).distinct()) else f
        }
        saveFolders(updated)
    }

    fun removeAppFromFolder(folderId: String, componentKey: String) {
        val updated = getFolders().mapNotNull { f ->
            if (f.id == folderId) {
                val remaining = f.appKeys.filterNot { it == componentKey }
                if (remaining.isEmpty()) null else f.copy(appKeys = remaining)
            } else {
                f
            }
        }
        saveFolders(updated)
    }

    fun renameFolder(folderId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        saveFolders(getFolders().map { if (it.id == folderId) it.copy(name = clean) else it })
    }

    fun deleteFolder(folderId: String) {
        saveFolders(getFolders().filterNot { it.id == folderId })
    }

    // Usage frequency
    fun incrementLaunchCount(componentKey: String) {
        val counts = getLaunchCounts().toMutableMap()
        counts[componentKey] = (counts[componentKey] ?: 0) + 1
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

    // Export / Import Backup JSON
    fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("amoledMode", amoledMode)
        root.put("monochromeIcons", monochromeIcons)
        root.put("showHomeLabels", showHomeLabels)
        root.put("showSystemStats", showSystemStats)
        root.put("gridColumns", gridColumns)
        root.put("clockStyle", clockStyle)
        root.put("iconSizeMode", iconSizeMode)
        root.put("wallpaperDimLevel", wallpaperDimLevel)
        root.put("blurEnabled", blurEnabled)
        root.put("immersiveFullscreen", immersiveFullscreen)
        root.put("showGesturePill", showGesturePill)
        root.put("showDrawerCategories", showDrawerCategories)
        root.put("autoKeyboard", autoKeyboard)
        root.put("autoLaunchSingle", autoLaunchSingle)
        root.put("doubleTapAction", doubleTapAction)
        root.put("swipeDownNotifications", swipeDownNotifications)
        root.put("hubQuickNote", hubQuickNote)
        root.put("pinnedHome", JSONArray(getPinnedHomeKeys()))
        root.put("dockKeys", JSONArray(getDockKeys()))
        root.put("hiddenKeys", JSONArray(getHiddenKeys().toList()))
        root.put("foldersRaw", sp.getString(KEY_FOLDERS, "[]"))
        root.put("customLabelsRaw", sp.getString(KEY_CUSTOM_LABELS, "{}"))
        return root.toString(2)
    }

    fun importBackupJson(jsonText: String): Boolean {
        return try {
            val root = JSONObject(jsonText)
            if (root.has("amoledMode")) amoledMode = root.getBoolean("amoledMode")
            if (root.has("monochromeIcons")) monochromeIcons = root.getBoolean("monochromeIcons")
            if (root.has("showHomeLabels")) showHomeLabels = root.getBoolean("showHomeLabels")
            if (root.has("showSystemStats")) showSystemStats = root.getBoolean("showSystemStats")
            if (root.has("gridColumns")) gridColumns = root.getInt("gridColumns")
            if (root.has("clockStyle")) clockStyle = root.getInt("clockStyle")
            if (root.has("iconSizeMode")) iconSizeMode = root.getInt("iconSizeMode")
            if (root.has("wallpaperDimLevel")) wallpaperDimLevel = root.getInt("wallpaperDimLevel")
            if (root.has("blurEnabled")) blurEnabled = root.getBoolean("blurEnabled")
            if (root.has("immersiveFullscreen")) immersiveFullscreen = root.getBoolean("immersiveFullscreen")
            if (root.has("showGesturePill")) showGesturePill = root.getBoolean("showGesturePill")
            if (root.has("showDrawerCategories")) showDrawerCategories = root.getBoolean("showDrawerCategories")
            if (root.has("autoKeyboard")) autoKeyboard = root.getBoolean("autoKeyboard")
            if (root.has("autoLaunchSingle")) autoLaunchSingle = root.getBoolean("autoLaunchSingle")
            if (root.has("doubleTapAction")) doubleTapAction = root.getInt("doubleTapAction")
            if (root.has("swipeDownNotifications")) swipeDownNotifications = root.getBoolean("swipeDownNotifications")
            if (root.has("hubQuickNote")) hubQuickNote = root.getString("hubQuickNote")

            root.optJSONArray("pinnedHome")?.let { arr ->
                setPinnedHomeKeys((0 until arr.length()).map { arr.getString(it) })
            }
            root.optJSONArray("dockKeys")?.let { arr ->
                setDockKeys((0 until arr.length()).map { arr.getString(it) })
            }
            root.optJSONArray("hiddenKeys")?.let { arr ->
                setHiddenKeys((0 until arr.length()).map { arr.getString(it) }.toSet())
            }
            root.optString("foldersRaw", "").takeIf { it.startsWith("[") }?.let {
                sp.edit().putString(KEY_FOLDERS, it).apply()
            }
            root.optString("customLabelsRaw", "").takeIf { it.startsWith("{") }?.let {
                sp.edit().putString(KEY_CUSTOM_LABELS, it).apply()
            }
            initializedDefaults = true
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun resetHomeAndDock() {
        sp.edit()
            .remove(KEY_PINNED_HOME)
            .remove(KEY_DOCK_KEYS)
            .remove(KEY_FOLDERS)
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
        private const val KEY_CLOCK_STYLE = "clock_style"
        private const val KEY_ICON_SIZE_MODE = "icon_size_mode"
        private const val KEY_WALLPAPER_DIM = "wallpaper_dim"
        private const val KEY_BLUR_ENABLED = "blur_enabled"
        private const val KEY_IMMERSIVE_FULLSCREEN = "immersive_fullscreen"
        private const val KEY_SHOW_GESTURE_PILL = "show_gesture_pill"
        private const val KEY_DRAWER_CATEGORIES = "drawer_categories"
        private const val KEY_AUTO_KEYBOARD = "auto_keyboard"
        private const val KEY_AUTO_LAUNCH_SINGLE = "auto_launch_single"
        private const val KEY_DOUBLE_TAP_ACTION = "double_tap_action"
        private const val KEY_SWIPE_DOWN_NOTIF = "swipe_down_notif"
        private const val KEY_HUB_NOTE = "hub_note"
        private const val KEY_INIT_DEFAULTS = "init_defaults"
        private const val KEY_PINNED_HOME = "pinned_home"
        private const val KEY_DOCK_KEYS = "dock_keys"
        private const val KEY_HIDDEN_KEYS = "hidden_keys"
        private const val KEY_LAUNCH_COUNTS = "launch_counts"
        private const val KEY_FOLDERS = "home_folders"
        private const val KEY_CUSTOM_LABELS = "custom_labels"
    }
}
