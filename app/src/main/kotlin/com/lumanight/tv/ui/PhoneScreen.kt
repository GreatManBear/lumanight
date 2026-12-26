package com.lumanight.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.lumanight.tv.R
import com.lumanight.tv.audio.DemoState
import com.lumanight.tv.edition.Edition
import com.lumanight.tv.edition.OtherEdition
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.SavedLook
import com.lumanight.tv.model.SavedLooks
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.phoneStatus
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** Everything the phone UI can ask for. All of it maps onto the same engine the TV UI uses. */
data class PhoneActions(
    val onToggleFilter: () -> Unit = {},
    val onEngageCurtain: () -> Unit = {},
    val onComparingChange: (Boolean) -> Unit = {},
    val onNightSoundChange: (Boolean) -> Unit = {},
    val onSoundDemo: (withNightSound: Boolean?) -> Unit = {},
    val onBrightnessPercentChange: (Int) -> Unit = {},
    val onLevelChange: (AutoLevel) -> Unit = {},
    val onApplyLook: (SavedLook) -> Unit = {},
    val onDimChange: (Int) -> Unit = {},
    val onWarmthChange: (Int) -> Unit = {},
    val onStartTimer: (Int) -> Unit = {},
    val onCancelTimer: () -> Unit = {},
    val onTimerEndChange: (DriftEndAction) -> Unit = {},
    val onTimerLowersVolumeChange: (Boolean) -> Unit = {},
    val onExtendTimer: () -> Unit = {},
    val onAutoModeChange: (AutoMode) -> Unit = {},
    val onStartTimeChange: (Int) -> Unit = {},
    val onEndTimeChange: (Int) -> Unit = {},
    val onRepeatChange: (ScheduleRepeat) -> Unit = {},
    val onWeekendHoursChange: (start: Int, end: Int) -> Unit = { _, _ -> },
    val onPickedNightChange: (DayOfWeek, NightPlan) -> Unit = { _, _ -> },
    val onWakeFadeChange: (Int) -> Unit = {},
    val onFadeInChange: (Int) -> Unit = {},
    val onExtraDimChange: (Boolean) -> Unit = {},
    val onOutsideChange: (Boolean) -> Unit = {},
    val onOutsideMinutesChange: (Int) -> Unit = {},
    val onOpenDisplaySettings: () -> Unit = {},
    /** Null where the home screen can't be asked to add a widget. */
    val onAddOutsideWidget: (() -> Unit)? = null,
    val onAddWidget: (() -> Unit)? = null,
    val onSaveLook: (String) -> Unit = {},
    val onRemoveLook: (String) -> Unit = {},
    val onBrightnessSyncChange: (Boolean) -> Unit = {},
    val onClockChange: (Boolean) -> Unit = {},
    val onNoiseChange: (SleepNoiseMode) -> Unit = {},
    val onNoiseLevelChange: (Int) -> Unit = {},
    val onRequestOverlay: () -> Unit = {},
    val onAcceptDisclosure: () -> Unit = {},
    val onDismissDisclosure: () -> Unit = {},
    val onDismissHelp: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    /** Null where the system has no "add tile" prompt (before Android 13). */
    val onAddTile: ((PhoneTile) -> Unit)? = null,
    val onOpenBatterySettings: () -> Unit = {},
    val onDismissStatus: () -> Unit = {},
)

enum class PhoneTile(val button: String) {
    FILTER("Filter"),
    AUTOMATIC("Automatic"),
    EXTRA_DIM("Extra dim"),
    BLACK_SCREEN("Black screen"),
    OUTSIDE("Outside mode"),
}

private enum class PhoneTab(val label: String, val icon: Int) {
    SCREEN("Screen", R.drawable.ic_night_tile),
    SLEEP("Sleep", R.drawable.ic_sleep),
    SETTINGS("Settings", R.drawable.ic_tune),
}

/** Who decides when the filter is on. Only one can be active. */
enum class AutoMode(val label: String) {
    OFF("Off"),
    HOURS("Hours"),
    SUNSET("Sunset"),
    DARK_ROOM("Dark room"),
    ;

    companion object {
        fun of(settings: AppSettings): AutoMode = when {
            settings.darkRoomEnabled -> DARK_ROOM
            !settings.scheduleEnabled -> OFF
            settings.useSolarSchedule -> SUNSET
            else -> HOURS
        }
    }
}

