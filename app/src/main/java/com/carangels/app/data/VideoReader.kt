package com.carangels.app.data

import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Finds the moments of a video that show something new, and gives out its sound. Call from a background thread.
 *
 * A moment is stored like a page of a document. Its page number is its second plus one, see [page] and [second].
 */
class VideoReader(private val file: File) {
    val seconds: Int by lazy {
        MediaMetadataRetriever().use { video ->
            video.setDataSource(file.path)
            ((video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) / 1000).toInt()
        }
    }

    /** Calls [use] with every moment that differs from the one before, in order. It returns false to stop. */
    suspend fun moments(width: Int, use: suspend (second: Int, picture: Bitmap) -> Boolean) {
        MediaMetadataRetriever().use { video ->
            video.setDataSource(file.path)
            var before: IntArray? = null
            var lastKept = 0
            for (second in 0..seconds step step(seconds)) {
                val picture = video.getScaledFrameAtTime(second * 1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST, width, width) ?: continue
                val print = fingerprint(picture)
                // Someone who talks in front of a still camera gives a new moment every half minute, for the sound.
                if (before != null && !showsNew(before, print) && second - lastKept < LONGEST_MOMENT) continue
                before = print
                lastKept = second
                if (!use(second, picture)) return
            }
        }
    }

    /** The sound between two moments as a WAV file with one channel, or null when the video is silent. */
    fun sound(from: Int, until: Int): ByteArray? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            extractor.seekTo(from * 1_000_000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            decoder = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            decoder.configure(format, null, null, 0)
            decoder.start()
            val samples = decode(extractor, decoder, format, until * 1_000_000L)
            return if (samples.size < WAV_RATE || samples.maxOf { abs(it.toInt()) } < SILENT) null else wav(samples)
        } finally {
            runCatching { decoder?.stop() }
            decoder?.release()
            extractor.release()
        }
    }

    private fun decode(extractor: MediaExtractor, decoder: MediaCodec, format: MediaFormat, untilUs: Long): ShortArray {
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var float = false
        val out = ShortArray(WAV_RATE * LONGEST_SOUND)
        var written = 0
        var position = 0.0 // In samples of the output.
        val info = MediaCodec.BufferInfo()
        var fed = false
        var idle = 0
        while (written < out.size && idle < 200) {
            if (!fed) {
                val index = decoder.dequeueInputBuffer(5_000)
                if (index >= 0) {
                    val size = extractor.readSampleData(checkNotNull(decoder.getInputBuffer(index)), 0)
                    fed = size < 0 || extractor.sampleTime > untilUs
                    if (fed) decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    else {
                        decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val index = decoder.dequeueOutputBuffer(info, 5_000)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                rate = decoder.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                float = decoder.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) == AudioFormat.ENCODING_PCM_FLOAT
            }
            if (index < 0) {
                idle++
                continue
            }
            idle = 0
            val bytes = checkNotNull(decoder.getOutputBuffer(index)).order(ByteOrder.nativeOrder())
            val frames = info.size / (channels * if (float) 4 else 2)
            val step = WAV_RATE.toDouble() / rate
            for (frame in 0 until frames) {
                position += step
                // Averages the channels, and leaves out samples to get from 44,100 or 48,000 to 16,000 a second.
                while (written < position && written < out.size) out[written++] = mix(bytes, info.offset, frame, channels, float)
            }
            decoder.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        return out.copyOf(written)
    }

    private fun mix(bytes: ByteBuffer, offset: Int, frame: Int, channels: Int, float: Boolean): Short {
        var sum = 0f
        for (channel in 0 until channels) {
            val at = frame * channels + channel
            sum += if (float) bytes.getFloat(offset + at * 4) * Short.MAX_VALUE else bytes.getShort(offset + at * 2).toFloat()
        }
        return (sum / channels).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    companion object {
        /** The longest piece of sound a model listens to at once, in seconds. */
        const val LONGEST_SOUND = 30
        private const val LONGEST_MOMENT = 28
        private const val WAV_RATE = 16_000
        private const val MOST_MOMENTS = 60
        /** Average change in brightness, of 255, from which a picture is a new one. */
        private const val OTHER_PICTURE = 9

        /** A label or arrow that appears only changes a few parts of the picture. */
        private const val OTHER_PART = 16
        private const val CHANGED_PARTS = 4
        private const val SILENT = 300
        private const val SIDE = 12
        private const val BLOCK = 8

        fun page(second: Int) = second + 1

        fun second(page: Int) = (page - 1).coerceAtLeast(0)

        /** How a player shows the moment, such as "1:05". */
        fun clock(page: Int): String = second(page).let { "%d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) }

        /** Looks every three seconds, and less often in a long video. */
        fun step(seconds: Int) = maxOf(3, (seconds + MOST_MOMENTS - 1) / MOST_MOMENTS)

        /** A very small grey copy, to compare pictures. */
        private fun fingerprint(picture: Bitmap): IntArray {
            val side = SIDE * BLOCK
            val pixels = IntArray(side * side)
            Bitmap.createScaledBitmap(picture, side, side, true).copy(Bitmap.Config.ARGB_8888, false).getPixels(pixels, 0, side, 0, 0, side, side)
            val sums = IntArray(SIDE * SIDE)
            pixels.forEachIndexed { index, it ->
                sums[index / side / BLOCK * SIDE + index % side / BLOCK] += ((it shr 16 and 0xFF) * 3 + (it shr 8 and 0xFF) * 6 + (it and 0xFF)) / 10
            }
            return IntArray(sums.size) { sums[it] / (BLOCK * BLOCK) }
        }

        fun showsNew(before: IntArray, now: IntArray): Boolean {
            val changes = before.indices.map { abs(before[it] - now[it]) }
            return changes.average() >= OTHER_PICTURE || changes.count { it >= OTHER_PART } >= CHANGED_PARTS
        }

        fun wav(samples: ShortArray): ByteArray {
            val size = samples.size * 2
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                .put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16)
                .putShort(1).putShort(1).putInt(WAV_RATE).putInt(WAV_RATE * 2).putShort(2).putShort(16)
                .put("data".toByteArray()).putInt(size)
            val data = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
            samples.forEach(data::putShort)
            return ByteArrayOutputStream(44 + size).apply { write(header.array()); write(data.array()) }.toByteArray()
        }
    }
}
