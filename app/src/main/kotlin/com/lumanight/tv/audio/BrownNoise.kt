package com.lumanight.tv.audio

import kotlin.random.Random

/** Each octave is half as strong as the one below it, like a waterfall far away. The two ears hear different noise. */
internal class BrownNoise(seed: Int = 1) : SleepSound {
    private val left = Channel(Random(seed))
    private val right = Channel(Random(seed + 1))

    override fun read(out: FloatArray) {
        for (i in out.indices step 2) {
            out[i] = left.next()
            out[i + 1] = right.next()
        }
    }

    private class Channel(private val random: Random) {
        private var sum = 0f
        private var slow = 0f

        fun next(): Float {
            sum = sum * 0.9955f + (random.nextFloat() * 2f - 1f) * 0.0225f
            // Takes out what is too low to hear and would only shake a speaker.
            slow += (sum - slow) * 0.0043f
            return sum - slow
        }
    }
}
