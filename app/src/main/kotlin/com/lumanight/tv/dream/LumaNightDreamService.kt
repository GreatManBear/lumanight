package com.lumanight.tv.dream

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * OLED-friendly dark Android TV screensaver displaying a slow-drifting 1800K warm red-amber clock
 * on a pure black background so pausing media at night never flashes bright wallpaper images.
 */
class LumaNightDreamService : DreamService() {

    private val handler = Handler(Looper.getMainLooper())
    private var container: LinearLayout? = null
    private var clockView: TextView? = null
    private var dateView: TextView? = null
    private var stepIndex = 0

    private val clockFormatter by lazy { DateFormat.getTimeFormat(this) } // follows the 12/24-hour setting
    private val dateFormatter = SimpleDateFormat("EEE, MMM d", Locale.getDefault())

    private val driftRunnable = object : Runnable {
        override fun run() {
            updateClockAndPosition()
            handler.postDelayed(this, 45_000L)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val stack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            alpha = 0.28f
        }.also { container = it }

        val timeText = TextView(this).apply {
            setTextColor(0xFFFF9E40.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 64f)
            gravity = Gravity.CENTER
        }.also { clockView = it }

        val dateText = TextView(this).apply {
            setTextColor(0xFFFFB74D.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
        }.also { dateView = it }

        stack.addView(timeText)
        stack.addView(dateText)

        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        )
        root.addView(stack, params)
        setContentView(root)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        updateClockAndPosition()
        handler.postDelayed(driftRunnable, 45_000L)
    }

    override fun onDreamingStopped() {
        handler.removeCallbacks(driftRunnable)
        super.onDreamingStopped()
    }

    private fun updateClockAndPosition() {
        val now = Date()
        clockView?.text = clockFormatter.format(now)
        dateView?.text = dateFormatter.format(now)

        stepIndex = (stepIndex + 1) % 6
        val positions = listOf(-120f to -60f, 110f to -45f, -80f to 65f, 120f to 55f, 0f to -75f, 0f to 70f)
        val (dx, dy) = positions[stepIndex]
        container?.translationX = dx
        container?.translationY = dy
    }
}
