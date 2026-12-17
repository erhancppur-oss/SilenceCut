package com.maximasoft.silencecut.core.audio.encoder

import com.maximasoft.silencecut.core.audio.decoder.PcmFormat
import java.io.File

/** Writes 16-bit PCM into a compressed file. Swappable like the decoder. */
interface AudioEncoder {
    /** File extension of what this encoder writes, without the dot. */
    val extension: String
    val mimeType: String

    /** Rough output bitrate (bits/s) for a format, used for the free-space check. */
    fun bitrateFor(format: PcmFormat): Int

    fun start(format: PcmFormat, output: File)
    /** Interleaved samples, [frames] per channel, starting at [offset] (in samples). Blocking. */
    fun write(pcm: ShortArray, offset: Int, frames: Int)
    /** Flushes, closes the file. */
    fun finish()
    /** Frees the codec without finishing (cancel/error). Safe to call more than once. */
    fun release()
}
