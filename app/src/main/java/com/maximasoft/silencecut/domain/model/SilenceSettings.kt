package com.maximasoft.silencecut.domain.model

/** Ready-made modes: only the minimum gap length changes. */
enum class Preset(val minSilenceMs: Int) {
    LIGHT(1500),
    NORMAL(800),
    AGGRESSIVE(400),
}

/**
 * What counts as silence and how much of it is kept.
 *
 * @param thresholdDb windows quieter than this (dBFS RMS) are silent. Ignored when [autoThreshold] is on.
 * @param minSilenceMs only gaps at least this long are shortened.
 * @param paddingMs kept on both sides of every cut, so words never lose their first/last sound.
 * @param autoThreshold measure the background noise first and put the threshold just above it.
 */
data class SilenceSettings(
    val thresholdDb: Float = DEFAULT_THRESHOLD_DB,
    val minSilenceMs: Int = Preset.NORMAL.minSilenceMs,
    val paddingMs: Int = DEFAULT_PADDING_MS,
    val autoThreshold: Boolean = false,
) {
    companion object {
        const val DEFAULT_THRESHOLD_DB = -40f
        const val MIN_THRESHOLD_DB = -50f
        const val MAX_THRESHOLD_DB = -20f
        const val DEFAULT_PADDING_MS = 120
        const val MIN_SILENCE_RANGE_MIN = 200
        const val MIN_SILENCE_RANGE_MAX = 3000
        const val PADDING_RANGE_MAX = 400

        fun of(preset: Preset) = SilenceSettings(minSilenceMs = preset.minSilenceMs)
    }
}
