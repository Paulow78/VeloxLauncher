package com.paulow.veloxlauncher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import java.lang.ref.WeakReference

/**
 * Lightweight, privacy-safe AccessibilityService strictly used for:
 * 1. Double-tap to lock screen (GLOBAL_ACTION_LOCK_SCREEN -> preserves fingerprint unlock on Android 13 MIUI 14!)
 * 2. Swipe-down to expand notification shade (GLOBAL_ACTION_NOTIFICATIONS)
 */
class VeloxAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally empty: Velox never reads screen content or user input.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<VeloxAccessibilityService>? = null

        fun lockScreen(): Boolean {
            val service = instanceRef?.get() ?: return false
            return service.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }

        fun expandNotifications(): Boolean {
            val service = instanceRef?.get() ?: return false
            return service.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
        }

        fun isEnabled(context: Context): Boolean {
            if (instanceRef?.get() != null) return true
            val expected = ComponentName(context, VeloxAccessibilityService::class.java).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.split(':').any {
                it.equals(expected, ignoreCase = true) ||
                    it.endsWith("/${VeloxAccessibilityService::class.java.name}", ignoreCase = true)
            }
        }
    }
}
