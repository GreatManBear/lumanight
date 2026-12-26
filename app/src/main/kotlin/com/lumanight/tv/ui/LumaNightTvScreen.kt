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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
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
import androidx.lifecycle.compose.LifecycleStartEffect
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.Preview
import com.lumanight.tv.audio.DemoState
import com.lumanight.tv.capabilities.TvBrandAdvisor
import com.lumanight.tv.edition.Edition
import com.lumanight.tv.R
import com.lumanight.tv.edition.OtherEdition
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.SavedLook
import com.lumanight.tv.model.SavedLooks
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.model.SoundProfilePreset
import com.lumanight.tv.remote.QrCode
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
import kotlinx.coroutines.delay

enum class TvPage(val title: String, val advancedOnly: Boolean = false) {
    TONIGHT("Tonight"),
    SCHEDULE("Schedule"),
    PICTURE("Picture", advancedOnly = true),
    SOUND("Sound"),
    DEVICE("Device"),
    PHONE("Phone Remote"),
    HELP("Help"),
}

/** Everything the TV screen can ask for. */
data class TvActions(
    val onAutoNightChange: (Boolean) -> Unit = {},
    val onToggleNow: () -> Unit = {},
    val onComparingChange: (Boolean) -> Unit = {},
    val onBlackScreen: () -> Unit = {},
    val onAutoLevelChange: (AutoLevel) -> Unit = {},
    val onStartTimer: (Int) -> Unit = {},
    val onExtendTimer: () -> Unit = {},
    val onCancelTimer: () -> Unit = {},
    val onTimerEndChange: (DriftEndAction) -> Unit = {},
    val onSleepSoundChange: (SleepNoiseMode) -> Unit = {},
    val onSleepSoundLevelChange: (Int) -> Unit = {},

    val onUseSunsetChange: (Boolean) -> Unit = {},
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
    val onApplyLook: (SavedLook) -> Unit = {},
    val onSaveLook: () -> Unit = {},
    val onRemoveLook: (String) -> Unit = {},
    val onSystemBrightnessChange: (Boolean) -> Unit = {},
    val onSystemBrightnessPercentChange: (Int) -> Unit = {},
    val onClockChange: (Boolean) -> Unit = {},
    val onOpenPictureSettings: () -> Unit = {},

    val onSoundDemo: (withNightSound: Boolean?) -> Unit = {},
    val onNightSoundChange: (Boolean) -> Unit = {},
    val onSoundProfileChange: (SoundProfilePreset) -> Unit = {},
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
        (advanced || !it.advancedOnly) && (it != TvPage.PHONE || uiState.phoneRemoteAvailable) &&
            (it != TvPage.DEVICE || Edition.HAS_DEVICE_PAGE)
    }
    var chosenPage by rememberSaveable { mutableStateOf(TvPage.TONIGHT) }
    // Leaving advanced mode also leaves its pages.
    val page = chosenPage.takeIf { it in pages } ?: TvPage.TONIGHT
    var showPrivacyPolicy by rememberSaveable { mutableStateOf(false) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    var compared by remember { mutableStateOf(false) }
    val compareFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }
    val menuFocus = remember { FocusRequester() }
    val pageFocus = remember { FocusRequester() }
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
    LaunchedEffect(comparing) {
        if (comparing) compared = true else runCatching { (if (compared) compareFocus else firstFocus).requestFocus() }
    }
    LaunchedEffect(page) {
        scroll.scrollTo(0)
        if (page != TvPage.SOUND) actions.onSoundDemo(null)
    }
    LifecycleStartEffect(comparing) {
        actions.onComparingChange(comparing)
        onStopOrDispose { actions.onComparingChange(false) }
    }
    if (comparing) {
        TvCompare(uiState, actions, onDone = { comparing = false })
        return
    }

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
                        // From the menu, start at the top of the page instead of whatever is level with the entry.
                        // Down on the last row must not jump over to the mode button in the menu.
                        .focusProperties {
                            onEnter = { if (requestedFocusDirection == FocusDirection.Right) pageFocus.requestFocus(FocusDirection.Down) }
                            onExit = { if (requestedFocusDirection == FocusDirection.Down) cancelFocusChange() }
                        }
                        .focusGroup()
                        .verticalScroll(scroll)
                        .focusRequester(pageFocus)
                        .focusGroup()
                        // Room for the focus outline, which the scroll area would cut off.
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CompositionLocalProvider(LocalMenuFocus provides menuFocus) {
                        if (!uiState.capabilities.hasOverlayPermission) PermissionCard(actions)
                        when (page) {
                            TvPage.TONIGHT -> TonightPage(uiState, actions, firstFocus, compareFocus, onCompare = { comparing = true })
                            TvPage.SCHEDULE -> SchedulePage(uiState, actions)
                            TvPage.PICTURE -> PicturePage(uiState, actions)
                            TvPage.SOUND -> SoundPage(uiState, actions)
                            TvPage.DEVICE -> Edition.TvDevicePage()
                            TvPage.PHONE -> PhonePage(uiState, actions)
                            TvPage.HELP -> HelpPage(uiState, actions, onShowPrivacyPolicy = { showPrivacyPolicy = true })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        uiState.statusBannerMessage?.let { MessageNote(it, actions.onDismissStatus, Modifier.align(Alignment.BottomCenter)) }

        if (uiState.showDisclosureDialog) {
            OverlayDisclosureDialog(
                onAcceptAndContinue = actions.onAcceptDisclosure,
                onDismiss = actions.onDismissDisclosure,
            )
        }
        if (uiState.showPermissionHelpDialog) {
            PermissionHelpDialog(
                brandMenuPath = uiState.capabilities.overlayMenuPath,
                onOpenGeneralSettings = actions.onOpenTvSettings,
                onDismiss = actions.onDismissHelp,
            )
        }
        if (showPrivacyPolicy) PrivacyDialog(onClose = { showPrivacyPolicy = false })
    }
}

