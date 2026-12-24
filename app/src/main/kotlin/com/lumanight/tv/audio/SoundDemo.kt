package com.lumanight.tv.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.lumanight.tv.engine.ResolvedAudioConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DemoState { OFF, LOADING, WITHOUT, WITH }

/**
 * Plays [DemoScene] over and over, first without Night Sound and then with it, through the very same effect that films
 * get at night. Ends by itself.
 */
class SoundDemo(private val context: Context, private val controller: NightAudioController, private val scope: CoroutineScope) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val current = MutableStateFlow(DemoState.OFF)
    val state: StateFlow<DemoState> = current

    private var job: Job? = null
    private var scene: ShortArray? = null
    private var chosenByHand = false
    private var config: ResolvedAudioConfig? = null

    fun start(nightConfig: ResolvedAudioConfig) {
        if (job?.isActive == true) return
        config = nightConfig
        chosenByHand = false
        current.value = DemoState.LOADING
        job = scope.launch {
            try {
                play(scene ?: loadScene().also { scene = it })
            } finally {
                controller.endDemo()
                current.value = DemoState.OFF
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun choose(withNightSound: Boolean) {
        if (current.value == DemoState.OFF || current.value == DemoState.LOADING) return
        chosenByHand = true
        show(withNightSound)
    }

    /** Another style was picked while the demo plays: let it be heard right away. */
    fun useStyle(nightConfig: ResolvedAudioConfig) {
        config = nightConfig
        if (current.value == DemoState.WITH) show(true)
    }

    private fun show(withNightSound: Boolean) {
        controller.setDemoEffect(config.takeIf { withNightSound })
        current.value = if (withNightSound) DemoState.WITH else DemoState.WITHOUT
    }

    private suspend fun loadScene(): ShortArray {
        val spoken = SpokenLines(context).speak(LINES)
        return withContext(Dispatchers.Default) {
            val mono = DemoScene.render(spoken?.get(0), spoken?.get(1))
            ShortArray(mono.size * 2) { (mono[it / 2] * Short.MAX_VALUE).toInt().toShort() }
        }
    }

    private suspend fun play(pcm: ShortArray) {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(DemoScene.SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val buffer = AudioTrack.getMinBufferSize(
            DemoScene.SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(CHUNK * 4)
        val session = audioManager.generateAudioSessionId()
        val track = runCatching { AudioTrack(attributes, format, buffer, AudioTrack.MODE_STREAM, session) }.getOrNull() ?: return
        // Music from another app pauses meanwhile and comes back afterwards.
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).build()
        try {
            audioManager.requestAudioFocus(focus)
            controller.beginDemo(track.audioSessionId)
            show(withNightSound = false)
            track.play()
            repeat(PASSES) { pass ->
                if (pass == 1 && !chosenByHand) show(withNightSound = true)
                val finished = withContext(Dispatchers.IO) {
                    var at = 0
                    while (isActive && at < pcm.size) {
                        val written = track.write(pcm, at, minOf(CHUNK, pcm.size - at))
                        if (written <= 0) return@withContext false
                        at += written
                    }
                    true
                }
                if (!finished) return
            }
        } finally {
            runCatching {
                track.pause()
                track.flush()
            }
            track.release()
            audioManager.abandonAudioFocusRequest(focus)
        }
    }

    private companion object {
        const val PASSES = 4
        const val CHUNK = 4_096
        val LINES = listOf("Wait. Did you hear that?", "Stay close to me. We have to leave, right now.")
    }
}
