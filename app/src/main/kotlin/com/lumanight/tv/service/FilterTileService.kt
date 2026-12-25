package com.lumanight.tv.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.MainActivity
import com.lumanight.tv.QuickActionActivity
import com.lumanight.tv.model.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Quick Settings tile that turns the filter on or off without opening the app. */
class FilterTileService : TileService() {

    private val app: LumaNightApplication
        get() = applicationContext as LumaNightApplication

    override fun onStartListening() {
        super.onStartListening()
        app.appScope.launch { render(isFilterOn() && app.overlayManager.isFilterShowing) }
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            openApp()
            return
        }
        app.appScope.launch {
            if (isFilterOn() && !app.overlayManager.isFilterShowing) {
                // Android stopped the app while the filter was on: bring it back instead of switching it off.
                app.scheduleManager.syncRuntimeState(app.settingsRepository.settingsFlow.first())
                render(true)
                return@launch
            }
            val turnOn = !isFilterOn()
            app.setFilterByHand(turnOn)
            render(turnOn)
        }
    }

    private suspend fun isFilterOn(): Boolean =
        app.evaluateNow(app.settingsRepository.settingsFlow.first()).effectiveEnabled && Settings.canDrawOverlays(this)

    private fun render(on: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private fun openApp() = openAndCollapse(Intent(this, MainActivity::class.java))
}

/** A tile for one of the phone's switches. */
abstract class SwitchTileService : TileService() {

    protected val app: LumaNightApplication get() = applicationContext as LumaNightApplication

    abstract fun isOn(settings: AppSettings): Boolean
    abstract suspend fun turn(on: Boolean)

    override fun onStartListening() {
        super.onStartListening()
        app.appScope.launch { render() }
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) return openAndCollapse(Intent(this, MainActivity::class.java))
        app.appScope.launch {
            turn(!isOn(app.settingsRepository.settingsFlow.first()))
            render()
        }
    }

    private suspend fun render() {
        val on = isOn(app.settingsRepository.settingsFlow.first())
        qsTile?.apply { state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE }?.updateTile()
    }
}

class AutomaticTileService : SwitchTileService() {
    override fun isOn(settings: AppSettings) = settings.isAutomatic
    override suspend fun turn(on: Boolean) = app.setAutomatic(on)
}

class ExtraDimTileService : SwitchTileService() {
    override fun isOn(settings: AppSettings) = settings.extraDimEnabled && app.evaluateNow(settings).effectiveEnabled
    override suspend fun turn(on: Boolean) = app.setExtraDim(on)
}

class OutsideTileService : SwitchTileService() {
    override fun isOn(settings: AppSettings) = settings.isOutside(System.currentTimeMillis())
    override suspend fun turn(on: Boolean) = app.setOutside(on)
}

/** Quick Settings tile that goes straight to the black screen from any app. */
class BlackScreenTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        // This one is a button, not a switch, so it never shows as "on".
        qsTile?.apply { state = Tile.STATE_INACTIVE }?.updateTile()
    }

    override fun onClick() {
        super.onClick()
        // Starting an activity closes the panel, which would otherwise stay on top of the black screen.
        openAndCollapse(Intent(this, QuickActionActivity::class.java).setAction(QuickActionActivity.ACTION_QUICK_CURTAIN))
    }
}

@SuppressLint("StartActivityAndCollapseDeprecated")
@Suppress("DEPRECATION")
private fun TileService.openAndCollapse(intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startActivityAndCollapse(PendingIntent.getActivity(this, 3, intent, PendingIntent.FLAG_IMMUTABLE))
    } else {
        startActivityAndCollapse(intent)
    }
}
