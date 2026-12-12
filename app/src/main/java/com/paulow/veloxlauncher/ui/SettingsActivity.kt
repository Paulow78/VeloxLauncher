package com.paulow.veloxlauncher.ui

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.paulow.veloxlauncher.BuildConfig
import com.paulow.veloxlauncher.R
import com.paulow.veloxlauncher.VeloxApplication
import com.paulow.veloxlauncher.data.AppRepository
import com.paulow.veloxlauncher.data.LauncherPrefs
import com.paulow.veloxlauncher.databinding.ActivitySettingsBinding
import com.paulow.veloxlauncher.service.VeloxAccessibilityService
import com.paulow.veloxlauncher.util.MiuiHelper
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: LauncherPrefs
    private lateinit var repository: AppRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val app = application as VeloxApplication
        prefs = app.prefs
        repository = app.repository

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.settingsRoot) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.versionBadge.text = "v${BuildConfig.VERSION_NAME}"

        setupMiuiAssistantActions()
        setupSwitches()
        setupManagementActions()
    }

    override fun onResume() {
        super.onResume()
        refreshLiveStatuses()
    }

    private fun setupMiuiAssistantActions() {
        binding.rowDefaultLauncher.setOnClickListener {
            MiuiHelper.openDefaultLauncherSettings(this)
        }
        binding.rowAccessibility.setOnClickListener {
            MiuiHelper.openAccessibilitySettings(this)
        }
        binding.rowMiuiAutostart.setOnClickListener {
            MiuiHelper.openMiuiAutostart(this)
        }
        binding.rowMiuiBattery.setOnClickListener {
            MiuiHelper.openMiuiBatterySaver(this)
        }
    }

    private fun setupSwitches() {
        binding.switchAmoled.isChecked = prefs.amoledMode
        binding.switchAmoled.setOnCheckedChangeListener { _, checked ->
            prefs.amoledMode = checked
        }

        val supportsMono = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        binding.switchMonochrome.isEnabled = supportsMono
        binding.switchMonochrome.isChecked = supportsMono && prefs.monochromeIcons
        binding.switchMonochrome.setOnCheckedChangeListener { _, checked ->
            prefs.monochromeIcons = checked
            repository.clearIconCache()
        }

        binding.switchHomeLabels.isChecked = prefs.showHomeLabels
        binding.switchHomeLabels.setOnCheckedChangeListener { _, checked ->
            prefs.showHomeLabels = checked
        }

        binding.switchSystemStats.isChecked = prefs.showSystemStats
        binding.switchSystemStats.setOnCheckedChangeListener { _, checked ->
            prefs.showSystemStats = checked
        }

        binding.switchGrid5Cols.isChecked = prefs.gridColumns == 5
        binding.switchGrid5Cols.setOnCheckedChangeListener { _, checked ->
            prefs.gridColumns = if (checked) 5 else 4
        }

        binding.switchAutoKeyboard.isChecked = prefs.autoKeyboard
        binding.switchAutoKeyboard.setOnCheckedChangeListener { _, checked ->
            prefs.autoKeyboard = checked
        }

        binding.switchAutoLaunch.isChecked = prefs.autoLaunchSingle
        binding.switchAutoLaunch.setOnCheckedChangeListener { _, checked ->
            prefs.autoLaunchSingle = checked
        }

        binding.switchDoubleTapLock.isChecked = prefs.doubleTapLock
        binding.switchDoubleTapLock.setOnCheckedChangeListener { _, checked ->
            prefs.doubleTapLock = checked
        }

        binding.switchSwipeDownNotif.isChecked = prefs.swipeDownNotifications
        binding.switchSwipeDownNotif.setOnCheckedChangeListener { _, checked ->
            prefs.swipeDownNotifications = checked
        }
    }

    private fun setupManagementActions() {
        binding.rowManageHidden.setOnClickListener {
            val hiddenApps = repository.getHiddenApps()
            if (hiddenApps.isEmpty()) {
                Toast.makeText(this, R.string.no_hidden_apps, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val labels = hiddenApps.map { it.label }.toTypedArray()
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pref_manage_hidden)
                .setItems(labels) { _, which ->
                    val target = hiddenApps[which]
                    val remaining = prefs.getHiddenKeys().toMutableSet()
                    remaining.remove(target.componentKey)
                    prefs.setHiddenKeys(remaining)
                    repository.notifyLayoutChanged()
                    Toast.makeText(
                        this,
                        "${target.label} restaurée",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        binding.rowResetLayout.setOnClickListener {
            prefs.resetHomeAndDock()
            repository.refreshApps()
            Toast.makeText(this, R.string.reset_done, Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshLiveStatuses() {
        val isDefault = MiuiHelper.isDefaultLauncher(this)
        binding.iconDefaultStatus.setImageResource(
            if (isDefault) R.drawable.ic_check_circle else R.drawable.ic_warning
        )
        binding.subDefaultLauncher.setText(
            if (isDefault) R.string.pref_default_launcher_ok else R.string.pref_default_launcher_off
        )

        val isA11y = VeloxAccessibilityService.isEnabled(this)
        binding.iconAccessibilityStatus.setImageResource(
            if (isA11y) R.drawable.ic_check_circle else R.drawable.ic_warning
        )
        binding.subAccessibility.setText(
            if (isA11y) R.string.pref_accessibility_ok else R.string.pref_accessibility_off
        )

        val stats = MiuiHelper.readSystemStats(this)
        val locale = Locale.getDefault()
        val miuiLine = stats.miuiVersion?.let { " • $it" } ?: ""
        val diag = buildString {
            appendLine("Appareil : ${stats.deviceModel}")
            appendLine("Système  : ${stats.androidVersion}$miuiLine")
            appendLine("Écran    : ${stats.refreshRateHz} Hz actif")
            appendLine(
                String.format(
                    locale,
                    "Stockage : %.1f Go libres / %.1f Go (%d%% utilisé)",
                    stats.storageFreeGb,
                    stats.storageTotalGb,
                    stats.storageUsedPercent
                )
            )
            append(
                String.format(
                    locale,
                    "RAM      : %.2f Go libres / %.2f Go",
                    stats.ramFreeGb,
                    stats.ramTotalGb
                )
            )
        }
        binding.diagText.text = diag
    }
}
