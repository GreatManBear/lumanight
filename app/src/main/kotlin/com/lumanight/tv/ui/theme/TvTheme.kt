package com.lumanight.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object LumaColors {
    val ObsidianBg = Color(0xFF0B0F17)
    val ObsidianSurface = Color(0xFF141B27)
    val ObsidianSurfaceElevated = Color(0xFF1D2738)
    val CardBorder = Color(0xFF2B384F)
    val WarmAmber = Color(0xFFFFB74D)
    val WarmAmberDark = Color(0xFF3E2707)
    val WarmAmberFocus = Color(0xFFFFE0B2)
    val SoftCream = Color(0xFFF3EFEA)
    val MutedSlate = Color(0xFF9AA8BE)
    val CalmTeal = Color(0xFF64D8CB)
    /** Text on amber or cream. */
    val OnLight = Color(0xFF231400)
    val DangerCoral = Color(0xFFFF8A80)
}

private val LumaTvColorScheme = darkColorScheme(
    primary = LumaColors.WarmAmber,
    onPrimary = Color(0xFF231400),
    primaryContainer = LumaColors.WarmAmberDark,
    onPrimaryContainer = LumaColors.WarmAmberFocus,
    secondary = LumaColors.CalmTeal,
    onSecondary = Color(0xFF002521),
    secondaryContainer = Color(0xFF123638),
    onSecondaryContainer = Color(0xFFB4F4EC),
    background = LumaColors.ObsidianBg,
    onBackground = LumaColors.SoftCream,
    surface = LumaColors.ObsidianSurface,
    onSurface = LumaColors.SoftCream,
    surfaceVariant = LumaColors.ObsidianSurfaceElevated,
    onSurfaceVariant = LumaColors.MutedSlate,
    border = LumaColors.CardBorder,
    error = LumaColors.DangerCoral,
    onError = Color(0xFF2B0000),
)

@Composable
fun LumaNightTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LumaTvColorScheme) {
        CompositionLocalProvider(
            LocalContentColor provides LumaColors.SoftCream,
            content = content,
        )
    }
}
