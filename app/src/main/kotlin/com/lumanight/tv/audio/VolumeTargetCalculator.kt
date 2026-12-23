package com.lumanight.tv.audio

import kotlin.math.roundToInt

/**
 * Pure calculator for safely stepping TV media volume down at night and computing
 * progressive sleep whisper drift targets without ever unexpectedly raising volume.
 */
object VolumeTargetCalculator {
    fun computeNightVolumeStepDown(
        currentVolume: Int,
        minVolume: Int,
        maxVolume: Int,
        targetPercent: Int,
        isVolumeFixed: Boolean,
    ): Int? {
        if (isVolumeFixed || maxVolume <= minVolume) {
            return null
        }
        val clampedPercent = targetPercent.coerceIn(0, 100)
        val range = maxVolume - minVolume
        val targetIndex = (minVolume + (range * (clampedPercent / 100.0)).roundToInt())
            .coerceIn(minVolume, maxVolume)

        return if (currentVolume > targetIndex) targetIndex else null
    }

    fun computeDriftVolumePercent(
        startCapPercent: Int,
        whisperFloorPercent: Int,
        driftProgress: Float,
    ): Int {
        val start = startCapPercent.coerceIn(1, 100)
        val floor = whisperFloorPercent.coerceIn(1, start)
        val progress = driftProgress.coerceIn(0f, 1f)
        return (start + (floor - start) * progress).roundToInt().coerceIn(floor, start)
    }
}