private val timerEndings = listOf(
    DriftEndAction.KEEP_PLAYING_WHISPER to "Stay dim",
    DriftEndAction.ENGAGE_SLEEP_CURTAIN to "Black screen",
    DriftEndAction.PAUSE_MEDIA to "Pause media",
)

@Composable
fun PhoneScreen(uiState: MainUiState, actions: PhoneActions) {
    var tab by rememberSaveable { mutableStateOf(PhoneTab.SCREEN) }
    var namingLook by rememberSaveable { mutableStateOf(false) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var showCredits by rememberSaveable { mutableStateOf(false) }
    var comparing by rememberSaveable { mutableStateOf(false) }

    LifecycleStartEffect(comparing) {
        actions.onComparingChange(comparing)
        onStopOrDispose { actions.onComparingChange(false) }
    }
    LaunchedEffect(tab) { if (tab != PhoneTab.SLEEP) actions.onSoundDemo(null) }
    if (comparing) {
        PhoneCompare(uiState, actions, onDone = { comparing = false })
        return
    }
    BackHandler(enabled = tab != PhoneTab.SCREEN) { tab = PhoneTab.SCREEN }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Every tab opens at its top.
        key(tab) {
            TabPage(tab.takeIf { it != PhoneTab.SCREEN }?.label ?: stringResource(R.string.app_name), Modifier.weight(1f)) { wide ->
                if (!uiState.capabilities.hasOverlayPermission) PermissionCard(actions)
                InstalledTwiceCard()
                when (tab) {
                    PhoneTab.SCREEN -> Cards(
                        wide,
                        { FilterCard(uiState, actions, onCompare = { comparing = true }, onSaveLook = { namingLook = true }) },
                        {
                            AutomaticCard(uiState, actions)
                            OutsideCard(uiState, actions)
                        },
                    )
                    PhoneTab.SLEEP -> Cards(
                        wide,
                        {
                            TimerCard(uiState, actions)
                            SleepSoundCard(uiState.settings, actions)
                        },
                        {
                            BlackScreenCard(uiState.settings, actions)
                            NightSoundCard(uiState, actions)
                        },
                    )
                    PhoneTab.SETTINGS -> Cards(
                        wide,
                        {
                            ShortcutsCard(actions)
                            LooksCard(uiState.settings, actions)
                            ScreenCard(uiState, actions)
                        },
                        {
                            Edition.PhoneDeviceCard()
                            BatteryCard(actions)
                            AboutCard(onPrivacy = { showPrivacy = true }, onCredits = { showCredits = true })
                        },
                    )
                }
            }
        }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
            PhoneTab.entries.forEach { item ->
                NavigationBarItem(
                    selected = tab == item,
                    onClick = { tab = item },
                    icon = { Icon(painterResource(item.icon), contentDescription = null) },
                    label = { Text(item.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                )
            }
        }
    }

    StatusMessage(uiState.statusBannerMessage, actions.onDismissStatus)
    PermissionDialogs(uiState, actions)
    if (namingLook) {
        NameLookDialog(
            suggestion = SavedLooks.nextName(uiState.settings.savedLooks),
            onSave = { namingLook = false; actions.onSaveLook(it) },
            onDismiss = { namingLook = false },
        )
    }
    if (showPrivacy) TextDialog("Privacy policy", stringResource(R.string.privacy_policy_text)) { showPrivacy = false }
    if (showCredits) TextDialog("Sounds by", stringResource(R.string.sound_credits)) { showCredits = false }
}

@Composable
private fun TabPage(title: String, modifier: Modifier, content: @Composable ColumnScope.(wide: Boolean) -> Unit) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            // Outside the scroll, so content never slides under the clock.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Tablets and phones on their side have room for two columns.
        val wide = maxWidth >= 680.dp
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .widthIn(max = if (wide) 1000.dp else 560.dp)
                .fillMaxWidth()
                .padding(horizontal = if (wide) 24.dp else 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(4.dp).semantics { heading() })
            content(wide)
        }
    }
}

/** Two groups of cards: next to each other when there is room, else one after the other. */
@Composable
private fun Cards(wide: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CardColumn(Modifier.weight(1f)) { first() }
            CardColumn(Modifier.weight(1f)) { second() }
        }
    } else {
        first()
        second()
    }
}

