package com.maximasoft.silencecut.core.audio.encoder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.maximasoft.silencecut.core.audio.decoder.PcmFormat
import java.io.File
import java.nio.ByteOrder

/**
 * AAC-LC in an .m4a (MPEG-4) container, with the platform's MediaCodec + MediaMuxer.
 * Android has no built-in MP3 encoder, and AAC/M4A plays everywhere (WhatsApp, Drive, players).
 */
class AacM4aEncoder : AudioEncoder {
    override val extension = "m4a"
    override val mimeType = "audio/mp4"

    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var track = -1
    private var muxerStarted = false
    private var sampleRate = 44100
    private var channels = 1
    private var framesQueued = 0L
    private val info = MediaCodec.BufferInfo()

    override fun bitrateFor(format: PcmFormat): Int {
        val perChannel = if (format.sampleRate <= 16_000) 32_000 else 64_000
        return (perChannel * format.channels).coerceAtMost(128_000)
    }

    override fun start(format: PcmFormat, output: File) {
        sampleRate = format.sampleRate
        channels = format.channels
        val mf = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateFor(format))
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)
        }
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
            it.configure(mf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            it.start()
        }
        muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    }

    override fun write(pcm: ShortArray, offset: Int, frames: Int) {
        val c = codec ?: error("not started")
        var pos = offset
        var left = frames * channels
        while (left > 0) {
            val idx = c.dequeueInputBuffer(TIMEOUT_US)
            if (idx >= 0) {
                val buf = c.getInputBuffer(idx)!!
                buf.clear()
                val maxSamples = (buf.capacity() / 2) / channels * channels
                val n = minOf(left, maxSamples)
                buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, pos, n)
                c.queueInputBuffer(idx, 0, n * 2, ptsUs(), 0)
                framesQueued += n / channels
                pos += n
                left -= n
            }
            drain(endOfStream = false)
        }
    }

    override fun finish() {
        val c = codec ?: return
        while (true) {
            val idx = c.dequeueInputBuffer(TIMEOUT_US)
            if (idx >= 0) {
                c.queueInputBuffer(idx, 0, 0, ptsUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                break
            }
            drain(endOfStream = false)
        }
        drain(endOfStream = true)
        muxer?.stop()
        release()
    }

    override fun release() {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        runCatching { muxer?.release() }
        muxer = null
    }

    private fun ptsUs(): Long = framesQueued * 1_000_000L / sampleRate

    private fun drain(endOfStream: Boolean) {
        val c = codec ?: return
        while (true) {
            val idx = c.dequeueOutputBuffer(info, if (endOfStream) TIMEOUT_US else 0)
            when {
                idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(!muxerStarted) { "format changed twice" }
                    track = muxer!!.addTrack(c.outputFormat)
                    muxer!!.start()
                    muxerStarted = true
                }
                idx >= 0 -> {
                    val buf = c.getOutputBuffer(idx)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && muxerStarted) {
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        muxer!!.writeSampleData(track, buf, info)
                    }
                    c.releaseOutputBuffer(idx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
