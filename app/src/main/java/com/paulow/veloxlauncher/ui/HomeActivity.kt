package com.paulow.veloxlauncher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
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
import androidx.core.view.WindowInsetsControllerCompat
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
import com.paulow.veloxlauncher.data.AppCategory
import com.paulow.veloxlauncher.data.AppEntry
import com.paulow.veloxlauncher.data.AppFolder
import com.paulow.veloxlauncher.data.AppRepository
import com.paulow.veloxlauncher.data.LauncherPrefs
import com.paulow.veloxlauncher.data.MathEvaluator
import com.paulow.veloxlauncher.databinding.ActivityHomeBinding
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

    private lateinit var homeAdapter: HomeGridAdapter
    private lateinit var drawerAdapter: AppGridAdapter
    private lateinit var folderAdapter: AppGridAdapter
    private lateinit var homeLayoutManager: GridLayoutManager
    private lateinit var drawerLayoutManager: GridLayoutManager
    private lateinit var homeGestureDetector: GestureDetector

    private var isDrawerOpen = false
    private var isHubOpen = false
    private var isAmoledSleepOpen = false
    private var openFolderId: String? = null

    private var selectedCategory: AppCategory = AppCategory.ALL
    private var currentDrawerApps: List<AppEntry> = emptyList()
    private var currentCalcResult: String? = null
    private var letterIndexMap: Map<String, Int> = emptyMap()

    private var lastGridColumns: Int = 5
    private var lastMonochromeSetting: Boolean = false
    private var lastBatteryPct: Int = -1
    private var lastBatteryTempC: Float = 0f
    private var lastBatteryCharging: Boolean = false

    private var systemTopInset = 0
    private var systemBottomInset = 0

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            lastBatteryCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            lastBatteryTempC = tempTenths / 10f
            if (level >= 0 && scale > 0) {
                lastBatteryPct = (level * 100) / scale
                binding.statBattery.text = if (lastBatteryCharging) "$lastBatteryPct% ⚡" else "$lastBatteryPct%"
                updateHubBatteryLabel()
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
        setupGesturePill()
        setupDrawerInteractions()
        setupCategoryChips()
        setupVeloxHub()
        setupFolderModal()
        setupAmoledSleepOverlay()
        setupBackNavigation()
        observeApps()
        applyPreferencesToUi()
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveNavigationMode()
        applyPreferencesToUi()
        updateDateAndTelemetry()
        updateSetupDotIndicator()
        registerSystemReceivers()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveNavigationMode()
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterSystemReceivers()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        when {
            isAmoledSleepOpen -> closeAmoledSleep()
            openFolderId != null -> closeFolderModal()
            isDrawerOpen -> closeDrawer()
            isHubOpen -> closeHub()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        uiScope.cancel()
    }

    private fun applyImmersiveNavigationMode() {
        val controller = WindowInsetsControllerCompat(window, binding.rootContainer)
        if (prefs.immersiveFullscreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } else {
            controller.show(WindowInsetsCompat.Type.navigationBars())
        }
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
            systemBottomInset = if (prefs.immersiveFullscreen) 0 else sysBars.bottom

            val sidePx = dpToPx(18)
            binding.homeLayer.setPadding(
                sidePx,
                systemTopInset + dpToPx(6),
                sidePx,
                systemBottomInset + dpToPx(4)
            )
            binding.hubContainer.setPadding(
                sidePx,
                systemTopInset + dpToPx(8),
                sidePx,
                maxOf(systemBottomInset, ime.bottom) + dpToPx(16)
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

        binding.homeHubButton.setOnClickListener { openHub() }
        binding.homeSearchBar.setOnClickListener { openDrawer(focusSearch = true) }
        binding.homeSettingsButton.setOnClickListener { openSettings() }
        binding.drawerSettingsBtn.setOnClickListener { openSettings() }
    }

    private fun setupAdapters() {
        val cols = prefs.gridColumns
        val iconDp = iconSizeDpForMode(prefs.iconSizeMode)

        homeAdapter = HomeGridAdapter(
            repository = repository,
            scope = uiScope,
            themedContext = this,
            showLabels = prefs.showHomeLabels,
            iconSizeDp = iconDp,
            onAppClick = ::launchAppFromUi,
            onAppLongClick = { showAppActionsSheet(it, insideFolderId = null) },
            onFolderClick = { folder, apps -> openFolderModal(folder, apps) },
            onFolderLongClick = ::showFolderOptionsDialog
        )
        homeLayoutManager = GridLayoutManager(this, cols)
        binding.homeGridRecycler.apply {
            layoutManager = homeLayoutManager
            adapter = homeAdapter
            setHasFixedSize(false)
            itemAnimator = null
            setItemViewCacheSize(24)
        }

        drawerAdapter = AppGridAdapter(
            repository = repository,
            scope = uiScope,
            themedContext = this,
            showLabels = true,
            iconSizeDp = iconDp,
            onAppClick = ::launchAppFromUi,
            onAppLongClick = { showAppActionsSheet(it, insideFolderId = null) }
        )
        drawerLayoutManager = GridLayoutManager(this, cols)
        binding.drawerRecycler.apply {
            layoutManager = drawerLayoutManager
            adapter = drawerAdapter
            setHasFixedSize(true)
            setItemViewCacheSize(36)
            recycledViewPool.setMaxRecycledViews(0, 44)
            itemAnimator = null
        }

        folderAdapter = AppGridAdapter(
            repository = repository,
            scope = uiScope,
            themedContext = this,
            showLabels = true,
            iconSizeDp = iconDp,
            onAppClick = { entry ->
                closeFolderModal()
                launchAppFromUi(entry)
            },
            onAppLongClick = { entry -> showAppActionsSheet(entry, insideFolderId = openFolderId) }
        )
        binding.folderAppsRecycler.apply {
            layoutManager = GridLayoutManager(this@HomeActivity, 3)
            adapter = folderAdapter
            itemAnimator = null
        }
    }

    private fun setupHomeGestures() {
        homeGestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (!isAnyOverlayOpen()) {
                        triggerDoubleTapAction()
                        return true
                    }
                    return false
                }

                override fun onLongPress(e: MotionEvent) {
                    if (!isAnyOverlayOpen()) {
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
                    if (isAnyOverlayOpen() || e1 == null) return false
                    val dy = e2.y - e1.y
                    val dx = e2.x - e1.x

                    // Vertical gestures: Swipe Up -> Drawer, Swipe Down -> Notifications
                    if (abs(dy) > abs(dx) * 1.15f && abs(dy) > dpToPx(38)) {
                        if (dy < 0 && velocityY < -220f) {
                            openDrawer(focusSearch = prefs.autoKeyboard)
                            return true
                        } else if (dy > 0 && velocityY > 220f && prefs.swipeDownNotifications) {
                            MiuiHelper.expandNotificationShade(this@HomeActivity)
                            return true
                        }
                    }

                    // Horizontal gesture: Swipe Right -> Velox Hub (Minus-One Dashboard)
                    if (abs(dx) > abs(dy) * 1.25f && dx > dpToPx(56) && velocityX > 260f) {
                        openHub()
                        return true
                    }
                    return false
                }
            }
        )

        val gestureTouchListener = View.OnTouchListener { _, event ->
            if (!isAnyOverlayOpen()) {
                homeGestureDetector.onTouchEvent(event)
            }
            false
        }

        binding.homeLayer.setOnTouchListener(gestureTouchListener)
        binding.homeCenterArea.setOnTouchListener(gestureTouchListener)

        binding.homeGridRecycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                if (!isAnyOverlayOpen()) homeGestureDetector.onTouchEvent(e)
                return false
            }
        })
    }

    private fun setupGesturePill() {
        var pillDownY = 0f
        binding.gesturePillBar.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pillDownY = event.rawY
                    v.animate().scaleX(1.08f).setDuration(80).start()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).setDuration(100).start()
                    val dy = event.rawY - pillDownY
                    if (dy < -dpToPx(24) || abs(dy) < dpToPx(12)) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        openDrawer(focusSearch = prefs.autoKeyboard)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun setupDrawerInteractions() {
        var dragStartY = 0f
        var dragStartX = 0f
        binding.drawerHeaderTouchArea.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartY = event.rawY
                    dragStartX = event.rawX
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val delta = (event.rawY - dragStartY).coerceAtLeast(0f)
                    binding.drawerContainer.translationY = delta
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val delta = event.rawY - dragStartY
                    val dx = abs(event.rawX - dragStartX)
                    if (delta > dpToPx(64) || dx > dpToPx(96)) {
                        closeDrawer()
                    } else {
                        animateDrawerTo(0f)
                    }
                    true
                }
                else -> false
            }
        }

        // Edge-swipe back or pull-down at top of RecyclerView to dismiss drawer without buttons
        var rvDownY = 0f
        var rvDownX = 0f
        binding.drawerRecycler.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        rvDownY = e.rawY
                        rvDownX = e.rawX
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dy = e.rawY - rvDownY
                        val dx = e.rawX - rvDownX
                        if (dy > dpToPx(84) && !rv.canScrollVertically(-1)) {
                            closeDrawer()
                            return true
                        }
                        // Buttonless left-edge swipe back
                        if (rvDownX < dpToPx(28) && dx > dpToPx(72) && abs(dy) < dpToPx(48)) {
                            closeDrawer()
                            return true
                        }
                    }
                }
                return false
            }
        })

        // Instant Search + Calculator TextWatcher
        binding.drawerSearchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty()
                binding.drawerSearchClear.isVisible = query.isNotEmpty()
                updateCalculatorCard(query)
                applyDrawerFilter(query, allowAutoLaunch = true)
            }
        })

        binding.calcResultCard.setOnClickListener {
            val value = currentCalcResult ?: return@setOnClickListener
            MiuiHelper.copyToClipboard(this, "Velox Calcul", value)
            Toast.makeText(this, getString(R.string.copied_result, value), Toast.LENGTH_SHORT).show()
        }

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

        binding.alphabetScroller.onLetterSelected = { letter ->
            binding.fastScrollBubble.text = letter
            binding.fastScrollBubble.isVisible = true
            letterIndexMap[letter]?.let { drawerLayoutManager.scrollToPositionWithOffset(it, 0) }
        }
        binding.alphabetScroller.onScrubFinished = {
            binding.fastScrollBubble.isVisible = false
        }
    }

    private fun setupCategoryChips() {
        renderCategoryChips()
    }

    private fun renderCategoryChips() {
        val row = binding.categoryChipsRow
        row.removeAllViews()
        val padH = dpToPx(14)
        val padV = dpToPx(7)
        val marginEnd = dpToPx(8)
        for (cat in AppCategory.entries) {
            val selected = cat == selectedCategory
            val chip = TextView(this).apply {
                text = cat.labelFr
                textSize = 12.5f
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
                setTextColor(
                    if (selected) Color.parseColor("#0C101C")
                    else ContextCompat.getColor(this@HomeActivity, R.color.velox_text_primary)
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    this.marginEnd = marginEnd
                }
                setOnClickListener {
                    if (selectedCategory != cat) {
                        selectedCategory = cat
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        renderCategoryChips()
                        applyDrawerFilter(
                            binding.drawerSearchInput.text?.toString().orEmpty(),
                            allowAutoLaunch = false
                        )
                        binding.drawerRecycler.scrollToPosition(0)
                    }
                }
            }
            row.addView(chip)
        }
    }

    private fun updateCalculatorCard(query: String) {
        val evaluated = MathEvaluator.evaluate(query)
        currentCalcResult = evaluated
        if (evaluated != null) {
            binding.calcResultCard.isVisible = true
            binding.calcResultValue.text = "= $evaluated"
        } else {
            binding.calcResultCard.isVisible = false
        }
    }

    private fun setupVeloxHub() {
        binding.btnCloseHub.setOnClickListener { closeHub() }
        binding.hubBtnWifi.setOnClickListener { MiuiHelper.openWifiSettings(this) }
        binding.hubBtnBluetooth.setOnClickListener { MiuiHelper.openBluetoothSettings(this) }
        binding.hubBtnDisplay.setOnClickListener { MiuiHelper.openDisplaySettings(this) }
        binding.hubBtnStorage.setOnClickListener { MiuiHelper.openStorageSettings(this) }

        binding.hubNoteInput.setText(prefs.hubQuickNote)
        binding.hubNoteInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                prefs.hubQuickNote = s?.toString().orEmpty()
            }
        })

        // Swipe left anywhere on Hub to dismiss smoothly back to Home
        var downX = 0f
        var downY = 0f
        binding.hubContainer.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                }
                MotionEvent.ACTION_UP -> {
                    val dx = e.rawX - downX
                    val dy = abs(e.rawY - downY)
                    if (dx < -dpToPx(72) && dy < dpToPx(64)) {
                        closeHub()
                    }
                }
            }
            false
        }
    }

    private fun setupFolderModal() {
        binding.folderOverlay.setOnClickListener { closeFolderModal() }
        binding.btnCloseFolder.setOnClickListener { closeFolderModal() }
        binding.btnFolderRename.setOnClickListener {
            val id = openFolderId ?: return@setOnClickListener
            val folder = prefs.getFolders().firstOrNull { it.id == id } ?: return@setOnClickListener
            promptRenameFolder(folder)
        }
    }

    private fun setupAmoledSleepOverlay() {
        binding.amoledSleepOverlay.setOnClickListener { closeAmoledSleep() }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    isAmoledSleepOpen -> closeAmoledSleep()
                    openFolderId != null -> closeFolderModal()
                    isHubOpen -> closeHub()
                    isDrawerOpen -> {
                        if (binding.drawerSearchInput.text.isNotEmpty()) {
                            binding.drawerSearchInput.setText("")
                        } else {
                            closeDrawer()
                        }
                    }
                }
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
                    refreshOpenFolderIfVisible()
                }
        }
    }

    private fun renderHomeAndDock() {
        val homeItems = repository.getHomeItems()
        homeAdapter.submitList(homeItems)
        binding.homeEmptyHint.isVisible = homeItems.isEmpty()

        renderDockRow(repository.getDockApps())
        renderMostUsedRow()
        renderHubFrequentRow()
    }

    private fun renderDockRow(dockApps: List<AppEntry>) {
        val container = binding.dockContainer
        container.removeAllViews()
        if (dockApps.isEmpty()) {
            container.isVisible = false
            return
        }
        container.isVisible = true
        val iconSize = dpToPx(iconSizeDpForMode(prefs.iconSizeMode).coerceAtMost(50))
        for (entry in dockApps) {
            val slot = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
                gravity = Gravity.CENTER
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
                showAppActionsSheet(entry, insideFolderId = null)
                true
            }
            container.addView(slot)
        }
    }

    private fun renderMostUsedRow() {
        val query = binding.drawerSearchInput.text?.toString().orEmpty()
        val mostUsed = repository.getMostUsedApps(prefs.gridColumns)
        if (query.isNotEmpty() || selectedCategory != AppCategory.ALL || mostUsed.isEmpty()) {
            binding.mostUsedSection.isVisible = false
            return
        }
        binding.mostUsedSection.isVisible = true
        populateCompactAppRow(binding.mostUsedRow, mostUsed)
    }

    private fun renderHubFrequentRow() {
        val mostUsed = repository.getMostUsedApps(4)
        if (mostUsed.isEmpty()) {
            binding.hubFrequentCard.isVisible = false
            return
        }
        binding.hubFrequentCard.isVisible = true
        populateCompactAppRow(binding.hubFrequentRow, mostUsed)
    }

    private fun populateCompactAppRow(container: LinearLayout, apps: List<AppEntry>) {
        container.removeAllViews()
        val inflater = LayoutInflater.from(this)
        for (entry in apps) {
            val itemView = inflater.inflate(R.layout.item_app_icon, container, false)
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
            itemView.setOnClickListener {
                if (isHubOpen) closeHub(immediate = true)
                launchAppFromUi(entry)
            }
            itemView.setOnLongClickListener {
                showAppActionsSheet(entry, insideFolderId = null)
                true
            }
            container.addView(itemView)
        }
    }

    private fun applyDrawerFilter(query: String, allowAutoLaunch: Boolean) {
        val results = repository.searchApps(query, selectedCategory)
        currentDrawerApps = results
        drawerAdapter.submitList(results)

        val isSearching = query.isNotBlank()
        binding.drawerEmptyText.isVisible = results.isEmpty() && currentCalcResult == null
        binding.categoryScrollView.isVisible = prefs.showDrawerCategories && !isSearching
        binding.alphabetScroller.isVisible = !isSearching && results.size > 12
        binding.mostUsedSection.isVisible =
            !isSearching && selectedCategory == AppCategory.ALL && repository.getMostUsedApps(1).isNotEmpty()

        if (!isSearching) {
            val index = LinkedHashMap<String, Int>()
            results.forEachIndexed { idx, app ->
                index.putIfAbsent(app.firstLetter, idx)
            }
            letterIndexMap = index
            binding.alphabetScroller.setAvailableLetters(index.keys.toList())
        }

        if (allowAutoLaunch && currentCalcResult == null && prefs.autoLaunchSingle &&
            query.trim().length >= 2 && results.size == 1
        ) {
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

    private fun setHomeBlur(blurred: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (blurred && prefs.blurEnabled && !prefs.amoledMode) {
                binding.homeLayer.setRenderEffect(
                    RenderEffect.createBlurEffect(26f, 26f, Shader.TileMode.CLAMP)
                )
            } else {
                binding.homeLayer.setRenderEffect(null)
            }
        }
    }

    private fun openDrawer(focusSearch: Boolean) {
        if (isHubOpen) closeHub(immediate = true)
        if (isDrawerOpen) {
            if (focusSearch) showKeyboardOnSearch()
            return
        }
        isDrawerOpen = true
        setHomeBlur(true)
        binding.drawerContainer.visibility = View.VISIBLE
        binding.drawerContainer.alpha = 0.25f
        val startOffset = (binding.rootContainer.height.takeIf { it > 0 } ?: 1600) * 0.26f
        binding.drawerContainer.translationY = startOffset

        binding.drawerContainer.animate().alpha(1f).setDuration(140).start()
        animateDrawerTo(0f)

        binding.homeLayer.animate()
            .alpha(0.35f)
            .scaleX(0.96f)
            .scaleY(0.96f)
            .setDuration(150)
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
        if (selectedCategory != AppCategory.ALL) {
            selectedCategory = AppCategory.ALL
            renderCategoryChips()
            applyDrawerFilter("", allowAutoLaunch = false)
        }
        binding.drawerRecycler.scrollToPosition(0)
        setHomeBlur(false)

        if (immediate) {
            binding.drawerContainer.visibility = View.GONE
            binding.drawerContainer.translationY = 0f
            binding.homeLayer.alpha = 1f
            binding.homeLayer.scaleX = 1f
            binding.homeLayer.scaleY = 1f
            return
        }

        val targetY = (binding.rootContainer.height.takeIf { it > 0 } ?: 1600) * 0.24f
        binding.drawerContainer.animate()
            .translationY(targetY)
            .alpha(0f)
            .setDuration(150)
            .withEndAction {
                binding.drawerContainer.visibility = View.GONE
                binding.drawerContainer.translationY = 0f
            }
            .start()

        binding.homeLayer.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(150)
            .start()
    }

    private fun animateDrawerTo(targetY: Float) {
        SpringAnimation(binding.drawerContainer, DynamicAnimation.TRANSLATION_Y, targetY).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            start()
        }
    }

    private fun openHub() {
        if (isHubOpen) return
        if (isDrawerOpen) closeDrawer(immediate = true)
        isHubOpen = true
        updateDateAndTelemetry()
        setHomeBlur(true)
        val width = (binding.rootContainer.width.takeIf { it > 0 } ?: 1080).toFloat()
        binding.hubContainer.visibility = View.VISIBLE
        binding.hubContainer.translationX = -width * 0.35f
        binding.hubContainer.alpha = 0.2f

        binding.hubContainer.animate().alpha(1f).setDuration(150).start()
        SpringAnimation(binding.hubContainer, DynamicAnimation.TRANSLATION_X, 0f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            start()
        }
        binding.homeLayer.animate().alpha(0.35f).scaleX(0.96f).scaleY(0.96f).setDuration(150).start()
    }

    private fun closeHub(immediate: Boolean = false) {
        if (!isHubOpen) return
        isHubOpen = false
        hideKeyboard()
        setHomeBlur(false)
        if (immediate) {
            binding.hubContainer.visibility = View.GONE
            binding.hubContainer.translationX = 0f
            binding.homeLayer.alpha = 1f
            binding.homeLayer.scaleX = 1f
            binding.homeLayer.scaleY = 1f
            return
        }
        val width = (binding.rootContainer.width.takeIf { it > 0 } ?: 1080).toFloat()
        binding.hubContainer.animate()
            .translationX(-width * 0.3f)
            .alpha(0f)
            .setDuration(150)
            .withEndAction {
                binding.hubContainer.visibility = View.GONE
                binding.hubContainer.translationX = 0f
            }
            .start()
        binding.homeLayer.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(150).start()
    }

    private fun openFolderModal(folder: AppFolder, apps: List<AppEntry>) {
        openFolderId = folder.id
        binding.folderModalTitle.text = folder.name
        folderAdapter.submitList(apps)
        setHomeBlur(true)
        binding.folderOverlay.visibility = View.VISIBLE
        binding.folderOverlay.alpha = 0f
        binding.folderCard.scaleX = 0.88f
        binding.folderCard.scaleY = 0.88f

        binding.folderOverlay.animate().alpha(1f).setDuration(140).start()
        binding.folderCard.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
    }

    private fun closeFolderModal() {
        if (openFolderId == null) return
        openFolderId = null
        setHomeBlur(false)
        binding.folderOverlay.animate()
            .alpha(0f)
            .setDuration(130)
            .withEndAction { binding.folderOverlay.visibility = View.GONE }
            .start()
    }

    private fun refreshOpenFolderIfVisible() {
        val id = openFolderId ?: return
        val folder = prefs.getFolders().firstOrNull { it.id == id }
        if (folder == null) {
            closeFolderModal()
            return
        }
        val map = repository.allApps.value.associateBy { it.componentKey }
        val apps = folder.appKeys.mapNotNull { map[it] }
        if (apps.isEmpty()) {
            closeFolderModal()
            return
        }
        binding.folderModalTitle.text = folder.name
        folderAdapter.submitList(apps)
    }

    private fun triggerDoubleTapAction() {
        when (prefs.doubleTapAction) {
            0 -> openDrawer(focusSearch = true)
            1 -> openAmoledSleep()
            2 -> MiuiHelper.expandNotificationShade(this)
            3 -> MiuiHelper.openCameraApp(this)
            else -> Unit
        }
    }

    private fun openAmoledSleep() {
        isAmoledSleepOpen = true
        binding.amoledSleepOverlay.alpha = 0f
        binding.amoledSleepOverlay.visibility = View.VISIBLE
        binding.amoledSleepOverlay.animate().alpha(1f).setDuration(180).start()
        val lp = window.attributes
        lp.screenBrightness = 0.01f
        window.attributes = lp
    }

    private fun closeAmoledSleep() {
        if (!isAmoledSleepOpen) return
        isAmoledSleepOpen = false
        val lp = window.attributes
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
        binding.amoledSleepOverlay.animate()
            .alpha(0f)
            .setDuration(140)
            .withEndAction { binding.amoledSleepOverlay.visibility = View.GONE }
            .start()
    }

    private fun isAnyOverlayOpen(): Boolean =
        isDrawerOpen || isHubOpen || openFolderId != null || isAmoledSleepOpen

    private fun showKeyboardOnSearch() {
        binding.drawerSearchInput.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(binding.drawerSearchInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.rootContainer.windowToken, 0)
        binding.drawerSearchInput.clearFocus()
        binding.hubNoteInput.clearFocus()
    }

    private fun showHomeOptionsDialog() {
        val items = arrayOf(
            getString(R.string.action_change_wallpaper),
            getString(R.string.action_create_folder),
            getString(R.string.hub_title),
            getString(R.string.action_launcher_settings)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.app_name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> MiuiHelper.openWallpaperPicker(this)
                    1 -> promptCreateFolder(initialAppKey = null)
                    2 -> openHub()
                    3 -> openSettings()
                }
            }
            .show()
    }

    private fun showFolderOptionsDialog(folder: AppFolder) {
        val items = arrayOf(
            getString(R.string.action_rename_folder),
            getString(R.string.action_delete_folder)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(folder.name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> promptRenameFolder(folder)
                    1 -> {
                        prefs.deleteFolder(folder.id)
                        repository.notifyLayoutChanged()
                        Toast.makeText(this, R.string.folder_deleted, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun promptCreateFolder(initialAppKey: String?) {
        val input = EditText(this).apply {
            hint = getString(R.string.folder_name_hint)
            setPadding(dpToPx(20), dpToPx(14), dpToPx(20), dpToPx(14))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_create_folder)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.text?.toString()?.trim().orEmpty()
                if (name.isNotEmpty()) {
                    val created = prefs.createFolder(name, initialAppKey)
                    repository.notifyLayoutChanged()
                    Toast.makeText(
                        this,
                        getString(R.string.folder_created, created.name),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptRenameFolder(folder: AppFolder) {
        val input = EditText(this).apply {
            setText(folder.name)
            setSelection(folder.name.length)
            setPadding(dpToPx(20), dpToPx(14), dpToPx(20), dpToPx(14))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_rename_folder)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                prefs.renameFolder(folder.id, input.text?.toString().orEmpty())
                repository.notifyLayoutChanged()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptRenameApp(entry: AppEntry) {
        val input = EditText(this).apply {
            setText(entry.label)
            setSelection(entry.label.length)
            hint = entry.label
            setPadding(dpToPx(20), dpToPx(14), dpToPx(20), dpToPx(14))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_rename_app)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                prefs.setCustomLabel(entry.componentKey, input.text?.toString())
                repository.refreshApps()
            }
            .setNeutralButton(R.string.reset_name) { _, _ ->
                prefs.setCustomLabel(entry.componentKey, null)
                repository.refreshApps()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptAddToFolder(entry: AppEntry) {
        val folders = prefs.getFolders()
        val labels = (folders.map { "📁  ${it.name}" } + getString(R.string.action_new_folder_option)).toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_add_to_folder)
            .setItems(labels) { _, which ->
                if (which < folders.size) {
                    val target = folders[which]
                    prefs.addAppToFolder(target.id, entry.componentKey)
                    repository.notifyLayoutChanged()
                    Toast.makeText(
                        this,
                        getString(R.string.added_to_folder, target.name),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    promptCreateFolder(initialAppKey = entry.componentKey)
                }
            }
            .show()
    }

    private fun showAppActionsSheet(entry: AppEntry, insideFolderId: String?) {
        val dialog = BottomSheetDialog(this)
        val view = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_app_actions, null)
        dialog.setContentView(view)

        val iconView = view.findViewById<ImageView>(R.id.sheetAppIcon)
        val nameView = view.findViewById<TextView>(R.id.sheetAppName)
        val pkgView = view.findViewById<TextView>(R.id.sheetAppPackage)
        val shortcutsBox = view.findViewById<LinearLayout>(R.id.shortcutsContainer)
        val pinHomeBtn = view.findViewById<TextView>(R.id.actionPinHome)
        val pinDockBtn = view.findViewById<TextView>(R.id.actionPinDock)
        val folderBtn = view.findViewById<TextView>(R.id.actionAddToFolder)
        val renameBtn = view.findViewById<TextView>(R.id.actionRenameApp)
        val hideBtn = view.findViewById<TextView>(R.id.actionHideApp)
        val infoBtn = view.findViewById<TextView>(R.id.actionAppInfo)
        val uninstallBtn = view.findViewById<TextView>(R.id.actionUninstall)

        nameView.text = entry.label
        pkgView.text = "${entry.category.labelFr} • ${entry.packageName}"
        repository.getCachedIcon(entry)?.let { iconView.setImageDrawable(it) } ?: uiScope.launch {
            iconView.setImageDrawable(repository.getIcon(entry, this@HomeActivity))
        }

        // Load Android 13 dynamic app shortcuts when available
        val shortcuts = repository.getShortcutsForApp(entry)
        if (shortcuts.isNotEmpty()) {
            shortcutsBox.isVisible = true
            shortcutsBox.removeAllViews()
            for (sc in shortcuts) {
                val tv = TextView(this).apply {
                    text = "⚡  ${sc.shortLabel}"
                    textSize = 14.5f
                    setTextColor(ContextCompat.getColor(this@HomeActivity, R.color.velox_text_primary))
                    setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10))
                    setBackgroundResource(R.drawable.bg_badge_chip)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpToPx(6) }
                    setOnClickListener {
                        dialog.dismiss()
                        closeFolderModal()
                        if (isDrawerOpen) closeDrawer(immediate = true)
                        repository.launchShortcut(sc)
                    }
                }
                shortcutsBox.addView(tv)
            }
        }

        val pinnedHome = prefs.getPinnedHomeKeys()
        val isPinnedHome = entry.componentKey in pinnedHome
        pinHomeBtn.setText(if (isPinnedHome) R.string.action_unpin_home else R.string.action_pin_home)

        val dockKeys = prefs.getDockKeys()
        val isInDock = entry.componentKey in dockKeys
        pinDockBtn.setText(if (isInDock) R.string.action_unpin_dock else R.string.action_pin_dock)

        if (insideFolderId != null) {
            folderBtn.setText(R.string.action_remove_from_folder)
        } else {
            folderBtn.setText(R.string.action_add_to_folder)
        }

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

        folderBtn.setOnClickListener {
            dialog.dismiss()
            if (insideFolderId != null) {
                prefs.removeAppFromFolder(insideFolderId, entry.componentKey)
                repository.notifyLayoutChanged()
            } else {
                promptAddToFolder(entry)
            }
        }

        renameBtn.setOnClickListener {
            dialog.dismiss()
            promptRenameApp(entry)
        }

        hideBtn.setOnClickListener {
            val hidden = prefs.getHiddenKeys().toMutableSet()
            hidden.add(entry.componentKey)
            prefs.setHiddenKeys(hidden)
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
            MiuiHelper.openAppInfo(this, entry.packageName)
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
            binding.hubContainer.setBackgroundColor(Color.BLACK)
            binding.drawerSearchCard.setBackgroundResource(R.drawable.bg_amoled_pill)
        } else {
            val scrim = when (prefs.wallpaperDimLevel) {
                0 -> R.drawable.bg_scrim_light
                2 -> R.drawable.bg_scrim_dark
                else -> R.drawable.bg_scrim_home
            }
            binding.rootContainer.setBackgroundResource(scrim)
            binding.statsRow.setBackgroundResource(R.drawable.bg_glass_pill)
            binding.homeSearchBar.setBackgroundResource(R.drawable.bg_glass_pill)
            binding.dockContainer.setBackgroundResource(R.drawable.bg_glass_dock)
            binding.drawerContainer.setBackgroundResource(R.drawable.bg_drawer_sheet)
            binding.hubContainer.setBackgroundResource(R.drawable.bg_drawer_sheet)
            binding.drawerSearchCard.setBackgroundResource(R.drawable.bg_glass_pill)
        }

        // Clock style: 0 = Pixel Left, 1 = HyperOS Centered, 2 = Compact
        when (prefs.clockStyle) {
            1 -> {
                binding.widgetContainer.gravity = Gravity.CENTER_HORIZONTAL
                binding.homeClock.textSize = 62f
                binding.homeDate.textSize = 15.5f
            }
            2 -> {
                binding.widgetContainer.gravity = Gravity.START
                binding.homeClock.textSize = 34f
                binding.homeDate.textSize = 13.5f
            }
            else -> {
                binding.widgetContainer.gravity = Gravity.START
                binding.homeClock.textSize = 50f
                binding.homeDate.textSize = 15f
            }
        }

        binding.statsRow.isVisible = prefs.showSystemStats
        binding.gesturePillBar.isVisible = prefs.showGesturePill
        binding.categoryScrollView.isVisible =
            prefs.showDrawerCategories && binding.drawerSearchInput.text.isNullOrBlank()

        val iconDp = iconSizeDpForMode(prefs.iconSizeMode)
        homeAdapter.setShowLabels(prefs.showHomeLabels)
        homeAdapter.setIconSizeDp(iconDp)
        drawerAdapter.setIconSizeDp(iconDp)
        folderAdapter.setIconSizeDp(iconDp)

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

        ViewCompat.requestApplyInsets(binding.rootContainer)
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

        // Update Velox Hub dashboard
        binding.hubSubtitle.text = "${stats.deviceModel} • ${stats.refreshRateHz} Hz"
        binding.hubStorageText.text = String.format(
            locale,
            "%.1f / %.1f Go libres (%d%%)",
            stats.storageFreeGb,
            stats.storageTotalGb,
            stats.storageUsedPercent
        )
        binding.hubStorageBar.progress = stats.storageUsedPercent

        binding.hubRamText.text = String.format(
            locale,
            "%.2f / %.2f Go libres",
            stats.ramFreeGb,
            stats.ramTotalGb
        )
        binding.hubRamBar.progress = stats.ramUsedPercent
        updateHubBatteryLabel(stats.refreshRateHz)
    }

    private fun updateHubBatteryLabel(refreshRateHz: Int = 120) {
        val pctText = if (lastBatteryPct >= 0) "$lastBatteryPct%" else "--%"
        val chargeTag = if (lastBatteryCharging) " ⚡" else ""
        val tempText = if (lastBatteryTempC > 0f) {
            String.format(Locale.getDefault(), " • %.1f °C", lastBatteryTempC)
        } else {
            ""
        }
        binding.hubBatteryDetail.text = "Batterie : $pctText$chargeTag$tempText • Écran $refreshRateHz Hz"
    }

    private fun updateSetupDotIndicator() {
        binding.miuiSetupDot.isVisible = !MiuiHelper.isDefaultLauncher(this)
    }

    private fun iconSizeDpForMode(mode: Int): Int = when (mode) {
        0 -> 44
        2 -> 56
        else -> 50
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}