@Composable
private fun CardColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterCard(uiState: MainUiState, actions: PhoneActions, onCompare: () -> Unit, onSaveLook: () -> Unit) {
    val settings = uiState.settings
    val allowed = uiState.capabilities.hasOverlayPermission
    val isOn = uiState.resolvedState.isFilterActive && allowed
    // Nothing looks chosen until the filter or an automatic mode is actually in use.
    val inUse = isOn || settings.isAutomatic
    PhoneCard {
        SwitchRow(
            title = "Night filter",
            subtitle = phoneStatus(LocalContext.current, settings, uiState.scheduleEvaluation, isOn, uiState.now),
            checked = isOn,
            onChange = { actions.onToggleFilter() },
            prominent = true,
        )
        Segments(
            options = AutoLevel.entries,
            selected = settings.chosenLevel.takeIf { inUse },
            label = AutoLevel::strength,
            onSelect = actions.onLevelChange,
        )
        if (settings.savedLooks.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                settings.savedLooks.forEach { look ->
                    Pill(
                        text = look.name,
                        selected = inUse && settings.levels == look.dimPercent to look.warmthPercent,
                        onClick = { actions.onApplyLook(look) },
                    )
                }
            }
        }
        PercentSlider("Dim", settings.dimPercent, 0, AppSettings.MAX_DIM_PERCENT, allowed, actions.onDimChange)
        PercentSlider("Warmth", settings.warmthPercent, 0, AppSettings.MAX_WARMTH_PERCENT, allowed, actions.onWarmthChange)
        if (settings.warmthPercent > 0) Caption("Warmth also colors black a little. Android's own Night Light doesn't: it's in Settings, under Display.")
        if (settings.isAutomatic && !isOn) Caption("You'll see changes the next time the filter turns on.")
        SwitchRow(
            title = "Extra dim",
            subtitle = "Much darker for now. Ends when the filter goes off.",
            checked = isOn && settings.extraDimEnabled,
            onChange = actions.onExtraDimChange,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onCompare) { Text("Compare") }
            TextButton(onClick = onSaveLook, enabled = settings.savedLooks.size < SavedLooks.MAX_COUNT) { Text("Save this look") }
        }
    }
}

@Composable
private fun AutomaticCard(uiState: MainUiState, actions: PhoneActions) {
    val settings = uiState.settings
    val mode = AutoMode.of(settings)
    PhoneCard {
        CardTitle("Automatic")
        Segments(
            options = AutoMode.entries.filter { it != AutoMode.DARK_ROOM || uiState.capabilities.hasAmbientLightSensor },
            selected = mode,
            label = AutoMode::label,
            onSelect = { if (mode != it) actions.onAutoModeChange(it) },
        )
        Rows { AutomaticDetails(uiState, mode, actions) }
    }
}

/** For the sun: the opposite of the night filter. */
@Composable
private fun OutsideCard(uiState: MainUiState, actions: PhoneActions) {
    val settings = uiState.settings
    // Not uiState.now: it can be a few seconds old, which would show a minute too many right after switching on.
    val left = settings.outsideMinutesLeft(System.currentTimeMillis())
    val hasSensor = uiState.capabilities.hasAmbientLightSensor
    PhoneCard {
        SwitchRow(
            title = "Outside mode",
            subtitle = when {
                left != null -> "Full brightness, $left min left"
                hasSensor -> "Full brightness and no tint. Ends by itself, or when you're back inside."
                else -> "Full brightness and no tint. Ends by itself."
            },
            checked = left != null && uiState.capabilities.hasOverlayPermission,
            onChange = actions.onOutsideChange,
        )
        Segments(
            options = AppSettings.OUTSIDE_OPTIONS,
            selected = settings.outsideMinutes,
            label = { "$it min" },
            onSelect = actions.onOutsideMinutesChange,
        )
        if (hasSensor && !uiState.adaptiveBrightness) {
            Caption("Many phones go even brighter in full sun, but only with Android's adaptive brightness on.")
            TextButton(onClick = actions.onOpenDisplaySettings) { Text("Display settings") }
        }
    }
}

@Composable
private fun AutomaticDetails(uiState: MainUiState, mode: AutoMode, actions: PhoneActions) {
    val settings = uiState.settings
    when (mode) {
        AutoMode.OFF -> Caption("Pick when the filter turns on by itself.")
        AutoMode.HOURS -> {
            NightChart(settings, uiState.now, showTimes = false)
            ScheduleHours(settings, actions)
        }
        AutoMode.SUNSET -> {
            NightChart(settings, uiState.now, showTimes = true)
            Caption("Sunset to sunrise, worked out from your time zone, not your location.")
        }
        AutoMode.DARK_ROOM -> Caption("On when the room gets dark, off when it's bright again.")
    }
    if (settings.scheduleEnabled) {
        MenuRow("Fade in", AppSettings.FADE_DURATION_OPTIONS, settings.fadeDurationMinutes, ::minutesOrOff, actions.onFadeInChange)
        MenuRow("Gentle wake-up", AppSettings.WAKE_FADE_OPTIONS, settings.wakeFadeMinutes, ::minutesOrOff, actions.onWakeFadeChange)
    }
}

