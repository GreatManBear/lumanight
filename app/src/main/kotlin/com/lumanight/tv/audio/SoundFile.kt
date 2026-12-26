package com.lumanight.tv.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.annotation.RawRes

/** Reads one of the app's own recordings, all of them 44.1 kHz stereo, piece by piece. Not for more than one thread. */
class SoundFile(context: Context, @RawRes recording: Int) : AutoCloseable {
    private val extractor = MediaExtractor()
    private val codec: MediaCodec
    private val info = MediaCodec.BufferInfo()
    private var inputEnded = false

    init {
        context.resources.openRawResourceFd(recording).use {
            extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
        }
        val format = extractor.getTrackFormat(0)
        extractor.selectTrack(0)
        codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
        codec.configure(format, null, null, 0)
        codec.start()
    }

    /** The next samples, left and right in turn, or null at the end. */
    fun next(): ShortArray? {
        while (true) {
            if (!inputEnded) {
                val index = codec.dequeueInputBuffer(0)
                if (index >= 0) {
                    val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(index)), 0)
                    inputEnded = size < 0
                    val flags = if (inputEnded) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                    codec.queueInputBuffer(index, 0, size.coerceAtLeast(0), extractor.sampleTime.coerceAtLeast(0), flags)
                    extractor.advance()
                }
            }
            val index = codec.dequeueOutputBuffer(info, WAIT_MICROS)
            if (index < 0) continue
            val samples = ShortArray(info.size / 2)
            codec.getOutputBuffer(index)?.apply { position(info.offset) }?.asShortBuffer()?.get(samples)
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return samples.takeIf { it.isNotEmpty() }
            if (samples.isNotEmpty()) return samples
        }
    }

    fun rewind() {
        codec.flush()
        extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        inputEnded = false
    }

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
        extractor.release()
    }

    companion object {
        const val SAMPLE_RATE = 44_100
        private const val WAIT_MICROS = 10_000L

        fun readAll(context: Context, @RawRes recording: Int): ShortArray = SoundFile(context, recording).use { file ->
            val parts = generateSequence { file.next() }.toList()
            ShortArray(parts.sumOf { it.size }).also { all ->
                parts.fold(0) { at, part -> part.copyInto(all, at); at + part.size }
            }
        }
    }
}
