package com.maximasoft.silencecut.core.audio.analysis

import kotlin.math.log10
import kotlin.math.max

/**
 * Loudness envelope: RMS of the mono mix in fixed windows (default 10 ms), in dBFS.
 * Only one float per window is stored, so a 2-hour recording needs ~2.9 MB instead of ~1.3 GB of PCM.
 */
class RmsAnalyzer(sampleRate: Int, private val channels: Int, windowMs: Int = WINDOW_MS) {
    val windowFrames: Int = max(1, sampleRate * windowMs / 1000)

    private var levels = FloatArray(64 * 1024)
    private var count = 0
    private var sumSq = 0.0
    private var inWindow = 0

    /** Total frames (samples per channel) seen so far. */
    var totalFrames: Long = 0
        private set

    fun feed(pcm: ShortArray, frames: Int) {
        var i = 0
        for (f in 0 until frames) {
            val v: Double = if (channels == 1) {
                pcm[i++].toDouble()
            } else {
                var s = 0
                for (c in 0 until channels) s += pcm[i++]
                s.toDouble() / channels
            }
            sumSq += v * v
            if (++inWindow == windowFrames) closeWindow()
        }
        totalFrames += frames
    }

    /** Closes the last, partial window and returns one dBFS value per window. */
    fun finish(): FloatArray {
        if (inWindow > 0) closeWindow()
        return levels.copyOf(count)
    }

    private fun closeWindow() {
        val meanSq = sumSq / inWindow
        if (count == levels.size) levels = levels.copyOf(levels.size * 2)
        levels[count++] = toDb(meanSq)
        sumSq = 0.0
        inWindow = 0
    }

    companion object {
        const val WINDOW_MS = 10
        const val FLOOR_DB = -100f
        private const val FULL_SCALE_SQ = 32768.0 * 32768.0

        fun toDb(meanSq: Double): Float =
            if (meanSq <= 0.0) FLOOR_DB else max(FLOOR_DB, (10.0 * log10(meanSq / FULL_SCALE_SQ)).toFloat())
    }
}
