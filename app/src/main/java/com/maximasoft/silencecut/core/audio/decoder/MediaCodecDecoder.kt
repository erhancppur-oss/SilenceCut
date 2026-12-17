package com.maximasoft.silencecut.core.audio.decoder

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteOrder

/**
 * Hardware/software decoding with the platform's own MediaExtractor + MediaCodec:
 * MP3, AAC/M4A, WAV, OGG (Vorbis/Opus), AMR, FLAC… whatever the phone supports, with no native libraries.
 */
class MediaCodecDecoder : AudioDecoder {

    override fun probeDurationUs(file: File): Long {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val track = findAudioTrack(extractor)
            val format = extractor.getTrackFormat(track)
            return if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        } catch (e: UnsupportedAudioException) {
            throw e
        } catch (e: Exception) {
            throw UnsupportedAudioException("Cannot open: ${e.message}", e)
        } finally {
            extractor.release()
        }
    }

    override suspend fun decode(
        file: File,
        onFormat: (PcmFormat) -> Unit,
        onBlock: (pcm: ShortArray, frames: Int) -> Unit,
        onProgress: (Float) -> Unit,
    ) {
        val ctx = currentCoroutineContext()
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            try {
                extractor.setDataSource(file.path)
            } catch (e: Exception) {
                throw UnsupportedAudioException("Cannot open: ${e.message}", e)
            }
            val track = findAudioTrack(extractor)
            extractor.selectTrack(track)
            val inFormat = extractor.getTrackFormat(track)
            val mime = inFormat.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (inFormat.containsKey(MediaFormat.KEY_DURATION)) inFormat.getLong(MediaFormat.KEY_DURATION) else 0L
            // Ask for 16-bit; decoders that still give float are converted below.
            inFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)

            codec = try {
                MediaCodec.createDecoderByType(mime).also { it.configure(inFormat, null, null, 0); it.start() }
            } catch (e: Exception) {
                throw UnsupportedAudioException("No decoder for $mime", e)
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var target: PcmFormat? = null // what we promised the caller
            var srcChannels = 0
            var isFloat = false
            var out = ShortArray(16 * 1024)
            var lastProgress = -1f

            fun readFormat(f: MediaFormat) {
                srcChannels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                if (target == null) {
                    val t = PcmFormat(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), srcChannels.coerceIn(1, 2))
                    target = t
                    onFormat(t)
                }
            }

            while (!outputDone) {
                ctx.ensureActive()
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val time = extractor.sampleTime
                            codec.queueInputBuffer(inIndex, 0, size, time.coerceAtLeast(0), 0)
                            extractor.advance()
                            if (durationUs > 0) {
                                val p = (time.toFloat() / durationUs).coerceIn(0f, 1f)
                                if (p - lastProgress >= 0.005f) { lastProgress = p; onProgress(p) }
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> readFormat(codec.outputFormat)
                    outIndex >= 0 -> {
                        if (info.size > 0) {
                            if (target == null) readFormat(codec.getOutputFormat(outIndex))
                            val t = target!!
                            val buf = codec.getOutputBuffer(outIndex)!!
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            buf.order(ByteOrder.LITTLE_ENDIAN)
                            val samples = if (isFloat) info.size / 4 else info.size / 2
                            val frames = samples / srcChannels
                            val needed = frames * t.channels
                            if (out.size < needed) out = ShortArray(needed)
                            if (isFloat) {
                                val fb = buf.asFloatBuffer()
                                copyFrames(frames, srcChannels, t.channels, out) { i ->
                                    (fb.get(i) * 32767f).coerceIn(-32768f, 32767f).toInt()
                                }
                            } else {
                                val sb = buf.asShortBuffer()
                                if (srcChannels == t.channels) sb.get(out, 0, needed)
                                else copyFrames(frames, srcChannels, t.channels, out) { i -> sb.get(i).toInt() }
                            }
                            if (frames > 0) onBlock(out, frames)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            onProgress(1f)
        } catch (e: IllegalStateException) {
            throw UnsupportedAudioException("Decoding failed: ${e.message}", e)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    /** Copies interleaved frames from [src] channels to [dst] channels (mono mix-down or duplication). */
    private inline fun copyFrames(frames: Int, src: Int, dst: Int, out: ShortArray, sample: (Int) -> Int) {
        var o = 0
        for (f in 0 until frames) {
            val base = f * src
            if (dst == 1) {
                var sum = 0
                for (c in 0 until src) sum += sample(base + c)
                out[o++] = (sum / src).toShort()
            } else if (src == 1) {
                val v = sample(base).toShort()
                out[o++] = v; out[o++] = v
            } else {
                // stereo target, 2+ source channels: keep the first two (front left/right)
                out[o++] = sample(base).toShort()
                out[o++] = sample(base + 1).toShort()
            }
        }
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        throw UnsupportedAudioException("No audio track")
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
