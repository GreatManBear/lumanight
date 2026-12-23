package com.lumanight.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.lumanight.tv.Preview
import com.lumanight.tv.R
import com.lumanight.tv.engine.AutoSleepResolver
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.ColorSpectrumMode
import com.lumanight.tv.model.DisplayPanelProfile
import com.lumanight.tv.model.DisplayPanelSelection
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.SavedLook
import com.lumanight.tv.model.SavedLooks
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.model.SoundProfilePreset
import com.lumanight.tv.remote.QrCode
import com.lumanight.tv.scheduler.LatitudeZone
import com.lumanight.tv.scheduler.ScheduleCalculator
import com.lumanight.tv.scheduler.formatTimeOfDay
import com.lumanight.tv.scheduler.nightStatus
import com.lumanight.tv.ui.components.LocalMenuFocus
import com.lumanight.tv.ui.components.leftGoesToMenu
import com.lumanight.tv.ui.components.OverlayDisclosureDialog
import com.lumanight.tv.ui.components.PermissionHelpDialog
import com.lumanight.tv.ui.components.TvActionButton
import com.lumanight.tv.ui.components.TvCardText
import com.lumanight.tv.ui.components.TvChoiceGrid
import com.lumanight.tv.ui.components.TvLevelCard
import com.lumanight.tv.ui.components.TvSectionCard
import com.lumanight.tv.ui.components.TvStepperBar
import com.lumanight.tv.ui.components.TvTimePickerRow
import com.lumanight.tv.ui.components.TvToggleRow
import com.lumanight.tv.ui.components.tvSwitchColors
import com.lumanight.tv.ui.theme.LumaColors
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

enum class TvPage(val title: String, val caption: String, val advancedOnly: Boolean = false) {
    TONIGHT("Tonight", "A softer TV every night, by itself"),
    SCHEDULE("Schedule", "When the night starts and ends"),
    PICTURE("Picture", "Set your own level", advancedOnly = true),
    SOUND("Sound", "Quieter nights, clearer voices", advancedOnly = true),
    PHONE("Phone Remote", "Change these settings from your phone"),
    HELP("Help", "Permissions, screensaver and privacy"),
}

/** Everything the TV screen can ask for. */
data class TvActions(
    val onAutoNightChange: (Boolean) -> Unit = {},
    val onToggleNow: () -> Unit = {},
    val onPreview: () -> Unit = {},
    val onBlackScreen: () -> Unit = {},
    val onAutoLevelChange: (AutoLevel) -> Unit = {},
    val onStartTimer: (Int) -> Unit = {},
    val onExtendTimer: () -> Unit = {},
    val onCancelTimer: () -> Unit = {},
    val onTimerEndChange: (DriftEndAction) -> Unit = {},
    val onSleepSoundChange: (SleepNoiseMode) -> Unit = {},
    val onSleepSoundLevelChange: (Int) -> Unit = {},

    val onUseSunsetChange: (Boolean) -> Unit = {},
    val onRegionChange: (LatitudeZone) -> Unit = {},
    val onSunsetOffsetChange: (Int) -> Unit = {},
    val onRepeatChange: (ScheduleRepeat) -> Unit = {},
    val onAdjustNightStart: (Int) -> Unit = {},
    val onAdjustDayStart: (Int) -> Unit = {},
    val onWeekendHoursChange: (start: Int, end: Int) -> Unit = { _, _ -> },
    val onPickedNightChange: (DayOfWeek, NightPlan) -> Unit = { _, _ -> },
    val onSoftStartChange: (Boolean) -> Unit = {},
    val onAdjustSoftStart: (Int) -> Unit = {},
    val onWakeFadeChange: (Int) -> Unit = {},

    val onDimChange: (Int) -> Unit = {},
    val onWarmthChange: (Int) -> Unit = {},
    val onColorChange: (ColorSpectrumMode) -> Unit = {},
    val onApplyLook: (SavedLook) -> Unit = {},
    val onSaveLook: () -> Unit = {},
    val onRemoveLook: (String) -> Unit = {},
    val onSoftenFlashesChange: (Int) -> Unit = {},
    val onDarkEdgesChange: (Int) -> Unit = {},
    val onScreenTypeChange: (DisplayPanelSelection) -> Unit = {},
    val onSystemBrightnessChange: (Boolean) -> Unit = {},
    val onSystemBrightnessPercentChange: (Int) -> Unit = {},
    val onClockChange: (Boolean) -> Unit = {},
    val onOpenPictureSettings: () -> Unit = {},

    val onNightSoundChange: (Boolean) -> Unit = {},
    val onSoundProfileChange: (SoundProfilePreset) -> Unit = {},
    val onVoiceClarityChange: (Int) -> Unit = {},
    val onBassChange: (Int) -> Unit = {},
    val onLowerVolumeChange: (Boolean) -> Unit = {},
    val onNightVolumeChange: (Int) -> Unit = {},
    val onTimerVolumeChange: (Int) -> Unit = {},
    val onTestVolume: () -> Unit = {},
    val onOpenSoundSettings: () -> Unit = {},

    val onPhoneRemoteChange: (Boolean) -> Unit = {},

    val onAdvancedChange: (Boolean) -> Unit = {},
    val onOpenScreensaverSettings: () -> Unit = {},
    val onOpenAppInfo: () -> Unit = {},
    val onRequestOverlay: () -> Unit = {},
    val onAcceptDisclosure: () -> Unit = {},
    val onDismissDisclosure: () -> Unit = {},
    val onOpenHelp: () -> Unit = {},
    val onDismissHelp: () -> Unit = {},
    val onOpenTvSettings: () -> Unit = {},
    val onDismissStatus: () -> Unit = {},
)

