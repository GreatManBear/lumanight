package com.lumanight.tv.capabilities

import android.os.Build

enum class TvBrandFamily(val label: String) {
    HISENSE("Hisense Smart TV"),
    TCL("TCL Smart TV"),
    SONY_BRAVIA("Sony Bravia TV"),
    NVIDIA_SHIELD("Nvidia Shield TV"),
    GOOGLE_CHROMECAST_STREAMER("Chromecast / Google TV Streamer"),
    WALMART_ONN("Walmart onn. Google TV"),
    PHILIPS("Philips Android / Google TV"),
    XIAOMI("Xiaomi Mi TV / Mi Box"),
    GENERIC_ANDROID_TV("Android TV / Google TV"),
}

data class TvBrandGuidance(
    val family: TvBrandFamily,
    val displayName: String,
    val isExternalHdmiStreamer: Boolean,
    val likelyOledCapableBrand: Boolean,
    val overlayMenuPath: String,
    val sleepOptimizationTips: List<String>,
)

/**
 * Pure brand & quirk advisor covering popular Android TV / Google TV smart TVs and streaming boxes.
 */
object TvBrandAdvisor {

    fun detectCurrentDevice(): TvBrandGuidance = detect(
        manufacturer = Build.MANUFACTURER,
        brand = Build.BRAND,
        model = Build.MODEL,
        device = Build.DEVICE,
        product = Build.PRODUCT,
        sdkInt = Build.VERSION.SDK_INT,
    )

