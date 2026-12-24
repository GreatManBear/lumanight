package com.lumanight.tv.edition

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumanight.tv.LumaNightApplication
import com.lumanight.tv.ui.CardTitle
import com.lumanight.tv.ui.Caption
import com.lumanight.tv.ui.PercentSlider
import com.lumanight.tv.ui.PhoneCard
import com.lumanight.tv.ui.SwitchRow
import com.lumanight.tv.ui.components.TvActionButton
import com.lumanight.tv.ui.components.TvCardText
import com.lumanight.tv.ui.components.TvSectionCard
import com.lumanight.tv.ui.components.TvStepperBar
import com.lumanight.tv.ui.components.TvToggleRow
import com.lumanight.tv.ui.theme.LumaColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Two plain lines: they work the same in every kind of command window. */
private fun unlockCommand(packageName: String) = listOf("WRITE_SECURE_SETTINGS", "DUMP")
    .joinToString("\n") { "adb shell pm grant $packageName android.permission.$it" }

private const val NIGHT_LIGHT_TEXT = "Changes the colors themselves, so black stays black. Also works in films that block other apps."
private const val EXTRA_DIM_TEXT = "Darker without a layer on top."
private const val BACKLIGHT_TEXT = "Goes back to normal in the morning. If nothing changes, this TV ignores it."
private const val FIND_SOUND_TEXT = "Night Sound finds players that don't announce themselves."

/** Looks again while the page is open, so it unlocks by itself after the command. */
@Composable
private fun controls(): DeviceControls {
    val controls = Edition.deepControls(LocalContext.current)
    LaunchedEffect(Unit) {
        while (true) {
            controls.refresh()
            delay(2_000L)
        }
    }
    return controls
}

/** After a change, let the night that may be running follow it. */
@Composable
private fun follow(): (() -> Unit) -> Unit {
    val app = LocalContext.current.applicationContext as LumaNightApplication
    return { change ->
        change()
        app.appScope.launch { app.settingsChanged() }
    }
}

@Composable
internal fun DevicePageTv() {
    val controls = controls()
    val state by controls.state.collectAsStateWithLifecycle()
    val follow = follow()
    if (!state.canChangeSettings) {
        TvSectionCard {
            TvCardText(
                "Unlock Once From a Computer",
                "1. TV Settings > System > About: press Build number seven times.\n" +
                    "2. Developer options: turn on USB or wireless debugging.\n" +
                    "3. On a computer with adb: adb connect, then this TV's address.\n" +
                    "4. Run the two commands below. This page opens up by itself.",
            )
            androidx.tv.material3.Text(
                unlockCommand(LocalContext.current.packageName),
                fontFamily = FontFamily.Monospace,
                style = androidx.tv.material3.MaterialTheme.typography.bodyMedium,
                color = LumaColors.WarmAmber,
            )
        }
        return
    }
    if (state.hasNightLight) {
        TvToggleRow("Use Android's Night Light", NIGHT_LIGHT_TEXT, state.useNightLight, { follow { controls.setUseNightLight(it) } })
    }
    if (state.hasExtraDim) {
        TvToggleRow("Use Android's Extra Dim", EXTRA_DIM_TEXT, state.useExtraDim, { follow { controls.setUseExtraDim(it) } })
    }
    if (state.hasBacklight) {
        TvToggleRow("Lower the Backlight at Night", BACKLIGHT_TEXT, state.lowerBacklight, { follow { controls.setLowerBacklight(it) } })
        if (state.lowerBacklight) {
            TvStepperBar("Backlight at Night", state.backlightPercent, 10, 100, 10, { follow { controls.setBacklightPercent(it) } },
                subtitle = "Compared with your normal backlight")
        }
    }
    // The values shown belong to the night while it lowers them, so they can't be edited then.
    state.picture.filterNot { state.nightIsOn && state.lowerBacklight && it.key in BACKLIGHT_KEYS }.forEach { picture ->
        TvStepperBar(
            label = picture.label,
            value = picture.value,
            minValue = minOf(0, picture.value),
            maxValue = maxOf(100, picture.value),
            step = 5,
            valueSuffix = "",
            onValueChange = { controls.setPicture(picture.key, it) },
        )
    }
    if (state.picture.any { it.changed }) {
        TvActionButton("Undo My Picture Changes", controls::undoPictureEdits, Modifier.fillMaxWidth())
    }
    if (state.canFindSound) {
        TvToggleRow("Night Sound in More Apps", FIND_SOUND_TEXT, state.findSound, { follow { controls.setFindSound(it) } })
    }
    if (controls.canTurnOff) {
        TvSectionCard { TvCardText("Turn Off TV", "LumaNight can switch this TV off after the sleep timer. Pick it on Tonight, under \"When it ends\".") }
    }
    missing(state)?.let { TvSectionCard { TvCardText("Not on This TV", it) } }
}

private fun missing(state: DeviceState): String? = listOfNotNull(
    "Android's Night Light".takeIf { !state.hasNightLight },
    "Extra Dim".takeIf { !state.hasExtraDim },
    "backlight and picture settings".takeIf { state.picture.isEmpty() },
).takeIf { it.isNotEmpty() }?.let { "This device doesn't share: ${it.joinToString(", ")}. LumaNight uses its own layer instead." }

@Composable
internal fun DeviceCardPhone() {
    val controls = controls()
    val state by controls.state.collectAsStateWithLifecycle()
    val follow = follow()
    PhoneCard {
        if (!state.canChangeSettings) {
            CardTitle("Device controls", "Unlock once: turn on USB debugging, connect a computer with adb and run these two lines.")
            SelectionContainer {
                androidx.compose.material3.Text(
                    unlockCommand(LocalContext.current.packageName),
                    fontFamily = FontFamily.Monospace,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
            return@PhoneCard
        }
        CardTitle("Device controls")
        Column {
            if (state.hasNightLight) {
                SwitchRow("Use Android's Night Light", NIGHT_LIGHT_TEXT, state.useNightLight, { follow { controls.setUseNightLight(it) } })
            }
            if (state.hasExtraDim) {
                SwitchRow("Use Android's Extra Dim", EXTRA_DIM_TEXT, state.useExtraDim, { follow { controls.setUseExtraDim(it) } })
            }
            if (state.canFindSound) {
                SwitchRow("Night sound in more apps", FIND_SOUND_TEXT, state.findSound, { follow { controls.setFindSound(it) } })
            }
        }
        if (state.hasBacklight) {
            SwitchRow("Lower the backlight at night", "Goes back to normal in the morning", state.lowerBacklight,
                { follow { controls.setLowerBacklight(it) } })
            if (state.lowerBacklight) {
                PercentSlider("Backlight at night", state.backlightPercent, 10, 100, true) { follow { controls.setBacklightPercent(it) } }
            }
        }
        if (state.picture.any { it.changed }) {
            FilledTonalButton(onClick = controls::undoPictureEdits) { androidx.compose.material3.Text("Undo picture changes") }
        }
        val missing = listOfNotNull(
            "Android's Night Light".takeIf { !state.hasNightLight },
            "Extra Dim".takeIf { !state.hasExtraDim },
        )
        if (missing.isNotEmpty()) {
            Caption("This device doesn't share ${missing.joinToString(" and ")}. LumaNight uses its own layer instead.")
        }
    }
}
