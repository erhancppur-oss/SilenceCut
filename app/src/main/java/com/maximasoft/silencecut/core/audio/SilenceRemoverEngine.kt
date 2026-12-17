package com.maximasoft.silencecut.core.audio

import com.maximasoft.silencecut.core.audio.analysis.CutPlan
import com.maximasoft.silencecut.core.audio.analysis.RmsAnalyzer
import com.maximasoft.silencecut.core.audio.analysis.Segment
import com.maximasoft.silencecut.core.audio.analysis.SilenceDetector
import com.maximasoft.silencecut.core.audio.decoder.AudioDecoder
import com.maximasoft.silencecut.core.audio.decoder.MediaCodecDecoder
import com.maximasoft.silencecut.core.audio.decoder.PcmFormat
import com.maximasoft.silencecut.core.audio.decoder.UnsupportedAudioException
import com.maximasoft.silencecut.core.audio.encoder.AacM4aEncoder
import com.maximasoft.silencecut.core.audio.encoder.AudioEncoder
import com.maximasoft.silencecut.domain.model.SilenceSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File

enum class Phase { ANALYZING, CUTTING }

sealed interface EngineState {
    /** [progress] is overall, 0..1 (analysis is the first ~45 %). */
    data class Working(val phase: Phase, val progress: Float) : EngineState
    data class Done(val report: EngineReport) : EngineState
}

data class EngineReport(
    val output: File,
    val originalMs: Long,
    val newMs: Long,
    val cutCount: Int,
    val thresholdDb: Float,
)

class NothingLeftException : Exception("The whole file is below the silence threshold")
class NotEnoughSpaceException(val neededBytes: Long) : Exception("Not enough free space")

/**
 * Removes pauses from a recording, entirely on the device, in two streaming passes:
 *
 * 1. **Analysis** – decode to PCM, keep only a 10 ms loudness envelope ([RmsAnalyzer]),
 *    then [SilenceDetector] turns it into the list of parts to keep.
 * 2. **Cutting** – decode again and hand only the kept frames to the encoder,
 *    with a 6 ms fade at every joint so cuts never click.
 *
 * Memory stays flat whatever the length (no full PCM in RAM), and cancelling the coroutine
 * stops both passes and deletes the half-written output.
 */
