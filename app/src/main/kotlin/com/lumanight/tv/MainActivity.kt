package com.lumanight.tv

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.service.AutomaticTileService
import com.lumanight.tv.service.BlackScreenTileService
import com.lumanight.tv.service.ExtraDimTileService
import com.lumanight.tv.service.FilterTileService
import com.lumanight.tv.service.OutsideTileService
import com.lumanight.tv.ui.LumaNightTvScreen
import com.lumanight.tv.ui.MainUiState
import com.lumanight.tv.ui.MainViewModel
import com.lumanight.tv.ui.PhoneActions
import com.lumanight.tv.ui.PhoneScreen
import com.lumanight.tv.ui.PhoneTheme
import com.lumanight.tv.ui.PhoneTile
import com.lumanight.tv.ui.TvActions
import com.lumanight.tv.ui.theme.LumaNightTvTheme
import com.lumanight.tv.widget.NightWidget
import com.lumanight.tv.widget.OutsideWidget

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!isTvDevice()) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            )
            setContent {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                PhoneTheme { PhoneScreen(uiState, phoneActions(uiState)) }
            }
            return
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            LumaNightTvTheme { LumaNightTvScreen(uiState, tvActions()) }
        }
    }

    private fun tvActions() = TvActions(
        onAutoNightChange = viewModel::setAutoNight,
        onToggleNow = viewModel::toggleMasterFilter,
        onComparingChange = viewModel::setComparing,
        onBlackScreen = viewModel::engageSleepCurtain,
        onAutoLevelChange = viewModel::selectAutoLevel,
        onStartTimer = viewModel::startSleepDrift,
        onExtendTimer = viewModel::extendSleepTimer,
        onCancelTimer = viewModel::cancelSleepDrift,
        onTimerEndChange = viewModel::setDriftEndAction,
        onSleepSoundChange = viewModel::setSleepNoiseMode,
        onSleepSoundLevelChange = viewModel::setSleepNoiseLevelPercent,
        onUseSunsetChange = viewModel::setUseSolarSchedule,
        onSunsetOffsetChange = viewModel::setSolarSunsetOffsetMinutes,
        onRepeatChange = viewModel::setScheduleRepeat,
        onAdjustNightStart = viewModel::adjustNightStartMinutes,
        onAdjustDayStart = viewModel::adjustDayStartMinutes,
        onWeekendHoursChange = viewModel::setWeekendHours,
        onPickedNightChange = viewModel::setPickedNight,
        onSoftStartChange = viewModel::setEveningStageEnabled,
        onAdjustSoftStart = viewModel::adjustEveningStartMinutes,
        onWakeFadeChange = viewModel::setWakeFadeMinutes,
        onDimChange = viewModel::setDimPercent,
        onWarmthChange = viewModel::setWarmthPercent,
        onApplyLook = viewModel::applyLook,
        onSaveLook = { viewModel.saveLook("") },
        onRemoveLook = viewModel::removeLook,
        onSystemBrightnessChange = { viewModel.toggleSystemBrightnessSync(this, it) },
        onSystemBrightnessPercentChange = viewModel::setSystemBrightnessPercent,
        onClockChange = viewModel::setDarkClockOnCurtain,
        onOpenPictureSettings = { viewModel.openNativeDisplaySettings(this) },
        onSoundDemo = viewModel::playSoundDemo,
        onNightSoundChange = viewModel::setAutoNightSoundEnabled,
        onSoundProfileChange = viewModel::selectSoundProfilePreset,
        onLowerVolumeChange = viewModel::setAutoVolumeDriftEnabled,
        onNightVolumeChange = viewModel::setNightVolumePercent,
        onTimerVolumeChange = viewModel::setSleepWhisperVolumePercent,
        onTestVolume = viewModel::testNightVolumeStepDownNow,
        onOpenSoundSettings = { viewModel.openNativeSoundSettings(this) },
        onPhoneRemoteChange = viewModel::setPhoneRemote,
        onAdvancedChange = viewModel::setAdvancedMode,
        onOpenScreensaverSettings = { viewModel.openScreensaverSettings(this) },
        onOpenAppInfo = { viewModel.openAppBatteryInfo(this) },
        onRequestOverlay = viewModel::requestOverlayPermissionFlow,
        onAcceptDisclosure = { viewModel.acceptDisclosureAndLaunchSettings(this) },
        onDismissDisclosure = viewModel::dismissDisclosure,
        onOpenHelp = viewModel::openPermissionHelpDialog,
        onDismissHelp = viewModel::dismissPermissionHelpDialog,
        onOpenTvSettings = { viewModel.openGeneralTvSettings(this) },
        onDismissStatus = viewModel::clearStatusBanner,
    )

    private fun phoneActions(uiState: MainUiState) = PhoneActions(
        onToggleFilter = viewModel::toggleMasterFilter,
        onEngageCurtain = viewModel::engageSleepCurtain,
        onComparingChange = viewModel::setComparing,
        onNightSoundChange = viewModel::setAutoNightSoundEnabled,
        onSoundDemo = viewModel::playSoundDemo,
        onBrightnessPercentChange = viewModel::setSystemBrightnessPercent,
        onLevelChange = viewModel::selectAutoLevel,
        onApplyLook = viewModel::applyLook,
        onDimChange = viewModel::setDimPercent,
        onWarmthChange = viewModel::setWarmthPercent,
        onStartTimer = viewModel::startSleepDrift,
        onCancelTimer = viewModel::cancelSleepDrift,
        onTimerEndChange = viewModel::setDriftEndAction,
        onTimerLowersVolumeChange = viewModel::setAutoVolumeDriftEnabled,
        onExtendTimer = viewModel::extendSleepTimer,
        onAutoModeChange = viewModel::setPhoneAutoMode,
        onStartTimeChange = { viewModel.adjustNightStartMinutes(it - uiState.settings.nightStartMinutes) },
        onEndTimeChange = { viewModel.adjustDayStartMinutes(it - uiState.settings.dayStartMinutes) },
        onRepeatChange = viewModel::setScheduleRepeat,
        onWeekendHoursChange = viewModel::setWeekendHours,
        onPickedNightChange = viewModel::setPickedNight,
        onWakeFadeChange = viewModel::setWakeFadeMinutes,
        onFadeInChange = viewModel::selectFadeDuration,
        onExtraDimChange = viewModel::setExtraDim,
        onOutsideChange = viewModel::setOutside,
        onOutsideMinutesChange = viewModel::setOutsideMinutes,
        onOpenDisplaySettings = { viewModel.openNativeDisplaySettings(this) },
        onAddOutsideWidget = widgets()?.let { manager -> { manager.requestPinAppWidget(ComponentName(this, OutsideWidget::class.java), null, null) } },
        onAddWidget = widgets()?.let { manager -> { manager.requestPinAppWidget(ComponentName(this, NightWidget::class.java), null, null) } },
        onSaveLook = viewModel::saveLook,
        onRemoveLook = viewModel::removeLook,
        onBrightnessSyncChange = { viewModel.toggleSystemBrightnessSync(this, it) },
        onClockChange = viewModel::setDarkClockOnCurtain,
        onNoiseChange = viewModel::setSleepNoiseMode,
        onNoiseLevelChange = viewModel::setSleepNoiseLevelPercent,
        onRequestOverlay = viewModel::requestOverlayPermissionFlow,
        onAcceptDisclosure = { viewModel.acceptDisclosureAndLaunchSettings(this) },
        onDismissDisclosure = viewModel::dismissDisclosure,
        onDismissHelp = viewModel::dismissPermissionHelpDialog,
        onOpenSettings = { viewModel.openGeneralTvSettings(this) },
        onAddTile = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ::requestQuickSettingsTile else null,
        onOpenBatterySettings = { viewModel.openAppBatteryInfo(this) },
        onDismissStatus = viewModel::clearStatusBanner,
    )

    private fun widgets() = AppWidgetManager.getInstance(this)?.takeIf { it.isRequestPinAppWidgetSupported }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestQuickSettingsTile(tile: PhoneTile) {
        val (service, label, icon) = when (tile) {
            PhoneTile.FILTER -> Triple(FilterTileService::class.java, R.string.tile_label, R.drawable.ic_night_tile)
            PhoneTile.AUTOMATIC -> Triple(AutomaticTileService::class.java, R.string.tile_auto_label, R.drawable.ic_auto)
            PhoneTile.EXTRA_DIM -> Triple(ExtraDimTileService::class.java, R.string.tile_extra_dim_label, R.drawable.ic_extra_dim)
            PhoneTile.OUTSIDE -> Triple(OutsideTileService::class.java, R.string.tile_outside_label, R.drawable.ic_outside)
            PhoneTile.BLACK_SCREEN -> Triple(BlackScreenTileService::class.java, R.string.tile_black_label, R.drawable.ic_black_tile)
        }
        getSystemService(StatusBarManager::class.java)?.requestAddTileService(
            ComponentName(this, service), getString(label), Icon.createWithResource(this, icon), mainExecutor,
        ) { }
    }

    override fun onStop() {
        super.onStop()
        viewModel.playSoundDemo(null)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnosticsAndSync(forceReprobeDsp = false)
    }
}
