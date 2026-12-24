package com.lumanight.tv.edition

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable

/** LumaNight Plus, the edition on GitHub. Its extra controls work after one command from a computer. */
object Edition {
    const val HAS_DEVICE_PAGE = true

    @SuppressLint("StaticFieldLeak") // the application context lives as long as the app
    private var controls: DeviceControls? = null

    fun deepControls(context: Context): DeviceControls =
        controls ?: DeviceControls(context.applicationContext).also { controls = it }

    @Composable
    fun TvDevicePage() = DevicePageTv()

    @Composable
    fun PhoneDeviceCard() = DeviceCardPhone()
}