/** The filter on one half of a picture. The three strengths can be tried right there. */
@Composable
private fun TvCompare(uiState: MainUiState, actions: TvActions, onDone: () -> Unit) {
    val settings = uiState.settings
    val (dim, warmth) = settings.levels
    val done = remember { FocusRequester() }
    BackHandler(onBack = onDone)
    LaunchedEffect(Unit) { runCatching { done.requestFocus() } }
    CompareView(dim, warmth, draggable = false) {
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AutoLevel.entries.forEach { level ->
                TvActionButton(
                    text = level.strength,
                    selected = settings.chosenLevel == level,
                    onClick = { actions.onAutoLevelChange(level) },
                )
            }
            TvActionButton("Done", onDone, Modifier.focusRequester(done))
        }
    }
}

@Composable
private fun PageHeader(page: TvPage, uiState: MainUiState) {
    val (badge, color) = when {
        uiState.isCurtainActive -> "Black screen" to LumaColors.WarmAmber
        uiState.resolvedState.isFilterActive -> "On" to LumaColors.WarmAmber
        uiState.preview == Preview.PICTURE -> "Preview" to LumaColors.SoftCream
        uiState.settings.isAutomatic -> "Ready for tonight" to LumaColors.SoftCream
        else -> "Off" to LumaColors.MutedSlate
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(page.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(LumaColors.ObsidianSurface)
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
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 14.dp),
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
            text = if (advanced) "Fewer Settings" else "More Settings",
            onClick = { onAdvancedChange(!advanced) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TonightPage(uiState: MainUiState, actions: TvActions, firstFocus: FocusRequester, compareFocus: FocusRequester, onCompare: () -> Unit) {
    val settings = uiState.settings
    val resolved = uiState.resolvedState
    val isOn = resolved.isFilterActive
    val context = LocalContext.current
    val installedTwice = remember(uiState.now.toLocalTime().minute) { OtherEdition.isInstalled(context) }

    BigSwitch(
        title = "Auto Night Light",
        line = if (settings.isAutomatic || isOn) {
            nightStatus(context, settings, uiState.scheduleEvaluation, uiState.now)
        } else {
            "Press OK once. Every night the TV gets softer and quieter by itself."
        },
        checked = settings.isAutomatic,
        onClick = { actions.onAutoNightChange(!settings.isAutomatic) },
        modifier = Modifier.focusRequester(firstFocus),
    )
    if (installedTwice) HelpCard(OtherEdition.TITLE, OtherEdition.TEXT, "Open App Info") { OtherEdition.openInfo(context) }
    TvChoiceGrid(items = AutoLevel.entries, columns = 3, spacing = 12) { level, mod ->
        TvLevelCard(
            level = level,
            selected = settings.chosenLevel == level,
            onClick = { actions.onAutoLevelChange(level) },
            modifier = mod,
        )
    }
    if (settings.chosenLevel == null) {
        val (dim, warmth) = settings.levels
        Text(
            "You use your own level: $dim% dim, $warmth% warm.",
            style = MaterialTheme.typography.bodyMedium,
            color = LumaColors.MutedSlate,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TvActionButton(if (isOn) "Turn Off Now" else "Turn On Now", actions.onToggleNow, Modifier.weight(1f))
        TvActionButton("Compare", onCompare, Modifier.weight(1f).focusRequester(compareFocus))
        TvActionButton("Black Screen", actions.onBlackScreen, Modifier.weight(1f))
    }

    TvSectionCard {
        val left = resolved.driftRemainingMinutes
        TvCardText(
            title = "Sleep Timer",
            subtitle = left?.let { if (it > 0) "$it min left" else "Finished. Clears in the morning" },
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
        val canTurnOff = (LocalContext.current.applicationContext as? LumaNightApplication)?.deepControls?.canTurnOff == true
        val endings = if (canTurnOff) timerEndings + (DriftEndAction.TURN_OFF_TV to "Turn Off TV") else timerEndings
        TvChoiceGrid(items = endings, columns = endings.size) { (action, label), mod ->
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
            subtitle = "Real recordings, played quietly under your show at night",
        )
        TvChoiceGrid(items = SleepNoiseMode.entries, columns = 3, spacing = 8) { mode, mod ->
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
private fun BigSwitch(title: String, line: String, checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LumaColors.ObsidianSurface,
            contentColor = LumaColors.SoftCream,
            focusedContainerColor = LumaColors.ObsidianSurfaceElevated,
            focusedContentColor = LumaColors.SoftCream,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, LumaColors.SoftCream), shape = shape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(line, style = MaterialTheme.typography.bodyLarge, color = LumaColors.MutedSlate)
            }
            Switch(checked = checked, onCheckedChange = null, colors = tvSwitchColors())
        }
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
            "Moves with the seasons. Worked out from the TV's time zone, no location used."
        },
        checked = settings.useSolarSchedule,
        onCheckedChange = actions.onUseSunsetChange,
    )
    if (!settings.useSolarSchedule) ScheduleNights(settings, actions)

    TvToggleRow(
        title = "Soft Start",
        subtitle = when {
            settings.useSolarSchedule -> "Half as strong from sunset, full strength at ${formatTimeOfDay(context, boundaries.nightStartMinutes)}"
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
    val (dim, warmth) = settings.levels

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
        value = dim,
        minValue = 0,
        maxValue = AppSettings.MAX_DIM_PERCENT,
        step = 5,
        onValueChange = actions.onDimChange,
    )
    TvStepperBar(
        label = "Warmth",
        subtitle = "Also colors black a little. For true black, set your TV's own color temperature to Warm instead.",
        value = warmth,
        minValue = 0,
        maxValue = AppSettings.MAX_WARMTH_PERCENT,
        step = 5,
        onValueChange = actions.onWarmthChange,
    )
    MyLooksCard(settings, actions)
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
                "Apps can't change it, but you can: it's in your TV's own picture settings.",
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
                    selected = !removing && !settings.autoModeEnabled && settings.levels == look.dimPercent to look.warmthPercent,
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
            "Yelling, sirens and bangs stay close to normal talking, and quiet voices come up."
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
    }

    if (nightSoundOn && caps.playsDolbyDirectly) {
        Text(
            "Works with most apps, such as YouTube. Films in Dolby 5.1 skip it: in Netflix, pick an audio language without \"5.1\".",
            style = MaterialTheme.typography.bodyMedium,
            color = LumaColors.MutedSlate,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }

    if (caps.supportsAnyDspEngine) {
        TvSectionCard {
            val demo = uiState.soundDemo
            val playing = demo == DemoState.WITHOUT || demo == DemoState.WITH
            val demoFocus = remember { FocusRequester() }
            var wasPlaying by remember { mutableStateOf(false) }
            // The buttons change places, so the remote has to be led along.
            LaunchedEffect(playing) {
                if (playing != wasPlaying) runCatching { demoFocus.requestFocus() }
                wasPlaying = playing
            }
            TvCardText(
                "Hear the Difference",
                when (demo) {
                    DemoState.OFF -> "A scene from the film Sintel: quiet voices, then a dragon. First without Night Sound, then with it."
                    DemoState.LOADING -> "Getting ready..."
                    DemoState.WITHOUT -> "Playing without Night Sound"
                    DemoState.WITH -> "Playing with Night Sound"
                },
            )
            if (!playing) {
                TvActionButton(
                    text = "Play the Demo",
                    onClick = { if (demo == DemoState.OFF) actions.onSoundDemo(false) },
                    modifier = Modifier.focusRequester(demoFocus),
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton("Without", { actions.onSoundDemo(false) }, selected = demo == DemoState.WITHOUT)
                    TvActionButton("With", { actions.onSoundDemo(true) }, Modifier.focusRequester(demoFocus), selected = demo == DemoState.WITH)
                    TvActionButton("Stop", { actions.onSoundDemo(null) })
                }
            }
        }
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
    Triple(SoundProfilePreset.BALANCED_NIGHT, "Balanced", "Loud scenes come down, still natural"),
    Triple(SoundProfilePreset.CLEAR_DIALOGUE, "Voices", "Speech first"),
    Triple(SoundProfilePreset.SLEEP_WHISPER, "Sleep", "Holds yelling, sirens and bangs at talking level, so nothing wakes you"),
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
    if (remember { TvBrandAdvisor.blocksSelfStart() }) {
        TvSectionCard {
            TvCardText(
                "Doesn't Start After the TV Was Off?",
                "Hisense blocks apps from starting by themselves. Open Device Assistant > App Manager > " +
                    "Self-launched applications and switch LumaNight on. It counts from the next restart.",
            )
        }
    }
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
    TvSectionCard { TvCardText("Sounds By", stringResource(R.string.sound_credits)) }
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

/** Over the bottom of the page, so nothing moves and it can be read wherever the page is scrolled to. */
@Composable
private fun MessageNote(message: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(message) {
        delay(maxOf(5_000L, message.length * 80L))
        onDismiss()
    }
    Text(
        message,
        style = MaterialTheme.typography.bodyLarge,
        color = LumaColors.SoftCream,
        modifier = modifier
            .padding(24.dp)
            .widthIn(max = 640.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(LumaColors.ObsidianSurfaceElevated)
            .border(1.dp, LumaColors.CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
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
