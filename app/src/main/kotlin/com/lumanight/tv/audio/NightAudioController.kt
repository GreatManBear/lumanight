package com.lumanight.tv.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.SystemClock
import android.view.KeyEvent
import com.lumanight.tv.capabilities.TvCapabilities
import com.lumanight.tv.engine.ResolvedAudioConfig
import com.lumanight.tv.model.CompressionStrength
import com.lumanight.tv.model.DspAttachMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class AudioDiagnostics(
    val currentVolume: Int,
    val minVolume: Int,
    val maxVolume: Int,
    val isVolumeFixed: Boolean,
    val dynamicsProcessingSupported: Boolean,
    val activeEffectSessionsCount: Int,
    val usingGlobalMixSession: Boolean,
    val activeEngineLabel: String,
    val lastEffectError: String?,
)

@Suppress("DEPRECATION")
private class FallbackAudioBundle(
    val equalizer: Equalizer?,
    val loudnessEnhancer: LoudnessEnhancer?,
    val virtualizer: Virtualizer?,
) {
    fun release() {
        runCatching {
            equalizer?.enabled = false
            equalizer?.release()
        }
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
        runCatching {
            virtualizer?.enabled = false
            virtualizer?.release()
        }
    }
}

/**
 * Manages safe TV night volume step-down, media pause on sleep drift completion,
 * and generalized AudioFX DSP processing across DynamicsProcessing (preferred) or
 * Hardware Equalizer + LoudnessEnhancer fallback, with non-overlapping global/per-app routing.
 */
