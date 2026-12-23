package com.lumanight.tv.audio

import com.lumanight.tv.model.SleepNoiseMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10

class SleepSoundSynthTest {
    private val rate = 44_100
    private val sounds = SleepNoiseMode.entries - SleepNoiseMode.OFF
    private val recordings = sounds.associateWith { mode ->
        SleepSoundSynth(mode, rate, seed = 1).let { synth -> FloatArray(rate * 32) { synth.next() } }
    }

    /** How bright a sound is: high for hiss, low for rumble. */
    private fun brightness(sound: FloatArray): Double {
        var change = 0.0
        for (i in 1 until sound.size) change += abs(sound[i] - sound[i - 1])
        return change / sound.sumOf { abs(it).toDouble() }
    }

    /** How much the loudness moves between half seconds: about 0 for a steady hum. */
    private fun movement(sound: FloatArray): Double {
        val blocks = sound.toList().chunked(rate / 2).map { SleepSoundSynth.rms(it.toFloatArray()).toDouble() }
        val average = blocks.average()
        return kotlin.math.sqrt(blocks.sumOf { (it - average) * (it - average) } / blocks.size) / average
    }

    @Test
    fun allSounds_areAboutEquallyLoud_andNeverClip() {
        recordings.forEach { (mode, sound) ->
            val off = 20 * log10(SleepSoundSynth.rms(sound) / SleepSoundSynth.LOUDNESS)
            assertTrue("$mode is $off dB away", abs(off) < 1.5)
            val clipped = sound.count { abs(it) > 1f }
            assertTrue("$mode clips $clipped samples", clipped < sound.size / 20_000)
        }
    }

    @Test
    fun sounds_differClearlyInBrightnessOrRhythm() {
        println(recordings.map { (m, s) -> "$m rms=${SleepSoundSynth.rms(s)} bright=${brightness(s)} move=${movement(s)}" }.joinToString("\n"))
        sounds.forEachIndexed { i, first ->
            sounds.drop(i + 1).forEach { second ->
                val a = recordings.getValue(first)
                val b = recordings.getValue(second)
                val brighter = maxOf(brightness(a), brightness(b)) / minOf(brightness(a), brightness(b))
                val livelier = maxOf(movement(a), movement(b)) / minOf(movement(a), movement(b))
                assertTrue("$first and $second sound alike: $brighter, $livelier", brighter > 2 || livelier > 3)
            }
        }
    }

    @Test
    fun off_isSilent() {
        val synth = SleepSoundSynth(SleepNoiseMode.OFF, rate, seed = 1)
        assertEquals(0f, SleepSoundSynth.rms(FloatArray(1_000) { synth.next() }), 0f)
    }
}
