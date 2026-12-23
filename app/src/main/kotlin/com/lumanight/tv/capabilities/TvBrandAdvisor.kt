package com.lumanight.tv.capabilities

import android.os.Build

/** Where each TV brand hides the "Display over other apps" setting. */
object TvBrandAdvisor {

    fun overlayMenuPath(): String = overlayMenuPath(
        listOf(Build.MANUFACTURER, Build.BRAND, Build.MODEL, Build.DEVICE, Build.PRODUCT).joinToString(" "),
    )

    fun overlayMenuPath(deviceNames: String): String {
        val names = deviceNames.lowercase()
        return when {
            "hisense" in names -> "Settings > Apps > Security & restrictions (or Special app access) > Display over other apps"
            "philips" in names || "tpvision" in names ->
                "Android Settings > Apps > Special app access > Display over other apps"
            else -> "Settings > Apps > Special app access > Display over other apps"
        }
    }
}
