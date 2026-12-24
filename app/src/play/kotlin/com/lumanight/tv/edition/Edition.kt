package com.lumanight.tv.edition

import android.content.Context
import androidx.compose.runtime.Composable

/** The Google Play edition: nothing beyond what Android offers every app. */
object Edition {
    const val HAS_DEVICE_PAGE = false

    @Suppress("UNUSED_PARAMETER")
    fun deepControls(context: Context): DeepControls? = null

    @Composable
    fun TvDevicePage() = Unit

    @Composable
    fun PhoneDeviceCard() = Unit
}