class NightAudioController(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val trackedSessions = ConcurrentHashMap.newKeySet<Int>()
    private val activeDpEffects = ConcurrentHashMap<Int, DynamicsProcessing>()
    private val activeFallbackBundles = ConcurrentHashMap<Int, FallbackAudioBundle>()

    @Volatile
    private var latestConfig: ResolvedAudioConfig? = null

    @Volatile
    private var latestCapabilities: TvCapabilities = TvCapabilities()

    @Volatile
    private var lastEffectError: String? = null

    /** While the before/after demo plays, only its own sound may be changed, or "before" would be changed as well. */
    @Volatile
    private var demoSession: Int? = null

    /** Players found by the GitHub edition. They work on more devices than the mix of everything. */
    @Volatile
    private var foundSessions: Set<Int> = emptySet()

    private val _activeSessionCount = MutableStateFlow(0)
    val activeSessionCount: StateFlow<Int> = _activeSessionCount.asStateFlow()

    fun getAudioDiagnostics(): AudioDiagnostics {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val min = audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val totalAttached = activeDpEffects.size + activeFallbackBundles.size
        val usingGlobal = activeDpEffects.containsKey(0) || activeFallbackBundles.containsKey(0)
        return AudioDiagnostics(
            currentVolume = current,
            minVolume = min,
            maxVolume = max,
            isVolumeFixed = audioManager.isVolumeFixed,
            dynamicsProcessingSupported = latestCapabilities.supportsDynamicsProcessing,
            activeEffectSessionsCount = totalAttached,
            usingGlobalMixSession = usingGlobal,
            activeEngineLabel = latestCapabilities.activeDspEngineName,
            lastEffectError = lastEffectError,
        )
    }

    /**
     * Lowers STREAM_MUSIC volume down to [targetPercent] if current volume is higher.
     * Never raises volume or un-mutes a quiet TV.
     */
    fun applyNightVolumeStepDown(targetPercent: Int): Boolean {
        if (audioManager.isVolumeFixed) return false

        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val min = audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val targetIndex = VolumeTargetCalculator.computeNightVolumeStepDown(
            currentVolume = current,
            minVolume = min,
            maxVolume = max,
            targetPercent = targetPercent,
            isVolumeFixed = false,
        ) ?: return false

        return runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
            true
        }.getOrDefault(false)
    }

    fun dispatchMediaPause() {
        val eventTime = SystemClock.uptimeMillis()
        runCatching {
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0),
            )
            audioManager.dispatchMediaKeyEvent(
                KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0),
            )
        }
    }

    fun applyResolvedAudioConfig(config: ResolvedAudioConfig, capabilities: TvCapabilities) {
        latestConfig = config
        latestCapabilities = capabilities
        if (demoSession != null) return

        if (!config.dspEnabled || !capabilities.supportsAnyDspEngine) {
            releaseAllEffects()
            return
        }

        if (usesGlobalMix(config, capabilities)) {
            // Ensure no per-app effects overlap with session 0
            releaseSessionsMatching { it != 0 }
            attachOrUpdateSession(sessionId = 0, config = config, capabilities = capabilities)
        } else {
            // Ensure session 0 does not overlap with per-app sessions
            releaseSessionsMatching { it == 0 }
            val wanted = trackedSessions + foundSessions
            releaseSessionsMatching { it !in wanted }
            wanted.forEach { sessionId ->
                attachOrUpdateSession(sessionId = sessionId, config = config, capabilities = capabilities)
            }
        }
        updateAttachedSessionCount()
    }

    private fun usesGlobalMix(config: ResolvedAudioConfig, capabilities: TvCapabilities): Boolean =
        capabilities.supportsGlobalSession0Dsp && foundSessions.isEmpty() && config.attachMode != DspAttachMode.PER_APP

    /** Takes effect with the next [applyResolvedAudioConfig]. */
    fun setFoundSessions(sessions: Set<Int>) {
        foundSessions = sessions
    }

    fun beginDemo(sessionId: Int) {
        releaseAllEffects()
        demoSession = sessionId
    }

    /** Null plays the demo untouched. */
    fun setDemoEffect(config: ResolvedAudioConfig?) {
        val session = demoSession ?: return
        if (config == null) releaseSingleSession(session) else attachOrUpdateSession(session, config, latestCapabilities)
    }

    fun endDemo() {
        val session = demoSession ?: return
        releaseSingleSession(session)
        demoSession = null
        latestConfig?.let { applyResolvedAudioConfig(it, latestCapabilities) }
    }

    fun onAudioSessionOpened(sessionId: Int) {
        if (sessionId <= 0) return
        trackedSessions.add(sessionId)
        val config = latestConfig ?: return
        if (!config.dspEnabled || demoSession != null) return

        if (!usesGlobalMix(config, latestCapabilities)) {
            attachOrUpdateSession(sessionId, config, latestCapabilities)
            updateAttachedSessionCount()
        }
    }

    fun onAudioSessionClosed(sessionId: Int) {
        if (sessionId <= 0) return
        trackedSessions.remove(sessionId)
        releaseSingleSession(sessionId)
        updateAttachedSessionCount()
    }

    /** How much the app's own sleep sound is raised when it goes through the mix of everything. */
    val ownSoundLiftDb: Int
        get() = latestConfig?.makeupGainDb?.takeIf { activeDpEffects.containsKey(0) } ?: 0

    fun releaseAllEffects() {
        releaseSessionsMatching { true }
        updateAttachedSessionCount()
    }

    private fun attachOrUpdateSession(
        sessionId: Int,
        config: ResolvedAudioConfig,
        capabilities: TvCapabilities,
    ) {
        if (capabilities.supportsDynamicsProcessing) {
            val existing = activeDpEffects[sessionId]
            if (existing != null) {
                runCatching {
                    existing.setPreEqAllChannelsTo(buildPreEq(config))
                    existing.setMbcAllChannelsTo(buildMbc(config))
                    existing.setLimiterAllChannelsTo(buildLimiter(config))
                    existing.enabled = true
                    lastEffectError = null
                    return
                }.onFailure {
                    releaseSingleSession(sessionId)
                }
            }

            runCatching {
                val dpConfig = buildNightDynamicsConfig(config)
                val effect = DynamicsProcessing(0, sessionId, dpConfig).apply {
                    enabled = true
                }
                activeDpEffects[sessionId] = effect
                lastEffectError = null
            }.onFailure { throwable ->
                lastEffectError = throwable.message ?: throwable.javaClass.simpleName
            }
            return
        }

        // Fallback chain: Hardware Equalizer + LoudnessEnhancer + Virtualizer
        val existingBundle = activeFallbackBundles[sessionId]
        if (existingBundle != null) {
            runCatching {
                applyFallbackSettings(existingBundle, config)
                lastEffectError = null
                return
            }.onFailure {
                releaseSingleSession(sessionId)
            }
        }

        runCatching {
            val eq = if (capabilities.supportsHardwareEqualizer) {
                runCatching { Equalizer(0, sessionId).apply { enabled = true } }.getOrNull()
            } else {
                null
            }
            val loudness = if (capabilities.supportsLoudnessEnhancer) {
                runCatching { LoudnessEnhancer(sessionId).apply { enabled = true } }.getOrNull()
            } else {
                null
            }
            @Suppress("DEPRECATION")
            val virt = if (capabilities.supportsVirtualizer) {
                runCatching { Virtualizer(0, sessionId) }.getOrNull()
            } else {
                null
            }
            val bundle = FallbackAudioBundle(eq, loudness, virt)
            applyFallbackSettings(bundle, config)
            activeFallbackBundles[sessionId] = bundle
            lastEffectError = null
        }.onFailure { throwable ->
            lastEffectError = throwable.message ?: throwable.javaClass.simpleName
        }
    }

    private fun applyFallbackSettings(bundle: FallbackAudioBundle, config: ResolvedAudioConfig) {
        bundle.equalizer?.let { eq ->
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val numBands = eq.numberOfBands.toInt()
            for (b in 0 until numBands) {
                val band = b.toShort()
                val centerHz = eq.getCenterFreq(band) / 1000
                val targetDb = when {
                    centerHz <= 150 -> config.subBassCutDb
                    centerHz <= 600 -> config.lowMidDb
                    centerHz <= 4500 -> config.dialogueClarityDb
                    else -> config.trebleSoftenDb
                }
                val millibels = (targetDb * 100).coerceIn(minMb, maxMb).toShort()
                eq.setBandLevel(band, millibels)
            }
            eq.enabled = true
        }

        bundle.loudnessEnhancer?.let { le ->
            // Nothing here holds the bangs back, so the voices can't be lifted as far as with the full effect.
            val gainMb = (config.makeupGainDb * 50).coerceIn(0, 500)
            le.setTargetGain(gainMb)
            le.enabled = gainMb > 0
        }

        @Suppress("DEPRECATION")
        bundle.virtualizer?.let { virt ->
            if (virt.strengthSupported) {
                if (config.narrowSoundstage) {
                    virt.setStrength(0)
                    virt.enabled = false
                }
            }
        }
    }

    /** Each band reaches from the one before up to its cutoff, so these are upper edges and not centers. */
    private fun buildPreEq(config: ResolvedAudioConfig): DynamicsProcessing.Eq =
        DynamicsProcessing.Eq(true, true, 4).apply {
            setBand(0, DynamicsProcessing.EqBand(true, BASS_EDGE_HZ, config.subBassCutDb.toFloat()))
            setBand(1, DynamicsProcessing.EqBand(true, 600f, config.lowMidDb.toFloat()))
            setBand(2, DynamicsProcessing.EqBand(true, VOICE_EDGE_HZ, config.dialogueClarityDb.toFloat()))
            setBand(3, DynamicsProcessing.EqBand(true, TOP_EDGE_HZ, config.trebleSoftenDb.toFloat()))
        }

    /**
     * Holds everything near one level. The threshold lies below quiet film speech, so talking is lifted by the makeup gain
     * and whatever is louder is held back more the louder it gets. Yelling, sirens and screams have their strength between
     * 1 and 5 kHz, where hearing is sharpest, so that band is held the hardest. Bass is held on its own and gets little
     * lift, so an explosion doesn't pull the voices down with it.
     */
    private fun buildMbc(config: ResolvedAudioConfig): DynamicsProcessing.Mbc {
        val active = config.compression != CompressionStrength.OFF
        val ratio = config.compression.ratio
        val threshold = config.compression.thresholdDb
        val makeup = config.makeupGainDb.toFloat()
        fun band(edgeHz: Float, attackMs: Float, releaseMs: Float, ratio: Float, threshold: Float, gainDb: Float) =
            DynamicsProcessing.MbcBand(
                active, edgeHz, attackMs, releaseMs, ratio, threshold, 10f, -62f, 1.5f, 0f, if (active) gainDb else 0f,
            )
        return DynamicsProcessing.Mbc(true, active, MBC_BANDS).apply {
            setBand(0, band(200f, 5f, 500f, ratio * 1.5f, threshold + 6f, 0f))
            setBand(1, band(SHARP_EDGE_HZ, 2f, 400f, ratio, threshold, makeup))
            setBand(2, band(VOICE_EDGE_HZ, 2f, 400f, ratio * 1.6f, threshold - 1f, makeup - 1f))
            setBand(3, band(TOP_EDGE_HZ, 2f, 250f, ratio, threshold, makeup / 3f))
        }
    }

    private fun buildLimiter(config: ResolvedAudioConfig): DynamicsProcessing.Limiter =
        DynamicsProcessing.Limiter(
            true,
            true,
            0,
            1f,
            60f,
            10f,
            config.limiterCeilingDb.toFloat(),
            0f,
        )

    private fun buildNightDynamicsConfig(config: ResolvedAudioConfig): DynamicsProcessing.Config {
        return DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            true,
            4,
            true,
            MBC_BANDS,
            false,
            0,
            true,
        )
            .setPreEqAllChannelsTo(buildPreEq(config))
            .setMbcAllChannelsTo(buildMbc(config))
            .setLimiterAllChannelsTo(buildLimiter(config))
            .build()
    }

    private fun releaseSingleSession(sessionId: Int) {
        activeDpEffects.remove(sessionId)?.let { effect ->
            runCatching {
                effect.enabled = false
                effect.release()
            }
        }
        activeFallbackBundles.remove(sessionId)?.release()
    }

    private fun releaseSessionsMatching(predicate: (Int) -> Boolean) {
        val dpKeys = activeDpEffects.keys.filter(predicate)
        dpKeys.forEach { releaseSingleSession(it) }
        val fbKeys = activeFallbackBundles.keys.filter(predicate)
        fbKeys.forEach { releaseSingleSession(it) }
    }

    private fun updateAttachedSessionCount() {
        _activeSessionCount.value = activeDpEffects.size + activeFallbackBundles.size
    }

    private companion object {
        const val BASS_EDGE_HZ = 140f
        const val VOICE_EDGE_HZ = 5_000f
        const val TOP_EDGE_HZ = 20_000f
        const val SHARP_EDGE_HZ = 900f
        const val MBC_BANDS = 4
    }
}
