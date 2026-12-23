package com.lumanight.tv.capabilities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvBrandAdvisorTest {

    @Test
    fun detectsPopularSmartTvAndStreamerBrands() {
        val hisense = TvBrandAdvisor.detect("Hisense", "Hisense", "4K Smart TV", "hisense_tv", "gtv", 32)
        assertEquals(TvBrandFamily.HISENSE, hisense.family)
        assertFalse(hisense.isExternalHdmiStreamer)

        val tcl = TvBrandAdvisor.detect("TCL", "TCL", "55Q750G", "tclient", "tcl_gtv", 33)
        assertEquals(TvBrandFamily.TCL, tcl.family)

        val sony = TvBrandAdvisor.detect("Sony", "Sony", "BRAVIA 4K", "bravia_atv", "sony_tv", 33)
        assertEquals(TvBrandFamily.SONY_BRAVIA, sony.family)
        assertTrue(sony.likelyOledCapableBrand)

        val shield = TvBrandAdvisor.detect("NVIDIA", "NVIDIA", "SHIELD Android TV", "mdarcy", "mdarcy", 30)
        assertEquals(TvBrandFamily.NVIDIA_SHIELD, shield.family)
        assertTrue(shield.isExternalHdmiStreamer)

        val chromecast = TvBrandAdvisor.detect("Google", "google", "Chromecast", "sabrina", "sabrina", 34)
        assertEquals(TvBrandFamily.GOOGLE_CHROMECAST_STREAMER, chromecast.family)
        assertTrue(chromecast.isExternalHdmiStreamer)
        assertTrue(chromecast.sleepOptimizationTips.any { it.contains("Android 14+") })

        val onn = TvBrandAdvisor.detect("onn.", "onn", "onn. 4K Pro", "sti6140", "onn_gtv", 33)
        assertEquals(TvBrandFamily.WALMART_ONN, onn.family)
        assertTrue(onn.isExternalHdmiStreamer)

        val philips = TvBrandAdvisor.detect("TP Vision", "Philips", "OLED807", "philips_tv", "philips", 31)
        assertEquals(TvBrandFamily.PHILIPS, philips.family)
        assertTrue(philips.likelyOledCapableBrand)

        val xiaomi = TvBrandAdvisor.detect("Xiaomi", "Xiaomi", "MiBox S", "mibox", "once", 30)
        assertEquals(TvBrandFamily.XIAOMI, xiaomi.family)
        assertTrue(xiaomi.isExternalHdmiStreamer)

        val generic = TvBrandAdvisor.detect("Acme", "Acme", "TV", "acme_tv", "gtv", 31)
        assertEquals(TvBrandFamily.GENERIC_ANDROID_TV, generic.family)
    }
}
