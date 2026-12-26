package com.diallearn.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

/**
 * Minimal, dull-looking Home Screen Widget designed to be 1-tap for parents
 * and very difficult for a 4-year-old:
 *  - Mode 0 (Secret Corner 1-Tap - Default): Main 75% body does NOTHING; only
 *    the hidden top-right micro corner toggles ON/OFF in one single tap.
 *  - Mode 1 (Biometric 1-Tap): Single tap opens instant Fingerprint/Face check.
 *  - Mode 2 (Stealth Full 1-Tap): Single tap anywhere on the subtle badge toggles.
 */
class QuickToggleWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_SECRET_TAP = "com.diallearn.app.ACTION_WIDGET_SECRET_TAP"
        const val ACTION_BODY_TAP = "com.diallearn.app.ACTION_WIDGET_BODY_TAP"

        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, QuickToggleWidget::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateSingleWidget(context, mgr, id)
            }
        }

        private fun updateSingleWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = PrefsManager(context)
            val enabled = prefs.isProtectionEnabled
            val mode = prefs.widgetToggleMode

            val views = RemoteViews(context.packageName, R.layout.widget_quick_toggle)
            views.setTextViewText(R.id.widgetLabel, if (enabled) "DL · ON" else "DL · OFF")
            views.setTextColor(
                R.id.widgetStatusDot,
                ContextCompat.getColor(
                    context,
                    if (enabled) R.color.widget_dot_on else R.color.widget_dot_off
                )
            )

            // Tiny corner hint dot is subtly visible in Secret Corner mode only
            views.setTextViewText(
                R.id.widgetCornerHint,
                if (mode == PrefsManager.WIDGET_SECRET_CORNER) "·" else ""
            )

            val secretPending = makeBroadcastPending(context, ACTION_SECRET_TAP, 101)
            val bodyPending = makeBroadcastPending(context, ACTION_BODY_TAP, 102)

            views.setOnClickPendingIntent(R.id.widgetSecretCorner, secretPending)
            views.setOnClickPendingIntent(R.id.widgetBodyZone, bodyPending)

            mgr.updateAppWidget(widgetId, views)
        }

        private fun makeBroadcastPending(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, QuickToggleWidget::class.java).apply {
                this.action = action
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(context, reqCode, intent, flags)
        }

        fun performToggleNow(context: Context) {
            val prefs = PrefsManager(context)
            val newState = !prefs.isProtectionEnabled
            prefs.isProtectionEnabled = newState
            if (!newState) {
                AudioSilenceManager.restoreMediaAudio(context)
            } else {
                prefs.forceRelockNow()
            }
            buzzConfirm(context, newState)
            updateAllWidgets(context)
        }

        private fun buzzConfirm(context: Context, turnedOn: Boolean) {
            val ms = if (turnedOn) 45L else 25L
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vib?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vib?.vibrate(ms)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val prefs = PrefsManager(context)
        val mode = prefs.widgetToggleMode

        when (intent.action) {
            ACTION_SECRET_TAP -> {
                if (mode == PrefsManager.WIDGET_BIOMETRIC) {
                    launchBiometricToggle(context)
                } else {
                    // Instant 1-tap toggle!
                    performToggleNow(context)
                }
            }
            ACTION_BODY_TAP -> {
                when (mode) {
                    PrefsManager.WIDGET_SECRET_CORNER -> {
                        // Intentionally ignore taps on the main body so a curious 4-year-old
                        // gets zero reaction and leaves the widget alone.
                    }
                    PrefsManager.WIDGET_BIOMETRIC -> launchBiometricToggle(context)
                    PrefsManager.WIDGET_DIRECT -> performToggleNow(context)
                }
            }
        }
    }

    private fun launchBiometricToggle(context: Context) {
        val authIntent = Intent(context, WidgetAuthActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(authIntent)
    }
}
