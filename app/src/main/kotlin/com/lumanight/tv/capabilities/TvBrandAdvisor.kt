package com.lumanight.tv.capabilities

import android.os.Build

/** What is different on some TV brands. */
object TvBrandAdvisor {

    private val thisDevice = listOf(Build.MANUFACTURER, Build.BRAND, Build.MODEL, Build.DEVICE, Build.PRODUCT).joinToString(" ")

    fun overlayMenuPath(): String = overlayMenuPath(thisDevice)

    /** Hisense stops every installed app from starting by itself after the TV was off, unless it is on a list. */
    fun blocksSelfStart(deviceNames: String = thisDevice): Boolean = "hisense" in deviceNames.lowercase()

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
