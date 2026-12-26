package com.lumanight.tv.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random

class SleepSoundTest {
    private fun rms(samples: List<Float>) = sqrt(samples.sumOf { (it * it).toDouble() } / samples.size)

    /** A pretend recording that is handed out in uneven pieces, as a decoder does. */
    private class Pieces(private val recording: ShortArray) {
        private var at = 0
        private val sizes = Random(5)
        var rounds = 0

        fun next(): ShortArray? {
            if (at == recording.size) return null
            val end = minOf(recording.size, at + 2 * sizes.nextInt(1, 900))
            return recording.copyOfRange(at, end).also { at = end }
        }

        fun rewind() {
            at = 0
            rounds++
        }
    }

    private fun play(recording: ShortArray, blocks: Int): Pair<FloatArray, Int> {
        val pieces = Pieces(recording)
        val loop = SeamlessLoop(2 * 1_000, pieces::next, pieces::rewind)
        val out = FloatArray(512)
        val all = FloatArray(blocks * out.size)
        repeat(blocks) { loop.read(out); out.copyInto(all, it * out.size) }
        return all to pieces.rounds
    }

    @Test
    fun loop_playsTheRecordingUnchangedUntilTheCrossfade_andKeepsLeftAndRightApart() {
        val recording = ShortArray(20_000) { i -> (if (i % 2 == 0) i / 2 else -i / 2).toShort() }
        val (all, _) = play(recording, 20)
        for (i in 0 until 10_000) assertEquals(recording[i] / 32_768f, all[i], 1e-6f)
        for (i in all.indices step 2) assertTrue(all[i] >= 0f && all[i + 1] <= 0f)
    }

    @Test
    fun loop_hasNoGapAndNoChangeInLoudness() {
        val random = Random(1)
        val recording = ShortArray(40_000) { random.nextInt(-9_000, 9_000).toShort() }
        val (all, rounds) = play(recording, 400)
        assertTrue("only $rounds rounds", rounds >= 4)
        val whole = rms(all.toList())
        all.toList().chunked(1_000).forEach { assertTrue(abs(20 * log10(rms(it) / whole)) < 1.2) }
    }

    @Test
    fun brownNoise_isDeepSteadyAndNeverClips() {
        val out = FloatArray(2 * 44_100 * 10)
        BrownNoise().read(out)
        val left = out.filterIndexed { i, _ -> i % 2 == 0 }
        val loudness = 20 * log10(rms(left))
        assertTrue("$loudness dB", loudness in -23.0..-15.0)
        assertTrue(out.all { abs(it) < 1f })
        assertEquals(0.0, left.average(), 0.01)
        // Rumble changes little from one sample to the next, hiss a lot.
        assertTrue(rms(left.zipWithNext { a, b -> b - a }) < rms(left) * 0.15)
    }
}