private fun minutesOrOff(minutes: Int): String = if (minutes == 0) "Off" else "$minutes min"

/** Which nights, and from when to when. */
@Composable
private fun ScheduleHours(settings: AppSettings, actions: PhoneActions) {
    val repeat = settings.scheduleRepeat
    when (repeat) {
        ScheduleRepeat.EVERY_NIGHT -> HoursRow(
            label = "Hours",
            spokenName = "Every night",
            plan = settings.nightPlan(DayOfWeek.MONDAY),
            onStart = actions.onStartTimeChange,
            onEnd = actions.onEndTimeChange,
        )
        ScheduleRepeat.WEEKDAYS_AND_WEEKEND -> {
            val weekend = settings.nightPlan(DayOfWeek.FRIDAY)
            HoursRow(
                label = "Sun to Thu",
                spokenName = "Weekday nights",
                plan = settings.nightPlan(DayOfWeek.MONDAY),
                onStart = actions.onStartTimeChange,
                onEnd = actions.onEndTimeChange,
            )
            HoursRow(
                label = "Fri and Sat",
                spokenName = "Weekend nights",
                plan = weekend,
                onStart = { actions.onWeekendHoursChange(it, weekend.endMinutes) },
                onEnd = { actions.onWeekendHoursChange(weekend.startMinutes, it) },
            )
        }
        ScheduleRepeat.PICK_NIGHTS -> {
            weekInLocalOrder().forEach { day ->
                val plan = settings.nightPlan(day)
                HoursRow(
                    label = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    spokenName = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                    plan = plan,
                    onStart = { actions.onPickedNightChange(day, plan.copy(startMinutes = it)) },
                    onEnd = { actions.onPickedNightChange(day, plan.copy(endMinutes = it)) },
                    onEnabledChange = { actions.onPickedNightChange(day, plan.copy(enabled = it)) },
                )
            }
            Caption("Friday's night ends on Saturday morning.")
        }
    }
    MenuRow("Nights", ScheduleRepeat.entries, repeat, ScheduleRepeat::label) { if (repeat != it) actions.onRepeatChange(it) }
}

/** Monday or Sunday first, as the person's region does it. */
fun weekInLocalOrder(): List<DayOfWeek> {
    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    return (0L..6L).map(first::plus)
}

@Composable
private fun TimerCard(uiState: MainUiState, actions: PhoneActions) {
    val settings = uiState.settings
    val left = uiState.resolvedState.driftRemainingMinutes
    PhoneCard {
        CardTitle(
            "Sleep timer",
            when (left) {
                null -> "Slowly dims while you fall asleep"
                0 -> "Finished. Clears in the morning"
                else -> "$left min left"
            },
        )
        if (left == null) {
            Segments(
                options = listOf(15, 30, 60, 90),
                selected = null,
                label = { "$it min" },
                onSelect = actions.onStartTimer,
                isChoice = false,
            )
        } else {
            LinearProgressIndicator(
                progress = { uiState.resolvedState.driftProgress ?: 0f },
                modifier = Modifier.fillMaxWidth(),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = actions.onCancelTimer) { Text("Stop timer") }
                if (left > 0) {
                    TextButton(
                        onClick = actions.onExtendTimer,
                        enabled = settings.driftDurationMinutes < AppSettings.MAX_DRIFT_DURATION_MINUTES,
                    ) { Text("+15 min") }
                }
            }
        }
        Rows {
            MenuRow(
                label = "When it ends",
                options = timerEndings.map { it.first },
                selected = DriftEndAction.fromId(settings.driftEndActionId),
                text = { action -> timerEndings.firstOrNull { it.first == action }?.second ?: "Black and pause" },
                onSelect = actions.onTimerEndChange,
            )
            SwitchRow("Lower the volume too", null, settings.autoVolumeDriftEnabled, actions.onTimerLowersVolumeChange)
        }
    }
}

