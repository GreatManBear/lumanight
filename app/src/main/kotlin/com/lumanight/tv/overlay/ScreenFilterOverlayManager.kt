package com.lumanight.tv.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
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
import com.lumanight.tv.model.AppSettings
import com.lumanight.tv.model.ColorSpectrumMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Date
import kotlin.math.hypot
import kotlin.math.roundToInt

data class PanelOverlayRenderStyle(
    val cornerGlowMask: Boolean = false,
    val verticalViewingCompPercent: Int = 0,
    val fastOledPixelOrbit: Boolean = false,
)

/**
 * Manages:
 * 1) The click-through dimmer, blue-light spectrum filter, and OLED/IPS/TN optical shaders.
 * 2) The Audio-Only Sleep Curtain (100% black screen while TV audio keeps playing).
 * 3) Optional WRITE_SETTINGS system brightness synchronization when supported.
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

    fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(appContext)

    fun markCurtainRequested(requested: Boolean) {
        isCurtainRequested = requested
    }

    fun hasPendingCurtainRequest(): Boolean = isCurtainRequested && !isCurtainAttached

    fun isCurtainActiveOrRequested(): Boolean =
        isCurtainAttached || _isCurtainActiveFlow.value || isCurtainRequested

    fun applyOverlay(enabled: Boolean, dimPercent: Int, warmthPercent: Int) {
        val spec = OverlayColorMath.computeOverlaySpec(
            dimPercent = dimPercent,
            warmthPercent = warmthPercent,
            spectrumMode = ColorSpectrumMode.WARM_AMBER,
        )
        applyOverlay(enabled = enabled, spec = spec, edgeVignettePercent = 0)
    }

    fun applyOverlay(
        enabled: Boolean,
        spec: OverlayVisualSpec,
        edgeVignettePercent: Int = 0,
        panelStyle: PanelOverlayRenderStyle = PanelOverlayRenderStyle(),
    ) {
        val clampedVignette = edgeVignettePercent.coerceIn(0, AppSettings.MAX_EDGE_VIGNETTE_PERCENT)
        val clampedVerticalComp = panelStyle.verticalViewingCompPercent.coerceIn(0, AppSettings.MAX_TN_VERTICAL_COMP_PERCENT)
        if (!enabled || !hasOverlayPermission()) {
            removeFilterOverlay()
            return
        }

        if (spec.windowAlpha <= 0.001f && clampedVignette <= 0 && clampedVerticalComp <= 0) {
            removeFilterOverlay()
            return
        }

        val view = filterView ?: FilterCanvasView(appContext).also { filterView = it }
        val params = filterParams ?: createFilterLayoutParams().also { filterParams = it }

        // Window alpha stays capped at MAX_OVERLAY_ALPHA (0.80f) for Android 12+ pass-through compliance.
        // Pre-scaling drawn alphas by 1 / MAX_OVERLAY_ALPHA preserves exact effective screen opacity.
        params.alpha = OverlayColorMath.MAX_OVERLAY_ALPHA
        view.updateStyle(
            spec = spec,
            edgeVignettePercent = clampedVignette,
            cornerGlowMask = panelStyle.cornerGlowMask,
            verticalCompPercent = clampedVerticalComp,
        )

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
    fun applyResolved(state: ResolvedNightState) = applyOverlay(
        enabled = state.isFilterActive,
        spec = OverlayColorMath.computeOverlaySpec(
            dimPercent = state.dimPercent,
            warmthPercent = state.warmthPercent,
            spectrumMode = state.spectrumMode,
            antiFlashPercent = state.antiFlashPercent,
            extraDimBoostPercent = state.extraDimBoostPercent,
            blackFloorLiftScale = state.blackFloorLiftScale,
            warmthTintFloorScale = state.warmthTintFloorScale,
        ),
        edgeVignettePercent = state.edgeVignettePercent,
        panelStyle = PanelOverlayRenderStyle(
            cornerGlowMask = state.cornerGlowMaskActive,
            verticalViewingCompPercent = state.verticalViewingCompPercent,
            fastOledPixelOrbit = state.fastOledBurnInOrbit,
        ),
    )

    fun setSleepCurtainActive(
        active: Boolean,
        showDimClock: Boolean,
        fastPixelOrbit: Boolean = false,
        onDismissedByUser: (() -> Unit)? = null,
    ) {
        if (!active || !hasOverlayPermission()) {
            removeSleepCurtain()
            return
        }

        if (isCurtainAttached) {
            isCurtainRequested = false
            curtainView?.updateClockSettings(showDimClock, fastPixelOrbit)
            return
        }

        val view = SleepCurtainView(
            context = appContext,
            showClock = showDimClock,
            fastPixelOrbit = fastPixelOrbit,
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

    fun removeOverlay() {
        removeFilterOverlay()
        removeSleepCurtain()
        restoreSystemBrightnessIfSaved()
    }

    private fun removeFilterOverlay() {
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

    private class FilterCanvasView(context: Context) : View(context) {
        private var baseFillColor: Int = Color.TRANSPARENT
        private var shownFillColor: Int = Color.TRANSPARENT
        private var colorAnimator: ValueAnimator? = null
        private var vignettePercent: Int = 0
        private var cornerGlowMask: Boolean = false
        private var verticalCompPercent: Int = 0
        private var cachedWidth: Int = -1
        private var cachedHeight: Int = -1
        private var cachedVignettePercent: Int = -1
        private var cachedCornerGlowMask: Boolean = false
        private var cachedVertWidth: Int = -1
        private var cachedVertHeight: Int = -1
        private var cachedVerticalCompPercent: Int = -1
        private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            isDither = true
            isFilterBitmap = true
        }
        private val verticalCompPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            isDither = true
            isFilterBitmap = true
        }

        fun updateStyle(
            spec: OverlayVisualSpec,
            edgeVignettePercent: Int,
            cornerGlowMask: Boolean,
            verticalCompPercent: Int,
        ) {
            val scaledAlpha = (spec.alphaByte / OverlayColorMath.MAX_OVERLAY_ALPHA)
                .roundToInt()
                .coerceIn(0, 255)
            val newColor = Color.argb(scaledAlpha, spec.red, spec.green, spec.blue)
            if (
                newColor != baseFillColor ||
                edgeVignettePercent != vignettePercent ||
                cornerGlowMask != this.cornerGlowMask ||
                verticalCompPercent != this.verticalCompPercent
            ) {
                if (newColor != baseFillColor) animateFillTo(newColor)
                baseFillColor = newColor
                vignettePercent = edgeVignettePercent
                this.cornerGlowMask = cornerGlowMask
                this.verticalCompPercent = verticalCompPercent
                invalidate()
            }
        }

        private fun animateFillTo(color: Int) {
            colorAnimator?.cancel()
            if (!isAttachedToWindow) {
                shownFillColor = color
                return
            }
            colorAnimator = ValueAnimator.ofArgb(shownFillColor, color).apply {
                duration = FADE_MS
                addUpdateListener {
                    shownFillColor = it.animatedValue as Int
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            colorAnimator?.cancel()
            shownFillColor = baseFillColor
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (Color.alpha(shownFillColor) > 0) {
                canvas.drawColor(shownFillColor)
            }
            if (width <= 0 || height <= 0) return

            if (vignettePercent > 0) {
                if (
                    width != cachedWidth ||
                    height != cachedHeight ||
                    vignettePercent != cachedVignettePercent ||
                    cornerGlowMask != cachedCornerGlowMask
                ) {
                    rebuildVignetteShader()
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vignettePaint)
            }

            if (verticalCompPercent > 0) {
                if (
                    width != cachedVertWidth ||
                    height != cachedVertHeight ||
                    verticalCompPercent != cachedVerticalCompPercent
                ) {
                    rebuildVerticalStabilizerShader()
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), verticalCompPaint)
            }
        }

        private fun rebuildVignetteShader() {
            cachedWidth = width
            cachedHeight = height
            cachedVignettePercent = vignettePercent
            cachedCornerGlowMask = cornerGlowMask

            val centerX = width / 2f
            val centerY = height / 2f
            val radius = hypot(centerX, centerY).coerceAtLeast(1f)
            val maxEdgeAlpha = if (cornerGlowMask) 235 else 220
            val edgeAlpha = ((vignettePercent / 100f) * 255f).roundToInt().coerceIn(0, maxEdgeAlpha)
            val edgeColor = Color.argb(edgeAlpha, 0, 0, 0)
            val midColor = Color.argb((edgeAlpha * if (cornerGlowMask) 0.36f else 0.25f).roundToInt(), 0, 0, 0)
            val stops = if (cornerGlowMask) {
                floatArrayOf(0f, 0.44f, 0.74f, 1.0f)
            } else {
                floatArrayOf(0f, 0.56f, 0.80f, 1.0f)
            }

            vignettePaint.shader = RadialGradient(
                centerX,
                centerY,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, midColor, edgeColor),
                stops,
                Shader.TileMode.CLAMP,
            )
        }

        private fun rebuildVerticalStabilizerShader() {
            cachedVertWidth = width
            cachedVertHeight = height
            cachedVerticalCompPercent = verticalCompPercent

            val bottomAlpha = ((verticalCompPercent / 100f) * 210f).roundToInt().coerceIn(0, 210)
            val midAlpha = (bottomAlpha * 0.42f).roundToInt()
            val midColor = Color.argb(midAlpha, 24, 10, 0)
            val bottomColor = Color.argb(bottomAlpha, 24, 10, 0)

            verticalCompPaint.shader = LinearGradient(
                0f,
                0f,
                0f,
                height.toFloat(),
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, midColor, bottomColor),
                floatArrayOf(0f, 0.35f, 0.72f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
    }

    @Suppress("DEPRECATION")
    private inner class SleepCurtainView(
        context: Context,
        private var showClock: Boolean,
        private var fastPixelOrbit: Boolean,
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
        private var dimHintScheduled = false

        private val orbitIntervalMs: Long
            get() = if (fastPixelOrbit) 25_000L else 45_000L

        private val tickRunnable = object : Runnable {
            override fun run() {
                updateClockAndBurnInPosition()
                mainHandler.postDelayed(this, orbitIntervalMs)
            }
        }

        private val whisperDimRunnable = Runnable {
            val targetAlpha = if (fastPixelOrbit) 0.10f else 0.14f
            infoContainer.animate().alpha(targetAlpha).setDuration(1200L).start()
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

            updateClockSettings(showClock, fastPixelOrbit)
            updateClockAndBurnInPosition()
            mainHandler.postDelayed(tickRunnable, orbitIntervalMs)
            if (!dimHintScheduled) {
                dimHintScheduled = true
                mainHandler.postDelayed(whisperDimRunnable, 6_000L)
            }
        }

        fun updateClockSettings(visible: Boolean, fastOrbit: Boolean) {
            showClock = visible
            val orbitChanged = fastPixelOrbit != fastOrbit
            fastPixelOrbit = fastOrbit
            clockTextView.visibility = if (visible) VISIBLE else GONE
            if (orbitChanged) {
                mainHandler.removeCallbacks(tickRunnable)
                mainHandler.postDelayed(tickRunnable, orbitIntervalMs)
            }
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
            val offsets = if (fastPixelOrbit) {
                listOf(
                    -160f to -85f,
                    150f to -75f,
                    -120f to 90f,
                    165f to 80f,
                    0f to -105f,
                    0f to 100f,
                    -180f to 10f,
                    175f to -15f,
                )
            } else {
                listOf(-90f to -50f, 80f to -40f, -60f to 55f, 95f to 45f, 0f to -65f, 0f to 60f)
            }
            driftStep = (driftStep + 1) % offsets.size
            val (dx, dy) = offsets[driftStep]
            infoContainer.translationX = dx
            infoContainer.translationY = dy
        }
    }

    private companion object {
        const val DOUBLE_TAP_WINDOW_MS = 600L
        const val FADE_MS = 350L
        const val KEY_LEVEL = "original_level"
        const val KEY_MODE = "original_mode"
    }
}
