package com.lumanight.tv.overlay

import com.lumanight.tv.model.ColorSpectrumMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayColorMathTest {

    @Test
    fun zeroDimAndZeroWarmth_returnsFullyTransparent() {
        val spec = OverlayColorMath.computeOverlaySpec(dimPercent = 0, warmthPercent = 0)
        assertEquals(0, spec.argb)
        assertEquals(0, spec.alphaByte)
        assertEquals(0f, spec.windowAlpha, 0.0001f)
    }

    @Test
    fun pureDimWithZeroWarmth_returnsNeutralBlack() {
        val spec = OverlayColorMath.computeOverlaySpec(dimPercent = 50, warmthPercent = 0)
        assertEquals(0, spec.red)
        assertEquals(0, spec.green)
        assertEquals(0, spec.blue)
        assertTrue(spec.alphaByte in 126..129)
    }

    @Test
    fun neutralDimMode_ignoresWarmthAndStaysPureBlack() {
        val spec = OverlayColorMath.computeOverlaySpec(
            dimPercent = 45,
            warmthPercent = 80,
            spectrumMode = ColorSpectrumMode.NEUTRAL_DIM,
        )
        assertEquals(0, spec.red)
        assertEquals(0, spec.green)
        assertEquals(0, spec.blue)
        assertTrue(spec.alphaByte > 0)
    }

    @Test
    fun deepSleepRedMode_eliminatesBlueChannelCompletely() {
        val spec = OverlayColorMath.computeOverlaySpec(
            dimPercent = 65,
            warmthPercent = 85,
            spectrumMode = ColorSpectrumMode.DEEP_SLEEP_RED,
            antiFlashPercent = 20,
        )
        assertEquals(0, spec.blue)
        assertTrue(spec.red > spec.green)
        assertTrue(spec.alphaByte > 0)
    }

    @Test
    fun warmthOnly_suppressesBlueLightRelatively() {
        val spec = OverlayColorMath.computeOverlaySpec(dimPercent = 0, warmthPercent = 80)
        assertTrue(spec.alphaByte > 0)
        assertTrue("Expected red > green", spec.red > spec.green)
        assertTrue("Expected green > blue", spec.green > spec.blue)
        assertEquals(255, spec.red)
    }

    @Test
    fun antiFlashSoftener_increasesOpacityWithoutExceedingSafeCap() {
        val baseline = OverlayColorMath.computeOverlaySpec(
            dimPercent = 40,
            warmthPercent = 40,
            antiFlashPercent = 0,
        )
        val softened = OverlayColorMath.computeOverlaySpec(
            dimPercent = 40,
            warmthPercent = 40,
            antiFlashPercent = 30,
        )
        assertTrue(softened.alphaByte > baseline.alphaByte)
        assertTrue(softened.windowAlpha <= OverlayColorMath.MAX_OVERLAY_ALPHA + 0.0001f)
    }

    @Test
    fun combinedHdrBoostAntiFlashAndDim_neverExceedsMaximumObscuringOpacity() {
        val spec = OverlayColorMath.computeOverlaySpec(
            dimPercent = 80,
            warmthPercent = 100,
            spectrumMode = ColorSpectrumMode.DEEP_SLEEP_RED,
            antiFlashPercent = 40,
            extraDimBoostPercent = 35,
        )
        assertTrue(
            "windowAlpha ${spec.windowAlpha} must stay <= ${OverlayColorMath.MAX_OVERLAY_ALPHA}",
            spec.windowAlpha <= OverlayColorMath.MAX_OVERLAY_ALPHA + 0.0001f,
        )
        assertTrue("alphaByte ${spec.alphaByte} must stay <= 204", spec.alphaByte <= 204)
    }

    @Test
    fun intensityScaleInterpolatesSmoothly() {
        val zeroScale = OverlayColorMath.computeOverlaySpec(dimPercent = 60, warmthPercent = 60, intensityScale = 0f)
        val halfScale = OverlayColorMath.computeOverlaySpec(dimPercent = 60, warmthPercent = 60, intensityScale = 0.5f)
        val fullScale = OverlayColorMath.computeOverlaySpec(dimPercent = 60, warmthPercent = 60, intensityScale = 1f)

        assertEquals(0, zeroScale.alphaByte)
        assertTrue(halfScale.alphaByte > zeroScale.alphaByte)
        assertTrue(fullScale.alphaByte > halfScale.alphaByte)
    }

    @Test
    fun zeroBlackFloorLiftScale_preservesTrueZeroRgbPixelsForOledAndProjector() {
        val neutralZeroLift = OverlayColorMath.computeOverlaySpec(
            dimPercent = 60,
            warmthPercent = 80,
            spectrumMode = ColorSpectrumMode.NEUTRAL_DIM,
            antiFlashPercent = 30,
            blackFloorLiftScale = 0f,
            warmthTintFloorScale = 0.62f,
        )
        assertEquals(0, neutralZeroLift.red)
        assertEquals(0, neutralZeroLift.green)
        assertEquals(0, neutralZeroLift.blue)

        val standardLift = OverlayColorMath.computeOverlaySpec(
            dimPercent = 60,
            warmthPercent = 60,
            spectrumMode = ColorSpectrumMode.WARM_AMBER,
            antiFlashPercent = 25,
            blackFloorLiftScale = 1f,
            warmthTintFloorScale = 1f,
        )
        val oledLift = OverlayColorMath.computeOverlaySpec(
            dimPercent = 60,
            warmthPercent = 60,
            spectrumMode = ColorSpectrumMode.WARM_AMBER,
            antiFlashPercent = 25,
            blackFloorLiftScale = 0f,
            warmthTintFloorScale = 0.62f,
        )
        assertTrue("Expected reduced tint lift on OLED black floor", oledLift.alphaByte < standardLift.alphaByte)
    }

    @Test
    fun autoLevels_warmWhitesWithoutTurningBlackBrown() {
        for (level in com.lumanight.tv.model.AutoLevel.entries) {
            val spec = OverlayColorMath.computeOverlaySpec(level.dimPercent, level.warmthPercent, ColorSpectrumMode.WARM_AMBER)
            fun shown(screen: Int, tint: Int) = screen * (1 - spec.windowAlpha) + tint * spec.windowAlpha
            assertTrue("$level lifts black to ${shown(0, spec.red)}", shown(0, spec.red) < 36)
            val white = Triple(shown(255, spec.red), shown(255, spec.green), shown(255, spec.blue))
            println("$level white=$white black=${shown(0, spec.red)}")
            assertTrue("$level $white", white.first > white.second && white.second > white.third && white.third > white.first * 0.75f)
        }
    }
}
