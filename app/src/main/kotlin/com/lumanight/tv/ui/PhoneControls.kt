package com.lumanight.tv.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumanight.tv.model.NightPlan
import com.lumanight.tv.scheduler.formatTimeOfDay
import com.lumanight.tv.ui.theme.LumaColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PhoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = LumaColors.WarmAmber,
            onPrimary = LumaColors.OnLight,
            primaryContainer = LumaColors.WarmAmberDark,
            onPrimaryContainer = LumaColors.WarmAmberFocus,
            // Tonal buttons are gray, so amber is left for what is on or chosen.
            secondaryContainer = LumaColors.ObsidianSurfaceElevated,
            onSecondaryContainer = LumaColors.SoftCream,
            // Raised surfaces stay gray instead of being mixed with amber.
            surfaceTint = LumaColors.ObsidianSurfaceElevated,
            background = LumaColors.ObsidianBg,
            onBackground = LumaColors.SoftCream,
            surface = LumaColors.ObsidianSurface,
            onSurface = LumaColors.SoftCream,
            onSurfaceVariant = LumaColors.MutedSlate,
            surfaceContainer = LumaColors.ObsidianSurfaceElevated,
            surfaceContainerHigh = LumaColors.ObsidianSurfaceElevated,
            surfaceContainerHighest = LumaColors.ObsidianSurfaceElevated,
            outline = LumaColors.MutedSlate,
            outlineVariant = LumaColors.CardBorder,
        ),
        typography = Typography().run {
            copy(
                bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
                bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
                titleMedium = titleMedium.copy(letterSpacing = 0.sp),
            )
        },
    ) {
        CompositionLocalProvider(
            LocalContentColor provides LumaColors.SoftCream,
            content = content,
        )
    }
}

@Composable
internal fun PhoneCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Rows that belong together, without the gap between other parts of a card. */
@Composable
internal fun Rows(content: @Composable ColumnScope.() -> Unit) = Column(content = content)

@Composable
internal fun CardTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        subtitle?.let { Caption(it) }
    }
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun Pill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isChoice: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val action = if (isChoice) {
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
            .then(action)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

/** Equally wide choices next to each other. With large text fewer share a row, so words don't break. */
@Composable
internal fun <T> Segments(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    isChoice: Boolean = true,
    perRow: Int = options.size,
) {
    val textSize = LocalDensity.current.fontScale
    val perRow = when {
        perRow > 3 && textSize > 1.15f -> 2
        perRow == 3 && textSize > 1.5f -> if (options.size == 3) 1 else 2
        else -> perRow
    }
    Column(
        modifier = if (isChoice) Modifier.selectableGroup() else Modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { option ->
                    Pill(
                        text = label(option),
                        selected = option == selected,
                        onClick = { onSelect(option) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        isChoice = isChoice,
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A name on the left and the current choice on the right. Tapping lists the others. */
@Composable
internal fun <T> MenuRow(label: String, options: List<T>, selected: T, text: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.DropdownList) { open = true }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(text(selected), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
        Box(Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(16.dp)) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text(option),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (option == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        onClick = {
                            open = false
                            onSelect(option)
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    prominent: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = if (prominent) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge)
            subtitle?.let { Caption(it) }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PercentSlider(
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
    var scrollingPast by remember { mutableStateOf(false) }
    val shown = if (dragging) local else value
    val colors = MaterialTheme.colorScheme
    val active = if (enabled) colors.primary else colors.outline
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text("$shown%", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
        }
        Slider(
            value = shown.toFloat(),
            onValueChange = {
                val next = it.roundToInt()
                if (!scrollingPast && (!dragging || next != local)) {
                    dragging = true
                    local = next
                    onChange(next)
                }
            },
            onValueChangeFinished = { dragging = false },
            valueRange = min.toFloat()..max.toFloat(),
            enabled = enabled,
            thumb = { Box(Modifier.size(22.dp).background(active, CircleShape)) },
            track = { state ->
                SliderDefaults.Track(
                    sliderState = state,
                    modifier = Modifier.height(4.dp),
                    enabled = enabled,
                    colors = SliderDefaults.colors(inactiveTrackColor = colors.outlineVariant),
                    drawStopIndicator = null,
                    thumbTrackGapSize = 0.dp,
                )
            },
            modifier = Modifier
                .height(40.dp)
                .noticeScroll { scrollingPast = it }
                .semantics { contentDescription = label },
        )
    }
}

/**
 * Tells whether a touch that began here is scrolling the page. The slider takes a quick flick
 * across it for a tap, so scrolling could change the filter by accident.
 */
private fun Modifier.noticeScroll(onChange: (Boolean) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onChange(false)
        while (true) {
            val touch = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            val moved = touch.position - down.position
            if (moved.getDistance() > viewConfiguration.touchSlop) {
                onChange(abs(moved.y) > abs(moved.x))
                break
            }
            if (!touch.pressed) break
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HoursRow(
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
                    Text("to", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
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
    var picking by rememberSaveable { mutableStateOf(false) }
    val time = formatTimeOfDay(LocalContext.current, minutesOfDay)
    Text(
        time,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button) { picking = true }
            .semantics { contentDescription = "$spokenName $time" }
            .padding(vertical = 12.dp),
    )
    if (picking) {
        PickTimeDialog(
            title = spokenName,
            minutesOfDay = minutesOfDay,
            onPick = { picking = false; onChange(it) },
            onDismiss = { picking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickTimeDialog(title: String, minutesOfDay: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(minutesOfDay / 60, minutesOfDay % 60, DateFormat.is24HourFormat(LocalContext.current))
    // The clock face needs height, which a phone on its side doesn't have.
    val roomForClock = LocalConfiguration.current.screenHeightDp.dp >= TimePickerDialogDefaults.MinHeightForTimePicker
    var typing by rememberSaveable { mutableStateOf(false) }
    val mode = if (typing || !roomForClock) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker
    val scheme = MaterialTheme.colorScheme
    val colors = TimePickerDefaults.colors(
        clockDialColor = scheme.background,
        timeSelectorUnselectedContainerColor = scheme.background,
        timeSelectorSelectedContentColor = scheme.primary,
        periodSelectorSelectedContainerColor = scheme.primaryContainer,
        periodSelectorSelectedContentColor = scheme.primary,
    )
    TimePickerDialog(
        onDismissRequest = onDismiss,
        containerColor = scheme.surfaceContainerHigh,
        title = { Caption(title, Modifier.padding(bottom = 16.dp)) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        modeToggleButton = {
            if (roomForClock) TimePickerDialogDefaults.DisplayModeToggle({ typing = !typing }, mode)
        },
    ) {
        if (mode == TimePickerDisplayMode.Input) TimeInput(state, colors = colors) else TimePicker(state, colors = colors)
    }
}
