package com.paulow.veloxlauncher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.BatteryManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.paulow.veloxlauncher.R
import com.paulow.veloxlauncher.VeloxApplication
import com.paulow.veloxlauncher.data.AppEntry
import com.paulow.veloxlauncher.data.AppRepository
import com.paulow.veloxlauncher.data.LauncherPrefs
import com.paulow.veloxlauncher.databinding.ActivityHomeBinding
import com.paulow.veloxlauncher.service.VeloxAccessibilityService
import com.paulow.veloxlauncher.util.MiuiHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class HomeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHomeBinding
    private lateinit var prefs: LauncherPrefs
    private lateinit var repository: AppRepository

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var homeAdapter: AppGridAdapter
    private lateinit var drawerAdapter: AppGridAdapter
    private lateinit var homeLayoutManager: GridLayoutManager
    private lateinit var drawerLayoutManager: GridLayoutManager
    private lateinit var homeGestureDetector: GestureDetector

    private var isDrawerOpen = false
    private var currentDrawerApps: List<AppEntry> = emptyList()
    private var letterIndexMap: Map<String, Int> = emptyMap()
    private var lastGridColumns: Int = 5
    private var lastMonochromeSetting: Boolean = false

    private var systemTopInset = 0
    private var systemBottomInset = 0

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            if (level >= 0 && scale > 0) {
                val pct = (level * 100) / scale
                binding.statBattery.text = if (isCharging) "$pct% ⚡" else "$pct%"
            }
        }
    }

    private val dateTickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateDateAndTelemetry()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val app = application as VeloxApplication
        prefs = app.prefs
        repository = app.repository

        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        lastGridColumns = prefs.gridColumns
        lastMonochromeSetting = prefs.monochromeIcons

        setupWindowInsets()
        setupHomeWidget()
        setupAdapters()
        setupHomeGestures()
        setupDrawerInteractions()
        setupBackNavigation()
        observeApps()
        applyPreferencesToUi()
    }

    override fun onResume() {
        super.onResume()
        applyPreferencesToUi()
        updateDateAndTelemetry()
        updateSetupDotIndicator()
        registerSystemReceivers()
    }

    override fun onPause() {
        super.onPause()
        unregisterSystemReceivers()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home while drawer is open smoothly returns to Home screen
        if (isDrawerOpen) {
            closeDrawer()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
    }

    private fun registerSystemReceivers() {
        try {
            registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val dateFilter = IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            registerReceiver(dateTickReceiver, dateFilter)
        } catch (_: Throwable) {
            // Safe ignore
        }
    }

    private fun unregisterSystemReceivers() {
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Throwable) {
        }
        try {
            unregisterReceiver(dateTickReceiver)
        } catch (_: Throwable) {
        }
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            systemTopInset = sysBars.top
            systemBottomInset = sysBars.bottom

            val sidePx = dpToPx(18)
            binding.homeLayer.setPadding(
                sidePx,
                systemTopInset + dpToPx(6),
                sidePx,
                systemBottomInset + dpToPx(6)
            )

            binding.drawerContainer.setPadding(
                0,
                systemTopInset,
                0,
                maxOf(systemBottomInset, ime.bottom)
            )
            insets
        }
    }

    private fun setupHomeWidget() {
        binding.homeClock.setOnClickListener { MiuiHelper.openClockApp(this) }
        binding.homeDate.setOnClickListener { MiuiHelper.openCalendarApp(this) }
        binding.statsRow.setOnClickListener { MiuiHelper.openStorageSettings(this) }

        binding.homeSearchBar.setOnClickListener {
            openDrawer(focusSearch = true)
        }
        binding.homeSettingsButton.setOnClickListener {
            openSettings()
        }
        binding.drawerSettingsBtn.setOnClickListener {
            openSettings()
        }
    }

    private fun setupAdapters() {
        val cols = prefs.gridColumns

        homeAdapter = AppGridAdapter(
            repository = repository,
            scope = uiScope,
            themedContext = this,
            showLabels = prefs.showHomeLabels,
            onAppClick = ::launchAppFromUi,
            onAppLongClick = ::showAppActionsSheet
        )
        homeLayoutManager = GridLayoutManager(this, cols)
        binding.homeGridRecycler.apply {
            layoutManager = homeLayoutManager
            adapter = homeAdapter
            setHasFixedSize(false)
            itemAnimator = null
            setItemViewCacheSize(20)
        }

        drawerAdapter = AppGridAdapter(
            repository = repository,
            scope = uiScope,
            themedContext = this,
            showLabels = true,
            onAppClick = ::launchAppFromUi,
            onAppLongClick = ::showAppActionsSheet
        )
        drawerLayoutManager = GridLayoutManager(this, cols)
        binding.drawerRecycler.apply {
            layoutManager = drawerLayoutManager
            adapter = drawerAdapter
            setHasFixedSize(true)
            setItemViewCacheSize(32)
            recycledViewPool.setMaxRecycledViews(0, 40)
            itemAnimator = null
        }
    }

    private fun setupHomeGestures() {
        homeGestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (!isDrawerOpen && prefs.doubleTapLock) {
                        triggerLockScreen()
                        return true
                    }
                    return false
                }

                override fun onLongPress(e: MotionEvent) {
                    if (!isDrawerOpen) {
                        binding.rootContainer.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showHomeOptionsDialog()
                    }
                }

                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    if (isDrawerOpen || e1 == null) return false
                    val dy = e2.y - e1.y
                    val dx = e2.x - e1.x
                    if (abs(dy) > abs(dx) * 1.15f && abs(dy) > dpToPx(42)) {
                        if (dy < 0 && velocityY < -250f) {
                            openDrawer(focusSearch = prefs.autoKeyboard)
                            return true
                        } else if (dy > 0 && velocityY > 250f && prefs.swipeDownNotifications) {
                            triggerNotificationShade()
                            return true
                        }
                    }
                    return false
                }
            }
        )

        val gestureTouchListener = View.OnTouchListener { _, event ->
            if (!isDrawerOpen) {
                homeGestureDetector.onTouchEvent(event)
            }
            false
        }

        binding.homeLayer.setOnTouchListener(gestureTouchListener)
        binding.homeCenterArea.setOnTouchListener(gestureTouchListener)

        // Intercept vertical flings over the home grid so swipe-up/swipe-down works seamlessly anywhere
        binding.homeGridRecycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                homeGestureDetector.onTouchEvent(e)
                return false
            }
        })
    }

    private fun setupDrawerInteractions() {
        // Drag down on top drawer handle to close
        var dragStartY = 0f
        binding.drawerHeaderTouchArea.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = (event.rawY - dragStartY).coerceAtLeast(0f)
                    binding.drawerContainer.translationY = delta
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val delta = event.rawY - dragStartY
                    if (delta > dpToPx(72)) {
                        closeDrawer()
                    } else {
                        animateDrawerTo(0f)
                    }
                    true
                }
                else -> false
            }
        }

        // Pull down when RecyclerView is at the very top to dismiss drawer
        var rvDownY = 0f
        binding.drawerRecycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> rvDownY = e.rawY
                    MotionEvent.ACTION_MOVE -> {
                        val dy = e.rawY - rvDownY
                        if (dy > dpToPx(84) && !rv.canScrollVertically(-1)) {
                            closeDrawer()
                            return true
                        }
                    }
                }
                return false
            }
        })

        // Instant Search TextWatcher
        binding.drawerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty()
                binding.drawerSearchClear.isVisible = query.isNotEmpty()
                applyDrawerFilter(query, allowAutoLaunch = true)
            }
        })

        binding.drawerSearchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH) {
                val top = currentDrawerApps.firstOrNull()
                if (top != null) {
                    launchAppFromUi(top)
                    return@setOnEditorActionListener true
                }
            }
            false
        }

        binding.drawerSearchClear.setOnClickListener {
            binding.drawerSearchInput.setText("")
        }

        // Right-edge 120Hz Alphabet Fast Scroller
        binding.alphabetScroller.onLetterSelected = { letter ->
            binding.fastScrollBubble.text = letter
            binding.fastScrollBubble.isVisible = true
            val pos = letterIndexMap[letter]
            if (pos != null) {
                drawerLayoutManager.scrollToPositionWithOffset(pos, 0)
            }
        }
        binding.alphabetScroller.onScrubFinished = {
            binding.fastScrollBubble.isVisible = false
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isDrawerOpen) {
                    if (binding.drawerSearchInput.text.isNotEmpty()) {
                        binding.drawerSearchInput.setText("")
                    } else {
                        closeDrawer()
                    }
                }
                // On Home screen, swallow back press (standard Android launcher behavior)
            }
        })
    }

    private fun observeApps() {
        uiScope.launch {
            combine(repository.allApps, repository.revision) { apps, _ -> apps }
                .collect {
                    renderHomeAndDock()
                    applyDrawerFilter(
                        binding.drawerSearchInput.text?.toString().orEmpty(),
                        allowAutoLaunch = false
                    )
                }
        }
    }

    private fun renderHomeAndDock() {
        val homeApps = repository.getPinnedHomeApps()
        homeAdapter.submitList(homeApps)
        binding.homeEmptyHint.isVisible = homeApps.isEmpty()

        val dockApps = repository.getDockApps()
        renderDockRow(dockApps)
        renderMostUsedRow()
    }

    private fun renderDockRow(dockApps: List<AppEntry>) {
        val container = binding.dockContainer
        container.removeAllViews()
        if (dockApps.isEmpty()) {
            container.isVisible = false
            return
        }
        container.isVisible = true
        val iconSize = dpToPx(48)
        for (entry in dockApps) {
            val slot = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
                gravity = android.view.Gravity.CENTER
                isClickable = true
                isFocusable = true
                val attrs = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackgroundBorderless))
                background = attrs.getDrawable(0)
                attrs.recycle()
            }
            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = entry.label
            }
            val cached = repository.getCachedIcon(entry)
            if (cached != null) {
                iv.setImageDrawable(cached)
            } else {
                uiScope.launch {
                    iv.setImageDrawable(repository.getIcon(entry, this@HomeActivity))
                }
            }
            slot.addView(iv)
            slot.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }
                false
            }
            slot.setOnClickListener { launchAppFromUi(entry) }
            slot.setOnLongClickListener {
                showAppActionsSheet(entry)
                true
            }
            container.addView(slot)
        }
    }

    private fun renderMostUsedRow() {
        val query = binding.drawerSearchInput.text?.toString().orEmpty()
        val mostUsed = repository.getMostUsedApps(prefs.gridColumns)
        if (query.isNotEmpty() || mostUsed.isEmpty()) {
            binding.mostUsedSection.isVisible = false
            return
        }
        binding.mostUsedSection.isVisible = true
        binding.mostUsedRow.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (entry in mostUsed) {
            val itemView = inflater.inflate(R.layout.item_app_icon, binding.mostUsedRow, false)
            itemView.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
            val icon = itemView.findViewById<ImageView>(R.id.appIcon)
            val label = itemView.findViewById<TextView>(R.id.appLabel)
            label.text = entry.label
            val cached = repository.getCachedIcon(entry)
            if (cached != null) {
                icon.setImageDrawable(cached)
            } else {
                uiScope.launch {
                    icon.setImageDrawable(repository.getIcon(entry, this@HomeActivity))
                }
            }
            itemView.setOnClickListener { launchAppFromUi(entry) }
            itemView.setOnLongClickListener {
                showAppActionsSheet(entry)
                true
            }
            binding.mostUsedRow.addView(itemView)
        }
    }

    private fun applyDrawerFilter(query: String, allowAutoLaunch: Boolean) {
        val results = repository.searchApps(query)
        currentDrawerApps = results
        drawerAdapter.submitList(results)

        binding.drawerEmptyText.isVisible = results.isEmpty()
        val isSearching = query.isNotBlank()
        binding.alphabetScroller.isVisible = !isSearching && results.size > 12
        binding.mostUsedSection.isVisible = !isSearching && repository.getMostUsedApps(1).isNotEmpty()

        if (!isSearching) {
            val index = LinkedHashMap<String, Int>()
            results.forEachIndexed { idx, app ->
                index.putIfAbsent(app.firstLetter, idx)
            }
            letterIndexMap = index
            binding.alphabetScroller.setAvailableLetters(index.keys.toList())
        }

        // 1-tap / zero-tap instant launch when query uniquely identifies 1 app
        if (allowAutoLaunch && prefs.autoLaunchSingle && query.trim().length >= 2 && results.size == 1) {
            launchAppFromUi(results.first())
        }
    }

    private fun launchAppFromUi(entry: AppEntry) {
        hideKeyboard()
        val launched = repository.launchApp(entry)
        if (!launched) {
            Toast.makeText(this, entry.label, Toast.LENGTH_SHORT).show()
        }
        if (isDrawerOpen) {
            binding.drawerSearchInput.setText("")
            closeDrawer(immediate = true)
        }
    }

    private fun openDrawer(focusSearch: Boolean) {
        if (isDrawerOpen) {
            if (focusSearch) showKeyboardOnSearch()
            return
        }
        isDrawerOpen = true
        binding.drawerContainer.visibility = View.VISIBLE
        binding.drawerContainer.alpha = 0.25f
        val startOffset = (binding.rootContainer.height.takeIf { it > 0 } ?: 1600) * 0.28f
        binding.drawerContainer.translationY = startOffset

        binding.drawerContainer.animate()
            .alpha(1f)
            .setDuration(150)
            .start()

        animateDrawerTo(0f)

        binding.homeLayer.animate()
            .alpha(0.35f)
            .scaleX(0.96f)
            .scaleY(0.96f)
            .setDuration(160)
            .start()

        if (focusSearch) {
            binding.drawerSearchInput.postDelayed({ showKeyboardOnSearch() }, 90)
        }
    }

    private fun closeDrawer(immediate: Boolean = false) {
        if (!isDrawerOpen) return
        isDrawerOpen = false
        hideKeyboard()
        binding.fastScrollBubble.isVisible = false
        if (binding.drawerSearchInput.text.isNotEmpty()) {
            binding.drawerSearchInput.setText("")
        }
        binding.drawerRecycler.scrollToPosition(0)

        if (immediate) {
            binding.drawerContainer.visibility = View.GONE
            binding.drawerContainer.translationY = 0f
            binding.homeLayer.alpha = 1f
            binding.homeLayer.scaleX = 1f
            binding.homeLayer.scaleY = 1f
            return
        }

        val targetY = (binding.rootContainer.height.takeIf { it > 0 } ?: 1600) * 0.25f
        binding.drawerContainer.animate()
            .translationY(targetY)
            .alpha(0f)
            .setDuration(160)
            .withEndAction {
                binding.drawerContainer.visibility = View.GONE
                binding.drawerContainer.translationY = 0f
            }
            .start()

        binding.homeLayer.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(160)
            .start()
    }

    private fun animateDrawerTo(targetY: Float) {
        SpringAnimation(binding.drawerContainer, DynamicAnimation.TRANSLATION_Y, targetY).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            start()
        }
    }

    private fun showKeyboardOnSearch() {
        binding.drawerSearchInput.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(binding.drawerSearchInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.drawerSearchInput.windowToken, 0)
        binding.drawerSearchInput.clearFocus()
    }

    private fun triggerLockScreen() {
        val locked = VeloxAccessibilityService.lockScreen()
        if (!locked) {
            showAccessibilityPromptDialog()
        }
    }

    private fun triggerNotificationShade() {
        val ok = MiuiHelper.expandNotificationShade(this)
        if (!ok) {
            showAccessibilityPromptDialog()
        }
    }

    private fun showAccessibilityPromptDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.accessibility_needed_title)
            .setMessage(R.string.accessibility_needed_message)
            .setPositiveButton(R.string.open_accessibility_settings) { _, _ ->
                MiuiHelper.openAccessibilitySettings(this)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showHomeOptionsDialog() {
        val items = arrayOf(
            getString(R.string.action_change_wallpaper),
            getString(R.string.action_launcher_settings),
            getString(R.string.action_miui_assistant)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.app_name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> MiuiHelper.openWallpaperPicker(this)
                    1, 2 -> openSettings()
                }
            }
            .show()
    }

    private fun showAppActionsSheet(entry: AppEntry) {
        val dialog = BottomSheetDialog(this)
        val view = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_app_actions, null)
        dialog.setContentView(view)

        val iconView = view.findViewById<ImageView>(R.id.sheetAppIcon)
        val nameView = view.findViewById<TextView>(R.id.sheetAppName)
        val pkgView = view.findViewById<TextView>(R.id.sheetAppPackage)
        val pinHomeBtn = view.findViewById<TextView>(R.id.actionPinHome)
        val pinDockBtn = view.findViewById<TextView>(R.id.actionPinDock)
        val hideBtn = view.findViewById<TextView>(R.id.actionHideApp)
        val infoBtn = view.findViewById<TextView>(R.id.actionAppInfo)
        val uninstallBtn = view.findViewById<TextView>(R.id.actionUninstall)

        nameView.text = entry.label
        pkgView.text = entry.packageName
        repository.getCachedIcon(entry)?.let { iconView.setImageDrawable(it) } ?: uiScope.launch {
            iconView.setImageDrawable(repository.getIcon(entry, this@HomeActivity))
        }

        val pinnedHome = prefs.getPinnedHomeKeys()
        val isPinnedHome = entry.componentKey in pinnedHome
        pinHomeBtn.setText(if (isPinnedHome) R.string.action_unpin_home else R.string.action_pin_home)

        val dockKeys = prefs.getDockKeys()
        val isInDock = entry.componentKey in dockKeys
        pinDockBtn.setText(if (isInDock) R.string.action_unpin_dock else R.string.action_pin_dock)

        pinHomeBtn.setOnClickListener {
            val updated = pinnedHome.toMutableList()
            if (isPinnedHome) {
                updated.remove(entry.componentKey)
                Toast.makeText(this, R.string.removed_from_home, Toast.LENGTH_SHORT).show()
            } else {
                updated.add(entry.componentKey)
                Toast.makeText(this, R.string.pinned_to_home, Toast.LENGTH_SHORT).show()
            }
            prefs.setPinnedHomeKeys(updated)
            repository.notifyLayoutChanged()
            dialog.dismiss()
        }

        pinDockBtn.setOnClickListener {
            val updated = dockKeys.toMutableList()
            if (isInDock) {
                updated.remove(entry.componentKey)
                prefs.setDockKeys(updated)
                repository.notifyLayoutChanged()
                Toast.makeText(this, R.string.removed_from_dock, Toast.LENGTH_SHORT).show()
            } else if (updated.size >= LauncherPrefs.MAX_DOCK_ITEMS) {
                Toast.makeText(this, R.string.dock_full_message, Toast.LENGTH_SHORT).show()
            } else {
                updated.add(entry.componentKey)
                prefs.setDockKeys(updated)
                repository.notifyLayoutChanged()
                Toast.makeText(this, R.string.pinned_to_dock, Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }

        hideBtn.setOnClickListener {
            val hidden = prefs.getHiddenKeys().toMutableSet()
            hidden.add(entry.componentKey)
            prefs.setHiddenKeys(hidden)
            // Also remove from home/dock if hidden
            prefs.setPinnedHomeKeys(pinnedHome.filterNot { it == entry.componentKey })
            prefs.setDockKeys(dockKeys.filterNot { it == entry.componentKey })
            repository.notifyLayoutChanged()
            Toast.makeText(this, R.string.app_hidden_toast, Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        infoBtn.setOnClickListener {
            dialog.dismiss()
            MiuiHelper.openAppInfo(this, entry.packageName)
        }

        uninstallBtn.setOnClickListener {
            dialog.dismiss()
            MiuiHelper.requestUninstall(this, entry.packageName)
        }

        dialog.show()
    }

    private fun applyPreferencesToUi() {
        val amoled = prefs.amoledMode
        if (amoled) {
            binding.rootContainer.setBackgroundColor(Color.BLACK)
            binding.statsRow.setBackgroundResource(R.drawable.bg_amoled_pill)
            binding.homeSearchBar.setBackgroundResource(R.drawable.bg_amoled_pill)
            binding.dockContainer.setBackgroundResource(R.drawable.bg_amoled_dock)
            binding.drawerContainer.setBackgroundResource(R.drawable.bg_drawer_sheet_amoled)
            binding.drawerSearchCard.setBackgroundResource(R.drawable.bg_amoled_pill)
        } else {
            binding.rootContainer.setBackgroundResource(R.drawable.bg_scrim_home)
            binding.statsRow.setBackgroundResource(R.drawable.bg_glass_pill)
            binding.homeSearchBar.setBackgroundResource(R.drawable.bg_glass_pill)
            binding.dockContainer.setBackgroundResource(R.drawable.bg_glass_dock)
            binding.drawerContainer.setBackgroundResource(R.drawable.bg_drawer_sheet)
            binding.drawerSearchCard.setBackgroundResource(R.drawable.bg_glass_pill)
        }

        binding.statsRow.isVisible = prefs.showSystemStats
        homeAdapter.setShowLabels(prefs.showHomeLabels)

        val cols = prefs.gridColumns
        if (cols != lastGridColumns) {
            lastGridColumns = cols
            homeLayoutManager.spanCount = cols
            drawerLayoutManager.spanCount = cols
            renderMostUsedRow()
        }

        if (prefs.monochromeIcons != lastMonochromeSetting) {
            lastMonochromeSetting = prefs.monochromeIcons
            repository.clearIconCache()
            homeAdapter.notifyDataSetChanged()
            drawerAdapter.notifyDataSetChanged()
            renderHomeAndDock()
        }
    }

    private fun updateDateAndTelemetry() {
        val locale = Locale.getDefault()
        val rawDate = SimpleDateFormat("EEEE d MMMM", locale).format(Date())
        binding.homeDate.text = rawDate.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(locale) else it.toString()
        }

        val stats = MiuiHelper.readSystemStats(this)
        binding.statStorage.text = String.format(locale, "%.1f Go libres", stats.storageFreeGb)
        val storageColor = when {
            stats.storageFreeGb < 5.0 -> ContextCompat.getColor(this, R.color.velox_danger)
            stats.storageFreeGb < 10.0 -> ContextCompat.getColor(this, R.color.velox_warn)
            else -> ContextCompat.getColor(this, R.color.velox_text_primary)
        }
        binding.statStorage.setTextColor(storageColor)

        binding.statRam.text = String.format(locale, "%.1f Go RAM", stats.ramFreeGb)
    }

    private fun updateSetupDotIndicator() {
        val needsSetup = !MiuiHelper.isDefaultLauncher(this) ||
            !VeloxAccessibilityService.isEnabled(this)
        binding.miuiSetupDot.isVisible = needsSetup
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}
