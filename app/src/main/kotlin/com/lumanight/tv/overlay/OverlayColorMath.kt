package com.lumanight.tv.overlay

import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.ColorSpectrumMode
import kotlin.math.roundToInt

/**
 * Result of calculating overlay tint and window opacity.
 * Keeping [windowAlpha] <= [OverlayColorMath.MAX_OVERLAY_ALPHA] complies with Android 12+
 * maximum obscuring opacity rules while preventing accidental total screen blackout on TVs.
 */
data class OverlayVisualSpec(
    val argb: Int,
    val opaqueRgb: Int,
    val windowAlpha: Float,
    val alphaByte: Int,
    val red: Int,
    val green: Int,
    val blue: Int,
)

/**
 * Pure color math for combining screen dimming, blue-light spectrum shifting,
 * anti-flash contrast softening, and HDR/room-darkness boosts.
 */
object OverlayColorMath {
    const val MAX_OVERLAY_ALPHA = 0.80f
    private const val MAX_WARMTH_ALPHA_CONTRIBUTION = 0.34f
    private const val MAX_ANTI_FLASH_ALPHA_CONTRIBUTION = 0.22f

    fun computeOverlayArgb(
        dimPercent: Int,
        warmthPercent: Int,
        intensityScale: Float = 1f,
    ): Int = computeOverlaySpec(
        dimPercent = dimPercent,
        warmthPercent = warmthPercent,
        intensityScale = intensityScale,
    ).argb

    fun computeOverlaySpec(
        dimPercent: Int,
        warmthPercent: Int,
        intensityScale: Float = 1f,
    ): OverlayVisualSpec = computeOverlaySpec(
        dimPercent = dimPercent,
        warmthPercent = warmthPercent,
        spectrumMode = ColorSpectrumMode.WARM_AMBER,
        antiFlashPercent = 0,
        extraDimBoostPercent = 0,
        intensityScale = intensityScale,
    )

    fun computeOverlaySpec(
        dimPercent: Int,
        warmthPercent: Int,
        spectrumMode: ColorSpectrumMode = ColorSpectrumMode.WARM_AMBER,
        antiFlashPercent: Int = 0,
        extraDimBoostPercent: Int = 0,
        intensityScale: Float = 1f,
    ): OverlayVisualSpec = computeOverlaySpec(
        dimPercent = dimPercent,
        warmthPercent = warmthPercent,
        spectrumMode = spectrumMode,
        antiFlashPercent = antiFlashPercent,
        extraDimBoostPercent = extraDimBoostPercent,
        intensityScale = intensityScale,
        blackFloorLiftScale = 1f,
        warmthTintFloorScale = 1f,
    )

    fun computeOverlaySpec(
        dimPercent: Int,
        warmthPercent: Int,
        spectrumMode: ColorSpectrumMode = ColorSpectrumMode.WARM_AMBER,
        antiFlashPercent: Int = 0,
        extraDimBoostPercent: Int = 0,
        intensityScale: Float = 1f,
        blackFloorLiftScale: Float = 1f,
        warmthTintFloorScale: Float = 1f,
    ): OverlayVisualSpec {
        val clampedDim = (dimPercent.coerceIn(0, AppSettings.MAX_DIM_PERCENT) +
            extraDimBoostPercent.coerceIn(0, 35)).coerceIn(0, 90)
        val clampedWarmth = if (spectrumMode == ColorSpectrumMode.NEUTRAL_DIM) {
            0
        } else {
            warmthPercent.coerceIn(0, AppSettings.MAX_WARMTH_PERCENT)
        }
        val clampedAntiFlash = antiFlashPercent.coerceIn(0, AppSettings.MAX_ANTI_FLASH_PERCENT)
        val scale = intensityScale.coerceIn(0f, 1f)
        val clampedLiftScale = blackFloorLiftScale.coerceIn(0f, 1.2f)
        val clampedTintScale = warmthTintFloorScale.coerceIn(0.35f, 1.2f)

        val dimFraction = (clampedDim / 100f) * scale
        val warmthFraction = clampedWarmth / 100f
        val warmthAlphaContribution = warmthFraction * MAX_WARMTH_ALPHA_CONTRIBUTION * clampedTintScale * scale
        val antiFlashAlphaContribution = (clampedAntiFlash / 100f) * MAX_ANTI_FLASH_ALPHA_CONTRIBUTION * scale

        val combinedAlpha = (
            1f - (1f - dimFraction) * (1f - warmthAlphaContribution) * (1f - antiFlashAlphaContribution)
            ).coerceIn(0f, MAX_OVERLAY_ALPHA)

        if (combinedAlpha <= 0.001f || (clampedDim == 0 && clampedWarmth == 0 && clampedAntiFlash == 0)) {
            return OverlayVisualSpec(
                argb = 0,
                opaqueRgb = 0xFF000000.toInt(),
                windowAlpha = 0f,
                alphaByte = 0,
                red = 0,
                green = 0,
                blue = 0,
            )
        }

        val totalContribution = dimFraction + warmthAlphaContribution + antiFlashAlphaContribution
        val amberWeight = if (totalContribution > 0f && clampedWarmth > 0) {
            (warmthAlphaContribution / totalContribution).coerceIn(0f, 1f)
        } else {
            0f
        }
        val antiFlashWeight = if (totalContribution > 0f && clampedAntiFlash > 0) {
            (antiFlashAlphaContribution / totalContribution).coerceIn(0f, 1f)
        } else {
            0f
        }

        val (targetRed, targetGreen, targetBlue) = when (spectrumMode) {
            ColorSpectrumMode.NEUTRAL_DIM -> Triple(0f, 0f, 0f)
            ColorSpectrumMode.WARM_AMBER -> Triple(
                255f,
                190f - (50f * warmthFraction),
                80f - (60f * warmthFraction),
            )
            ColorSpectrumMode.CANDLELIGHT -> Triple(
                255f,
                160f - (45f * warmthFraction),
                40f - (35f * warmthFraction),
            )
            ColorSpectrumMode.DEEP_SLEEP_RED -> Triple(
                255f,
                95f - (55f * warmthFraction),
                0f,
            )
        }

        // Anti-flash veil lifts pure black slightly into warm charcoal to soften sudden cut-to-white flashes.
        // Scaled down (0f on OLED/IPS/Projector) to preserve true black or avoid washing out dark scenes.
        val veilLift = 18f * antiFlashWeight * clampedLiftScale
        val veilBlueLift = if (spectrumMode == ColorSpectrumMode.DEEP_SLEEP_RED) {
            0f
        } else {
            10f * antiFlashWeight * clampedLiftScale
        }

        val red = (targetRed * amberWeight + veilLift).roundToInt().coerceIn(0, 255)
        val green = (targetGreen * amberWeight + veilLift * 0.75f).roundToInt().coerceIn(0, 255)
        val blue = (targetBlue * amberWeight + veilBlueLift).roundToInt().coerceIn(0, 255)
        val alphaByte = (combinedAlpha * 255f).roundToInt().coerceIn(0, 204)

        val argb = (alphaByte shl 24) or (red shl 16) or (green shl 8) or blue
        val opaqueRgb = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

        return OverlayVisualSpec(
            argb = argb,
            opaqueRgb = opaqueRgb,
            windowAlpha = alphaByte / 255f,
            alphaByte = alphaByte,
            red = red,
            green = green,
            blue = blue,
        )
    }
}
