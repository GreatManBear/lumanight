package com.lumanight.tv.capabilities

import com.lumanight.tv.model.DisplayPanelProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayPanelDetectorTest {

    @Test
    fun sonyBraviaOled_detectsOledWithHighConfidence() {
        val guidance = TvBrandAdvisor.detect("Sony", "Sony", "BRAVIA 4K UR3", "XR-65A80L", "bravia", 34)
        val result = DisplayPanelDetector.classify(
            manufacturer = "Sony",
            brand = "Sony",
            model = "XR-65A80L",
            device = "bravia",
            product = "xr65a80l",
            displayName = "BRAVIA OLED",
            edidProductName = "SONY TV XR",
            edidManufacturerPnpId = "SNY",
            edidSinkSummary = "Built-in Panel",
            brandGuidance = guidance,
            hasHdr = true,
            desiredMinLuminance = 0.0001f,
            desiredMaxLuminance = 850f,
            isWideColorGamut = true,
            maxRefreshRateHz = 120,
        )
        assertEquals(DisplayPanelProfile.OLED, result.detectedProfile)
        assertEquals(PanelDetectionConfidence.HIGH, result.confidence)
    }

    @Test
    fun selfEmissiveZeroMinLuminanceAnd120HzOnOledBrand_detectsOledHeuristic() {
        val guidance = TvBrandAdvisor.detect("TPVision", "Philips", "55POS9002", "ph_tv", "philips", 33)
        val result = DisplayPanelDetector.classify(
            manufacturer = "TPVision",
            brand = "Philips",
            model = "2024 TV",
            device = "ph_tv",
            product = "philips",
            displayName = "Built-in Screen",
            edidProductName = null,
            edidManufacturerPnpId = "PHL",
            edidSinkSummary = "Built-in Panel",
            brandGuidance = guidance,
            hasHdr = true,
            desiredMinLuminance = 0.0f,
            desiredMaxLuminance = 800f,
            isWideColorGamut = true,
            maxRefreshRateHz = 120,
        )
        assertEquals(DisplayPanelProfile.OLED, result.detectedProfile)
        assertEquals(PanelDetectionConfidence.MEDIUM, result.confidence)
    }

    @Test
    fun hisenseAndTclMiniLedModels_detectVaMiniLedWithHighConfidence() {
        val hisenseGuidance = TvBrandAdvisor.detect("Hisense", "Hisense", "65U8K", "hisense", "u8k", 33)
        val hisense = DisplayPanelDetector.classify(
            manufacturer = "Hisense",
            brand = "Hisense",
            model = "65U8K",
            device = "hisense",
            product = "u8k",
            displayName = "Built-in Screen",
            edidProductName = null,
            edidManufacturerPnpId = "HEC",
            edidSinkSummary = "Built-in Panel",
            brandGuidance = hisenseGuidance,
            hasHdr = true,
            desiredMinLuminance = 0.02f,
            desiredMaxLuminance = 1500f,
            isWideColorGamut = true,
            maxRefreshRateHz = 144,
        )
        assertEquals(DisplayPanelProfile.VA_MINI_LED, hisense.detectedProfile)
        assertEquals(PanelDetectionConfidence.HIGH, hisense.confidence)

        val tclGuidance = TvBrandAdvisor.detect("TCL", "TCL", "65QM850G", "tcl", "qm8", 33)
        val tcl = DisplayPanelDetector.classify(
            manufacturer = "TCL",
            brand = "TCL",
            model = "65QM850G",
            device = "tcl",
            product = "qm8",
            displayName = "Built-in Screen",
            edidProductName = null,
            edidManufacturerPnpId = "TCL",
            edidSinkSummary = "Built-in Panel",
            brandGuidance = tclGuidance,
            hasHdr = true,
            desiredMinLuminance = 0.02f,
            desiredMaxLuminance = 1800f,
            isWideColorGamut = true,
            maxRefreshRateHz = 120,
        )
        assertEquals(DisplayPanelProfile.VA_MINI_LED, tcl.detectedProfile)
        assertEquals(PanelDetectionConfidence.HIGH, tcl.confidence)
    }

    @Test
    fun xgimiAndHisenseLaserTv_detectProjectorWithHighConfidence() {
        val hisenseGuidance = TvBrandAdvisor.detect("Hisense", "Hisense", "PX2-PRO", "hisense", "px2", 33)
        val laserTv = DisplayPanelDetector.classify(
            manufacturer = "Hisense",
            brand = "Hisense",
            model = "PX2-PRO",
            device = "hisense",
            product = "px2",
            displayName = "Laser Cinema",
            edidProductName = null,
            edidManufacturerPnpId = null,
            edidSinkSummary = "Built-in Panel",
            brandGuidance = hisenseGuidance,
            hasHdr = true,
            desiredMinLuminance = 0.1f,
            desiredMaxLuminance = 400f,
            isWideColorGamut = true,
            maxRefreshRateHz = 60,
        )
        assertEquals(DisplayPanelProfile.PROJECTOR, laserTv.detectedProfile)
        assertEquals(PanelDetectionConfidence.HIGH, laserTv.confidence)

        val xgimiGuidance = TvBrandAdvisor.detect("XGIMI", "XGIMI", "HORIZON Ultra", "xgimi", "horizon", 33)
        val xgimi = DisplayPanelDetector.classify(
            manufacturer = "XGIMI",
            brand = "XGIMI",
            model = "HORIZON Ultra",
            device = "xgimi",
            product = "horizon",
            displayName = "Projector",
            edidProductName = null,
            edidManufacturerPnpId = null,
            edidSinkSummary = "Built-in Panel",
            brandGuidance = xgimiGuidance,
            hasHdr = true,
            desiredMinLuminance = null,
            desiredMaxLuminance = null,
            isWideColorGamut = true,
            maxRefreshRateHz = 60,
        )
        assertEquals(DisplayPanelProfile.PROJECTOR, xgimi.detectedProfile)
        assertEquals(PanelDetectionConfidence.HIGH, xgimi.confidence)
    }

    @Test
    fun sonyX80kAndLgQned_detectIpsAdsHeuristic() {
        val guidance = TvBrandAdvisor.detect("Sony", "Sony", "KD-55X80K", "bravia", "x80k", 33)
        val sonyIps = DisplayPanelDetector.classify(
            manufacturer = "Sony",
            brand = "Sony",
            model = "KD-55X80K",
            device = "bravia",
            product = "x80k",
            displayName = "Built-in Screen",
            edidProductName = null,
            edidManufacturerPnpId = "SNY",
            edidSinkSummary = "Built-in Panel",
            brandGuidance = guidance,
            hasHdr = true,
            desiredMinLuminance = 0.12f,
            desiredMaxLuminance = 380f,
            isWideColorGamut = false,
            maxRefreshRateHz = 60,
        )
        assertEquals(DisplayPanelProfile.IPS_ADS, sonyIps.detectedProfile)
        assertEquals(PanelDetectionConfidence.MEDIUM, sonyIps.confidence)

        val streamerGuidance = TvBrandAdvisor.detect("Nvidia", "Nvidia", "SHIELD Android TV", "mdarcy", "mdarcy", 33)
        val lgQned = DisplayPanelDetector.classify(
            manufacturer = "Nvidia",
            brand = "Nvidia",
            model = "SHIELD Android TV",
            device = "mdarcy",
            product = "mdarcy",
            displayName = "LG QNED80",
            edidProductName = "LG QNED80URA",
            edidManufacturerPnpId = "GSM",
            edidSinkSummary = "Direct HDMI Sink (LG QNED80URA)",
            brandGuidance = streamerGuidance,
            hasHdr = true,
            desiredMinLuminance = 0.08f,
            desiredMaxLuminance = 450f,
            isWideColorGamut = true,
            maxRefreshRateHz = 120,
        )
        assertEquals(DisplayPanelProfile.IPS_ADS, lgQned.detectedProfile)
        assertEquals(PanelDetectionConfidence.MEDIUM, lgQned.confidence)
    }

    @Test
    fun externalStreamerWithGenericEdid_returnsLowConfidenceWithHonestTnIpsVaExplanation() {
        val guidance = TvBrandAdvisor.detect("Google", "Google", "Google TV Streamer", "kirkwood", "kirkwood", 34)
        val result = DisplayPanelDetector.classify(
            manufacturer = "Google",
            brand = "Google",
            model = "Google TV Streamer",
            device = "kirkwood",
            product = "kirkwood",
            displayName = "HDMI Display",
            edidProductName = "HDMI-TV",
            edidManufacturerPnpId = "ACR",
            edidSinkSummary = "Direct HDMI Sink (HDMI-TV • ACR)",
            brandGuidance = guidance,
            hasHdr = true,
            desiredMinLuminance = 0.05f,
            desiredMaxLuminance = 400f,
            isWideColorGamut = false,
            maxRefreshRateHz = 60,
        )
        assertEquals(DisplayPanelProfile.BALANCED_LCD, result.detectedProfile)
        assertEquals(PanelDetectionConfidence.LOW, result.confidence)
        assertTrue(result.reason.contains("TN vs IPS vs VA"))
    }
}
