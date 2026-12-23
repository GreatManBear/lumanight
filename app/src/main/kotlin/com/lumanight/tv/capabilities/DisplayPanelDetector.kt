package com.lumanight.tv.capabilities

import android.hardware.display.DeviceProductInfo
import android.os.Build
import android.view.Display
import com.lumanight.tv.model.DisplayPanelProfile
import kotlin.math.roundToInt

enum class PanelDetectionConfidence(val badge: String) {
    HIGH("High Confidence"),
    MEDIUM("Heuristic Estimate"),
    LOW("Select Panel Manually"),
}

data class PanelDetectionResult(
    val detectedProfile: DisplayPanelProfile,
    val confidence: PanelDetectionConfidence,
    val reason: String,
    val edidSinkSummary: String,
)

/**
 * Infers display panel technology (OLED, VA/Mini-LED, IPS/ADS, TN, Projector) from
 * TV model strings, HDMI EDID DeviceProductInfo (API 31+), HDR luminance caps, and refresh rates.
 * Because Android TV APIs do not expose raw LCD crystal alignment directly, manual panel selection
 * remains first-class for TN / IPS / VA monitors and HDMI boxes.
 */
object DisplayPanelDetector {

    private val emulatorSignature = listOf("sdk_google", "sdk_gphone", "emu64", "ranchu", "goldfish")
    private val projectorKeywords = listOf(
        "xgimi", "nebula", "anker", "epson", "benq", "awol",
        "formovie", "jmgo", "dangbei", "vava", "valerion", "projector", "laser tv",
    )
    private val projectorModelRegex = Regex("""\b(px[1-9][a-z0-9-]*|pl[1-9][a-z0-9-]*|l5[a-z0-9-]*|l9[a-z0-9-]*|c1|c2)\b""")
    private val oledRegex = Regex("""\b(oled[0-9a-z-]*|qd-?oled|xr-?[0-9]{2}a[0-9]{2}[a-z]*|a80[a-z]*|a90[a-z]*|a95[a-z]*|a8h|a9g|a9s|xr80|bravia 8|a85[a-z0-9]*|a9[gh]|z85[a-z]*|z90[a-z]*|z95[a-z]*|mz2000|lz2000)\b""")
    private val vaMiniLedRegex = Regex("""\b(u[6789][a-z0-9-]*|ux[a-z0-9-]*|uled|qm[678][a-z0-9-]*|q[6789]0?[a-z0-9-]*|c[78][0-9]{1,2}[a-z]*|x9[035][a-z]*|xr70|xr90|bravia [79]|qn[89][0-9][a-z]*)\b""")
    private val ipsRegex = Regex("""\b(nanocell[a-z0-9-]*|qned[a-z0-9-]*|x75[a-z0-9]*|x80[a-z0-9]*|x81[a-z0-9]*)\b""")
    private val tnMonitorRegex = Regex("""\b(tn|twisted nematic|zowie|xl2[0-9]{3}[a-z]*|vg2[45][0-9][a-z]*)\b""")
    private val oledPnpIds = setOf("GSM", "LGD", "SNY", "PHL", "SAM")

    fun defaultResult(): PanelDetectionResult = PanelDetectionResult(
        detectedProfile = DisplayPanelProfile.BALANCED_LCD,
        confidence = PanelDetectionConfidence.LOW,
        reason = "Android TV does not expose raw LCD crystal alignment (IPS vs VA vs TN) — choose your panel for tailored night optics.",
        edidSinkSummary = "Built-in / Standard Display",
    )

    fun detectFromDisplay(display: Display?, brandGuidance: TvBrandGuidance): PanelDetectionResult {
        @Suppress("DEPRECATION")
        val hdrCaps = display?.hdrCapabilities
        @Suppress("DEPRECATION")
        val hasHdr = (hdrCaps?.supportedHdrTypes?.isNotEmpty() == true)
        val desiredMinLux = hdrCaps?.desiredMinLuminance
        val desiredMaxLux = hdrCaps?.desiredMaxLuminance

        val maxHz = display?.supportedModes
            ?.maxOfOrNull { it.refreshRate.roundToInt() }
            ?: display?.mode?.refreshRate?.roundToInt()
            ?: 60

        val isWideGamut = display?.isWideColorGamut == true
        val displayName = display?.name.orEmpty()

        var edidName: String? = null
        var edidPnpId: String? = null
        var sinkLabel = "Built-in / Standard Display"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && display != null) {
            runCatching {
                display.deviceProductInfo?.let { info ->
                    edidName = info.name
                    edidPnpId = info.manufacturerPnpId
                    sinkLabel = formatSinkSummary(info)
                }
            }
        } else if (brandGuidance.isExternalHdmiStreamer) {
            sinkLabel = "HDMI Output (EDID Details Require Android 12+)"
        }

