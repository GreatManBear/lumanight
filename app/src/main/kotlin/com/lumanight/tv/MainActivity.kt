package com.lumanight.tv

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.model.ColorSpectrumMode
import com.lumanight.tv.service.BlackScreenTileService
import com.lumanight.tv.service.FilterTileService
import com.lumanight.tv.ui.AutoMode
import com.lumanight.tv.ui.LumaNightTvScreen
import com.lumanight.tv.ui.MainUiState
import com.lumanight.tv.ui.MainViewModel
import com.lumanight.tv.ui.PhoneActions
import com.lumanight.tv.ui.PhoneScreen
import com.lumanight.tv.ui.PhoneTheme
import com.lumanight.tv.ui.PhoneTile
import com.lumanight.tv.ui.TvActions
import com.lumanight.tv.ui.theme.LumaNightTvTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.refreshDiagnosticsAndSync()
    }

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
        onAutoNightChange = { enabled ->
            if (enabled) ensureNotificationPermissionIfNeeded()
            viewModel.setAutoNight(enabled)
        },
        onToggleNow = {
            ensureNotificationPermissionIfNeeded()
            viewModel.toggleMasterFilter()
        },
        onPreview = viewModel::showPreview,
        onBlackScreen = {
            ensureNotificationPermissionIfNeeded()
            viewModel.engageSleepCurtain()
        },
        onAutoLevelChange = viewModel::selectAutoLevel,
        onStartTimer = { minutes ->
            ensureNotificationPermissionIfNeeded()
            viewModel.startSleepDrift(minutes)
        },
        onExtendTimer = viewModel::extendSleepTimer,
        onCancelTimer = viewModel::cancelSleepDrift,
        onTimerEndChange = viewModel::setDriftEndAction,
        onSleepSoundChange = viewModel::setSleepNoiseMode,
        onSleepSoundLevelChange = viewModel::setSleepNoiseLevelPercent,
        onUseSunsetChange = viewModel::setUseSolarSchedule,
        onRegionChange = viewModel::setLatitudeZone,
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
        onColorChange = viewModel::setColorSpectrumMode,
        onApplyLook = { viewModel.applyLook(it.dimPercent, it.warmthPercent, ColorSpectrumMode.fromId(it.spectrumId)) },
        onSaveLook = { viewModel.saveLook("") },
        onRemoveLook = viewModel::removeLook,
        onSoftenFlashesChange = viewModel::setAntiFlashSoftenerPercent,
        onDarkEdgesChange = viewModel::setEdgeVignettePercent,
        onScreenTypeChange = viewModel::setDisplayPanelSelection,
        onSystemBrightnessChange = { viewModel.toggleSystemBrightnessSync(this, it) },
        onSystemBrightnessPercentChange = viewModel::setSystemBrightnessPercent,
        onClockChange = viewModel::setDarkClockOnCurtain,
        onOpenPictureSettings = { viewModel.openNativeDisplaySettings(this) },
        onNightSoundChange = viewModel::setAutoNightSoundEnabled,
        onSoundProfileChange = viewModel::selectSoundProfilePreset,
        onVoiceClarityChange = viewModel::setDialogueClarityDb,
        onBassChange = viewModel::setSubBassCutDb,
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
        onToggleFilter = {
            ensureNotificationPermissionIfNeeded()
            viewModel.toggleMasterFilter()
        },
        onEngageCurtain = {
            ensureNotificationPermissionIfNeeded()
            viewModel.engageSleepCurtain()
        },
        onApplyLook = viewModel::applyLook,
        onDimChange = viewModel::setDimPercent,
        onWarmthChange = viewModel::setWarmthPercent,
        onStartTimer = { minutes ->
            ensureNotificationPermissionIfNeeded()
            viewModel.startSleepDrift(minutes)
        },
        onCancelTimer = viewModel::cancelSleepDrift,
        onTimerEndChange = viewModel::setDriftEndAction,
        onTimerLowersVolumeChange = viewModel::setAutoVolumeDriftEnabled,
        onExtendTimer = viewModel::extendSleepTimer,
        onAutoModeChange = { mode ->
            if (mode != AutoMode.OFF) ensureNotificationPermissionIfNeeded()
            viewModel.setPhoneAutoMode(mode)
        },
        onStartTimeChange = { viewModel.adjustNightStartMinutes(it - uiState.settings.nightStartMinutes) },
        onAutoLevelChange = viewModel::setAutomaticLevel,
        onEndTimeChange = { viewModel.adjustDayStartMinutes(it - uiState.settings.dayStartMinutes) },
        onRepeatChange = viewModel::setScheduleRepeat,
        onWeekendHoursChange = viewModel::setWeekendHours,
        onPickedNightChange = viewModel::setPickedNight,
        onWakeFadeChange = viewModel::setWakeFadeMinutes,
        onFadeInChange = viewModel::selectFadeDuration,
        onAdvancedChange = viewModel::setAdvancedMode,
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

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestQuickSettingsTile(tile: PhoneTile) {
        val isFilter = tile == PhoneTile.FILTER
        getSystemService(StatusBarManager::class.java)?.requestAddTileService(
            ComponentName(this, if (isFilter) FilterTileService::class.java else BlackScreenTileService::class.java),
            getString(if (isFilter) R.string.tile_label else R.string.tile_black_label),
            Icon.createWithResource(this, if (isFilter) R.drawable.ic_night_tile else R.drawable.ic_black_tile),
            mainExecutor,
        ) { }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnosticsAndSync(forceReprobeDsp = false)
    }

    private fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
