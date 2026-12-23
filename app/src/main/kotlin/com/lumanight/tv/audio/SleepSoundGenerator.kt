package com.lumanight.tv.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.lumanight.tv.model.SleepNoiseMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays a sleep sound under whatever is on, without asking for audio focus, so films and shows keep playing.
 * Always fades in and out, and fades through silence when the sound changes.
 */
class SleepSoundGenerator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @Volatile
    private var wantedMode: SleepNoiseMode = SleepNoiseMode.OFF

    @Volatile
    private var wantedGain: Float = 0f

    @Synchronized
    fun update(mode: SleepNoiseMode, levelPercent: Int) {
        wantedGain = levelPercent.coerceIn(0, 100) / 100f * MAX_GAIN
        wantedMode = mode
        if (mode != SleepNoiseMode.OFF && job?.isActive != true) {
            job = scope.launch { play() }
        }
    }

    fun stop() = update(SleepNoiseMode.OFF, 0)

    private fun CoroutineScope.play() {
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(FRAMES * 4)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuffer * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        val pcm = ShortArray(FRAMES * 2)
        var mode = wantedMode
        var left = SleepSoundSynth(mode, SAMPLE_RATE, seed = 1)
        var right = SleepSoundSynth(mode, SAMPLE_RATE, seed = 2)
        var gain = 0f
        try {
            track.play()
            while (isActive) {
                if (gain == 0f && mode != wantedMode) {
                    mode = wantedMode
                    left = SleepSoundSynth(mode, SAMPLE_RATE, seed = 1)
                    right = SleepSoundSynth(mode, SAMPLE_RATE, seed = 2)
                }
                if (mode == SleepNoiseMode.OFF) {
                    // Decided under the same lock as update(), so a sound chosen right now isn't lost.
                    synchronized(this@SleepSoundGenerator) {
                        if (wantedMode == SleepNoiseMode.OFF) {
                            job = null
                            return
                        }
                    }
                    continue
                }
                val target = if (mode == wantedMode) wantedGain else 0f
                for (i in 0 until FRAMES) {
                    gain = if (gain < target) minOf(target, gain + FADE_IN_STEP) else maxOf(target, gain - FADE_OUT_STEP)
                    pcm[i * 2] = toPcm(left.next() * gain)
                    pcm[i * 2 + 1] = toPcm(right.next() * gain)
                }
                // A negative result means the output went away, such as an unplugged sound bar.
                if (track.write(pcm, 0, pcm.size) < 0) return
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun toPcm(sample: Float): Short = (sample.coerceIn(-0.95f, 0.95f) * Short.MAX_VALUE).toInt().toShort()

    private companion object {
        const val SAMPLE_RATE = 44_100
        const val FRAMES = 2_048
        const val MAX_GAIN = 0.9f
        const val FADE_IN_STEP = MAX_GAIN / (SAMPLE_RATE * 2.5f)
        const val FADE_OUT_STEP = MAX_GAIN / (SAMPLE_RATE * 1.5f)
    }
}
