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
import com.paulow.veloxlauncher.util.MiuiHelper
import java.util.Locale

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: LauncherPrefs
    private lateinit var repository: AppRepository

    private val clockLabels = arrayOf("Pixel Minimal (gauche)", "HyperOS Centré (grand)", "Compact")
    private val iconSizeLabels = arrayOf("Compact (44 dp)", "Standard (50 dp)", "Grand (56 dp)")
    private val dimLabels = arrayOf("Léger (fond vif)", "Équilibré", "Sombre (haut contraste)")
    private val doubleTapLabels = arrayOf(
        "Recherche instantanée",
        "Écran Veille AMOLED Noir Pur",
        "Volet de notifications",
        "Ouvrir l'Appareil photo",
        "Désactivé"
    )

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

        setupButtonlessGesturesSection()
        setupMiuiAssistantActions()
        setupVisualPickersAndSwitches()
        setupBehaviorControls()
        setupManagementActions()
    }

    override fun onResume() {
        super.onResume()
        refreshLiveStatuses()
    }

    private fun setupButtonlessGesturesSection() {
        binding.switchImmersive.isChecked = prefs.immersiveFullscreen
        binding.switchImmersive.setOnCheckedChangeListener { _, checked ->
            prefs.immersiveFullscreen = checked
        }

        binding.switchGesturePill.isChecked = prefs.showGesturePill
        binding.switchGesturePill.setOnCheckedChangeListener { _, checked ->
            prefs.showGesturePill = checked
        }

        binding.rowMiuiFsgGuide.setOnClickListener {
            showMiuiFullscreenGestureGuide()
        }
    }

    private fun showMiuiFullscreenGestureGuide() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.miui_fsg_dialog_title)
            .setMessage(R.string.miui_fsg_dialog_message)
            .setPositiveButton(R.string.btn_copy_enable_cmd) { _, _ ->
                MiuiHelper.copyToClipboard(this, "MIUI FSG Enable", MiuiHelper.ADB_HIDE_NAVBAR_CMD)
                Toast.makeText(this, R.string.cmd_copied, Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton(R.string.btn_copy_restore_cmd) { _, _ ->
                MiuiHelper.copyToClipboard(this, "MIUI FSG Restore", MiuiHelper.ADB_RESTORE_NAVBAR_CMD)
                Toast.makeText(this, R.string.cmd_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun setupMiuiAssistantActions() {
        binding.rowDefaultLauncher.setOnClickListener {
            MiuiHelper.openDefaultLauncherSettings(this)
        }
        binding.rowMiuiAutostart.setOnClickListener {
            MiuiHelper.openMiuiAutostart(this)
        }
        binding.rowMiuiBattery.setOnClickListener {
            MiuiHelper.openMiuiBatterySaver(this)
        }
    }

    private fun setupVisualPickersAndSwitches() {
        binding.subClockStyle.text = clockLabels[prefs.clockStyle]
        binding.rowClockStyle.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pref_clock_style)
                .setSingleChoiceItems(clockLabels, prefs.clockStyle) { dlg, which ->
                    prefs.clockStyle = which
                    binding.subClockStyle.text = clockLabels[which]
                    dlg.dismiss()
                }
                .show()
        }

        binding.subIconSize.text = iconSizeLabels[prefs.iconSizeMode]
        binding.rowIconSize.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pref_icon_size)
                .setSingleChoiceItems(iconSizeLabels, prefs.iconSizeMode) { dlg, which ->
                    prefs.iconSizeMode = which
                    binding.subIconSize.text = iconSizeLabels[which]
                    dlg.dismiss()
                }
                .show()
        }

        binding.subWallpaperDim.text = dimLabels[prefs.wallpaperDimLevel]
        binding.rowWallpaperDim.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pref_wallpaper_dim)
                .setSingleChoiceItems(dimLabels, prefs.wallpaperDimLevel) { dlg, which ->
                    prefs.wallpaperDimLevel = which
                    binding.subWallpaperDim.text = dimLabels[which]
                    dlg.dismiss()
                }
                .show()
        }

        binding.switchAmoled.isChecked = prefs.amoledMode
        binding.switchAmoled.setOnCheckedChangeListener { _, checked ->
            prefs.amoledMode = checked
        }

        val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        binding.switchBlur.isEnabled = supportsBlur
        binding.switchBlur.isChecked = supportsBlur && prefs.blurEnabled
        binding.switchBlur.setOnCheckedChangeListener { _, checked ->
            prefs.blurEnabled = checked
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

        binding.switchCategories.isChecked = prefs.showDrawerCategories
        binding.switchCategories.setOnCheckedChangeListener { _, checked ->
            prefs.showDrawerCategories = checked
        }
    }

    private fun setupBehaviorControls() {
        binding.subDoubleTapAction.text = doubleTapLabels[prefs.doubleTapAction]
        binding.rowDoubleTapAction.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pref_double_tap_action)
                .setSingleChoiceItems(doubleTapLabels, prefs.doubleTapAction) { dlg, which ->
                    prefs.doubleTapAction = which
                    binding.subDoubleTapAction.text = doubleTapLabels[which]
                    dlg.dismiss()
                }
                .show()
        }

        binding.switchAutoKeyboard.isChecked = prefs.autoKeyboard
        binding.switchAutoKeyboard.setOnCheckedChangeListener { _, checked ->
            prefs.autoKeyboard = checked
        }

        binding.switchAutoLaunch.isChecked = prefs.autoLaunchSingle
        binding.switchAutoLaunch.setOnCheckedChangeListener { _, checked ->
            prefs.autoLaunchSingle = checked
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
                    Toast.makeText(this, "${target.label} restaurée", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        binding.rowExportBackup.setOnClickListener {
            val json = prefs.exportBackupJson()
            MiuiHelper.copyToClipboard(this, "Velox Backup JSON", json)
            Toast.makeText(this, R.string.backup_exported, Toast.LENGTH_SHORT).show()
        }

        binding.rowImportBackup.setOnClickListener {
            val raw = MiuiHelper.readClipboardText(this).orEmpty()
            if (raw.isNotBlank() && prefs.importBackupJson(raw)) {
                repository.refreshApps()
                Toast.makeText(this, R.string.backup_imported, Toast.LENGTH_SHORT).show()
                recreate()
            } else {
                Toast.makeText(this, R.string.backup_import_error, Toast.LENGTH_LONG).show()
            }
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

        val isFsgHidden = MiuiHelper.isMiuiSystemNavHidden(this)
        binding.iconFsgStatus.setImageResource(
            if (isFsgHidden) R.drawable.ic_check_circle else R.drawable.ic_warning
        )
        binding.subFsgStatus.setText(
            if (isFsgHidden) R.string.pref_miui_fsg_ok else R.string.pref_miui_fsg_off
        )

        val stats = MiuiHelper.readSystemStats(this)
        val locale = Locale.getDefault()
        val diag = buildString {
            appendLine("Appareil : ${stats.deviceModel}")
            appendLine("Système  : ${stats.androidVersion}")
            appendLine("Build    : ${stats.buildDisplay}")
            appendLine("Écran    : ${stats.refreshRateHz} Hz actif")
            appendLine("Nav MIUI : ${if (isFsgHidden) "Sans boutons (global)" else "Immersif dans Velox"}")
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