class SilenceRemoverEngine(
    private val decoder: AudioDecoder = MediaCodecDecoder(),
    private val encoderFactory: () -> AudioEncoder = { AacM4aEncoder() },
) {
    val outputExtension: String get() = encoderFactory().extension

    /** Same as [run], as a stream of states (latest progress wins, [EngineState.Done] is always delivered last). */
    fun process(input: File, output: File, settings: SilenceSettings): Flow<EngineState> = channelFlow {
        val report = run(input, output, settings) { phase, p -> trySend(EngineState.Working(phase, p)) }
        send(EngineState.Done(report))
    }.buffer(1, BufferOverflow.DROP_OLDEST).flowOn(Dispatchers.Default)

    suspend fun run(
        input: File,
        output: File,
        settings: SilenceSettings,
        onProgress: (Phase, Float) -> Unit,
    ): EngineReport = withContext(Dispatchers.Default) {
        // ---- Pass 1: loudness envelope ----
        var format: PcmFormat? = null
        var analyzer: RmsAnalyzer? = null
        decoder.decode(
            input,
            onFormat = { f -> format = f; analyzer = RmsAnalyzer(f.sampleRate, f.channels) },
            onBlock = { pcm, frames -> analyzer!!.feed(pcm, frames) },
            onProgress = { p -> onProgress(Phase.ANALYZING, p * ANALYSIS_SHARE) },
        )
        val fmt = format ?: throw UnsupportedAudioException("No audio decoded")
        val a = analyzer!!
        val levels = a.finish()
        val plan = SilenceDetector.plan(levels, a.windowFrames, a.totalFrames, fmt.sampleRate, settings)
        if (plan.keptFrames < fmt.sampleRate * MIN_OUTPUT_MS / 1000) throw NothingLeftException()

        // ---- Pass 2: write only what is kept ----
        val encoder = encoderFactory()
        val keptSeconds = plan.keptFrames / fmt.sampleRate
        val needed = keptSeconds * encoder.bitrateFor(fmt) / 8 + SPACE_MARGIN
        output.parentFile?.let { dir -> if (dir.usableSpace < needed) throw NotEnoughSpaceException(needed) }

        try {
            encoder.start(fmt, output)
            writeKept(input, fmt, plan, encoder) { p -> onProgress(Phase.CUTTING, ANALYSIS_SHARE + p * (1 - ANALYSIS_SHARE)) }
            encoder.finish()
        } catch (e: Throwable) {
            encoder.release()
            output.delete()
            throw if (e is CancellationException || e is UnsupportedAudioException) e
            else UnsupportedAudioException("Encoding failed: ${e.message}", e)
        }
        onProgress(Phase.CUTTING, 1f)

        EngineReport(
            output = output,
            originalMs = plan.totalFrames * 1000 / fmt.sampleRate,
            newMs = plan.keptFrames * 1000 / fmt.sampleRate,
            cutCount = plan.cutCount,
            thresholdDb = plan.thresholdDb,
        )
    }

    private suspend fun writeKept(
        input: File,
        fmt: PcmFormat,
        plan: CutPlan,
        encoder: AudioEncoder,
        onProgress: (Float) -> Unit,
    ) {
        val keep = plan.keep
        val ch = fmt.channels
        val fade = (fmt.sampleRate * FADE_MS / 1000).coerceAtLeast(1)
        var scratch = ShortArray(8 * 1024)
        var position = 0L // source frame index of the current block's first frame
        var seg = 0

        decoder.decode(
            input,
            onFormat = { f ->
                if (f != fmt) throw UnsupportedAudioException("Decoder gave a different format on the second pass")
            },
            onBlock = { pcm, frames ->
                val blockStart = position
                val blockEnd = position + frames
                while (seg < keep.size && keep[seg].end <= blockStart) seg++
                var s = seg
                while (s < keep.size && keep[s].start < blockEnd) {
                    val k = keep[s]
                    val from = maxOf(k.start, blockStart)
                    val to = minOf(k.end, blockEnd)
                    val n = (to - from).toInt()
                    if (n > 0) {
                        val src = ((from - blockStart) * ch).toInt()
                        if (scratch.size < n * ch) scratch = ShortArray(n * ch)
                        System.arraycopy(pcm, src, scratch, 0, n * ch)
                        applyFades(scratch, n, ch, from, k, plan.totalFrames, fade)
                        encoder.write(scratch, 0, n)
                    }
                    if (k.end <= blockEnd) s++ else break
                }
                seg = s
                position = blockEnd
            },
            onProgress = onProgress,
        )
    }

    /** Short linear fade-in after a cut and fade-out before one (not at the file's own start/end). */
    private fun applyFades(buf: ShortArray, frames: Int, ch: Int, firstFrame: Long, seg: Segment, total: Long, fade: Int) {
        val fadeIn = seg.start > 0
        val fadeOut = seg.end < total
        if (!fadeIn && !fadeOut) return
        for (i in 0 until frames) {
            val f = firstFrame + i
            var g = 1f
            if (fadeIn) {
                val d = f - seg.start
                if (d < fade) g = minOf(g, d.toFloat() / fade)
            }
            if (fadeOut) {
                val d = seg.end - 1 - f
                if (d < fade) g = minOf(g, d.toFloat() / fade)
            }
            if (g < 1f) for (c in 0 until ch) {
                val idx = i * ch + c
                buf[idx] = (buf[idx] * g).toInt().toShort()
            }
        }
    }

    private companion object {
        const val ANALYSIS_SHARE = 0.45f
        const val FADE_MS = 6
        const val MIN_OUTPUT_MS = 300
        const val SPACE_MARGIN = 5L * 1024 * 1024
    }
}
