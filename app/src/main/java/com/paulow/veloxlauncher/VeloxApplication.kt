package com.paulow.veloxlauncher

import android.app.Application
import com.google.android.material.color.DynamicColors
import com.paulow.veloxlauncher.data.AppRepository
import com.paulow.veloxlauncher.data.LauncherPrefs

class VeloxApplication : Application() {

    lateinit var prefs: LauncherPrefs
        private set

    lateinit var repository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        // Material You dynamic colors on Android 12+ / Android 13 MIUI 14
        DynamicColors.applyToActivitiesIfAvailable(this)
        prefs = LauncherPrefs(this)
        repository = AppRepository(this, prefs)
    }
}
