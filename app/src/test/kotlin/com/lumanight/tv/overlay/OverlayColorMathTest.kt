package com.lumanight.tv.overlay

import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.AutoLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayColorMathTest {

    /** What a gray of this brightness looks like through the filter: red, green, blue. */
    private fun seen(screen: Int, dim: Int, warmth: Int): List<Float> {
        val spec = OverlayColorMath.computeOverlaySpec(dim, warmth)
        return listOf(spec.red, spec.green, spec.blue).map { screen * (1 - spec.windowAlpha) + it * spec.windowAlpha }
    }

    @Test
    fun nothingChosen_isInvisible() {
        assertEquals(0, OverlayColorMath.computeOverlaySpec(0, 0).argb)
    }

    @Test
    fun dimWithoutWarmth_isPlainBlack() {
        val spec = OverlayColorMath.computeOverlaySpec(50, 0)
        assertEquals(0, spec.red + spec.green + spec.blue)
        assertTrue(spec.alphaByte in 127..128)
    }

    @Test
    fun warmth_looksTheSameAtEveryBrightness() {
        fun blueToRed(dim: Int) = seen(255, dim, 40).let { it[2] / it[0] }
        for (dim in 0..60 step 10) assertEquals(blueToRed(0), blueToRed(dim), 0.015f)
    }

    @Test
    fun everyCombination_isWarmWhiteAndNeverRedOrTooDense() {
        for (dim in 0..AppSettings.MAX_DIM_PERCENT step 5) for (warmth in 5..100 step 5) {
            val (red, green, blue) = seen(255, dim, warmth)
            assertTrue("$dim/$warmth: $red $green $blue", red >= green && green >= blue)
            assertTrue("$dim/$warmth is too red", green > red * 0.8f)
            assertTrue(OverlayColorMath.computeOverlaySpec(dim, warmth).windowAlpha <= OverlayColorMath.MAX_OVERLAY_ALPHA)
        }
    }

    @Test
    fun moreDim_isAlwaysDarker_andMoreWarmthIsNeverBrighterOnWhite() {
        for (warmth in 0..100 step 20) {
            val brightness = (0..70 step 5).map { seen(255, it, warmth).sum() }
            assertEquals(brightness.sortedDescending(), brightness)
        }
        for (dim in 0..60 step 20) {
            val blue = (0..100 step 5).map { seen(255, dim, it)[2] }
            assertEquals(blue.sortedDescending(), blue)
        }
    }

    @Test
    fun autoLevels_keepBlackNearlyBlack() {
        for (level in AutoLevel.entries) {
            val black = seen(0, level.dimPercent, level.warmthPercent)
            assertTrue("$level lifts black to $black", black[0] <= 21 && black[1] <= 11 && black[2] == 0f)
            val white = seen(255, level.dimPercent, level.warmthPercent)
            assertTrue("$level white $white", white[2] > white[0] * 0.85f)
        }
    }
}
