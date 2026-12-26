package com.lumanight.tv.capabilities

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class TvBrandAdvisorTest {

    @Test
    fun everyBrandGetsAPathToThePermission() {
        assertTrue(TvBrandAdvisor.overlayMenuPath("Hisense 4K Smart TV hisense_tv").contains("Security & restrictions"))
        assertTrue(TvBrandAdvisor.overlayMenuPath("TPVision OLED807").startsWith("Android Settings"))
        assertTrue(TvBrandAdvisor.overlayMenuPath("Sony BRAVIA 4K").contains("Special app access > Display over other apps"))
    }

    @Test
    fun onlyHisense_blocksSelfStart() {
        assertTrue(TvBrandAdvisor.blocksSelfStart("Hisense SmartTV 4K FFM"))
        assertFalse(TvBrandAdvisor.blocksSelfStart("Sony BRAVIA 4K"))
    }
}
