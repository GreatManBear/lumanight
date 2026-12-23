package com.lumanight.tv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.NightPreset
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
                    val label = if (isTvDevice()) nextLevel(app) else nextPreset(app)
                    Toast.makeText(app, "LumaNight: $label", Toast.LENGTH_SHORT).show()
                }

                ACTION_QUICK_TIMER -> {
                    app.startSleepTimer(QUICK_TIMER_MINUTES)
                    Toast.makeText(app, "Sleep timer: $QUICK_TIMER_MINUTES minutes", Toast.LENGTH_SHORT).show()
                }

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

    /** Auto 1, Auto 2, Auto 3, off. Shows right away, because somebody pressed a button for it. */
    private suspend fun nextLevel(app: LumaNightApplication): String {
        val settings = app.settingsRepository.settingsFlow.first()
        val isOn = app.evaluateNow(settings).effectiveEnabled
        val next = when {
            !isOn || !settings.autoModeEnabled -> AutoLevel.entries.first()
            else -> AutoLevel.entries.getOrNull(settings.autoLevel.ordinal + 1)
        }
        if (next != null) app.settingsRepository.setAutoLevel(next)
        if (isOn != (next != null)) app.setFilterByHand(next != null) else app.settingsChanged()
        return next?.title ?: "off"
    }

    private suspend fun nextPreset(app: LumaNightApplication): String {
        val order = listOf(
            NightPreset.CINEMA_WARM,
            NightPreset.EVENING_COMFORT,
            NightPreset.LATE_NIGHT,
            NightPreset.DEEP_SLEEP,
            NightPreset.DAYTIME_CLEAR,
        )
        val current = app.settingsRepository.settingsFlow.first().selectedPresetId
        val next = order[(order.indexOfFirst { it.id == current } + 1) % order.size]
        app.applyPresetByHand(next)
        return next.title
    }

    companion object {
        const val ACTION_QUICK_TOGGLE = "com.lumanight.tv.action.QUICK_TOGGLE"
        const val ACTION_QUICK_CURTAIN = "com.lumanight.tv.action.QUICK_CURTAIN"
        const val ACTION_QUICK_TIMER = "com.lumanight.tv.action.QUICK_TIMER"
        private const val QUICK_TIMER_MINUTES = 30
        const val ACTION_QUICK_CYCLE_PRESET = "com.lumanight.tv.action.QUICK_CYCLE_PRESET"
    }
}
