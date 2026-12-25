package com.lumanight.tv.capabilities

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the light says while Outside mode is on. */
data class OutsideState(
    /** So bright that Android's adaptive brightness goes higher than an app may ask for. */
    val fullSun: Boolean = false,
    val wentInside: Boolean = false,
)

/**
 * Turns light readings into [OutsideState]. Every change has to last a while, so a shadow or a hand over the sensor
 * changes nothing. Indoors only counts after real daylight, so the mode can also be used inside.
 */
class OutsideTracker {
    private var seenDaylight = false
    private var fullSun = false
    private var sunChangedAt: Long? = null
    private var darkSince: Long? = null

    /** A change is on its way that needs another look later, because a steady light sends no new readings. */
    val isWaiting: Boolean get() = sunChangedAt != null || darkSince != null

    fun onLight(lux: Float, nowMillis: Long): OutsideState {
        if (lux >= DAYLIGHT_LUX) seenDaylight = true

        val sunChanges = if (fullSun) lux < SUN_GONE_LUX else lux >= FULL_SUN_LUX
        sunChangedAt = if (sunChanges) sunChangedAt ?: nowMillis else null
        sunChangedAt?.let { since ->
            if (nowMillis - since >= if (fullSun) SUN_GONE_MILLIS else FULL_SUN_MILLIS) {
                fullSun = !fullSun
                sunChangedAt = null
            }
        }

        darkSince = if (seenDaylight && lux < INSIDE_LUX) darkSince ?: nowMillis else null
        return OutsideState(fullSun, wentInside = darkSince?.let { nowMillis - it >= INSIDE_MILLIS } == true)
    }

    /** With the screen off the phone is in a pocket, which says nothing. */
    fun forgetPending() {
        sunChangedAt = null
        darkSince = null
    }

    companion object {
        const val FULL_SUN_LUX = 10_000f
        const val SUN_GONE_LUX = 5_000f
        const val DAYLIGHT_LUX = 2_000f
        const val INSIDE_LUX = 400f
        const val FULL_SUN_MILLIS = 2_000L
        const val SUN_GONE_MILLIS = 5_000L
        const val INSIDE_MILLIS = 30_000L
    }
}

/** Reads the light sensor, only while Outside mode and the screen are on. Nothing is stored. */
class OutsideLight(context: Context) {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
    private val handler = Handler(Looper.getMainLooper())
    private val current = MutableStateFlow(OutsideState())
    val state: StateFlow<OutsideState> = current

    private var tracker = OutsideTracker()
    private var listening = false
    private var lux = 0f
    private val lookAgain = Runnable { read() }

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            lux = event.values.firstOrNull() ?: return
            read()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun follow(outside: Boolean, screenOn: Boolean) {
        val listen = outside && screenOn
        if (listen != listening) {
            if (listen) {
                listening = sensor != null && sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
            } else {
                listening = false
                sensorManager?.unregisterListener(listener)
                handler.removeCallbacks(lookAgain)
                tracker.forgetPending()
            }
        }
        if (!outside) {
            tracker = OutsideTracker()
            current.value = OutsideState()
        }
    }

    private fun read() {
        handler.removeCallbacks(lookAgain)
        if (!listening) return
        current.value = tracker.onLight(lux, SystemClock.elapsedRealtime())
        if (tracker.isWaiting) handler.postDelayed(lookAgain, LOOK_AGAIN_MILLIS)
    }

    private companion object {
        const val LOOK_AGAIN_MILLIS = 1_000L
    }
}
