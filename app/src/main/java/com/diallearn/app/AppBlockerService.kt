package com.diallearn.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

/**
 * Core accessibility watchdog:
 * 1. Detects when a locked app is in foreground.
 * 2. Runs a 1-second strict wall-clock check so apps lock every 2 minutes
 *    irrespective of scrolling, watching video, or touch activity.
 * 3. Silences all media audio, sends GLOBAL_ACTION_HOME to kick the app out
 *    of foreground, and launches the visible 10-digit Telugu learning lock screen.
 */
class AppBlockerService : AccessibilityService() {

    private lateinit var prefs: PrefsManager
    private val handler = Handler(Looper.getMainLooper())
    private var currentForegroundPkg: String = ""
    private var lastLockLaunchMs: Long = 0L

    private val settingsPackages = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller"
    )

    companion object {
        @Volatile
        var isServiceRunning = false

        @Volatile
        var isLockScreenVisible = false

        @Volatile
        var parentBypassUntilMs = 0L
    }

    private val timerWatchdog = object : Runnable {
        override fun run() {
            checkAndEnforceLock()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = PrefsManager(this)
        isServiceRunning = true
        handler.removeCallbacks(timerWatchdog)
        handler.post(timerWatchdog)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank()) return

        // Ignore transient system UI notifications/keyboards so foreground stays accurate
        if (pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard")) {
            return
        }

        currentForegroundPkg = pkg
        checkAndEnforceLock()
    }

    private fun checkAndEnforceLock() {
        if (!prefs.isProtectionEnabled) return
        if (isLockScreenVisible) return
        if (currentForegroundPkg.isBlank() || currentForegroundPkg == packageName) return

        // Parent briefly opened Android Settings via parent gate
        if (System.currentTimeMillis() < parentBypassUntilMs) return

        val lockedSet = prefs.lockedPackages
        val isTargetLockedApp = lockedSet.contains(currentForegroundPkg)
        val isProtectedSettings = prefs.protectSettingsApp && settingsPackages.contains(currentForegroundPkg)

        if (!isTargetLockedApp && !isProtectedSettings) return

        // If target app is within its strict 2-minute unlock window, allow it
        if (isTargetLockedApp && prefs.isCurrentlyUnlocked()) {
            return
        }

        // Throttle duplicate triggers within 900ms
        val now = System.currentTimeMillis()
        if (now - lastLockLaunchMs < 900L) return
        lastLockLaunchMs = now

        val blockedPkg = currentForegroundPkg
        if (isTargetLockedApp) {
            prefs.lastBlockedPackage = blockedPkg
        } else {
            prefs.lastBlockedPackage = ""
        }

        // 1. Literally stop media & mute STREAM_MUSIC so zero sound leaks from blocked app
        AudioSilenceManager.silenceBlockedApps(this)

        // 2. Push the blocked app completely out of foreground (stops videos & games)
        performGlobalAction(GLOBAL_ACTION_HOME)

        // 3. Launch full-screen visible 10-digit keypad
        handler.postDelayed({
            val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                putExtra(LockScreenActivity.EXTRA_BLOCKED_PKG, blockedPkg)
                putExtra(LockScreenActivity.EXTRA_IS_PREVIEW, false)
            }
            startActivity(lockIntent)
        }, 120L)
    }

    override fun onInterrupt() {
        // Required override
    }

    override fun onDestroy() {
        isServiceRunning = false
        handler.removeCallbacks(timerWatchdog)
        AudioSilenceManager.restoreMediaAudio(this)
        super.onDestroy()
    }
}
