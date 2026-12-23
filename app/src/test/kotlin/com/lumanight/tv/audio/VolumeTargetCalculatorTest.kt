package com.lumanight.tv.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VolumeTargetCalculatorTest {

    @Test
    fun louderCurrentVolume_stepsDownToTargetIndex() {
        val result = VolumeTargetCalculator.computeNightVolumeStepDown(
            currentVolume = 40,
            minVolume = 0,
            maxVolume = 100,
            targetPercent = 15,
            isVolumeFixed = false,
        )
        assertEquals(15, result)
    }

    @Test
    fun quieterOrMutedVolume_isNeverRaised() {
        val quietResult = VolumeTargetCalculator.computeNightVolumeStepDown(
            currentVolume = 8,
            minVolume = 0,
            maxVolume = 100,
            targetPercent = 15,
            isVolumeFixed = false,
        )
        assertNull(quietResult)

        val mutedResult = VolumeTargetCalculator.computeNightVolumeStepDown(
            currentVolume = 0,
            minVolume = 0,
            maxVolume = 100,
            targetPercent = 15,
            isVolumeFixed = false,
        )
        assertNull(mutedResult)
    }

    @Test
    fun fixedVolumeDevice_returnsNull() {
        val result = VolumeTargetCalculator.computeNightVolumeStepDown(
            currentVolume = 80,
            minVolume = 0,
            maxVolume = 100,
            targetPercent = 15,
            isVolumeFixed = true,
        )
        assertNull(result)
    }

    @Test
    fun computeDriftVolumePercent_interpolatesFromStartToWhisperFloor() {
        assertEquals(
            20,
            VolumeTargetCalculator.computeDriftVolumePercent(
                startCapPercent = 20,
                whisperFloorPercent = 8,
                driftProgress = 0f,
            ),
        )
        assertEquals(
            14,
            VolumeTargetCalculator.computeDriftVolumePercent(
                startCapPercent = 20,
                whisperFloorPercent = 8,
                driftProgress = 0.5f,
            ),
        )
        assertEquals(
            8,
            VolumeTargetCalculator.computeDriftVolumePercent(
                startCapPercent = 20,
                whisperFloorPercent = 8,
                driftProgress = 1f,
            ),
        )
    }
}
