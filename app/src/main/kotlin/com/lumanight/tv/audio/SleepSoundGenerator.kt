package com.lumanight.tv.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.lumanight.tv.R
import com.lumanight.tv.model.SleepNoiseMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.pow

/**
 * Plays a sleep sound under whatever is on, without asking for audio focus, so films and shows keep playing.
 * Always fades in and out, and fades through silence when the sound changes.
 */
class SleepSoundGenerator(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @Volatile
    private var wantedMode: SleepNoiseMode = SleepNoiseMode.OFF

    @Volatile
    private var wantedGain: Float = 0f

    /** [liftDb]: how much Night Sound will raise this sound again, because it works on everything the TV plays. */
    @Synchronized
    fun update(mode: SleepNoiseMode, levelPercent: Int, liftDb: Int = 0) {
        wantedGain = levelPercent.coerceIn(0, 100) / 100f * FULL_GAIN * 10f.pow(-liftDb / 20f)
        wantedMode = mode
        if (mode != SleepNoiseMode.OFF && job?.isActive != true) {
            job = scope.launch { runCatching { play() } }
        }
    }

    fun stop() = update(SleepNoiseMode.OFF, 0)

    private fun CoroutineScope.play() {
        val format = AudioFormat.Builder()
            .setSampleRate(SoundFile.SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(format)
            // Enough to get over the moment when a recording starts again.
            .setBufferSizeInBytes(SoundFile.SAMPLE_RATE * 8 * 3 / 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        val samples = FloatArray(FRAMES * 2)
        var mode = SleepNoiseMode.OFF
        var sound: SleepSound? = null
        var gain = 0f
        var loudest = 0f
        try {
            track.play()
            while (isActive) {
                if (gain == 0f) loudest = 0f
                if (gain == 0f && mode != wantedMode) {
                    sound?.close()
                    sound = null
                    mode = wantedMode
                    sound = open(mode)
                }
                val playing = sound
                if (playing == null) {
                    // Decided under the same lock as update(), so a sound chosen right now isn't lost.
                    synchronized(this@SleepSoundGenerator) {
                        if (wantedMode == SleepNoiseMode.OFF) {
                            job = null
                            return
                        }
                    }
                    continue
                }
                playing.read(samples)
                val target = if (mode == wantedMode) wantedGain else 0f
                // Steps go by the loudest it has been, so a quiet sound takes just as long to fade as a loud one.
                loudest = maxOf(loudest, target)
                val step = loudest / SoundFile.SAMPLE_RATE
                for (i in 0 until FRAMES) {
                    gain = if (gain < target) minOf(target, gain + step / FADE_IN_SECONDS) else maxOf(target, gain - step / FADE_OUT_SECONDS)
                    samples[i * 2] = (samples[i * 2] * gain).coerceIn(-1f, 1f)
                    samples[i * 2 + 1] = (samples[i * 2 + 1] * gain).coerceIn(-1f, 1f)
                }
                // A negative result means the output went away, such as an unplugged sound bar.
                if (track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING) < 0) return
            }
        } finally {
            sound?.close()
            runCatching { track.stop() }
            track.release()
        }
    }

    private fun open(mode: SleepNoiseMode): SleepSound? = when (mode) {
        SleepNoiseMode.OFF -> null
        SleepNoiseMode.SOFT_RAIN -> Recording(R.raw.sleep_rain)
        SleepNoiseMode.OCEAN -> Recording(R.raw.sleep_waves)
        SleepNoiseMode.FIREPLACE -> Recording(R.raw.sleep_fireplace)
        SleepNoiseMode.STREAM -> Recording(R.raw.sleep_stream)
        SleepNoiseMode.BROWN_NOISE -> BrownNoise()
    }

    private inner class Recording(id: Int) : SleepSound {
        private val file = SoundFile(context, id)
        private val loop = SeamlessLoop(OVERLAP_SECONDS * SoundFile.SAMPLE_RATE * 2, file::next, file::rewind)
        override fun read(out: FloatArray) = loop.read(out)
        override fun close() = file.close()
    }

    private companion object {
        const val FRAMES = 2_048
        const val FULL_GAIN = 1.6f
        const val FADE_IN_SECONDS = 2.5f
        const val FADE_OUT_SECONDS = 1.5f
        const val OVERLAP_SECONDS = 3
    }
}

internal interface SleepSound : AutoCloseable {
    /** Fills [out] with left and right in turn. */
    fun read(out: FloatArray)
    override fun close() = Unit
}
