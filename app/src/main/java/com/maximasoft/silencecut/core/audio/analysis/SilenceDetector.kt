package com.maximasoft.silencecut.core.audio.analysis

import com.maximasoft.silencecut.domain.model.SilenceSettings

/** Frames [start, end) of the source that end up in the output. */
data class Segment(val start: Long, val end: Long) {
    val length: Long get() = end - start
}

data class CutPlan(
    val keep: List<Segment>,
    val cutCount: Int,
    val totalFrames: Long,
    val thresholdDb: Float,
) {
    val keptFrames: Long = keep.sumOf { it.length }
}

/**
 * Pure logic (no Android), unit tested: from the loudness envelope to the list of parts to keep.
 *
 * 1. A window is silent when its RMS is under the threshold.
 * 2. Very short loud blips (≤ 20 ms: a click, a tap) inside a pause don't break it.
 * 3. A pause that lasts at least `minSilenceMs` is cut, except `paddingMs` on each side,
 *    so speech keeps its natural breath and no word loses its first or last sound.
 */
object SilenceDetector {
    private const val BRIDGE_WINDOWS = 3
    private const val MIN_CUT_MS = 20

    fun plan(
        levels: FloatArray,
        windowFrames: Int,
        totalFrames: Long,
        sampleRate: Int,
        settings: SilenceSettings,
    ): CutPlan {
        val threshold = if (settings.autoThreshold) estimateThreshold(levels) else settings.thresholdDb
        val minSilence = msToFrames(settings.minSilenceMs, sampleRate)
        val pad = msToFrames(settings.paddingMs, sampleRate)
        val minCut = msToFrames(MIN_CUT_MS, sampleRate)

        val cuts = ArrayList<Segment>()
        for (run in silentRuns(levels, threshold)) {
            val start = run.first.toLong() * windowFrames
            val end = minOf(run.last.toLong() * windowFrames + windowFrames, totalFrames)
            if (end - start < minSilence) continue
            val cutStart = start + pad
            val cutEnd = end - pad
            if (cutEnd - cutStart >= minCut) cuts += Segment(cutStart, cutEnd)
        }

        val keep = ArrayList<Segment>(cuts.size + 1)
        var pos = 0L
        for (c in cuts) {
            if (c.start > pos) keep += Segment(pos, c.start)
            pos = c.end
        }
        if (pos < totalFrames) keep += Segment(pos, totalFrames)
        return CutPlan(keep, cuts.size, totalFrames, threshold)
    }

    /** Runs of silent windows (inclusive index ranges), with short loud blips bridged. */
    internal fun silentRuns(levels: FloatArray, threshold: Float): List<IntRange> {
        val runs = ArrayList<IntRange>()
        var i = 0
        val n = levels.size
        while (i < n) {
            if (levels[i] >= threshold) { i++; continue }
            val start = i
            var end = i // last silent index
            var j = i + 1
            while (j < n) {
                if (levels[j] < threshold) { end = j; j++; continue }
                // loud window: look ahead, bridge only if silence resumes quickly
                var k = j
                while (k < n && k - j < BRIDGE_WINDOWS && levels[k] >= threshold) k++
                if (k < n && k - j < BRIDGE_WINDOWS && levels[k] < threshold) { j = k; continue }
                break
            }
            runs += start..end
            i = end + 1
        }
        return runs
    }

    /**
     * Noise-floor based threshold: the 5th percentile of all windows (the room/hiss level in pauses)
     * plus 10 dB, kept between -50 and -30 dB so speech is never treated as silence.
     */
    fun estimateThreshold(levels: FloatArray): Float {
        if (levels.isEmpty()) return SilenceSettings.DEFAULT_THRESHOLD_DB
        val sorted = levels.copyOf().also { it.sort() }
        val floor = sorted[(sorted.size * 0.05).toInt().coerceAtMost(sorted.size - 1)]
        return (floor + 10f).coerceIn(SilenceSettings.MIN_THRESHOLD_DB, -30f)
    }

    private fun msToFrames(ms: Int, sampleRate: Int): Long = ms.toLong() * sampleRate / 1000
}
