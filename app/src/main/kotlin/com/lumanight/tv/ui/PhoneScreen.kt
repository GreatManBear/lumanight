package com.lumanight.tv.ui

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumanight.tv.R
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.model.ColorSpectrumMode
import com.lumanight.tv.model.DriftEndAction
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.model.SavedLook
import com.lumanight.tv.model.SavedLooks
import com.lumanight.tv.model.ScheduleRepeat
import com.lumanight.tv.model.SleepNoiseMode
import com.lumanight.tv.scheduler.formatTimeOfDay
import com.lumanight.tv.scheduler.formatWhen
import com.lumanight.tv.ui.theme.LumaColors
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the phone UI can ask for. All of it maps onto the same engine the TV UI uses. */
data class PhoneActions(
    val onToggleFilter: () -> Unit = {},
    val onEngageCurtain: () -> Unit = {},
    val onApplyLook: (dim: Int, warmth: Int, spectrum: ColorSpectrumMode) -> Unit = { _, _, _ -> },
    val onDimChange: (Int) -> Unit = {},
    val onWarmthChange: (Int) -> Unit = {},
    val onStartTimer: (Int) -> Unit = {},
    val onCancelTimer: () -> Unit = {},
    val onTimerEndChange: (DriftEndAction) -> Unit = {},
    val onTimerLowersVolumeChange: (Boolean) -> Unit = {},
    val onExtendTimer: () -> Unit = {},
    val onAutoModeChange: (AutoMode) -> Unit = {},
    val onAutoLevelChange: (AutoLevel) -> Unit = {},
    val onStartTimeChange: (Int) -> Unit = {},
    val onEndTimeChange: (Int) -> Unit = {},
    val onRepeatChange: (ScheduleRepeat) -> Unit = {},
    val onWeekendHoursChange: (start: Int, end: Int) -> Unit = { _, _ -> },
    val onPickedNightChange: (DayOfWeek, NightPlan) -> Unit = { _, _ -> },
    val onWakeFadeChange: (Int) -> Unit = {},
    val onFadeInChange: (Int) -> Unit = {},
    val onAdvancedChange: (Boolean) -> Unit = {},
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

enum class PhoneTile { FILTER, BLACK_SCREEN }

/** Who decides when the filter is on. Only one can be active. */
enum class AutoMode(val label: String) {
    OFF("Off"),
    HOURS("Set hours"),
    SUNSET("Sunset to sunrise"),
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

private data class Look(
    val label: String,
    val dim: Int,
    val warmth: Int,
    val spectrum: ColorSpectrumMode,
    val swatch: Color,
)

private val looks = listOf(
    Look("Reading", 15, 30, ColorSpectrumMode.WARM_AMBER, Color(0xFFFFE3BC)),
    Look("Evening", 30, 40, ColorSpectrumMode.WARM_AMBER, Color(0xFFFFC57A)),
    Look("Bedtime", 55, 65, ColorSpectrumMode.CANDLELIGHT, Color(0xFFD98A3D)),
    Look("Dim only", 45, 0, ColorSpectrumMode.NEUTRAL_DIM, Color(0xFF8A94A6)),
)

/** Strong enough to surprise people, so it stays out of the simple view. */
private val redLook = Look("Deep red", 60, 90, ColorSpectrumMode.DEEP_SLEEP_RED, Color(0xFFB03A2E))

private fun ownLook(saved: SavedLook): Look = Look(
    label = saved.name,
    dim = saved.dimPercent,
    warmth = saved.warmthPercent,
    spectrum = ColorSpectrumMode.fromId(saved.spectrumId),
    swatch = lerp(Color(0xFF8A94A6), Color(0xFFD98A3D), saved.warmthPercent / 100f),
)

private val timerEndings = listOf(
    DriftEndAction.KEEP_PLAYING_WHISPER to "Stay dim",
    DriftEndAction.ENGAGE_SLEEP_CURTAIN to "Black screen",
    DriftEndAction.PAUSE_MEDIA to "Pause media",
)

@Composable
fun PhoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = LumaColors.WarmAmber,
            onPrimary = Color(0xFF231400),
            primaryContainer = LumaColors.WarmAmberDark,
            onPrimaryContainer = LumaColors.WarmAmberFocus,
            // Lighter than the "on" card, so chosen chips and slider tracks stay visible on it.
            secondaryContainer = Color(0xFF6B4712),
            onSecondaryContainer = LumaColors.WarmAmberFocus,
            background = LumaColors.ObsidianBg,
            onBackground = LumaColors.SoftCream,
            surface = LumaColors.ObsidianSurface,
            onSurface = LumaColors.SoftCream,
            onSurfaceVariant = LumaColors.MutedSlate,
            surfaceContainerHigh = LumaColors.ObsidianSurfaceElevated,
            surfaceContainerHighest = LumaColors.ObsidianSurfaceElevated,
            outline = LumaColors.MutedSlate,
            outlineVariant = LumaColors.CardBorder,
        ),
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneScreen(uiState: MainUiState, actions: PhoneActions) {
    val settings = uiState.settings
    val resolved = uiState.resolvedState
    val hasOverlay = uiState.capabilities.hasOverlayPermission
    val filterOn = resolved.isFilterActive && hasOverlay
    val advanced = settings.advancedMode
    var namingLook by rememberSaveable { mutableStateOf(false) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Outside the scroll, so content never slides under the clock.
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = LumaColors.WarmAmberFocus,
                )
                SingleChoiceSegmentedButtonRow {
                    listOf(false to "Simple", true to "Advanced").forEachIndexed { index, (value, label) ->
                        SegmentedButton(
                            selected = advanced == value,
                            onClick = { if (advanced != value) actions.onAdvancedChange(value) },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                            icon = {},
                        ) { Text(label, maxLines = 1) }
                    }
                }
            }

            if (!hasOverlay) {
                PhoneCard(container = LumaColors.WarmAmberDark) {
                    Text("One permission needed", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "To dim your screen in every app, LumaNight needs \"Display over other apps\".",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = actions.onRequestOverlay) { Text("Set up") }
                }
            }

            PhoneCard(container = if (filterOn) LumaColors.WarmAmberDark else MaterialTheme.colorScheme.surface) {
                SwitchRow(
                    title = if (filterOn) "Night filter is on" else "Night filter is off",
                    subtitle = filterStatus(uiState, filterOn),
                    checked = filterOn,
                    onChange = { actions.onToggleFilter() },
                    prominent = true,
                )
                PercentSlider("Dim", settings.dimPercent, 0, AppSettings.MAX_DIM_PERCENT, hasOverlay, actions.onDimChange)
                PercentSlider("Warmth", settings.warmthPercent, 0, AppSettings.MAX_WARMTH_PERCENT, hasOverlay, actions.onWarmthChange)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (looks + listOf(redLook).filter { advanced } + settings.savedLooks.map(::ownLook)).forEach { look ->
                        FilterChip(
                            // Nothing looks chosen until the filter or an automatic mode is actually in use.
                            selected = (filterOn || settings.isAutomatic) &&
                                settings.dimPercent == look.dim &&
                                settings.warmthPercent == look.warmth &&
                                settings.colorSpectrumModeId == look.spectrum.id,
                            onClick = { actions.onApplyLook(look.dim, look.warmth, look.spectrum) },
                            label = { Text(look.label) },
                            leadingIcon = {
                                Box(Modifier.size(14.dp).background(look.swatch, CircleShape))
                            },
                        )
                    }
                }
                if (settings.isAutomatic && !filterOn) {
                    Caption("Changes here are used the next time the filter turns on.")
                }
            }

            PhoneCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Black screen", style = MaterialTheme.typography.titleMedium)
                        Caption("Sound keeps playing. Double-tap to come back.")
                    }
                    FilledTonalButton(onClick = actions.onEngageCurtain) { Text("Go black") }
                }
            }

            PhoneCard {
                val progress = resolved.driftProgress
                Text("Sleep timer", style = MaterialTheme.typography.titleMedium)
                Caption(
                    when (val left = resolved.driftRemainingMinutes) {
                        null -> "Slowly dims the screen while you fall asleep."
                        0 -> "Finished"
                        else -> "$left min left"
                    },
                )
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        drawStopIndicator = {},
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = actions.onCancelTimer) { Text("Stop timer") }
                        if ((resolved.driftRemainingMinutes ?: 0) > 0) {
                            OutlinedButton(
                                onClick = actions.onExtendTimer,
                                enabled = settings.driftDurationMinutes < AppSettings.MAX_DRIFT_DURATION_MINUTES,
                            ) { Text("+15 min") }
                        }
                    }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60, 90).forEach { minutes ->
                            FilterChip(
                                selected = false,
                                onClick = { actions.onStartTimer(minutes) },
                                label = { Text("$minutes min") },
                            )
                        }
                    }
                }
                Caption("When it ends")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    timerEndings.forEach { (action, label) ->
                        FilterChip(
                            selected = settings.driftEndActionId == action.id,
                            onClick = { actions.onTimerEndChange(action) },
                            label = { Text(label) },
                        )
                    }
                }
                SwitchRow(
                    title = "Lower the volume too",
                    subtitle = "Fades media volume down during the timer",
                    checked = settings.autoVolumeDriftEnabled,
                    onChange = actions.onTimerLowersVolumeChange,
                )
            }

            PhoneCard {
                Text("Automatic", style = MaterialTheme.typography.titleMedium)
                Caption("Turns the filter on and off for you.")
                val mode = AutoMode.of(settings)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutoMode.entries
                        .filter { it != AutoMode.DARK_ROOM || uiState.capabilities.hasAmbientLightSensor }
                        .forEach { option ->
                            FilterChip(
                                selected = mode == option,
                                onClick = { if (mode != option) actions.onAutoModeChange(option) },
                                label = { Text(option.label) },
                            )
                        }
                }
                if (mode != AutoMode.OFF) {
                    Caption("How strong")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AutoLevel.entries.forEach { level ->
                            FilterChip(
                                selected = settings.nightLevels == level.dimPercent to level.warmthPercent &&
                                    settings.colorSpectrumModeId == ColorSpectrumMode.WARM_AMBER.id,
                                onClick = { actions.onAutoLevelChange(level) },
                                label = { Text(level.title) },
                            )
                        }
                    }
                }
                val times = uiState.effectiveBoundaries
                when (mode) {
                    AutoMode.OFF -> Unit
                    AutoMode.HOURS -> ScheduleHours(settings, actions)
                    AutoMode.SUNSET -> Caption(
                        "Today: about ${formatTime(times.nightStartMinutes)} to ${formatTime(times.dayStartMinutes)}. " +
                            "Estimated from your time zone, no location used.",
                    )
                    AutoMode.DARK_ROOM -> Caption(
                        "On when the light around your phone goes low, off when it's bright again. Uses the light sensor.",
                    )
                }
                if (settings.scheduleEnabled) {
                    val wakeMinutes = settings.wakeFadeMinutes
                    SwitchRow(
                        title = "Gentle wake-up",
                        subtitle = "Slowly clears the screen over the last " +
                            "${if (wakeMinutes > 0) wakeMinutes else AppSettings.DEFAULT_WAKE_FADE_MINUTES} minutes",
                        checked = wakeMinutes > 0,
                        onChange = { actions.onWakeFadeChange(if (it) AppSettings.DEFAULT_WAKE_FADE_MINUTES else 0) },
                    )
                    if (advanced) {
                        if (wakeMinutes > 0) {
                            Caption("Wake-up length")
                            MinuteChips(AppSettings.WAKE_FADE_OPTIONS.filter { it > 0 }, wakeMinutes, actions.onWakeFadeChange)
                        }
                        Caption("Fade in at the start")
                        MinuteChips(AppSettings.FADE_DURATION_OPTIONS, settings.fadeDurationMinutes, actions.onFadeInChange)
                    }
                }
            }

            if (!advanced) {
                val hiddenButOn = listOfNotNull(
                    "sleep sound".takeIf { settings.autoAmbientBedEnabled },
                    "lower system brightness".takeIf {
                        settings.systemBrightnessSyncEnabled && uiState.capabilities.hasWriteSettingsPermission
                    },
                )
                if (hiddenButOn.isNotEmpty()) {
                    Caption("Also in use: ${hiddenButOn.joinToString(" and ")}. Change it under Advanced.")
                }
            }

            if (advanced) {
                PhoneCard {
                    Text("Your looks", style = MaterialTheme.typography.titleMedium)
                    Caption("Save the dim and warmth you have now. Saved looks appear next to Reading and Evening.")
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
                    OutlinedButton(
                        onClick = { namingLook = true },
                        enabled = settings.savedLooks.size < SavedLooks.MAX_COUNT,
                    ) { Text("Save current look") }
                }
                actions.onAddTile?.let { addTile ->
                    PhoneCard {
                        Text("Quick Settings tiles", style = MaterialTheme.typography.titleMedium)
                        Caption("Swipe down from any app and tap once.")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { addTile(PhoneTile.FILTER) }) { Text("Add filter tile") }
                            OutlinedButton(onClick = { addTile(PhoneTile.BLACK_SCREEN) }) { Text("Add black screen tile") }
                        }
                    }
                }
                PhoneCard {
                    SwitchRow(
                        title = "Lower system brightness too",
                        subtitle = "Turns the real backlight down with the filter, then restores it. Needs one more permission.",
                        checked = settings.systemBrightnessSyncEnabled && uiState.capabilities.hasWriteSettingsPermission,
                        onChange = actions.onBrightnessSyncChange,
                    )
                    SwitchRow(
                        title = "Clock on black screen",
                        subtitle = "Shows a faint, slowly moving clock",
                        checked = settings.darkClockOnCurtain,
                        onChange = actions.onClockChange,
                    )
                }
                PhoneCard {
                    val noise = if (settings.autoAmbientBedEnabled) {
                        SleepNoiseMode.fromId(settings.sleepNoiseModeId)
                    } else {
                        SleepNoiseMode.OFF
                    }
                    Text("Sleep sound", style = MaterialTheme.typography.titleMedium)
                    Caption("Plays quietly while the filter is on.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SleepNoiseMode.entries.forEach { mode ->
                            FilterChip(
                                selected = noise == mode,
                                onClick = { actions.onNoiseChange(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    if (noise != SleepNoiseMode.OFF) {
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
                PhoneCard {
                    Caption("If the filter switches itself off, set battery use to Unrestricted in the app's settings.")
                    OutlinedButton(onClick = actions.onOpenBatterySettings) { Text("Open app settings") }
                }
            }
            TextButton(onClick = { showPrivacy = true }) { Text("Privacy policy") }
            Spacer(Modifier.height(16.dp))
        }
    }

    uiState.statusBannerMessage?.let { message ->
        LaunchedEffect(message) {
            delay(5_000L)
            actions.onDismissStatus()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Snackbar(
                modifier = Modifier.widthIn(max = 600.dp).semantics { liveRegion = LiveRegionMode.Polite },
                containerColor = LumaColors.WarmAmberFocus,
                contentColor = Color(0xFF231400),
            ) { Text(message) }
        }
    }

    if (uiState.showDisclosureDialog) {
        AlertDialog(
            onDismissRequest = actions.onDismissDisclosure,
            title = { Text("Display over other apps") },
            text = {
                Text(
                    "LumaNight uses this permission only to draw its dim and warm layer, and the black screen, on top of whatever you are watching or reading.\n\n" +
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

    if (namingLook) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { namingLook = false },
            title = { Text("Name this look") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(SavedLooks.MAX_NAME_LENGTH) },
                    placeholder = { Text(SavedLooks.nextName(settings.savedLooks)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = { namingLook = false; actions.onSaveLook(name) }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { namingLook = false }) { Text("Cancel") } },
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("Privacy policy") },
            text = {
                Text(
                    stringResource(R.string.privacy_policy_text),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun filterStatus(uiState: MainUiState, filterOn: Boolean): String {
    val settings = uiState.settings
    val evaluation = uiState.scheduleEvaluation
    val resolved = uiState.resolvedState
    val nextTime = evaluation.nextTransition?.let { formatWhen(LocalContext.current, it, uiState.now) }
    return when {
        filterOn -> {
            val look = "${resolved.dimPercent}% dim, ${resolved.warmthPercent}% warm"
            val end = evaluation.nextTransition?.takeIf { settings.scheduleEnabled && !evaluation.isOverridden }
            if (end != null) "$look, until ${formatTime(end.hour * 60 + end.minute)}" else look
        }
        settings.darkRoomEnabled ->
            if (evaluation.isOverridden) "Off for now. Starts again once the room has been bright" else "Turns on when the room is dark"
        settings.scheduleEnabled -> when {
            nextTime == null -> "Pick at least one night below"
            evaluation.isOverridden -> "Off for now. Back $nextTime"
            else -> "Turns on $nextTime"
        }
        else -> "Dims and warms the screen in every app"
    }
}

/** Which nights, and from when to when. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleHours(settings: AppSettings, actions: PhoneActions) {
    val repeat = settings.scheduleRepeat
    Caption("Which nights")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ScheduleRepeat.entries.forEach { option ->
            FilterChip(
                selected = repeat == option,
                onClick = { if (repeat != option) actions.onRepeatChange(option) },
                label = { Text(option.label) },
            )
        }
    }
    when (repeat) {
        ScheduleRepeat.EVERY_NIGHT -> {
            TimeRow("Start", settings.nightStartMinutes, actions.onStartTimeChange)
            TimeRow("End", settings.dayStartMinutes, actions.onEndTimeChange)
        }
        ScheduleRepeat.WEEKDAYS_AND_WEEKEND -> {
            val weekend = settings.nightPlan(DayOfWeek.FRIDAY)
            HoursRow(
                label = "Sunday to Thursday",
                spokenName = "Weekday nights",
                plan = settings.nightPlan(DayOfWeek.MONDAY),
                onStart = actions.onStartTimeChange,
                onEnd = actions.onEndTimeChange,
            )
            HoursRow(
                label = "Friday, Saturday",
                spokenName = "Weekend nights",
                plan = weekend,
                onStart = { actions.onWeekendHoursChange(it, weekend.endMinutes) },
                onEnd = { actions.onWeekendHoursChange(weekend.startMinutes, it) },
            )
        }
        ScheduleRepeat.PICK_NIGHTS -> {
            weekInLocalOrder().forEach { day ->
                val plan = settings.nightPlan(day)
                val name = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                HoursRow(
                    label = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    spokenName = name,
                    plan = plan,
                    onStart = { actions.onPickedNightChange(day, plan.copy(startMinutes = it)) },
                    onEnd = { actions.onPickedNightChange(day, plan.copy(endMinutes = it)) },
                    onEnabledChange = { actions.onPickedNightChange(day, plan.copy(enabled = it)) },
                )
            }
            Caption("A night belongs to the evening it starts: Friday ends on Saturday morning.")
        }
    }
}

/** Monday or Sunday first, as the person's region does it. */
fun weekInLocalOrder(): List<DayOfWeek> {
    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    return (0L..6L).map(first::plus)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HoursRow(
    label: String,
    spokenName: String,
    plan: NightPlan,
    onStart: (Int) -> Unit,
    onEnd: (Int) -> Unit,
    onEnabledChange: ((Boolean) -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // With large text the times go below the name, in every row alike.
        val nameModifier = if (LocalDensity.current.fontScale > 1.2f) Modifier.fillMaxWidth() else Modifier
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = nameModifier)
            if (plan.enabled) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeButton("$spokenName, start", plan.startMinutes, onStart)
                    Text("to", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TimeButton("$spokenName, end", plan.endMinutes, onEnd)
                }
            } else {
                Text("Off", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onEnabledChange != null) {
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = plan.enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.semantics { contentDescription = spokenName },
            )
        }
    }
}

@Composable
private fun TimeButton(spokenName: String, minutesOfDay: Int, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    val time = formatTime(minutesOfDay)
    TextButton(
        onClick = { pickTime(context, minutesOfDay, onChange) },
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.semantics { contentDescription = "$spokenName $time" },
    ) { Text(time, style = MaterialTheme.typography.titleMedium, maxLines = 1) }
}

private fun pickTime(context: Context, minutesOfDay: Int, onChange: (Int) -> Unit) {
    TimePickerDialog(
        context,
        { _, hour, minute -> onChange(hour * 60 + minute) },
        minutesOfDay / 60,
        minutesOfDay % 60,
        DateFormat.is24HourFormat(context),
    ).show()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinuteChips(options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { minutes ->
            FilterChip(
                selected = minutes == selected,
                onClick = { onSelect(minutes) },
                label = { Text(if (minutes == 0) "None" else "$minutes min") },
            )
        }
    }
}

@Composable
private fun PhoneCard(
    container: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = container,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    prominent: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = if (prominent) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.titleMedium
                },
            )
            Caption(subtitle)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun PercentSlider(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    // Track the thumb locally while dragging; saved settings lag a few frames behind.
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableIntStateOf(value) }
    val shown = if (dragging) local else value
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text("$shown%", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value = shown.toFloat(),
            onValueChange = {
                val next = it.roundToInt()
                if (!dragging || next != local) {
                    dragging = true
                    local = next
                    onChange(next)
                }
            },
            onValueChangeFinished = { dragging = false },
            valueRange = min.toFloat()..max.toFloat(),
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun TimeRow(label: String, minutesOfDay: Int, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { pickTime(context, minutesOfDay, onChange) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(
            formatTime(minutesOfDay),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun formatTime(minutesOfDay: Int): String = formatTimeOfDay(LocalContext.current, minutesOfDay)
