package com.lumanight.tv.overlay

import com.lumanight.tv.model.AppSettings
import kotlin.math.roundToInt

/** The color and opacity of the layer over the screen. */
data class OverlayVisualSpec(
    val alphaByte: Int,
    val red: Int,
    val green: Int,
    val blue: Int,
) {
    val windowAlpha: Float get() = alphaByte / 255f
    val argb: Int get() = (alphaByte shl 24) or (red shl 16) or (green shl 8) or blue
}

/**
 * Works like tinted glass: first the picture gets warmer, then all of it gets darker. So the same warmth looks the same
 * at every brightness, and dimming also dims the tint.
 *
 * A layer can't take blue away, it can only cover the picture a little and add its own color. That color shows as haze
 * in dark scenes, so it has no blue at all, only as much green as warm white needs, and stays faint.
 */
object OverlayColorMath {
    /** Android 12+ blocks touches through anything denser than this. It also keeps the screen from going fully black. */
    const val MAX_OVERLAY_ALPHA = 0.80f

    /** How much of the picture the tint covers at 100% warmth. */
    private const val FULL_WARMTH_COVER = 0.26f
    private const val TINT_RED = 255f
    private const val TINT_GREEN = 132f

    fun computeOverlaySpec(dimPercent: Int, warmthPercent: Int): OverlayVisualSpec {
        val dim = dimPercent.coerceIn(0, AppSettings.MAX_DIM_PERCENT) / 100f
        val tint = warmthPercent.coerceIn(0, AppSettings.MAX_WARMTH_PERCENT) / 100f * FULL_WARMTH_COVER
        val alpha = (1f - (1f - dim) * (1f - tint)).coerceAtMost(MAX_OVERLAY_ALPHA)
        if (alpha <= 0.001f) return OverlayVisualSpec(0, 0, 0, 0)

        val tintShare = tint * (1f - dim) / alpha
        return OverlayVisualSpec(
            alphaByte = (alpha * 255f).roundToInt(),
            red = (TINT_RED * tintShare).roundToInt().coerceIn(0, 255),
            green = (TINT_GREEN * tintShare).roundToInt().coerceIn(0, 255),
            blue = 0,
        )
    }
}
