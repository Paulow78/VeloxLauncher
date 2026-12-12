package com.paulow.veloxlauncher.data

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.util.LruCache
import androidx.core.graphics.drawable.DrawableCompat
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

class AppRepository(
    private val context: Context,
    private val prefs: LauncherPrefs
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager

    // In-memory LRU cache to eliminate IPC / disk icon loading during 120Hz scrolling
    private val iconCache = LruCache<String, Drawable>(180)
    private val activityInfoMap = HashMap<String, LauncherActivityInfo>(128)

    private val _allApps = MutableStateFlow<List<AppEntry>>(emptyList())
    val allApps: StateFlow<List<AppEntry>> = _allApps.asStateFlow()

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageAdded(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refreshApps()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = refreshApps()
    }

    init {
        try {
            launcherApps.registerCallback(callback)
        } catch (_: Throwable) {
            // Ignore on restricted environments
        }
        refreshApps()
    }

    fun clearIconCache() {
        iconCache.evictAll()
        _revision.value++
    }

    fun notifyLayoutChanged() {
        _revision.value++
    }

    fun refreshApps() {
        scope.launch {
            val collator = Collator.getInstance(Locale.getDefault()).apply {
                strength = Collator.PRIMARY
            }
            val loadedMap = LinkedHashMap<String, AppEntry>(128)
            val infoMap = HashMap<String, LauncherActivityInfo>(128)
            val selfPkg = context.packageName

            val profiles = try {
                userManager.userProfiles
            } catch (_: Throwable) {
                listOf(Process.myUserHandle())
            }

            // Primary source: LauncherApps (supports MIUI Dual Apps / work profiles)
            for (profile in profiles) {
                val activities = try {
                    launcherApps.getActivityList(null, profile)
                } catch (_: Throwable) {
                    emptyList()
                }
                for (info in activities) {
                    val pkg = info.applicationInfo.packageName
                    if (pkg == selfPkg) continue
                    val entry = AppEntry(
                        packageName = pkg,
                        activityName = info.name,
                        label = info.label?.toString()?.trim().orEmpty().ifEmpty { pkg },
                        userHandle = info.user
                    )
                    loadedMap[entry.componentKey] = entry
                    infoMap[entry.componentKey] = info
                }
            }

            // Fallback via standard <queries> MAIN/LAUNCHER intent (works even before set as default Home)
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val pm = context.packageManager
            val resolved = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(mainIntent, 0)
                }
            } catch (_: Throwable) {
                emptyList()
            }
            val myUser = Process.myUserHandle()
            for (ri in resolved) {
                val actInfo = ri.activityInfo ?: continue
                val pkg = actInfo.packageName ?: continue
                if (pkg == selfPkg) continue
                val key = "$pkg/${actInfo.name}"
                if (key !in loadedMap) {
                    val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                    loadedMap[key] = AppEntry(
                        packageName = pkg,
                        activityName = actInfo.name,
                        label = label,
                        userHandle = myUser
                    )
                }
            }

            val loaded = loadedMap.values.sortedWith { a, b -> collator.compare(a.label, b.label) }

            synchronized(activityInfoMap) {
                activityInfoMap.clear()
                activityInfoMap.putAll(infoMap)
            }

            if (!prefs.initializedDefaults && loaded.isNotEmpty()) {
                seedRedmiDefaults(loaded)
            }

            _allApps.value = loaded
            _revision.value++

            // Warm up icon cache for home and dock apps on background thread
            val priorityKeys = (prefs.getDockKeys() + prefs.getPinnedHomeKeys()).toSet()
            loaded.filter { it.componentKey in priorityKeys }.forEach { loadIconSync(it, context) }
        }
    }

    /**
     * Automatically populates sensible Dock & Home favorites matching stock Redmi/MIUI 14 & Google apps.
     */
    private fun seedRedmiDefaults(apps: List<AppEntry>) {
        fun findByPackages(vararg candidates: String): AppEntry? {
            for (pkg in candidates) {
                val match = apps.firstOrNull { it.packageName == pkg }
                if (match != null) return match
            }
            return null
        }

        val dockCandidates = listOfNotNull(
            findByPackages("com.google.android.dialer", "com.android.contacts", "com.android.dialer"),
            findByPackages("com.google.android.apps.messaging", "com.android.mms"),
            findByPackages("com.android.chrome", "org.mozilla.firefox", "com.brave.browser", "com.mi.globalbrowser"),
            findByPackages("com.android.camera", "com.google.android.GoogleCamera"),
            findByPackages("com.whatsapp", "com.google.android.gm", "org.telegram.messenger")
        ).distinctBy { it.componentKey }.take(LauncherPrefs.MAX_DOCK_ITEMS)

        val dockSet = dockCandidates.map { it.componentKey }.toSet()

        val homeCandidates = listOfNotNull(
            findByPackages("com.android.vending"),
            findByPackages("com.android.settings"),
            findByPackages("com.miui.gallery", "com.google.android.apps.photos"),
            findByPackages("com.android.deskclock", "com.google.android.deskclock"),
            findByPackages("com.miui.notes", "com.google.android.keep"),
            findByPackages("com.miui.calculator", "com.google.android.calculator"),
            findByPackages("com.google.android.youtube"),
            findByPackages("com.google.android.apps.maps"),
            findByPackages("com.mi.android.globalFileexplorer", "com.google.android.apps.nbu.files"),
            findByPackages("com.spotify.music", "com.miui.player")
        ).distinctBy { it.componentKey }
            .filterNot { it.componentKey in dockSet }
            .take(10)

        prefs.setDockKeys(dockCandidates.map { it.componentKey })
        prefs.setPinnedHomeKeys(homeCandidates.map { it.componentKey })
        prefs.initializedDefaults = true
    }

    suspend fun getIcon(entry: AppEntry, themedContext: Context): Drawable =
        withContext(Dispatchers.IO) {
            loadIconSync(entry, themedContext)
        }

    fun getCachedIcon(entry: AppEntry): Drawable? {
        val cacheKey = "${entry.componentKey}:${prefs.monochromeIcons}"
        return iconCache.get(cacheKey)
    }

    private fun loadIconSync(entry: AppEntry, themedContext: Context): Drawable {
        val useMono = prefs.monochromeIcons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        val cacheKey = "${entry.componentKey}:$useMono"
        iconCache.get(cacheKey)?.let { return it }

        val info = synchronized(activityInfoMap) { activityInfoMap[entry.componentKey] }
        val rawIcon: Drawable = try {
            info?.getBadgedIcon(0) ?: context.packageManager.getActivityIcon(entry.componentName)
        } catch (_: Throwable) {
            try {
                context.packageManager.getApplicationIcon(entry.packageName)
            } catch (_: Throwable) {
                ColorDrawable(Color.DKGRAY)
            }
        }

        val finalIcon = if (useMono && rawIcon is AdaptiveIconDrawable) {
            buildMonochromeDrawable(rawIcon, themedContext) ?: rawIcon
        } else {
            rawIcon
        }

        iconCache.put(cacheKey, finalIcon)
        return finalIcon
    }

    private fun buildMonochromeDrawable(icon: AdaptiveIconDrawable, themedContext: Context): Drawable? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val mono = icon.monochrome?.mutate() ?: return null
        val bgColor = MaterialColors.getColor(
            themedContext,
            com.google.android.material.R.attr.colorPrimaryContainer,
            Color.parseColor("#242B3D")
        )
        val fgColor = MaterialColors.getColor(
            themedContext,
            com.google.android.material.R.attr.colorOnPrimaryContainer,
            Color.parseColor("#DCE6FF")
        )
        DrawableCompat.setTint(mono, fgColor)
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }
        val insetFg = InsetDrawable(mono, 0.14f)
        return LayerDrawable(arrayOf(bg, insetFg))
    }

    fun launchApp(entry: AppEntry): Boolean {
        return try {
            launcherApps.startMainActivity(entry.componentName, entry.userHandle, null, null)
            prefs.incrementLaunchCount(entry.componentKey)
            _revision.value++
            true
        } catch (_: Throwable) {
            try {
                val intent = context.packageManager.getLaunchIntentForPackage(entry.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    prefs.incrementLaunchCount(entry.componentKey)
                    _revision.value++
                    true
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun getVisibleDrawerApps(): List<AppEntry> {
        val hidden = prefs.getHiddenKeys()
        return _allApps.value.filterNot { it.componentKey in hidden }
    }

    fun getHiddenApps(): List<AppEntry> {
        val hidden = prefs.getHiddenKeys()
        return _allApps.value.filter { it.componentKey in hidden }
    }

    fun getDockApps(): List<AppEntry> {
        val map = _allApps.value.associateBy { it.componentKey }
        return prefs.getDockKeys().mapNotNull { map[it] }
    }

    fun getPinnedHomeApps(): List<AppEntry> {
        val map = _allApps.value.associateBy { it.componentKey }
        return prefs.getPinnedHomeKeys().mapNotNull { map[it] }
    }

    fun getMostUsedApps(limit: Int): List<AppEntry> {
        val counts = prefs.getLaunchCounts()
        if (counts.isEmpty()) return emptyList()
        val visibleMap = getVisibleDrawerApps().associateBy { it.componentKey }
        return counts.entries
            .sortedByDescending { it.value }
            .mapNotNull { visibleMap[it.key] }
            .take(limit)
    }

    fun searchApps(rawQuery: String): List<AppEntry> {
        val q = SearchMatcher.normalize(rawQuery)
        val visible = getVisibleDrawerApps()
        if (q.isEmpty()) return visible

        val counts = prefs.getLaunchCounts()
        return visible.mapNotNull { entry ->
            val baseScore = SearchMatcher.score(entry.normalizedLabel, q, entry.packageName)
                ?: return@mapNotNull null
            val usageBoost = (counts[entry.componentKey] ?: 0).coerceAtMost(40)
            entry to (baseScore + usageBoost)
        }.sortedWith(
            compareByDescending<Pair<AppEntry, Int>> { it.second }
                .thenBy { it.first.label.lowercase(Locale.ROOT) }
        ).map { it.first }
    }
}
