package com.lumanight.tv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Switch
import androidx.tv.material3.SwitchColors
import androidx.tv.material3.SwitchDefaults
import androidx.tv.material3.Text
import com.lumanight.tv.model.AutoLevel
import com.lumanight.tv.overlay.OverlayColorMath
import com.lumanight.tv.scheduler.formatTimeOfDay
import com.lumanight.tv.ui.theme.LumaColors

/** The current entry of the menu on the left. */
val LocalMenuFocus = staticCompositionLocalOf<FocusRequester?> { null }

/**
 * For rows whose buttons sit on the right: Left from the first button goes to the menu.
 * Without this it jumps to whatever is further left on the page, often the very last row.
 */
@Composable
fun Modifier.leftGoesToMenu(): Modifier {
    val menu = LocalMenuFocus.current ?: return this
    return focusProperties {
        onExit = { if (requestedFocusDirection == FocusDirection.Left) menu.requestFocus() }
    }.focusGroup()
}

@Composable
fun TvSectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LumaColors.ObsidianSurface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** The title of a card with an optional line of explanation. */
@Composable
fun TvCardText(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    subtitleColor: Color = LumaColors.MutedSlate,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = subtitleColor) }
    }
}

/** A pill. Amber means chosen, cream means the remote is on it, so the two can't be mixed up. */
@Composable
fun TvActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    prominent: Boolean = false,
    enabled: Boolean = true,
) {
    val isSign = text.length == 1 // a lone + or − needs to be bigger to be seen from the sofa
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.semantics { if (selected) this.selected = true },
        shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = when {
                prominent -> LumaColors.WarmAmber
                selected -> LumaColors.WarmAmberDark
                else -> LumaColors.ObsidianSurfaceElevated
            },
            contentColor = when {
                prominent -> LumaColors.OnLight
                selected -> LumaColors.WarmAmber
                else -> LumaColors.SoftCream
            },
            focusedContainerColor = LumaColors.SoftCream,
            focusedContentColor = LumaColors.OnLight,
            pressedContainerColor = LumaColors.WarmAmber,
            pressedContentColor = LumaColors.OnLight,
            disabledContainerColor = LumaColors.ObsidianSurface,
            disabledContentColor = LumaColors.MutedSlate.copy(alpha = 0.5f),
        ),
        border = ClickableSurfaceDefaults.border(
            // A chosen button keeps an amber ring while the remote is on it.
            focusedBorder = if (selected) {
                Border(BorderStroke(3.dp, LumaColors.WarmAmber), shape = CircleShape)
            } else {
                Border.None
            },
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(
            text = text,
            style = if (isSign) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 14.dp, vertical = if (isSign) 6.dp else 11.dp),
        )
    }
}

@Composable
fun <T> TvChoiceGrid(
    items: List<T>,
    columns: Int,
    modifier: Modifier = Modifier,
    spacing: Int = 10,
    itemContent: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.dp),
    ) {
        items.chunked(columns).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.dp),
            ) {
                rowItems.forEach { item ->
                    itemContent(item, Modifier.weight(1f))
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun tvSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = LumaColors.OnLight,
    checkedTrackColor = LumaColors.WarmAmber,
    checkedBorderColor = LumaColors.WarmAmber,
    uncheckedThumbColor = LumaColors.MutedSlate,
    uncheckedTrackColor = LumaColors.ObsidianBg,
    uncheckedBorderColor = LumaColors.MutedSlate,
)

@Composable
fun TvToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(20.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = LumaColors.ObsidianSurface,
            contentColor = LumaColors.SoftCream,
            focusedContainerColor = LumaColors.ObsidianSurfaceElevated,
            focusedContentColor = LumaColors.SoftCream,
            disabledContainerColor = LumaColors.ObsidianSurface.copy(alpha = 0.55f),
            disabledContentColor = LumaColors.MutedSlate,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, LumaColors.SoftCream), shape = RoundedCornerShape(20.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TvCardText(title, subtitle, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = null, colors = tvSwitchColors())
        }
    }
}

/** Minus, the value, plus: one press apart, with a bar below. */
@Composable
fun TvStepperBar(
    label: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    step: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    valueSuffix: String = "%",
    signedPrefix: Boolean = false,
    subtitle: String? = null,
) {
    val fraction = ((value - minValue).toFloat() / (maxValue - minValue).coerceAtLeast(1)).coerceIn(0f, 1f)
    val shown = if (signedPrefix && value > 0) "+$value$valueSuffix" else "$value$valueSuffix"
    TvSectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.leftGoesToMenu(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TvCardText(label, subtitle, modifier = Modifier.weight(1f))
            TvActionButton(
                text = "−",
                enabled = value > minValue,
                onClick = { onValueChange((value - step).coerceAtLeast(minValue)) },
                modifier = Modifier.semantics { contentDescription = "Less $label" },
            )
            Text(
                text = shown,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = LumaColors.SoftCream,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.width(92.dp),
            )
            TvActionButton(
                text = "+",
                enabled = value < maxValue,
                onClick = { onValueChange((value + step).coerceAtMost(maxValue)) },
                modifier = Modifier.semantics { contentDescription = "More $label" },
            )
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(LumaColors.ObsidianSurfaceElevated)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(CircleShape).background(LumaColors.WarmAmber))
        }
    }
}

