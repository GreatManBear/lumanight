package com.lumanight.tv.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.core.content.edit
import com.lumanight.tv.R
import com.lumanight.tv.capabilities.isTvDevice
import com.lumanight.tv.engine.ResolvedNightState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Date
import kotlin.math.roundToInt

/**
 * Draws the click-through filter and the black screen (sound keeps playing) over every app, and lowers Android's own
 * brightness if the person allowed that.
 */
class ScreenFilterOverlayManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isTv = appContext.isTvDevice()

    private var filterView: FilterCanvasView? = null
    private var filterParams: WindowManager.LayoutParams? = null
    private var isFilterAttached = false

    /** True only while the filter is really on screen. The saved setting can say "on" after Android kills the app. */
    val isFilterShowing: Boolean get() = isFilterAttached && !isFilterFadingOut
    private var isFilterFadingOut = false

    private var curtainView: SleepCurtainView? = null
    private var curtainParams: WindowManager.LayoutParams? = null
    private var isCurtainAttached = false

    private val _isCurtainActiveFlow = MutableStateFlow(false)
    val isCurtainActiveFlow: StateFlow<Boolean> = _isCurtainActiveFlow.asStateFlow()

    @Volatile
    private var isCurtainRequested: Boolean = false

    private val brightnessPrefs = appContext.getSharedPreferences("lumanight_brightness", Context.MODE_PRIVATE)
    private var appliedBrightnessPercent: Int? = null
    private var writtenBrightness: Int? = null
    private var brightPixel: View? = null

    /** True while the app compares pictures itself; the real filter would cover both halves. */
    var isPaused = false
        set(value) {
            field = value
            if (value) hideFilter()
        }

    fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(appContext)

    fun markCurtainRequested(requested: Boolean) {
        isCurtainRequested = requested
    }

    fun hasPendingCurtainRequest(): Boolean = isCurtainRequested && !isCurtainAttached

    fun isCurtainActiveOrRequested(): Boolean =
        isCurtainAttached || _isCurtainActiveFlow.value || isCurtainRequested

    /** Shows the filter at this strength, or fades it away when nothing of it would be visible. */
    fun showFilter(dimPercent: Int, warmthPercent: Int) {
        val spec = OverlayColorMath.computeOverlaySpec(dimPercent, warmthPercent)
        if (spec.alphaByte == 0 || isPaused || !hasOverlayPermission()) return hideFilter()

        val view = filterView ?: FilterCanvasView(appContext).also { filterView = it }
        val params = filterParams ?: createFilterLayoutParams().also { filterParams = it }

        // Window alpha stays capped at MAX_OVERLAY_ALPHA (0.80f) for Android 12+ pass-through compliance.
        // Pre-scaling drawn alphas by 1 / MAX_OVERLAY_ALPHA preserves exact effective screen opacity.
        params.alpha = OverlayColorMath.MAX_OVERLAY_ALPHA
        view.show(spec)

        if (!isFilterAttached) {
            runCatching {
                view.alpha = 0f
                windowManager.addView(view, params)
                isFilterAttached = true
                view.animate().alpha(1f).setDuration(FADE_MS).start()
            }.onFailure {
                isFilterAttached = false
            }
        } else {
            if (isFilterFadingOut) {
                isFilterFadingOut = false
                view.animate().cancel()
                view.animate().alpha(1f).setDuration(FADE_MS).start()
            }
            runCatching {
                windowManager.updateViewLayout(view, params)
            }.onFailure {
                isFilterAttached = false
            }
        }
    }

    /** Draws exactly what the resolver worked out. */
    fun applyResolved(state: ResolvedNightState) =
        if (state.isFilterActive) showFilter(state.dimPercent, state.warmthPercent) else hideFilter()

    fun setSleepCurtainActive(
        active: Boolean,
        showDimClock: Boolean,
        onDismissedByUser: (() -> Unit)? = null,
    ) {
        if (!active || !hasOverlayPermission()) {
            removeSleepCurtain()
            return
        }

        if (isCurtainAttached) {
            isCurtainRequested = false
            curtainView?.setClockVisible(showDimClock)
            return
        }

        val view = SleepCurtainView(
            context = appContext,
            showClock = showDimClock,
            onVolumeKey = { keyCode ->
                val direction = when (keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP -> AudioManager.ADJUST_RAISE
                    KeyEvent.KEYCODE_VOLUME_DOWN -> AudioManager.ADJUST_LOWER
                    KeyEvent.KEYCODE_VOLUME_MUTE -> AudioManager.ADJUST_TOGGLE_MUTE
                    else -> null
                }
                if (direction != null) {
                    runCatching {
                        audioManager.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            direction,
                            AudioManager.FLAG_SHOW_UI,
                        )
                    }
                }
            },
            onDismiss = {
                removeSleepCurtain()
                onDismissedByUser?.invoke()
            },
        ).also { curtainView = it }

        val params = curtainParams ?: createCurtainLayoutParams().also { curtainParams = it }

        runCatching {
            windowManager.addView(view, params)
            isCurtainAttached = true
            _isCurtainActiveFlow.value = true
            isCurtainRequested = false
            view.post { view.requestFocus() }
        }.onFailure {
            isCurtainAttached = false
            _isCurtainActiveFlow.value = false
            isCurtainRequested = false
        }
    }

    fun applySystemBrightnessSync(enabled: Boolean, targetPercent: Int, strength: Float = 1f) {
        if (!Settings.System.canWrite(appContext)) return

        val resolver = appContext.contentResolver
        if (!enabled) {
            restoreSystemBrightnessIfSaved()
            return
        }
        val current = runCatching { Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrNull()
        if (appliedBrightnessPercent == targetPercent) {
            // Only a schedule fade still moves it. If the person moved the slider themselves, theirs wins.
            if (current != writtenBrightness) return
        }

        // Stored on disk: if Android kills the app, the original brightness must not be lost.
        if (!brightnessPrefs.contains(KEY_LEVEL)) {
            brightnessPrefs.edit(commit = true) {
                runCatching {
                    putInt(KEY_LEVEL, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS))
                    putInt(KEY_MODE, Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE))
                }
            }
        }

        val wanted = ((targetPercent.coerceIn(5, 100) / 100f) * 255f).roundToInt()
        val original = brightnessPrefs.getInt(KEY_LEVEL, wanted)
        // On phones this only ever lowers: a screen that is already darker must not light up at bedtime.
        val target = if (isTv) wanted else minOf(wanted, original)
        val brightnessValue = (original + (target - original) * strength).roundToInt().coerceIn(1, 255)
        if (appliedBrightnessPercent == targetPercent && brightnessValue == writtenBrightness) return
        appliedBrightnessPercent = targetPercent

        runCatching {
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS,
                brightnessValue,
            )
            writtenBrightness = brightnessValue
        }
    }

    /**
     * Full screen brightness, through one invisible pixel that asks for it. Unlike the brightness setting this needs no
     * further permission, and Android goes back to normal by itself if the app is ended.
     */
    fun setFullBrightness(on: Boolean) {
        if (on && brightPixel == null && hasOverlayPermission()) {
            val view = View(appContext)
            val params = createFilterLayoutParams().apply {
                width = 1
                height = 1
                alpha = OverlayColorMath.MAX_OVERLAY_ALPHA
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            }
            runCatching { windowManager.addView(view, params) }.onSuccess { brightPixel = view }
        } else if (!on) {
            brightPixel?.let { view -> runCatching { windowManager.removeViewImmediate(view) } }
            brightPixel = null
        }
    }

    fun removeOverlay() {
        hideFilter()
        setFullBrightness(false)
        removeSleepCurtain()
        restoreSystemBrightnessIfSaved()
    }

    fun hideFilter() {
        val view = filterView
        if (view == null || !isFilterAttached || isFilterFadingOut) return
        isFilterFadingOut = true
        view.animate().alpha(0f).setDuration(FADE_MS).start()
        // Not withEndAction: the window must go even if Android skips or cancels the animation.
        mainHandler.postDelayed({
            if (isFilterFadingOut) {
                isFilterFadingOut = false
                isFilterAttached = false
                runCatching { windowManager.removeViewImmediate(view) }
            }
        }, FADE_MS + 50L)
    }

    private fun removeSleepCurtain() {
        val view = curtainView
        if (view != null && isCurtainAttached) {
            view.stopTimers()
            runCatching {
                windowManager.removeViewImmediate(view)
            }
            isCurtainAttached = false
        }
        isCurtainRequested = false
        _isCurtainActiveFlow.value = false
    }

    fun restoreSystemBrightnessIfSaved() {
        appliedBrightnessPercent = null
        writtenBrightness = null
        if (!brightnessPrefs.contains(KEY_LEVEL) || !Settings.System.canWrite(appContext)) return
        val resolver = appContext.contentResolver
        runCatching {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, brightnessPrefs.getInt(KEY_LEVEL, 128))
            if (brightnessPrefs.contains(KEY_MODE)) {
                Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, brightnessPrefs.getInt(KEY_MODE, 0))
            }
        }
        brightnessPrefs.edit { clear() }
    }

    @Suppress("DEPRECATION")
    private fun createFilterLayoutParams(): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            // Android 11+ insets overlays by default, which left the navigation bar area bright.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        }
    }

    @Suppress("DEPRECATION")
    private fun createCurtainLayoutParams(): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.OPAQUE,
        ).apply {
            if (!isTv) screenBrightness = 0f // lowest backlight while the curtain is up
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            // Android 11+ insets overlays by default, which left the navigation bar area bright.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        }
    }

    /** One flat color over everything. Changes glide instead of jumping. */
    private class FilterCanvasView(context: Context) : View(context) {
        private var targetColor: Int = Color.TRANSPARENT
        private var shownColor: Int = Color.TRANSPARENT
        private var colorAnimator: ValueAnimator? = null

        fun show(spec: OverlayVisualSpec) {
            val alpha = (spec.alphaByte / OverlayColorMath.MAX_OVERLAY_ALPHA).roundToInt().coerceIn(0, 255)
            val color = Color.argb(alpha, spec.red, spec.green, spec.blue)
            if (color == targetColor) return
            targetColor = color
            colorAnimator?.cancel()
            if (!isAttachedToWindow) {
                shownColor = color
                return
            }
            colorAnimator = ValueAnimator.ofArgb(shownColor, color).apply {
                duration = FADE_MS
                addUpdateListener {
                    shownColor = it.animatedValue as Int
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            colorAnimator?.cancel()
            shownColor = targetColor
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(shownColor)
        }
    }

    @Suppress("DEPRECATION")
    private inner class SleepCurtainView(
        context: Context,
        showClock: Boolean,
        private val onVolumeKey: (Int) -> Unit,
        private val onDismiss: () -> Unit,
    ) : FrameLayout(context) {

        private val clockFormatter = DateFormat.getTimeFormat(context) // follows the 12/24-hour setting
        private val infoContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        private val clockTextView = TextView(context).apply {
            setTextColor(0xFFFF9E40.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            gravity = Gravity.CENTER
        }
        private val hintTextView = TextView(context).apply {
            setTextColor(0xFFFFB74D.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            text = context.getString(R.string.sleep_curtain_hint)
            gravity = Gravity.CENTER
        }

        private var driftStep = 0

        private val tickRunnable = object : Runnable {
            override fun run() {
                updateClockAndBurnInPosition()
                mainHandler.postDelayed(this, CLOCK_MOVE_MS)
            }
        }

        private val whisperDimRunnable = Runnable {
            infoContainer.animate().alpha(0.12f).setDuration(1200L).start()
        }

        init {
            setBackgroundColor(Color.BLACK)
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            // On phones touch goes through onTouchEvent, so only accessibility services trigger this click.
            setOnClickListener { onDismiss() }
            if (!isTv) {
                systemUiVisibility = SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    SYSTEM_UI_FLAG_FULLSCREEN or
                    SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            }

            infoContainer.addView(clockTextView)
            infoContainer.addView(hintTextView)
            infoContainer.alpha = 0.55f

            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            addView(infoContainer, lp)

            setClockVisible(showClock)
            updateClockAndBurnInPosition()
            mainHandler.postDelayed(tickRunnable, CLOCK_MOVE_MS)
            mainHandler.postDelayed(whisperDimRunnable, 6_000L)
        }

        fun setClockVisible(visible: Boolean) {
            clockTextView.visibility = if (visible) VISIBLE else GONE
        }

        fun stopTimers() {
            mainHandler.removeCallbacks(tickRunnable)
            mainHandler.removeCallbacks(whisperDimRunnable)
        }

        private var lastTapUpMillis = 0L

        /** Phones need a double tap, so a brush against the pillow doesn't light the screen. */
        @SuppressLint("ClickableViewAccessibility") // performClick() dismisses directly, see init
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (isTv) return super.onTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                if (event.eventTime - lastTapUpMillis <= DOUBLE_TAP_WINDOW_MS) {
                    onDismiss()
                } else {
                    lastTapUpMillis = event.eventTime
                    mainHandler.removeCallbacks(whisperDimRunnable)
                    infoContainer.animate().alpha(0.55f).setDuration(200L).start()
                    mainHandler.postDelayed(whisperDimRunnable, 3_000L)
                }
            }
            return true
        }

        // Android 13+ can deliver Back through this callback instead of as a key event.
        private var backCallback: Any? = null

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val callback = OnBackInvokedCallback { onDismiss() }
                findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    callback,
                )
                backCallback = callback
            }
        }

        override fun onDetachedFromWindow() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                (backCallback as? OnBackInvokedCallback)?.let {
                    findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(it)
                }
                backCallback = null
            }
            super.onDetachedFromWindow()
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP,
                    KeyEvent.KEYCODE_VOLUME_DOWN,
                    KeyEvent.KEYCODE_VOLUME_MUTE,
                    -> {
                        onVolumeKey(event.keyCode)
                        return true
                    }

                    else -> {
                        onDismiss()
                        return true
                    }
                }
            }
            return true
        }

        private fun updateClockAndBurnInPosition() {
            clockTextView.text = clockFormatter.format(Date())
            val offsets = listOf(-160f to -85f, 150f to -75f, -120f to 90f, 165f to 80f, 0f to -105f, 0f to 100f, -180f to 10f, 175f to -15f)
            driftStep = (driftStep + 1) % offsets.size
            val (dx, dy) = offsets[driftStep]
            infoContainer.translationX = dx
            infoContainer.translationY = dy
        }
    }

    private companion object {
        const val DOUBLE_TAP_WINDOW_MS = 600L
        const val FADE_MS = 350L
        const val CLOCK_MOVE_MS = 30_000L
        const val KEY_LEVEL = "original_level"
        const val KEY_MODE = "original_mode"
    }
}
