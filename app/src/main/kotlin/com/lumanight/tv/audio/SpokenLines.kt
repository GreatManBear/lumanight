package com.lumanight.tv.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/** Lets the voice that is installed on the device say a line and returns it as samples. Null when there is none. */
internal class SpokenLines(private val context: Context) {

    suspend fun speak(lines: List<String>): List<FloatArray>? = withTimeoutOrNull(TIMEOUT_MILLIS) {
        withContext(Dispatchers.Main) {
            val ready = CompletableDeferred<Boolean>()
            val engine = TextToSpeech(context) { status -> ready.complete(status == TextToSpeech.SUCCESS) }
            val files = lines.indices.map { File(context.cacheDir, "demo-line-$it.wav") }
            try {
                if (!ready.await() || engine.setLanguage(Locale.US) < TextToSpeech.LANG_AVAILABLE) return@withContext null
                engine.setSpeechRate(0.95f)
                lines.indices.map { i -> record(engine, lines[i], files[i]) ?: return@withContext null }
            } finally {
                engine.shutdown()
                files.forEach { it.delete() }
            }
        }
    }

    private suspend fun record(engine: TextToSpeech, line: String, file: File): FloatArray? {
        val done = CompletableDeferred<Boolean>()
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { done.complete(true) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { done.complete(false) }
            override fun onError(utteranceId: String?, errorCode: Int) { done.complete(false) }
        })
        if (engine.synthesizeToFile(line, null, file, file.name) != TextToSpeech.SUCCESS || !done.await()) return null
        return withContext(Dispatchers.IO) { runCatching { WavReader.read(file.readBytes(), DemoScene.SAMPLE_RATE) }.getOrNull() }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 7_000L
    }
}

/** Reads 16-bit WAV data as mono samples at the wanted rate. */
internal object WavReader {
    fun read(bytes: ByteArray, sampleRate: Int): FloatArray? {
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF") return null
        var channels = 0
        var rate = 0
        var at = 12
        while (at + 8 <= bytes.size) {
            val name = String(bytes, at, 4)
            val declared = data.getInt(at + 4)
            // Some voices leave the size open because they write the file while speaking.
            val size = if (declared < 0 || at + 8 + declared > bytes.size) bytes.size - at - 8 else declared
            when (name) {
                "fmt " -> {
                    channels = data.getShort(at + 10).toInt()
                    rate = data.getInt(at + 12)
                    if (data.getShort(at + 22).toInt() != 16) return null
                }
                "data" -> {
                    val frames = size / 2 / channels.coerceAtLeast(1)
                    if (channels < 1 || rate <= 0 || frames < 2) return null
                    fun sample(frame: Int) = data.getShort(at + 8 + frame.coerceAtMost(frames - 1) * channels * 2) / 32_768f
                    return FloatArray((frames.toLong() * sampleRate / rate).toInt()) { i ->
                        val position = i.toDouble() * rate / sampleRate
                        val frame = position.toInt()
                        val part = (position - frame).toFloat()
                        sample(frame) * (1 - part) + sample(frame + 1) * part
                    }
                }
            }
            at += 8 + size + (size and 1)
        }
        return null
    }
}
