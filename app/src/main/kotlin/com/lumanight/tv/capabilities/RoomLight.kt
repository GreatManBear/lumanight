package com.lumanight.tv.capabilities

/** Decides whether a room counts as dark. The gap between the two limits stops the filter flickering at dusk. */
object RoomLight {
    const val DARK_BELOW_LUX = 8f
    const val BRIGHT_ABOVE_LUX = 25f
    const val DARK_DELAY_MS = 5_000L
    const val BRIGHT_DELAY_MS = 1_500L

    fun isDark(lux: Float, currentlyDark: Boolean): Boolean =
        if (currentlyDark) lux <= BRIGHT_ABOVE_LUX else lux < DARK_BELOW_LUX
}
