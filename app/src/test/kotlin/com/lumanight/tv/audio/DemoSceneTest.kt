package com.lumanight.tv.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class DemoSceneTest {
    private fun level(scene: FloatArray, from: Float, to: Float): Double {
        val part = scene.slice((from * DemoScene.SAMPLE_RATE).toInt() until (to * DemoScene.SAMPLE_RATE).toInt())
        return 20 * log10(sqrt(part.sumOf { (it * it).toDouble() } / part.size))
    }

    @Test
    fun voicesAreFarBelowTheBang_asInAFilm() {
        val scene = DemoScene.render()
        val voice = level(scene, DemoScene.FIRST_LINE_AT, DemoScene.FIRST_LINE_AT + 1f)
        val bang = level(scene, DemoScene.BANG_AT, DemoScene.BANG_AT + 0.6f)
        assertTrue("voice $voice, bang $bang", bang - voice in 18.0..32.0)
        assertTrue("never clips", scene.all { abs(it) < 0.99f })
        assertTrue("loops without a click", abs(scene.first()) < 0.01f && abs(scene.last()) < 0.01f)
    }

    @Test
    fun readsWavAndKeepsItsLength() {
        val frames = 24_000
        val wav = ByteBuffer.allocate(44 + frames * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + frames * 2); put("WAVEfmt ".toByteArray()); putInt(16)
            putShort(1); putShort(1); putInt(24_000); putInt(48_000); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(-1)
            repeat(frames) { putShort((sin(it * 0.1) * 20_000).toInt().toShort()) }
        }.array()
        val samples = WavReader.read(wav, DemoScene.SAMPLE_RATE)
        assertNotNull(samples)
        assertEquals(DemoScene.SAMPLE_RATE, samples!!.size)
        assertEquals(20_000 / 32_768f, samples.max(), 0.02f)
        assertNull(WavReader.read(ByteArray(10), 44_100))
    }
}
