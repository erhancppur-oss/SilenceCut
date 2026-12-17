package com.maximasoft.silencecut.core.audio.decoder

import java.io.File

/** Format of the PCM a decoder hands out: always 16-bit interleaved. */
data class PcmFormat(val sampleRate: Int, val channels: Int)

/**
 * Turns a compressed audio file into 16-bit PCM blocks.
 * The engine only talks to this interface, so the MediaCodec implementation can later be swapped
 * (e.g. for an FFmpeg-based one) without touching analysis or encoding.
 */
interface AudioDecoder {
    /** Container length in microseconds (0 if unknown). Throws [UnsupportedAudioException] when there is no audio track. */
    fun probeDurationUs(file: File): Long

    /**
     * Decodes the whole file, in order.
     *
     * @param onFormat called once, before the first block. The real format is only known after decoding
     *  starts (HE-AAC doubles the header's sample rate, for example).
     * @param onBlock interleaved samples in that format; [pcm] is reused after the call returns.
     *  `frames` = samples per channel. A channel-count change mid-stream is mixed back to the first one.
     * @param onProgress 0..1 by stream position.
     * Cancellation: the coroutine's job is checked between blocks.
     */
    suspend fun decode(
        file: File,
        onFormat: (PcmFormat) -> Unit,
        onBlock: (pcm: ShortArray, frames: Int) -> Unit,
        onProgress: (Float) -> Unit,
    )
}

class UnsupportedAudioException(message: String, cause: Throwable? = null) : Exception(message, cause)
