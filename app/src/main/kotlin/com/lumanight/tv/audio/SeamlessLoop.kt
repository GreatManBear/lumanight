package com.lumanight.tv.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Repeats a recording without a gap or a jump: its last seconds fade into its first ones. Only those few seconds are kept
 * in memory. [next] gives the following samples (left and right in turn) or null at the end, [rewind] starts over.
 */
class SeamlessLoop(private val overlap: Int, private val next: () -> ShortArray?, private val rewind: () -> Unit) {
    private var ahead = FloatArray(overlap * 2)
    private var start = 0
    private var size = 0

    fun read(out: FloatArray) {
        while (size < overlap + out.size) {
            val part = next()
            if (part != null) add(part) else startOver()
        }
        ahead.copyInto(out, 0, start, start + out.size)
        start += out.size
        size -= out.size
    }

    /** What is still waiting is the end of the recording. */
    private fun startOver() {
        rewind()
        val end = ahead.copyOfRange(start, start + size)
        start = 0
        size = 0
        while (size < end.size) add(checkNotNull(next()) { "The recording is shorter than its crossfade" })
        val frames = end.size / 2
        for (i in end.indices) {
            // Equal power, because two different pieces of rain don't add up like one sound.
            val part = (i / 2 + 0.5) / frames * PI / 2
            ahead[i] = (end[i] * cos(part) + ahead[i] * sin(part)).toFloat()
        }
    }

    private fun add(part: ShortArray) {
        if (start + size + part.size > ahead.size) {
            val target = if (size + part.size > ahead.size) FloatArray((size + part.size) * 2) else ahead
            ahead.copyInto(target, 0, start, start + size)
            ahead = target
            start = 0
        }
        for (i in part.indices) ahead[start + size + i] = part[i] / 32_768f
        size += part.size
    }
}