    fun detect(
        manufacturer: String,
        brand: String,
        model: String,
        device: String,
        product: String,
        sdkInt: Int,
    ): TvBrandGuidance {
        val signature = listOf(manufacturer, brand, model, device, product)
            .joinToString(" ")
            .lowercase()

        val family = when {
            containsAny(signature, "sdk_google", "sdk_gphone", "emu64", "ranchu", "goldfish") ->
                TvBrandFamily.GENERIC_ANDROID_TV
            containsAny(signature, "hisense") -> TvBrandFamily.HISENSE
            containsAny(signature, "tcl", "beyondtv", "tclient") -> TvBrandFamily.TCL
            containsAny(signature, "sony", "bravia") -> TvBrandFamily.SONY_BRAVIA
            containsAny(signature, "nvidia", "shield", "mdarcy", "darcy", "foster") -> TvBrandFamily.NVIDIA_SHIELD
            containsAny(signature, "onn", "walmart", "sti6140", "aml_s905") -> TvBrandFamily.WALMART_ONN
            containsAny(signature, "philips", "tpvision") -> TvBrandFamily.PHILIPS
            containsAny(signature, "xiaomi", "mitv", "mibox") -> TvBrandFamily.XIAOMI
            containsAny(signature, "google", "sabrina", "boreal", "kirkwood", "streamer") ->
                TvBrandFamily.GOOGLE_CHROMECAST_STREAMER
            else -> TvBrandFamily.GENERIC_ANDROID_TV
        }

        val isExternalStreamer = family in setOf(
            TvBrandFamily.NVIDIA_SHIELD,
            TvBrandFamily.GOOGLE_CHROMECAST_STREAMER,
            TvBrandFamily.WALMART_ONN,
        ) || (family == TvBrandFamily.XIAOMI && containsAny(signature, "mibox", "box", "stick"))

        val likelyOled = family in setOf(
            TvBrandFamily.SONY_BRAVIA,
            TvBrandFamily.PHILIPS,
        )

        val overlayPath = when (family) {
            TvBrandFamily.HISENSE ->
                "Settings -> Apps -> Security & restrictions (or Special app access) -> Display over other apps"
            TvBrandFamily.TCL ->
                "Settings -> Apps -> Special app access -> Display over other apps (enable Unrestricted battery if dimmed out)"
            TvBrandFamily.SONY_BRAVIA ->
                "Settings -> Apps -> Special app access -> Display over other apps -> LumaNight TV"
            TvBrandFamily.NVIDIA_SHIELD ->
                "Settings -> Apps -> Special app access -> Display over other apps (or grant via ADB if hidden)"
            TvBrandFamily.GOOGLE_CHROMECAST_STREAMER, TvBrandFamily.WALMART_ONN ->
                "Settings -> Apps -> Special app access -> Display over other apps"
            TvBrandFamily.PHILIPS ->
                "Android Settings -> Apps -> Special app access -> Display over other apps"
            TvBrandFamily.XIAOMI ->
                "Settings -> Apps -> Special app access -> Display over other apps (also disable Battery Saver)"
            TvBrandFamily.GENERIC_ANDROID_TV ->
                "Settings -> Apps -> Special app access -> Display over other apps"
        }

        val tips = buildList {
            when (family) {
                TvBrandFamily.HISENSE -> {
                    add("Disable 'Auto Light Sensor' & 'Energy Saving' in Hisense Picture settings so hardware dimming doesn't fight LumaNight.")
                    add("PWM flicker tip: keep Hisense Backlight higher (60–100%) and let LumaNight dim smoothly with zero flicker.")
                }
                TvBrandFamily.TCL -> {
                    add("Turn off 'Adaptive Brightness / Dynamic Contrast' in TCL Picture settings for steady dark-room brightness.")
                    add("Budget MediaTek TCL models: set LumaNight Battery usage to Unrestricted in App Info so streaming apps don't close the overlay.")
                }
                TvBrandFamily.SONY_BRAVIA -> {
                    add("Sony OLED / Mini-LED tip: enable Edge Vignette (15–30%) or the black screen to protect pixels overnight.")
                    add("Turn off Sony 'Light Sensor' in Picture Settings for predictable evening fades.")
                }
                TvBrandFamily.NVIDIA_SHIELD -> {
                    add("Nvidia Shield outputs directly via HDMI: LumaNight dims and warms the entire signal sent to ANY connected TV.")
                    add("If Shield outputs fixed-volume Dolby/DTS passthrough to an AVR/soundbar, use Black Screen + AVR Night Mode.")
                }
                TvBrandFamily.GOOGLE_CHROMECAST_STREAMER -> {
                    add("Streaming dongle/box: LumaNight dims and filters the entire HDMI picture output to any TV.")
                    add("Set Display -> Match Content Dynamic Range = Match Content so SDR UI stays dim when HDR isn't active.")
                }
                TvBrandFamily.WALMART_ONN -> {
                    add("Set LumaNight Battery usage to Unrestricted in App Info so Android doesn't reclaim the overlay on low-RAM models.")
                    add("External Google TV box: dims every streaming app rendered through HDMI.")
                }
                TvBrandFamily.PHILIPS -> {
                    add("Philips OLED & Ambilight tip: use the black screen or OLED Edge Vignette at night, and switch Ambilight to 'Follow Audio' or 'Off'.")
                }
                TvBrandFamily.XIAOMI -> {
                    add("MIUI / Google TV battery savers can sleep background overlays — set LumaNight Battery to Unrestricted in App Info.")
                }
                TvBrandFamily.GENERIC_ANDROID_TV -> {
                    add("Turn off built-in 'Ambient Light Sensor' and 'Eco Mode' in TV Picture Settings for consistent night dimming.")
                }
            }

            if (sdkInt >= 34) {
                add("Android 14+ Google TV note: some devices reset 'Display over other apps' after a full power reboot; LumaNight will notify you if re-approval is needed.")
            }

            add("Enable 'LumaNight Dark Clock' under TV Settings -> System -> Ambient Mode / Screensaver to replace bright stock screensavers.")
        }

        return TvBrandGuidance(
            family = family,
            displayName = family.label,
            isExternalHdmiStreamer = isExternalStreamer,
            likelyOledCapableBrand = likelyOled,
            overlayMenuPath = overlayPath,
            sleepOptimizationTips = tips,
        )
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}