        return classify(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            device = Build.DEVICE,
            product = Build.PRODUCT,
            displayName = displayName,
            edidProductName = edidName,
            edidManufacturerPnpId = edidPnpId,
            edidSinkSummary = sinkLabel,
            brandGuidance = brandGuidance,
            hasHdr = hasHdr,
            desiredMinLuminance = desiredMinLux,
            desiredMaxLuminance = desiredMaxLux,
            isWideColorGamut = isWideGamut,
            maxRefreshRateHz = maxHz,
        )
    }

    fun classify(
        manufacturer: String,
        brand: String,
        model: String,
        device: String,
        product: String,
        displayName: String,
        edidProductName: String?,
        edidManufacturerPnpId: String?,
        edidSinkSummary: String,
        brandGuidance: TvBrandGuidance,
        hasHdr: Boolean,
        desiredMinLuminance: Float?,
        desiredMaxLuminance: Float?,
        isWideColorGamut: Boolean,
        maxRefreshRateHz: Int,
    ): PanelDetectionResult {
        val combinedSignature = listOfNotNull(
            manufacturer,
            brand,
            model,
            device,
            product,
            displayName,
            edidProductName,
        ).joinToString(" ").lowercase()

        val pnp = edidManufacturerPnpId?.uppercase().orEmpty()

        if (emulatorSignature.any { combinedSignature.contains(it) }) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.BALANCED_LCD,
                confidence = PanelDetectionConfidence.LOW,
                reason = "Android TV emulator virtual display — pick any panel profile below to preview its optical tuning.",
                edidSinkSummary = edidSinkSummary,
            )
        }

        if (projectorKeywords.any { combinedSignature.contains(it) } ||
            projectorModelRegex.containsMatchIn(combinedSignature)
        ) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.PROJECTOR,
                confidence = PanelDetectionConfidence.HIGH,
                reason = "Detected projector / Laser TV hardware signature ($model${edidProductName?.let { " / EDID: $it" } ?: ""}).",
                edidSinkSummary = edidSinkSummary,
            )
        }

        if (combinedSignature.contains("oled") ||
            combinedSignature.contains("qd-oled") ||
            oledRegex.containsMatchIn(combinedSignature)
        ) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.OLED,
                confidence = PanelDetectionConfidence.HIGH,
                reason = "Matched OLED / QD-OLED panel identifier in device or EDID metadata.",
                edidSinkSummary = edidSinkSummary,
            )
        }

        if (desiredMinLuminance != null &&
            desiredMinLuminance in 0f..0.0005f &&
            hasHdr &&
            isWideColorGamut &&
            maxRefreshRateHz >= 120 &&
            (brandGuidance.likelyOledCapableBrand || pnp in oledPnpIds)
        ) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.OLED,
                confidence = PanelDetectionConfidence.MEDIUM,
                reason = "True-zero HDR black floor (${"%.4f".format(desiredMinLuminance)} nits) + ${maxRefreshRateHz}Hz wide gamut suggests an OLED display.",
                edidSinkSummary = edidSinkSummary,
            )
        }

        if (vaMiniLedRegex.containsMatchIn(combinedSignature)) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.VA_MINI_LED,
                confidence = PanelDetectionConfidence.HIGH,
                reason = "Matched VA / QLED / Mini-LED series SKU for anti-bloom & PWM-safe night tuning.",
                edidSinkSummary = edidSinkSummary,
            )
        }

        if (!brandGuidance.isExternalHdmiStreamer &&
            ((desiredMaxLuminance != null && desiredMaxLuminance >= 650f) ||
                (brandGuidance.family in setOf(TvBrandFamily.HISENSE, TvBrandFamily.TCL) && hasHdr && isWideColorGamut))
        ) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.VA_MINI_LED,
                confidence = PanelDetectionConfidence.MEDIUM,
                reason = "High-contrast ${brandGuidance.displayName} HDR/WCG hardware typically uses a VA or Mini-LED panel (override if your screen size uses IPS/ADS).",
                edidSinkSummary = edidSinkSummary,
            )
        }

        if (ipsRegex.containsMatchIn(combinedSignature)) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.IPS_ADS,
                confidence = PanelDetectionConfidence.MEDIUM,
                reason = "Matched IPS / ADS panel family — enabling corner glow masking and grey black-floor reduction.",
                edidSinkSummary = edidSinkSummary,
            )
        }

        if (tnMonitorRegex.containsMatchIn(combinedSignature)) {
            return PanelDetectionResult(
                detectedProfile = DisplayPanelProfile.TN_LCD,
                confidence = PanelDetectionConfidence.MEDIUM,
                reason = "Matched TN monitor EDID signature — enabling Bed-Angle Vertical Gamma Stabilizer & dithering.",
                edidSinkSummary = edidSinkSummary,
            )
        }

        return PanelDetectionResult(
            detectedProfile = DisplayPanelProfile.BALANCED_LCD,
            confidence = PanelDetectionConfidence.LOW,
            reason = if (brandGuidance.isExternalHdmiStreamer) {
                "HDMI streamer EDID (${edidProductName ?: "standard"}) does not report LCD crystal type (TN vs IPS vs VA) — select your TV/monitor panel manually for tailored optics."
            } else {
                "Android TV APIs do not expose raw LCD crystal alignment (TN vs IPS vs VA) — select your panel manually if you know it."
            },
            edidSinkSummary = edidSinkSummary,
        )
    }

    private fun formatSinkSummary(info: DeviceProductInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return "Standard Display"
        val sinkType = when (info.connectionToSinkType) {
            DeviceProductInfo.CONNECTION_TO_SINK_BUILT_IN -> "Built-in Panel"
            DeviceProductInfo.CONNECTION_TO_SINK_DIRECT -> "Direct HDMI Sink"
            DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE -> "HDMI via AVR/Switch"
            else -> "Standard Display"
        }
        val edidPart = listOfNotNull(
            info.name?.takeIf { it.isNotBlank() },
            info.manufacturerPnpId.takeIf { it.isNotBlank() },
        ).joinToString(" • ")
        return if (edidPart.isNotBlank()) "$sinkType ($edidPart)" else sinkType
    }
}
