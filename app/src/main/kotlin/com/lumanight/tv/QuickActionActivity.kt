package com.lumanight.tv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.service.NightFilterService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Headless shortcut activity designed for Android TV remote button mappers
 * (e.g., Button Mapper, tvQuickActions). Finishes immediately in onCreate() to comply with Theme.NoDisplay.
 */
class QuickActionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val action = intent?.action ?: ACTION_QUICK_TOGGLE
        val app = applicationContext as LumaNightApplication

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                getString(R.string.app_name) + ": Grant Display over other apps first",
                Toast.LENGTH_SHORT,
            ).show()
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            finish()
            return
        }

        if (action == ACTION_QUICK_CURTAIN) {
            app.overlayManager.markCurtainRequested(true)
            val serviceIntent = Intent(app, NightFilterService::class.java).apply {
                this.action = NightFilterService.ACTION_ENGAGE_CURTAIN
            }
            runCatching { ContextCompat.startForegroundService(app, serviceIntent) }
            finish()
            return
        }

        app.appScope.launch {
            when (action) {
                ACTION_QUICK_CYCLE_PRESET -> {
                    val label = nextLevel(app)
                    Toast.makeText(app, "LumaNight: $label", Toast.LENGTH_SHORT).show()
                }

                ACTION_QUICK_TIMER -> {
                    app.startSleepTimer(QUICK_TIMER_MINUTES)
                    Toast.makeText(app, "Sleep timer: $QUICK_TIMER_MINUTES minutes", Toast.LENGTH_SHORT).show()
                }

                ACTION_QUICK_AUTO -> {
                    val turnOn = !app.settingsRepository.settingsFlow.first().isAutomatic
                    app.setAutomatic(turnOn)
                    Toast.makeText(app, if (turnOn) "Automatic is on" else "Automatic is off", Toast.LENGTH_SHORT).show()
                }

                ACTION_QUICK_OUTSIDE -> if (!app.isTvDevice()) {
                    val turnOn = !app.settingsRepository.settingsFlow.first().isOutside(System.currentTimeMillis())
                    app.setOutside(turnOn)
                    Toast.makeText(app, if (turnOn) "Outside mode is on" else "Outside mode is off", Toast.LENGTH_SHORT).show()
                }

                ACTION_QUICK_EXTRA_DIM -> app.setExtraDim(!app.settingsRepository.settingsFlow.first().extraDimEnabled)

                else -> {
                    val updated = app.settingsRepository.settingsFlow.first()
                    val targetEnabled = !app.evaluateNow(updated).effectiveEnabled
                    app.setFilterByHand(targetEnabled)
                    Toast.makeText(
                        app,
                        if (targetEnabled) "LumaNight is on" else "LumaNight is off",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }

        finish()
    }

    /** Gentle, medium, strong, off. Shows right away, because somebody pressed a button for it. */
    private suspend fun nextLevel(app: LumaNightApplication): String {
        val settings = app.settingsRepository.settingsFlow.first()
        val isOn = app.evaluateNow(settings).effectiveEnabled
        val current = settings.chosenLevel
        val next = when {
            !isOn || current == null -> AutoLevel.entries.first()
            else -> AutoLevel.entries.getOrNull(current.ordinal + 1)
        }
        if (next != null) app.settingsRepository.setAutoLevel(next)
        if (isOn != (next != null)) app.setFilterByHand(next != null) else app.settingsChanged()
        return next?.strength ?: "off"
    }

    companion object {
        const val ACTION_QUICK_TOGGLE = "com.lumanight.tv.action.QUICK_TOGGLE"
        const val ACTION_QUICK_CURTAIN = "com.lumanight.tv.action.QUICK_CURTAIN"
        const val ACTION_QUICK_TIMER = "com.lumanight.tv.action.QUICK_TIMER"
        const val ACTION_QUICK_AUTO = "com.lumanight.tv.action.QUICK_AUTO"
        const val ACTION_QUICK_EXTRA_DIM = "com.lumanight.tv.action.QUICK_EXTRA_DIM"
        const val ACTION_QUICK_OUTSIDE = "com.lumanight.tv.action.QUICK_OUTSIDE"
        const val QUICK_TIMER_MINUTES = 30
        const val ACTION_QUICK_CYCLE_PRESET = "com.lumanight.tv.action.QUICK_CYCLE_PRESET"
    }
}
