package com.maximasoft.silencecut

import com.maximasoft.silencecut.core.audio.analysis.RmsAnalyzer
import com.maximasoft.silencecut.core.audio.analysis.Segment
import com.maximasoft.silencecut.core.audio.analysis.SilenceDetector
import com.maximasoft.silencecut.domain.model.SilenceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SilenceDetectorTest {
    private val sr = 1000 // 1 frame = 1 ms keeps the numbers readable
    private val win = 10  // 10 ms windows

    /** Builds an envelope from (durationMs, loud?) parts. */
    private fun env(vararg parts: Pair<Int, Boolean>): FloatArray =
        parts.flatMap { (ms, loud) -> List(ms / win) { if (loud) -20f else -70f } }.toFloatArray()

    @Test
    fun longPauseIsCutKeepingPadding() {
        val levels = env(1000 to true, 2000 to false, 1000 to true)
        val plan = SilenceDetector.plan(levels, win, 4000, sr, SilenceSettings(minSilenceMs = 800, paddingMs = 120))
        assertEquals(1, plan.cutCount)
        assertEquals(listOf(Segment(0, 1120), Segment(2880, 4000)), plan.keep)
        assertEquals(4000L - 1760, plan.keptFrames)
    }

    @Test
    fun shortPauseIsKept() {
        val levels = env(1000 to true, 500 to false, 1000 to true)
        val plan = SilenceDetector.plan(levels, win, 2500, sr, SilenceSettings(minSilenceMs = 800))
        assertEquals(0, plan.cutCount)
        assertEquals(listOf(Segment(0, 2500)), plan.keep)
    }

    @Test
    fun aggressiveCutsShortPause() {
        val levels = env(1000 to true, 500 to false, 1000 to true)
        val plan = SilenceDetector.plan(levels, win, 2500, sr, SilenceSettings(minSilenceMs = 400, paddingMs = 80))
        assertEquals(1, plan.cutCount)
        assertEquals(2500L - 340, plan.keptFrames)
    }

    @Test
    fun shortClickDoesNotSplitPause() {
        val levels = env(1000 to true, 600 to false, 20 to true, 600 to false, 1000 to true)
        val plan = SilenceDetector.plan(levels, win, 3220, sr, SilenceSettings(minSilenceMs = 800, paddingMs = 100))
        assertEquals(1, plan.cutCount)
    }

    @Test
    fun leadingAndTrailingSilenceAreTrimmed() {
        val levels = env(3000 to false, 1000 to true, 3000 to false)
        val plan = SilenceDetector.plan(levels, win, 7000, sr, SilenceSettings(minSilenceMs = 800, paddingMs = 120))
        assertEquals(2, plan.cutCount)
        assertEquals(listOf(Segment(0, 120), Segment(2880, 4120), Segment(6880, 7000)), plan.keep)
    }

    @Test
    fun autoThresholdSitsAboveNoiseFloor() {
        val levels = env(2000 to false, 8000 to true) // noise at -70 dB
        val t = SilenceDetector.estimateThreshold(levels)
        assertEquals(-50f, t) // -70 + 10 clamped to -50
        val noisy = FloatArray(1000) { if (it % 3 == 0) -45f else -18f }
        val t2 = SilenceDetector.estimateThreshold(noisy)
        assertTrue(t2 > -45f && t2 <= -30f)
    }

    @Test
    fun rmsOfFullScaleSquareIsZeroDb() {
        val a = RmsAnalyzer(sampleRate = 1000, channels = 1)
        val pcm = ShortArray(100) { if (it % 2 == 0) 32767 else -32767 }
        a.feed(pcm, 100)
        val levels = a.finish()
        assertEquals(10, levels.size)
        assertTrue(levels.all { it > -0.01f })
    }
}
