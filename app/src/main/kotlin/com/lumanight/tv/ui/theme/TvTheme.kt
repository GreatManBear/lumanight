package com.lumanight.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/** Neutral dark grays with one soft amber accent, so the app itself is easy on the eyes at night. */
object LumaColors {
    val ObsidianBg = Color(0xFF0F1012)
    val ObsidianSurface = Color(0xFF191A1D)
    val ObsidianSurfaceElevated = Color(0xFF28292D)
    val CardBorder = Color(0xFF36373C)
    val WarmAmber = Color(0xFFEBBC78)
    /** Behind amber text: something that is chosen. */
    val WarmAmberDark = Color(0xFF3B3124)
    val WarmAmberFocus = Color(0xFFF6DFBC)
    val SoftCream = Color(0xFFEFEBE4)
    val MutedSlate = Color(0xFFA6A7AC)
    /** Text on amber or cream. */
    val OnLight = Color(0xFF231A0C)
    val DangerCoral = Color(0xFFFF8A80)
}

private val LumaTvColorScheme = darkColorScheme(
    primary = LumaColors.WarmAmber,
    onPrimary = LumaColors.OnLight,
    primaryContainer = LumaColors.WarmAmberDark,
    onPrimaryContainer = LumaColors.WarmAmberFocus,
    secondary = LumaColors.WarmAmber,
    onSecondary = LumaColors.OnLight,
    secondaryContainer = LumaColors.WarmAmberDark,
    onSecondaryContainer = LumaColors.WarmAmberFocus,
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
    val typography = Typography().run {
        copy(
            bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
            bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
            titleMedium = titleMedium.copy(letterSpacing = 0.sp),
            labelLarge = labelLarge.copy(letterSpacing = 0.sp),
        )
    }
    MaterialTheme(colorScheme = LumaTvColorScheme, typography = typography) {
        CompositionLocalProvider(
            LocalContentColor provides LumaColors.SoftCream,
            content = content,
        )
    }
}