@Composable
fun LumaNightTvScreen(uiState: MainUiState, actions: TvActions) {
    val advanced = uiState.settings.advancedMode
    val pages = TvPage.entries.filter {
        (advanced || !it.advancedOnly) && (it != TvPage.PHONE || uiState.phoneRemoteAvailable)
    }
    var chosenPage by rememberSaveable { mutableStateOf(TvPage.TONIGHT) }
    // Leaving advanced mode also leaves its pages.
    val page = chosenPage.takeIf { it in pages } ?: TvPage.TONIGHT
    var showPrivacyPolicy by rememberSaveable { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }
    val menuFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()

    BackHandler(
        enabled = uiState.showDisclosureDialog || uiState.showPermissionHelpDialog || page != TvPage.TONIGHT,
    ) {
        when {
            uiState.showDisclosureDialog -> actions.onDismissDisclosure()
            uiState.showPermissionHelpDialog -> actions.onDismissHelp()
            else -> chosenPage = TvPage.TONIGHT
        }
    }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    LaunchedEffect(page) { scroll.scrollTo(0) }

    Box(Modifier.fillMaxSize().background(LumaColors.ObsidianBg)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            NavigationRail(
                pages = pages,
                selected = page,
                current = menuFocus,
                advanced = advanced,
                onSelect = { chosenPage = it },
                onAdvancedChange = actions.onAdvancedChange,
                modifier = Modifier.width(190.dp).fillMaxHeight(),
            )
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PageHeader(page, uiState)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // Down on the last row must not jump over to the mode button in the menu.
                        .focusProperties {
                            onExit = { if (requestedFocusDirection == FocusDirection.Down) cancelFocusChange() }
                        }
                        .focusGroup()
                        .verticalScroll(scroll)
                        // Room for the focus outline, which the scroll area would cut off.
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CompositionLocalProvider(LocalMenuFocus provides menuFocus) {
                        if (!uiState.capabilities.hasOverlayPermission) PermissionCard(actions)
                        uiState.statusBannerMessage?.let { MessageCard(it, actions.onDismissStatus) }
                        when (page) {
                            TvPage.TONIGHT -> TonightPage(uiState, actions, firstFocus)
                            TvPage.SCHEDULE -> SchedulePage(uiState, actions)
                            TvPage.PICTURE -> PicturePage(uiState, actions)
                            TvPage.SOUND -> SoundPage(uiState, actions)
                            TvPage.PHONE -> PhonePage(uiState, actions)
                            TvPage.HELP -> HelpPage(uiState, actions, onShowPrivacyPolicy = { showPrivacyPolicy = true })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        if (uiState.showDisclosureDialog) {
            OverlayDisclosureDialog(
                onAcceptAndContinue = actions.onAcceptDisclosure,
                onDismiss = actions.onDismissDisclosure,
            )
        }
        if (uiState.showPermissionHelpDialog) {
            PermissionHelpDialog(
                brandMenuPath = uiState.capabilities.brandGuidance.overlayMenuPath,
                onOpenGeneralSettings = actions.onOpenTvSettings,
                onDismiss = actions.onDismissHelp,
            )
        }
        if (showPrivacyPolicy) PrivacyDialog(onClose = { showPrivacyPolicy = false })
    }
}

@Composable
private fun PageHeader(page: TvPage, uiState: MainUiState) {
    val (badge, color) = when {
        uiState.isCurtainActive -> "Black screen" to LumaColors.WarmAmber
        uiState.resolvedState.isFilterActive -> "On" to LumaColors.WarmAmber
        uiState.preview == Preview.PICTURE -> "Preview" to LumaColors.CalmTeal
        uiState.settings.isAutomatic -> "Ready for tonight" to LumaColors.CalmTeal
        else -> "Off" to LumaColors.MutedSlate
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(page.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(page.caption, style = MaterialTheme.typography.bodyMedium, color = LumaColors.MutedSlate)
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(color.copy(alpha = 0.14f))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Text(badge, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color)
        }
    }
}

@Composable
private fun NavigationRail(
    pages: List<TvPage>,
    selected: TvPage,
    current: FocusRequester,
    advanced: Boolean,
    onSelect: (TvPage) -> Unit,
    onAdvancedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        // Coming from the page, the remote lands on the current entry instead of whichever is nearest.
        modifier = modifier.focusProperties { onEnter = { current.requestFocus() } }.focusGroup(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "LumaNight",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = LumaColors.WarmAmber,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 14.dp),
        )
        pages.forEach { page ->
            val isSelected = page == selected
            Surface(
                onClick = { onSelect(page) },
                modifier = Modifier.fillMaxWidth().then(if (isSelected) Modifier.focusRequester(current) else Modifier),
                shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (isSelected) LumaColors.ObsidianSurfaceElevated else Color.Transparent,
                    contentColor = if (isSelected) LumaColors.WarmAmber else LumaColors.SoftCream,
                    focusedContainerColor = LumaColors.SoftCream,
                    focusedContentColor = LumaColors.OnLight,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
            ) {
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        TvActionButton(
            text = if (advanced) "Simple View" else "More Settings",
            onClick = { onAdvancedChange(!advanced) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TonightPage(uiState: MainUiState, actions: TvActions, firstFocus: FocusRequester) {
    val settings = uiState.settings
    val resolved = uiState.resolvedState
    val isOn = resolved.isFilterActive
    val context = LocalContext.current

    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BigCard(
            title = "Auto Night Light",
            line = if (settings.isAutomatic || isOn) {
                nightStatus(context, settings, uiState.scheduleEvaluation, uiState.now)
            } else {
                "Press OK once. Every night the TV gets softer and quieter by itself."
            },
            highlighted = settings.isAutomatic,
            onClick = { actions.onAutoNightChange(!settings.isAutomatic) },
            modifier = Modifier.weight(1.9f).focusRequester(firstFocus),
            checked = settings.isAutomatic,
        )
        BigCard(
            title = "Black Screen",
            line = "Sound keeps playing. OK brings the picture back.",
            highlighted = false,
            onClick = actions.onBlackScreen,
            modifier = Modifier.weight(1f),
        )
    }

    SectionTitle(
        "How Strong",
        if (settings.autoModeEnabled) {
            "Choosing one shows it for a few seconds. It waits for the night."
        } else {
            val (dim, warmth) = settings.nightLevels
            "You use your own level: $dim% darker, $warmth% warm. Choose Auto 1, 2 or 3 to go back."
        },
    )
    TvChoiceGrid(items = AutoLevel.entries, columns = 3, spacing = 14) { level, mod ->
        TvLevelCard(
            level = level,
            selected = settings.autoModeEnabled && settings.autoLevel == level,
            onClick = { actions.onAutoLevelChange(level) },
            modifier = mod,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TvActionButton(text = if (isOn) "Turn Off Now" else "Turn On Now", onClick = actions.onToggleNow)
        TvActionButton(text = "Preview", enabled = !isOn, onClick = actions.onPreview)
    }

    TvSectionCard {
        val left = resolved.driftRemainingMinutes
        TvCardText(
            title = "Sleep Timer",
            subtitle = left?.let { "$it min left" } ?: "Slowly gets darker and quieter while you fall asleep.",
            subtitleColor = if (left != null) LumaColors.CalmTeal else LumaColors.MutedSlate,
        )
        if (left == null) {
            TvChoiceGrid(items = AppSettings.DRIFT_DURATION_OPTIONS.filter { it > 0 }, columns = 4) { minutes, mod ->
                TvActionButton(text = "$minutes min", onClick = { actions.onStartTimer(minutes) }, modifier = mod)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvActionButton(
                    text = "+15 min",
                    enabled = left > 0 && settings.driftDurationMinutes < AppSettings.MAX_DRIFT_DURATION_MINUTES,
                    onClick = actions.onExtendTimer,
                )
                TvActionButton(text = "Stop Timer", onClick = actions.onCancelTimer)
            }
        }
        Text("When it ends", style = MaterialTheme.typography.bodyMedium, color = LumaColors.MutedSlate)
        TvChoiceGrid(items = timerEndings, columns = 4) { (action, label), mod ->
            TvActionButton(
                text = label,
                selected = settings.driftEndActionId == action.id,
                onClick = { actions.onTimerEndChange(action) },
                modifier = mod,
            )
        }
    }

    SleepSoundCard(settings, actions)
}

private val timerEndings = listOf(
    DriftEndAction.KEEP_PLAYING_WHISPER to "Keep Playing",
    DriftEndAction.ENGAGE_SLEEP_CURTAIN to "Go Black",
    DriftEndAction.PAUSE_MEDIA to "Pause",
    DriftEndAction.CURTAIN_AND_PAUSE to "Black + Pause",
)

@Composable
private fun SleepSoundCard(settings: AppSettings, actions: TvActions) {
    val chosen = if (settings.autoAmbientBedEnabled) {
        SleepNoiseMode.fromId(settings.sleepNoiseModeId)
    } else {
        SleepNoiseMode.OFF
    }
    TvSectionCard {
        TvCardText(
            title = "Sleep Sound",
            subtitle = "Plays quietly under your show at night. Choosing one lets you hear it for a few seconds.",
        )
        TvChoiceGrid(items = SleepNoiseMode.entries, columns = 5, spacing = 8) { mode, mod ->
            TvActionButton(
                text = mode.label,
                selected = chosen == mode,
                onClick = { actions.onSleepSoundChange(mode) },
                modifier = mod,
            )
        }
    }
    if (chosen != SleepNoiseMode.OFF && settings.advancedMode) {
        TvStepperBar(
            label = "Sleep Sound Level",
            value = settings.sleepNoiseLevelPercent,
            minValue = AppSettings.MIN_NOISE_LEVEL_PERCENT,
            maxValue = AppSettings.MAX_NOISE_LEVEL_PERCENT,
            step = 5,
            onValueChange = actions.onSleepSoundLevelChange,
        )
    }
}

@Composable
private fun BigCard(
    title: String,
    line: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(112.dp),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(22.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (highlighted) LumaColors.WarmAmberDark else LumaColors.ObsidianSurface,
            contentColor = LumaColors.SoftCream,
            focusedContainerColor = if (highlighted) LumaColors.WarmAmberDark else LumaColors.ObsidianSurfaceElevated,
            focusedContentColor = LumaColors.SoftCream,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, LumaColors.SoftCream), shape = RoundedCornerShape(22.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = if (checked != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (highlighted) LumaColors.WarmAmber else LumaColors.SoftCream,
                )
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (highlighted) LumaColors.SoftCream else LumaColors.MutedSlate,
                )
            }
            if (checked != null) Switch(checked = checked, onCheckedChange = null, colors = tvSwitchColors())
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 4.dp, start = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = LumaColors.MutedSlate) }
    }
}

@Composable
private fun SchedulePage(uiState: MainUiState, actions: TvActions) {
    val context = LocalContext.current
    val settings = uiState.settings
    val boundaries = uiState.effectiveBoundaries

    TvToggleRow(
        title = "Auto Night Light",
        subtitle = if (settings.isAutomatic) {
            nightStatus(context, settings, uiState.scheduleEvaluation, uiState.now)
        } else {
            "Off. The hours below are used once you turn it on."
        },
        checked = settings.isAutomatic,
        onCheckedChange = actions.onAutoNightChange,
    )
    TvToggleRow(
        title = "Follow Sunset and Sunrise",
        subtitle = if (settings.useSolarSchedule) {
            val start = if (settings.eveningStageEnabled) boundaries.eveningStartMinutes else boundaries.nightStartMinutes
            "Today from ${formatTimeOfDay(context, start)} to ${formatTimeOfDay(context, boundaries.dayStartMinutes)}, every night"
        } else {
            "Moves with the seasons. Estimated from the time zone, no location used."
        },
        checked = settings.useSolarSchedule,
        onCheckedChange = actions.onUseSunsetChange,
    )
    if (!settings.useSolarSchedule) ScheduleNights(settings, actions)

    TvToggleRow(
        title = "Soft Start",
        subtitle = when {
            settings.useSolarSchedule -> "Half as strong from sunset, full strength two hours later"
            settings.scheduleRepeat == ScheduleRepeat.EVERY_NIGHT ->
                "Half as strong from ${formatTimeOfDay(context, settings.eveningStartMinutes)} until the night starts"
            else -> "Half as strong for ${spokenMinutes(ScheduleCalculator.eveningLeadMinutes(settings))} before the night starts"
        },
        checked = settings.eveningStageEnabled,
        onCheckedChange = actions.onSoftStartChange,
    )
    if (settings.advancedMode && settings.eveningStageEnabled && !settings.useSolarSchedule) {
        val lead = ScheduleCalculator.eveningLeadMinutes(settings)
        if (settings.scheduleRepeat == ScheduleRepeat.EVERY_NIGHT) {
            TvTimePickerRow("Soft Start From", null, settings.eveningStartMinutes, actions.onAdjustSoftStart)
        } else {
            TvStepperBar(
                label = "Soft Start Length",
                value = lead,
                minValue = 15,
                maxValue = 240,
                step = 15,
                valueSuffix = " min",
                onValueChange = { actions.onAdjustSoftStart(lead - it) },
            )
        }
    }
    TvToggleRow(
        title = "Gentle Wake-Up",
        subtitle = "Slowly clears the picture over the last ${
            settings.wakeFadeMinutes.takeIf { it > 0 } ?: AppSettings.DEFAULT_WAKE_FADE_MINUTES
        } minutes",
        checked = settings.wakeFadeMinutes > 0,
        onCheckedChange = { actions.onWakeFadeChange(if (it) AppSettings.DEFAULT_WAKE_FADE_MINUTES else 0) },
    )

    if (settings.advancedMode && settings.useSolarSchedule) {
        TvSectionCard {
            TvCardText("Region", "Only used to estimate sunset")
            TvChoiceGrid(items = LatitudeZone.entries, columns = 3) { zone, mod ->
                TvActionButton(
                    text = zone.label,
                    selected = LatitudeZone.fromId(settings.latitudeZoneId) == zone,
                    onClick = { actions.onRegionChange(zone) },
                    modifier = mod,
                )
            }
        }
        TvStepperBar(
            label = "Start Before or After Sunset",
            value = settings.solarSunsetOffsetMinutes,
            minValue = AppSettings.MIN_SOLAR_OFFSET_MINUTES,
            maxValue = AppSettings.MAX_SOLAR_OFFSET_MINUTES,
            step = 15,
            valueSuffix = " min",
            signedPrefix = true,
            onValueChange = actions.onSunsetOffsetChange,
        )
    }
}

private fun spokenMinutes(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** Which nights, and from when to when. */
@Composable
private fun ScheduleNights(settings: AppSettings, actions: TvActions) {
    val context = LocalContext.current
    val repeat = settings.scheduleRepeat
    TvSectionCard {
        TvCardText("Which Nights")
        TvChoiceGrid(items = ScheduleRepeat.entries, columns = 3) { option, mod ->
            TvActionButton(
                text = option.label,
                selected = repeat == option,
                onClick = { if (repeat != option) actions.onRepeatChange(option) },
                modifier = mod,
            )
        }
    }
    when (repeat) {
        ScheduleRepeat.EVERY_NIGHT -> {
            TvTimePickerRow("Night Starts", null, settings.nightStartMinutes, actions.onAdjustNightStart)
            TvTimePickerRow("Morning", null, settings.dayStartMinutes, actions.onAdjustDayStart)
        }
        ScheduleRepeat.WEEKDAYS_AND_WEEKEND -> {
            val weekend = settings.nightPlan(DayOfWeek.FRIDAY)
            TvTimePickerRow("Weekday Nights Start", "Sunday to Thursday", settings.nightStartMinutes, actions.onAdjustNightStart)
            TvTimePickerRow("Weekday Mornings", "Monday to Friday", settings.dayStartMinutes, actions.onAdjustDayStart)
            TvTimePickerRow("Weekend Nights Start", "Friday and Saturday", weekend.startMinutes, {
                actions.onWeekendHoursChange(weekend.startMinutes + it, weekend.endMinutes)
            })
            TvTimePickerRow("Weekend Mornings", "Saturday and Sunday", weekend.endMinutes, {
                actions.onWeekendHoursChange(weekend.startMinutes, weekend.endMinutes + it)
            })
        }
        ScheduleRepeat.PICK_NIGHTS -> {
            var day by rememberSaveable { mutableStateOf(LocalDateTime.now().minusHours(5).dayOfWeek) }
            val plan = settings.nightPlan(day)
            val dayName = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            TvSectionCard {
                Text(
                    text = "Choose a night to change. A night belongs to the evening it starts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumaColors.MutedSlate,
                )
                TvChoiceGrid(items = weekInLocalOrder(), columns = 7, spacing = 8) { option, mod ->
                    Column(modifier = mod, horizontalAlignment = Alignment.CenterHorizontally) {
                        val night = settings.nightPlan(option)
                        TvActionButton(
                            text = option.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                            selected = option == day,
                            onClick = { day = option },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = if (night.enabled) formatTimeOfDay(context, night.startMinutes) else "Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (night.enabled) LumaColors.WarmAmber else LumaColors.MutedSlate,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            TvToggleRow(
                title = "$dayName Night",
                subtitle = if (plan.enabled) {
                    "On from ${formatTimeOfDay(context, plan.startMinutes)} to ${formatTimeOfDay(context, plan.endMinutes)}"
                } else {
                    "The TV stays normal this night"
                },
                checked = plan.enabled,
                onCheckedChange = { actions.onPickedNightChange(day, plan.copy(enabled = it)) },
            )
            if (plan.enabled) {
                TvTimePickerRow("$dayName Night Starts", null, plan.startMinutes, {
                    actions.onPickedNightChange(day, plan.copy(startMinutes = plan.startMinutes + it))
                })
                TvTimePickerRow("${day.plus(1).getDisplayName(TextStyle.FULL, Locale.ENGLISH)} Morning", null, plan.endMinutes, {
                    actions.onPickedNightChange(day, plan.copy(endMinutes = plan.endMinutes + it))
                })
            }
        }
    }
}

@Composable
private fun PicturePage(uiState: MainUiState, actions: TvActions) {
    val settings = uiState.settings
    val caps = uiState.capabilities
    val levels = AutoSleepResolver.steadyLevels(settings)

    TvSectionCard {
        Row(
            modifier = Modifier.leftGoesToMenu(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TvCardText(
                title = if (settings.autoModeEnabled) "Using ${settings.autoLevel.title}" else "Using your own level",
                subtitle = if (settings.autoModeEnabled) {
                    "Change anything below to make it your own."
                } else {
                    "Used every night, and whenever you turn the filter on."
                },
                modifier = Modifier.weight(1f),
            )
            if (!settings.autoModeEnabled) {
                TvActionButton(
                    text = "Back to ${settings.autoLevel.title}",
                    onClick = { actions.onAutoLevelChange(settings.autoLevel) },
                )
            }
        }
    }
    TvStepperBar(
        label = "Dim",
        value = levels.dimPercent,
        minValue = 0,
        maxValue = AppSettings.MAX_DIM_PERCENT,
        step = 5,
        onValueChange = actions.onDimChange,
    )
    TvStepperBar(
        label = "Warmth",
        value = levels.warmthPercent,
        minValue = 0,
        maxValue = AppSettings.MAX_WARMTH_PERCENT,
        step = 5,
        onValueChange = actions.onWarmthChange,
    )
    TvSectionCard {
        TvCardText("Color", "Amber is like a phone's night light. Red is much stronger.")
        TvChoiceGrid(items = ColorSpectrumMode.entries, columns = 4) { mode, mod ->
            TvActionButton(
                text = mode.title,
                selected = levels.spectrum == mode,
                onClick = { actions.onColorChange(mode) },
                modifier = mod,
            )
        }
    }
    MyLooksCard(settings, actions)

    SectionTitle("Fine-Tuning")
    TvStepperBar(
        label = "Soften Bright Flashes",
        subtitle = "Calms sudden white scenes. Too much looks foggy.",
        value = levels.antiFlashPercent,
        minValue = 0,
        maxValue = AppSettings.MAX_ANTI_FLASH_PERCENT,
        step = 5,
        onValueChange = actions.onSoftenFlashesChange,
    )
    TvStepperBar(
        label = "Darker Edges",
        subtitle = "Tones down channel logos and tickers",
        value = levels.edgeVignettePercent,
        minValue = 0,
        maxValue = AppSettings.MAX_EDGE_VIGNETTE_PERCENT,
        step = 5,
        onValueChange = actions.onDarkEdgesChange,
    )
    TvSectionCard {
        val detected = when (caps.panelDetection.detectedProfile) {
            DisplayPanelProfile.OLED -> "OLED"
            DisplayPanelProfile.PROJECTOR -> "a projector"
            else -> "an LED TV"
        }
        TvCardText("Screen Type", "Keeps black areas black. Automatic thinks this is $detected.")
        val chosen = DisplayPanelSelection.fromId(settings.displayPanelSelectionId)
        TvChoiceGrid(items = screenTypes, columns = 4) { (selection, label), mod ->
            TvActionButton(
                text = label,
                selected = chosen == selection || (label == "LED" && screenTypes.none { it.first == chosen }),
                onClick = { actions.onScreenTypeChange(selection) },
                modifier = mod,
            )
        }
    }
    if (caps.hasWriteSettingsPermission) {
        TvToggleRow(
            title = "Lower Android's Brightness Too",
            subtitle = "Some TVs ignore this. If nothing changes, leave it off.",
            checked = settings.systemBrightnessSyncEnabled,
            onCheckedChange = actions.onSystemBrightnessChange,
        )
        if (settings.systemBrightnessSyncEnabled) {
            TvStepperBar(
                label = "Android Brightness at Night",
                value = settings.systemBrightnessPercent,
                minValue = AppSettings.MIN_SYSTEM_BRIGHTNESS_PERCENT,
                maxValue = AppSettings.MAX_SYSTEM_BRIGHTNESS_PERCENT,
                step = 5,
                onValueChange = actions.onSystemBrightnessPercentChange,
            )
        }
    }
    TvSectionCard {
        Row(
            modifier = Modifier.leftGoesToMenu(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TvCardText(
                "TV Backlight",
                "Android TV doesn't let apps change the backlight, so LumaNight darkens the picture itself. " +
                    "The real backlight is in your TV's own picture settings.",
                modifier = Modifier.weight(1f),
            )
            TvActionButton(text = "Open Settings", onClick = actions.onOpenPictureSettings)
        }
    }
    TvToggleRow(
        title = "Clock on the Black Screen",
        subtitle = "Faint, and moves slowly to protect the screen",
        checked = settings.darkClockOnCurtain,
        onCheckedChange = actions.onClockChange,
    )
}

private val screenTypes = listOf(
    DisplayPanelSelection.AUTO to "Automatic",
    DisplayPanelSelection.OLED to "OLED",
    DisplayPanelSelection.VA_MINI_LED to "LED",
    DisplayPanelSelection.PROJECTOR to "Projector",
)

@Composable
private fun MyLooksCard(settings: AppSettings, actions: TvActions) {
    var removing by remember { mutableStateOf(false) }
    TvSectionCard {
        TvCardText(
            "My Looks",
            if (removing) "Choose the look to remove." else "Save this level and bring it back with one press.",
        )
        if (settings.savedLooks.isNotEmpty()) {
            TvChoiceGrid(items = settings.savedLooks, columns = 3) { look, mod ->
                TvActionButton(
                    text = "${look.name} (${look.dimPercent}% / ${look.warmthPercent}%)",
                    selected = !removing && !settings.autoModeEnabled && settings.dimPercent == look.dimPercent &&
                        settings.warmthPercent == look.warmthPercent && settings.colorSpectrumModeId == look.spectrumId,
                    onClick = {
                        if (removing) actions.onRemoveLook(look.name) else actions.onApplyLook(look)
                        removing = false
                    },
                    modifier = mod,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvActionButton(
                text = "Save Current Look",
                enabled = settings.savedLooks.size < SavedLooks.MAX_COUNT,
                onClick = actions.onSaveLook,
            )
            if (settings.savedLooks.isNotEmpty()) {
                TvActionButton(
                    text = if (removing) "Cancel" else "Remove a Look",
                    onClick = { removing = !removing },
                )
            }
        }
    }
}

@Composable
private fun SoundPage(uiState: MainUiState, actions: TvActions) {
    val settings = uiState.settings
    val caps = uiState.capabilities
    val nightSoundOn = settings.nightSoundEnabled && caps.supportsAnyDspEngine

    TvToggleRow(
        title = "Night Sound",
        subtitle = if (caps.supportsAnyDspEngine) {
            "Clearer voices, less boom, softer loud scenes. Works in apps that allow it."
        } else {
            "This TV doesn't let apps change the sound. Lowering the volume still works."
        },
        checked = nightSoundOn,
        enabled = caps.supportsAnyDspEngine,
        onCheckedChange = actions.onNightSoundChange,
    )
    if (nightSoundOn) {
        TvSectionCard {
            val chosen = SoundProfilePreset.fromId(settings.soundProfilePresetId)
            TvCardText("Style", soundStyles.firstOrNull { it.first == chosen }?.third ?: "Your own mix")
            TvChoiceGrid(items = soundStyles, columns = 4) { (preset, label, _), mod ->
                TvActionButton(
                    text = label,
                    selected = chosen == preset,
                    onClick = { actions.onSoundProfileChange(preset) },
                    modifier = mod,
                )
            }
        }
        TvStepperBar(
            label = "Voices",
            subtitle = "Lifts speech so you can keep the volume lower",
            value = settings.dialogueClarityDb,
            minValue = AppSettings.MIN_DIALOGUE_DB,
            maxValue = AppSettings.MAX_DIALOGUE_DB,
            step = 1,
            valueSuffix = " dB",
            signedPrefix = true,
            onValueChange = actions.onVoiceClarityChange,
        )
        TvStepperBar(
            label = "Bass",
            subtitle = "Less bass means less rumble through walls and floors",
            value = settings.subBassCutDb,
            minValue = AppSettings.MIN_SUB_BASS_DB,
            maxValue = AppSettings.MAX_SUB_BASS_DB,
            step = 1,
            valueSuffix = " dB",
            signedPrefix = true,
            onValueChange = actions.onBassChange,
        )
    }

    TvToggleRow(
        title = "Lower the Volume",
        subtitle = if (caps.isVolumeFixed) {
            "Not available: your sound system controls the volume"
        } else {
            "When the night starts, and slowly during the sleep timer. Never makes it louder."
        },
        checked = settings.lowerVolumeEnabled && !caps.isVolumeFixed,
        enabled = !caps.isVolumeFixed,
        onCheckedChange = actions.onLowerVolumeChange,
    )
    if (settings.lowerVolumeEnabled && !caps.isVolumeFixed) {
        TvStepperBar(
            label = "Volume at Night",
            subtitle = "The most it will be when the night starts",
            value = settings.nightVolumePercent,
            minValue = AppSettings.MIN_NIGHT_VOLUME_PERCENT,
            maxValue = AppSettings.MAX_NIGHT_VOLUME_PERCENT,
            step = 5,
            onValueChange = actions.onNightVolumeChange,
        )
        TvStepperBar(
            label = "Volume When the Timer Ends",
            value = settings.sleepWhisperVolumePercent,
            minValue = AppSettings.MIN_SLEEP_WHISPER_VOLUME_PERCENT,
            maxValue = AppSettings.MAX_SLEEP_WHISPER_VOLUME_PERCENT,
            step = 2,
            onValueChange = actions.onTimerVolumeChange,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!caps.isVolumeFixed) TvActionButton(text = "Try the Night Volume", onClick = actions.onTestVolume)
        TvActionButton(text = "TV Sound Settings", onClick = actions.onOpenSoundSettings)
    }
}

private val soundStyles = listOf(
    Triple(SoundProfilePreset.BALANCED_NIGHT, "Balanced", "A little calmer, still natural"),
    Triple(SoundProfilePreset.CLEAR_DIALOGUE, "Voices", "Speech first"),
    Triple(SoundProfilePreset.SLEEP_WHISPER, "Sleep", "Very even and soft, for falling asleep"),
    Triple(SoundProfilePreset.APARTMENT_NO_BASS, "Less Bass", "For thin walls and neighbors"),
)

@Composable
private fun PhonePage(uiState: MainUiState, actions: TvActions) {
    val settings = uiState.settings
    val on = settings.phoneRemoteEnabled
    TvToggleRow(
        title = "Phone Remote",
        subtitle = "Opens a small page for phones on your home network. No app or account needed.",
        checked = on,
        onCheckedChange = actions.onPhoneRemoteChange,
    )
    if (!on) return
    val address = uiState.phoneRemoteAddress
    if (address == null) {
        TvSectionCard { TvCardText("Connecting", "Make sure this TV is on your Wi-Fi or connected by cable.") }
        return
    }
    TvSectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            // The code sits after "#", which browsers keep to themselves and never send anywhere.
            QrImage("$address/#${settings.phoneRemoteCode}", Modifier.size(176.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Scan with your phone's camera", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "Your phone must be on the same Wi-Fi. Or type this in its browser:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LumaColors.MutedSlate,
                )
                Text(address, style = MaterialTheme.typography.titleLarge, color = LumaColors.WarmAmber)
                Text(
                    "Code  ${settings.phoneRemoteCode.chunked(3).joinToString(" ")}",
                    style = MaterialTheme.typography.titleLarge,
                    color = LumaColors.WarmAmber,
                )
            }
        }
    }
    Text(
        "Only phones with the code can change anything. Turning this off and on makes a new code. " +
            "It works while Auto Night Light is on or this app is open.",
        style = MaterialTheme.typography.bodyMedium,
        color = LumaColors.MutedSlate,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun QrImage(text: String, modifier: Modifier = Modifier) {
    val rows = remember(text) { QrCode.encode(text) }
    Canvas(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .semantics { contentDescription = "QR code for the phone page" },
    ) {
        // Whole pixels per square, so no thin lines appear between them.
        val cell = kotlin.math.floor(size.minDimension / (QrCode.SIZE + 8))
        val start = kotlin.math.floor((size.minDimension - cell * QrCode.SIZE) / 2)
        rows.forEachIndexed { row, columns ->
            columns.forEachIndexed { column, dark ->
                if (dark) {
                    drawRect(Color.Black, Offset(start + column * cell, start + row * cell), Size(cell, cell))
                }
            }
        }
    }
}

@Composable
private fun HelpPage(uiState: MainUiState, actions: TvActions, onShowPrivacyPolicy: () -> Unit) {
    val allowed = uiState.capabilities.hasOverlayPermission
    HelpCard(
        "Display Over Other Apps",
        if (allowed) "Allowed. LumaNight can soften the picture in every app." else "Needed before anything can work.",
        "Open Setting",
        actions.onRequestOverlay,
    )
    HelpCard(
        "Dark Clock Screensaver",
        "A dim clock instead of bright photos when you pause for a while.",
        "Screensaver Settings",
        actions.onOpenScreensaverSettings,
    )
    HelpCard(
        "Filter Disappears by Itself?",
        "Some TVs close apps to save memory. Allow LumaNight to run in the background.",
        "App Info",
        actions.onOpenAppInfo,
    )
    TvSectionCard {
        TvCardText(
            "A Button on Your Remote",
            "Apps such as Button Mapper can put LumaNight on a spare button. Choose the LumaNight shortcut " +
                "for on and off, black screen, sleep timer or next strength.",
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TvActionButton(text = "Privacy Policy", onClick = onShowPrivacyPolicy)
        TvActionButton(text = "Can't Find the Permission?", onClick = actions.onOpenHelp)
    }
}

@Composable
private fun HelpCard(title: String, text: String, button: String, onClick: () -> Unit) {
    TvSectionCard {
        Row(
            modifier = Modifier.leftGoesToMenu(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TvCardText(title, text, modifier = Modifier.weight(1f))
            TvActionButton(text = button, onClick = onClick)
        }
    }
}

@Composable
private fun PermissionCard(actions: TvActions) {
    TvSectionCard(containerColor = LumaColors.WarmAmberDark) {
        Row(
            modifier = Modifier.leftGoesToMenu(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvCardText(
                title = "One permission needed",
                subtitle = "Allow \"Display over other apps\" so LumaNight can soften the picture everywhere.",
                modifier = Modifier.weight(1f),
                subtitleColor = LumaColors.SoftCream,
            )
            TvActionButton(text = "Set Up", prominent = true, onClick = actions.onRequestOverlay)
            TvActionButton(text = "Help", onClick = actions.onOpenHelp)
        }
    }
}

@Composable
private fun MessageCard(message: String, onDismiss: () -> Unit) {
    TvSectionCard(containerColor = LumaColors.ObsidianSurfaceElevated) {
        Row(
            modifier = Modifier.leftGoesToMenu(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TvActionButton(text = "OK", onClick = onDismiss)
        }
    }
}

@Composable
private fun PrivacyDialog(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        val closeFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { closeFocus.requestFocus() }
        Column(
            modifier = Modifier
                .width(640.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(LumaColors.ObsidianSurface)
                .border(1.dp, LumaColors.CardBorder, RoundedCornerShape(22.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("LumaNight privacy policy", style = MaterialTheme.typography.titleLarge, color = LumaColors.WarmAmber)
            TvActionButton(text = "Close", onClick = onClose, modifier = Modifier.focusRequester(closeFocus))
            Text(
                stringResource(R.string.privacy_policy_text),
                color = LumaColors.SoftCream,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
            )
        }
    }
}