@Composable
private fun BlackScreenCard(settings: AppSettings, actions: PhoneActions) = PhoneCard {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        CardTitle("Black screen", "Sound keeps playing. Double-tap to come back.", Modifier.weight(1f))
        FilledTonalButton(onClick = actions.onEngageCurtain) { Text("Go black") }
    }
    SwitchRow("Show a faint clock", null, settings.darkClockOnCurtain, actions.onClockChange)
}

@Composable
private fun LooksCard(settings: AppSettings, actions: PhoneActions) {
    if (settings.savedLooks.isEmpty()) return
    PhoneCard {
        CardTitle("Your looks")
        settings.savedLooks.forEach { look ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(look.name, style = MaterialTheme.typography.bodyLarge)
                    Caption("${look.dimPercent}% dim, ${look.warmthPercent}% warm")
                }
                TextButton(
                    onClick = { actions.onRemoveLook(look.name) },
                    modifier = Modifier.semantics { contentDescription = "Remove ${look.name}" },
                ) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun NightSoundCard(uiState: MainUiState, actions: PhoneActions) {
    if (!uiState.capabilities.supportsAnyDspEngine) return
    val demo = uiState.soundDemo
    PhoneCard {
        SwitchRow(
            title = "Night sound",
            subtitle = "While the filter is on, yelling, sirens and bangs stay close to normal talking. Works in apps that allow it.",
            checked = uiState.settings.nightSoundEnabled,
            onChange = actions.onNightSoundChange,
        )
        if (demo == DemoState.OFF || demo == DemoState.LOADING) {
            FilledTonalButton(onClick = { actions.onSoundDemo(false) }, enabled = demo == DemoState.OFF) { Text("Play a before and after") }
        } else {
            Segments(
                options = listOf(DemoState.WITHOUT, DemoState.WITH),
                selected = demo,
                label = { if (it == DemoState.WITH) "With" else "Without" },
                onSelect = { actions.onSoundDemo(it == DemoState.WITH) },
            )
            TextButton(onClick = { actions.onSoundDemo(null) }) { Text("Stop") }
        }
    }
}

/** Drag the line. The strengths can be tried right there, and what is chosen stays. */
@Composable
private fun PhoneCompare(uiState: MainUiState, actions: PhoneActions, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val (dim, warmth) = uiState.settings.levels
    CompareView(dim, warmth, draggable = true) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp)
                .widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhoneCard {
                Segments(
                    options = AutoLevel.entries,
                    selected = uiState.settings.chosenLevel,
                    label = AutoLevel::strength,
                    onSelect = actions.onLevelChange,
                )
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            }
        }
    }
}

@Composable
private fun SleepSoundCard(settings: AppSettings, actions: PhoneActions) = PhoneCard {
    val sound = if (settings.autoAmbientBedEnabled) SleepNoiseMode.fromId(settings.sleepNoiseModeId) else SleepNoiseMode.OFF
    CardTitle("Sleep sound", "Real recordings, played quietly while the filter is on. Tap one to hear it.")
    Segments(SleepNoiseMode.entries, sound, SleepNoiseMode::label, actions.onNoiseChange, perRow = 3)
    if (sound != SleepNoiseMode.OFF) {
        PercentSlider(
            "Sound level",
            settings.sleepNoiseLevelPercent,
            AppSettings.MIN_NOISE_LEVEL_PERCENT,
            AppSettings.MAX_NOISE_LEVEL_PERCENT,
            true,
            actions.onNoiseLevelChange,
        )
    }
}

