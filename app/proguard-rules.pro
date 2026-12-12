# Keep Manifest-referenced components
-keep class com.paulow.veloxlauncher.VeloxApplication { *; }
-keep class com.paulow.veloxlauncher.ui.** { *; }

# Keep StatusBarManager notification shade helper safely
-dontwarn android.app.StatusBarManager