@Composable
fun TvTimePickerRow(
    title: String,
    subtitle: String?,
    minutesOfDay: Int,
    onAdjustMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // With large text the name goes above, so the time is never cut off.
    val nameAbove = LocalDensity.current.fontScale > 1.15f || LocalConfiguration.current.screenWidthDp < 900
    TvSectionCard(modifier = modifier) {
        if (nameAbove) TvCardText(title, subtitle)
        Row(
            modifier = Modifier.leftGoesToMenu(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!nameAbove) TvCardText(title, subtitle, modifier = Modifier.weight(1f))
            TvActionButton(text = "−1 h", onClick = { onAdjustMinutes(-60) })
            TvActionButton(text = "−15 min", onClick = { onAdjustMinutes(-15) })
            Text(
                text = formatTimeOfDay(LocalContext.current, minutesOfDay),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = LumaColors.SoftCream,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 104.dp),
            )
            TvActionButton(text = "+15 min", onClick = { onAdjustMinutes(15) })
            TvActionButton(text = "+1 h", onClick = { onAdjustMinutes(60) })
        }
    }
}

/** Auto 1, 2 or 3 with a small sample of what it does to a bright and a dark picture. */
@Composable
fun TvLevelCard(level: AutoLevel, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint = Color(OverlayColorMath.computeOverlaySpec(level.dimPercent, level.warmthPercent).argb)
    val shape = RoundedCornerShape(20.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { if (selected) this.selected = true },
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) LumaColors.WarmAmberDark else LumaColors.ObsidianSurface,
            contentColor = if (selected) LumaColors.WarmAmber else LumaColors.SoftCream,
            focusedContainerColor = if (selected) LumaColors.WarmAmberDark else LumaColors.ObsidianSurfaceElevated,
            focusedContentColor = if (selected) LumaColors.WarmAmber else LumaColors.SoftCream,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, LumaColors.SoftCream), shape = shape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(level.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(level.strength, style = MaterialTheme.typography.bodyMedium, color = LumaColors.MutedSlate)
            }
            Box(Modifier.size(width = 52.dp, height = 34.dp).clip(RoundedCornerShape(8.dp)).background(samplePicture)) {
                Box(Modifier.fillMaxSize().background(tint))
            }
        }
    }
}

private val samplePicture = Brush.horizontalGradient(listOf(Color(0xFF6FA8DC), Color(0xFFF7F9FC)))

@Composable
fun OverlayDisclosureDialog(
    onAcceptAndContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val continueFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        continueFocusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.width(640.dp),
            shape = RoundedCornerShape(20.dp),
            colors = SurfaceDefaults.colors(
                containerColor = LumaColors.ObsidianSurfaceElevated,
                contentColor = LumaColors.SoftCream,
            ),
            border = Border(BorderStroke(1.dp, LumaColors.CardBorder)),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Allow Display Over Other Apps",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                Text(
                    text = "LumaNight uses Android's \"Display over other apps\" permission only to draw its dim and warm layer, and the black screen, over your TV picture.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LumaColors.SoftCream,
                )

                Text(
                    text = "• Your remote keeps working normally.\n" +
                        "• Only the black screen reacts to the remote: volume, and OK or Back to leave it.\n" +
                        "• LumaNight can't see your screen and collects no data.\n" +
                        "• On the next screen, find \"LumaNight TV\" and switch it ON, then press Back on your remote.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumaColors.MutedSlate,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
                ) {
                    TvActionButton(
                        text = "Not Now",
                        onClick = onDismiss,
                    )
                    TvActionButton(
                        text = "Continue to TV Settings",
                        prominent = true,
                        onClick = onAcceptAndContinue,
                        modifier = Modifier.focusRequester(continueFocusRequester),
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionHelpDialog(
    brandMenuPath: String,
    onOpenGeneralSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val okFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        okFocusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.width(680.dp),
            shape = RoundedCornerShape(20.dp),
            colors = SurfaceDefaults.colors(
                containerColor = LumaColors.ObsidianSurfaceElevated,
                contentColor = LumaColors.SoftCream,
            ),
            border = Border(BorderStroke(1.dp, LumaColors.CardBorder)),
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Finding the Permission",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                Text(
                    text = "Some TVs hide this permission. Try one of these:",
                    style = MaterialTheme.typography.bodyMedium,
                )

                Text(
                    text = "1. In the TV settings:\n   $brandMenuPath\n\n" +
                        "2. From a computer, with debugging on:\n   adb shell appops set com.lumanight.tv SYSTEM_ALERT_WINDOW allow",
                    style = MaterialTheme.typography.bodySmall,
                    color = LumaColors.MutedSlate,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
                ) {
                    TvActionButton(
                        text = "Open TV Settings",
                        onClick = onOpenGeneralSettings,
                    )
                    TvActionButton(
                        text = "Got It",
                        prominent = true,
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(okFocusRequester),
                    )
                }
            }
        }
    }
}