@Composable
private fun ScreenCard(uiState: MainUiState, actions: PhoneActions) = PhoneCard {
    SwitchRow(
        title = "Lower screen brightness too",
        subtitle = "Follows the filter and goes back afterwards. Needs one more permission.",
        checked = uiState.settings.systemBrightnessSyncEnabled && uiState.capabilities.hasWriteSettingsPermission,
        onChange = actions.onBrightnessSyncChange,
    )
    if (uiState.settings.systemBrightnessSyncEnabled && uiState.capabilities.hasWriteSettingsPermission) {
        PercentSlider(
            "Brightness at night",
            uiState.settings.systemBrightnessPercent,
            AppSettings.MIN_SYSTEM_BRIGHTNESS_PERCENT,
            AppSettings.MAX_SYSTEM_BRIGHTNESS_PERCENT,
            true,
            actions.onBrightnessPercentChange,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShortcutsCard(actions: PhoneActions) {
    if (actions.onAddWidget == null && actions.onAddTile == null) return
    PhoneCard {
        actions.onAddWidget?.let { addWidget ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CardTitle("Home screen widget", "Every switch in one place. Resize it to show more or less.", Modifier.weight(1f))
                FilledTonalButton(onClick = addWidget) { Text("Add widget") }
            }
        }
        actions.onAddOutsideWidget?.let { addWidget ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CardTitle("Outside widget", "Just Outside mode, in one tap.", Modifier.weight(1f))
                FilledTonalButton(onClick = addWidget) { Text("Add outside") }
            }
        }
        actions.onAddTile?.let { addTile ->
            CardTitle("Quick Settings", "Swipe down in any app and tap once. Add:")
            Segments(PhoneTile.entries, null, PhoneTile::button, addTile, isChoice = false, perRow = 2)
        }
    }
}

@Composable
private fun InstalledTwiceCard() {
    val context = LocalContext.current
    // Asked again after coming back from the page where one of them can be removed.
    val twice by produceState(false) { while (true) { value = OtherEdition.isInstalled(context); delay(2_000L) } }
    if (!twice) return
    PhoneCard {
        CardTitle(OtherEdition.TITLE, OtherEdition.TEXT)
        FilledTonalButton(onClick = { OtherEdition.openInfo(context) }) { Text("Open the other one's info") }
    }
}

@Composable
private fun BatteryCard(actions: PhoneActions) = PhoneCard {
    CardTitle("Filter turns itself off?", "Set battery use to Unrestricted in the app's settings")
    FilledTonalButton(onClick = actions.onOpenBatterySettings) { Text("Open app settings") }
}

@Composable
private fun AboutCard(onPrivacy: () -> Unit, onCredits: () -> Unit) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Caption("${stringResource(R.string.app_name)} ${version.orEmpty()}")
        Row {
            TextButton(onClick = onCredits) { Text("Credits") }
            TextButton(onClick = onPrivacy) { Text("Privacy") }
        }
    }
}

@Composable
private fun PermissionCard(actions: PhoneActions) = PhoneCard {
    CardTitle("One permission needed", "\"Display over other apps\" lets LumaNight soften the screen everywhere.")
    Button(onClick = actions.onRequestOverlay) { Text("Set up") }
}

@Composable
private fun StatusMessage(message: String?, onDismiss: () -> Unit) {
    if (message == null) return
    LaunchedEffect(message) {
        delay(5_000L)
        onDismiss()
    }
    Box(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 16.dp, end = 16.dp, bottom = 96.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Snackbar(
            modifier = Modifier.widthIn(max = 560.dp).semantics { liveRegion = LiveRegionMode.Polite },
            containerColor = MaterialTheme.colorScheme.outlineVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) { Text(message) }
    }
}

@Composable
private fun PermissionDialogs(uiState: MainUiState, actions: PhoneActions) {
    if (uiState.showDisclosureDialog) {
        AlertDialog(
            onDismissRequest = actions.onDismissDisclosure,
            title = { Text("Display over other apps") },
            text = {
                Text(
                    "LumaNight uses this permission only to draw its dim and warm layer and the black screen on top of whatever you are watching or reading, and to hold full brightness in Outside mode.\n\n" +
                        "It cannot see your screen, your taps pass through the filter to the app underneath, and no data is collected.\n\n" +
                        "On the next screen, find LumaNight, turn it on, then come back.",
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { Button(onClick = actions.onAcceptDisclosure) { Text("Continue") } },
            dismissButton = { TextButton(onClick = actions.onDismissDisclosure) { Text("Not now") } },
        )
    }
    if (uiState.showPermissionHelpDialog) {
        AlertDialog(
            onDismissRequest = actions.onDismissHelp,
            title = { Text("Turn it on in Settings") },
            text = { Text("Settings > Apps > Special app access > Display over other apps > LumaNight") },
            confirmButton = { Button(onClick = actions.onOpenSettings) { Text("Open settings") } },
            dismissButton = { TextButton(onClick = actions.onDismissHelp) { Text("Close") } },
        )
    }
}

@Composable
private fun NameLookDialog(suggestion: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name this look") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(SavedLooks.MAX_NAME_LENGTH) },
                placeholder = { Text(suggestion) },
                singleLine = true,
            )
        },
        confirmButton = { Button(onClick = { onSave(name) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun TextDialog(title: String, text: String, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = { Text(text, modifier = Modifier.verticalScroll(rememberScrollState())) },
    confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
)
