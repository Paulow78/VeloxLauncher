# Keep AccessibilityService & Manifest-referenced components
-keep class com.paulow.veloxlauncher.service.VeloxAccessibilityService { *; }
-keep class com.paulow.veloxlauncher.VeloxApplication { *; }
-keep class com.paulow.veloxlauncher.ui.** { *; }

# Keep StatusBarManager reflection fallback safely
-dontwarn android.app.StatusBarManager
