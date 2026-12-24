package com.lumanight.tv.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A few seconds of made-up film: someone talks quietly, something explodes, they keep talking. The levels are those of
 * a real film, where voices sit far below the effects, because that gap is what Night Sound is for.
 */
object DemoScene {
    const val SAMPLE_RATE = 44_100
    const val SECONDS = 9.5f
    const val FIRST_LINE_AT = 0.4f
    const val BANG_AT = 3.4f
    const val SECOND_LINE_AT = 5.6f

    private const val VOICE_LEVEL_DB = -33f
    private const val BANG_LEVEL_DB = -11f

    /** Mono, -1 to 1. Without spoken lines a hummed stand-in takes their place. */
    fun render(firstLine: FloatArray? = null, secondLine: FloatArray? = null): FloatArray {
        val scene = FloatArray((SECONDS * SAMPLE_RATE).toInt())
        addRoom(scene)
        add(scene, atLevel(firstLine ?: hummedLine(5), VOICE_LEVEL_DB), FIRST_LINE_AT)
        add(scene, atLevel(secondLine ?: hummedLine(7), VOICE_LEVEL_DB), SECOND_LINE_AT)
        add(scene, atLevel(bang(), BANG_LEVEL_DB), BANG_AT)
        for (i in scene.indices) scene[i] = softClip(scene[i])
        return scene
    }

    private fun add(scene: FloatArray, sound: FloatArray, atSeconds: Float) {
        val start = (atSeconds * SAMPLE_RATE).toInt()
        for (i in sound.indices) if (start + i < scene.size) scene[start + i] += sound[i]
    }

    /** Scales by the loud parts only, so pauses between words don't matter. */
    private fun atLevel(sound: FloatArray, levelDb: Float): FloatArray {
        val peak = sound.maxOfOrNull { abs(it) } ?: 0f
        if (peak <= 0f) return sound
        var sum = 0.0
        var count = 0
        for (sample in sound) if (abs(sample) > peak * 0.05f) {
            sum += sample * sample
            count++
        }
        val gain = 10f.pow(levelDb / 20f) / sqrt(sum / count.coerceAtLeast(1)).toFloat()
        return FloatArray(sound.size) { sound[it] * gain }
    }

    /** Barely audible air, so the quiet parts aren't dead silent. */
    private fun addRoom(scene: FloatArray) {
        val random = Random(3)
        var low = 0f
        for (i in scene.indices) {
            low += (random.nextFloat() * 2f - 1f - low) * 0.05f
            val edge = minOf(1f, i / 8_000f, (scene.size - i) / 8_000f)
            scene[i] += low * 0.006f * edge
        }
    }

    private fun bang(): FloatArray {
        val random = Random(7)
        var phase = 0.0
        var rumble = 0f
        var rumble2 = 0f
        var body = 0f
        return FloatArray((2.6f * SAMPLE_RATE).toInt()) { i ->
            val t = i / SAMPLE_RATE.toFloat()
            val noise = random.nextFloat() * 2f - 1f
            phase += 2 * PI * (38 + 45 * exp(-t * 9)) / SAMPLE_RATE
            rumble += (noise - rumble) * 0.03f
            rumble2 += (rumble - rumble2) * 0.03f
            body += (noise - body) * 0.22f
            val attack = minOf(1f, t / 0.006f)
            val fadeOut = minOf(1f, (2.6f - t) / 0.4f)
            attack * fadeOut * (
                0.75f * sin(phase).toFloat() * exp(-t * 2.4f) +
                    7f * rumble2 * exp(-t * 1.5f) +
                    0.85f * body * exp(-t * 5.5f) +
                    0.25f * noise * exp(-t * 16f)
                )
        }
    }

    /** Speech rhythm without words, for the few devices that have no voice installed. */
    private fun hummedLine(syllables: Int): FloatArray {
        val length = 0.24f
        val vowels = listOf(600f to 1_050f, 420f to 1_900f, 480f to 900f, 650f to 1_600f)
        val out = FloatArray((syllables * length * SAMPLE_RATE).toInt())
        var phase = 0f
        val first = Resonator()
        val second = Resonator()
        for (i in out.indices) {
            val t = i / SAMPLE_RATE.toFloat()
            val syllable = (t / length).toInt()
            val inside = t / length - syllable
            val (f1, f2) = vowels[(syllable * 3 + 1) % vowels.size]
            val pitch = 118f + 16f * sin(syllable * 1.7f) - 8f * t
            phase = (phase + pitch / SAMPLE_RATE) % 1f
            val voice = (1f - 2f * phase) * sin(PI.toFloat() * inside.coerceIn(0f, 1f)).pow(0.6f)
            out[i] = first.next(voice, f1, 90f) + 0.6f * second.next(voice, f2, 120f)
        }
        return out
    }

    private class Resonator {
        private var y1 = 0f
        private var y2 = 0f

        fun next(x: Float, frequency: Float, width: Float): Float {
            val r = exp(-PI * width / SAMPLE_RATE).toFloat()
            val y = (1f - r) * x + 2f * r * kotlin.math.cos(2 * PI * frequency / SAMPLE_RATE).toFloat() * y1 - r * r * y2
            y2 = y1
            y1 = y
            return y
        }
    }

    private fun softClip(x: Float): Float =
        if (abs(x) < 0.8f) x else x.compareTo(0f) * (0.8f + 0.18f * (1f - exp(-(abs(x) - 0.8f) / 0.18f)))
}
