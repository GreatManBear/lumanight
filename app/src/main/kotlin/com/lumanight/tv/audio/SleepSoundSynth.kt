package com.lumanight.tv.audio

import com.lumanight.tv.model.SleepNoiseMode
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Makes one channel of a sleep sound, sample by sample, with no recordings. All sounds come out equally loud
 * (about [LOUDNESS] RMS) so switching between them never startles, but each has its own color and rhythm.
 */
class SleepSoundSynth(private val mode: SleepNoiseMode, private val sampleRate: Int, seed: Int) {

    private val random = Random(seed)
    // The two channels share the slow swell of the waves; only the texture differs from left to right.
    private var time = 0.0

    private val low = OnePole(sampleRate)
    private val mid = OnePole(sampleRate)
    private val soft = OnePole(sampleRate)
    private val rumble = OnePole(sampleRate)
    private var dropLevel = 0f
    private var dropDecay = 0f
    private var dropPhase = 0.0
    private var dropStep = 0.0
    private var popLevel = 0f
    private var popDecay = 0f
    private var crackleBurst = 0f

    fun next(): Float {
        time += 1.0 / sampleRate
        val white = random.nextFloat() * 2f - 1f
        return when (mode) {
            SleepNoiseMode.OFF -> 0f
            SleepNoiseMode.SOFT_RAIN -> rain(white)
            SleepNoiseMode.OCEAN -> ocean(white)
            SleepNoiseMode.FIREPLACE -> fireplace(white)
            SleepNoiseMode.BROWN_NOISE -> hum(white)
        }
    }

    /** A light, bright hiss with single drops hitting a window. */
    private fun rain(white: Float): Float {
        val hiss = soft.lowPass(white - low.lowPass(white, 900f), 6_500f)
        if (random.nextFloat() < 26f / sampleRate) {
            dropLevel = 0.12f + random.nextFloat().pow(3) * 0.55f
            dropDecay = decay(0.004f + random.nextFloat() * 0.012f)
            dropStep = 2 * PI * (1_300 + random.nextFloat() * 2_600) / sampleRate
            dropPhase = 0.0
        }
        dropPhase += dropStep
        dropLevel *= dropDecay
        return hiss * 0.49f + sin(dropPhase).toFloat() * dropLevel
    }

    /** Waves that build, break and pull back, about every ten seconds. */
    private fun ocean(white: Float): Float {
        val swell = (0.5 - 0.5 * sin(2 * PI * time / 10.5 + 0.6 * sin(2 * PI * time / 47.0))).toFloat().pow(2.2f)
        val body = low.lowPass(rumble.lowPass(white, 420f), 420f) * 2.6f
        val foam = mid.lowPass(white, 500f + 3_600f * swell) - soft.lowPass(white, 350f)
        return body * (0.34f + 0.90f * swell) + foam * swell * 0.95f
    }

    /** A low, warm bed with wood that crackles and pops now and then. */
    private fun fireplace(white: Float): Float {
        val flame = (0.85 + 0.15 * sin(2 * PI * time / 3.7) * sin(2 * PI * time / 1.3)).toFloat()
        val bed = low.lowPass(rumble.lowPass(white, 260f), 260f) * 3.25f * flame
        if (random.nextFloat() < 0.5f / sampleRate) crackleBurst = 1f
        crackleBurst *= decay(0.35f)
        if (random.nextFloat() < (2.5f + 45f * crackleBurst) / sampleRate) {
            popLevel = 0.2f + random.nextFloat().pow(2) * 0.55f
            popDecay = decay(0.0012f + random.nextFloat() * 0.005f)
        }
        popLevel *= popDecay
        val snap = white - soft.lowPass(white, 1_400f)
        return bed + snap * popLevel
    }

    /** Deep and perfectly even, like the cabin of a plane. */
    private fun hum(white: Float): Float = mid.lowPass(low.lowPass(rumble.lowPass(white, 110f), 190f), 700f) * 3.95f

    private fun decay(seconds: Float): Float = exp(-1f / (seconds * sampleRate))

    private class OnePole(private val sampleRate: Int) {
        private var state = 0f
        fun lowPass(input: Float, cutoffHz: Float): Float {
            val x = (2 * PI * cutoffHz / sampleRate).toFloat()
            state += (x / (1f + x)) * (input - state)
            return state
        }
    }

    companion object {
        const val LOUDNESS = 0.16f

        fun rms(samples: FloatArray): Float = sqrt(samples.fold(0.0) { sum, v -> sum + v * v } / samples.size).toFloat()
    }
}
