package com.gabribu.spitify.playback

import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Format
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

internal data class LivePcmSnapshot(
    val active: Boolean = false,
    val sampleRateHz: Int = 44_100,
    val rms: Float = 0f,
    val rtaBands: FloatArray = FloatArray(31),
    val waveform: FloatArray = FloatArray(128),
    val pitchMidi: Int? = null,
    val bpm: Int = 0, // 0 until real signal locks (NEVER hardcoded 120!)
    val exactBpm: Double = 0.0,
    val beatsPerBar: Int = 4, // 3 (3/4), 4 (4/4), or 6 (6/8)
    val firstBeatOffsetMs: Long = 0L,
    val tempoConfidence: Float = 0f,
    val timestampMs: Long = 0L,
    val meterLocked: Boolean = false,
)

/**
 * Real-time zero-permission ExoPlayer PCM analysis tap driven directly by decoded
 * audio frames inside `NativeProcessingAudioSink.handleBuffer(...)`.
 *
 * Computes:
 * - True multi-band onset/energy envelope synced to `presentationTimeUs`
 * - Multi-lag autocorrelation BPM (60-200 BPM, NO 120 BPM bias) with parabolic refinement
 * - Periodic accent meter classification (`3/4`, `4/4`, `6/8`) from real beat energy
 * - Exact `firstBeatOffsetMs` phase lock for sample-accurate AudioTrack PCM metronome
 * - 31-band spectrum (for real-time source detection) + autocorrelation pitch tracking
 */
internal object LivePcmAnalysisTap {
    private const val TAG = "SpitifyPcmTempo"
    private const val WINDOW_SAMPLES = 1_024
    private const val HOP_MS = 20L
    private const val MAX_HISTORY_FRAMES = 1_200 // ~24 seconds @ 20 ms
    private const val LOG_INTERVAL_MS = 2_000L

    // Log-spaced center frequencies (25 Hz .. 18 kHz) for 31-band Hann-windowed Goertzel extraction
    private val BAND_FREQS = floatArrayOf(
        25f, 32f, 40f, 50f, 63f, 80f, 100f, 125f, 160f, 200f,
        250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f, 2000f,
        2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 14000f, 16000f, 18000f,
    )

    private val HANN_WINDOW = FloatArray(WINDOW_SAMPLES) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (WINDOW_SAMPLES - 1)))).toFloat()
    }

    private val _snapshot = MutableStateFlow(LivePcmSnapshot())
    val snapshot: StateFlow<LivePcmSnapshot> = _snapshot.asStateFlow()

    private val lock = Any()
    private val monoRing = FloatArray(WINDOW_SAMPLES)
    private val analysisWindow = FloatArray(WINDOW_SAMPLES)
    private var ringWrite = 0
    private var ringCount = 0

    // Pre-allocated onset envelope history (timestamped on ExoPlayer's real presentation clock)
    private val onsetFlux = FloatArray(MAX_HISTORY_FRAMES)
    private val onsetBass = FloatArray(MAX_HISTORY_FRAMES)
    private val onsetTimeMs = LongArray(MAX_HISTORY_FRAMES)
    private var histStart = 0
    private var histCount = 0

    private val prevBands = FloatArray(31)
    private val rtaSmooth = FloatArray(31)
    private var lastEmitMs = Long.MIN_VALUE
    private var lastAnalyzeMs = Long.MIN_VALUE
    private var lastLogMs = 0L
    private var lastSampleRate = 44_100
    private var lastPresentationMs = Long.MIN_VALUE

    // Current locked real-time tempo estimate
    private var curExactBpm = 0.0
    private var curMeter = 4
    private var curFirstBeatMs = 0L
    private var curConfidence = 0f
    private var curMeterLocked = false
    private var pendingMeter = 4
    private var pendingMeterVotes = 0

    fun reset() {
        synchronized(lock) {
            ringWrite = 0
            ringCount = 0
            histStart = 0
            histCount = 0
            prevBands.fill(0f)
            rtaSmooth.fill(0f)
            lastEmitMs = Long.MIN_VALUE
            lastAnalyzeMs = Long.MIN_VALUE
            lastPresentationMs = Long.MIN_VALUE
            curExactBpm = 0.0
            curMeter = 4
            curFirstBeatMs = 0L
            curConfidence = 0f
            curMeterLocked = false
            pendingMeter = 4
            pendingMeterVotes = 0
            _snapshot.value = LivePcmSnapshot()
        }
    }

    /** Called read-only on ExoPlayer's playback thread via `buffer.duplicate()`. Zero blocking I/O. */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun observeBuffer(
        buffer: ByteBuffer,
        format: Format?,
        presentationTimeUs: Long,
    ) {
        if (format == null || !buffer.hasRemaining()) return
        val enc = format.pcmEncoding
        val channels = format.channelCount.coerceAtLeast(1)
        val sr = format.sampleRate.coerceAtLeast(8_000)
        if (enc != C.ENCODING_PCM_16BIT && enc != C.ENCODING_PCM_FLOAT) return

        val posMs = (presentationTimeUs / 1_000L).coerceAtLeast(0L)
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)

        synchronized(lock) {
            // Reset history cleanly on seek / track discontinuity
            if (lastPresentationMs != Long.MIN_VALUE && abs(posMs - lastPresentationMs) > 1_200L) {
                histStart = 0
                histCount = 0
                curExactBpm = 0.0
                curMeter = 4
                curConfidence = 0f
                curMeterLocked = false
                lastAnalyzeMs = Long.MIN_VALUE
            }
            lastPresentationMs = posMs
            lastSampleRate = sr

            // Push undecimated contiguous mono samples so Goertzel & pitch keep full Nyquist (22-24 kHz)
            val bytesPerSample = if (enc == C.ENCODING_PCM_FLOAT) 4 else 2
            val frameBytes = bytesPerSample * channels
            val totalFrames = dup.remaining() / frameBytes
            if (totalFrames <= 0) return

            val startFrame = max(0, totalFrames - WINDOW_SAMPLES)
            val basePos = dup.position()
            for (frame in startFrame until totalFrames) {
                val base = basePos + frame * frameBytes
                if (base + frameBytes > dup.limit()) break
                var mono = 0f
                for (ch in 0 until channels) {
                    val off = base + ch * bytesPerSample
                    mono += if (enc == C.ENCODING_PCM_FLOAT) {
                        dup.getFloat(off).coerceIn(-1f, 1f)
                    } else {
                        dup.getShort(off) / 32768f
                    }
                }
                mono /= channels
                monoRing[ringWrite] = mono
                ringWrite = (ringWrite + 1) % WINDOW_SAMPLES
                if (ringCount < WINDOW_SAMPLES) ringCount++
            }

            if (ringCount < WINDOW_SAMPLES / 2) return
            if (lastEmitMs != Long.MIN_VALUE && posMs - lastEmitMs < HOP_MS) return
            lastEmitMs = posMs

            val available = ringCount
            var rmsSq = 0f
            for (i in 0 until available) {
                val idx = (ringWrite - available + i + WINDOW_SAMPLES) % WINDOW_SAMPLES
                val s = monoRing[idx]
                analysisWindow[i] = s
                rmsSq += s * s
            }
            val rms = sqrt(rmsSq / available.coerceAtLeast(1)).coerceIn(0f, 1f)

            val wave = FloatArray(128)
            val decWave = max(1, available / 128)
            var outIdx = 0
            var wi = 0
            while (outIdx < 128 && wi < available) {
                wave[outIdx++] = analysisWindow[wi]
                wi += decWave
            }

            // Compute spectrum & pitch at TRUE audio sampleRate (no aliasing above 375 Hz!)
            val bands = computeGoertzelBands(analysisWindow, available, sr.toFloat())
            var flux = 0f
            var bassEnergy = 0f
            for (b in bands.indices) {
                val diff = max(0f, bands[b] - prevBands[b])
                val weight = when {
                    b <= 8 -> 1.9f // kick / sub-bass downbeat emphasis
                    b <= 16 -> 1.25f // snare / mid-body
                    else -> 0.85f
                }
                flux += diff * weight
                if (b <= 9) bassEnergy += bands[b]
                prevBands[b] = bands[b]
                rtaSmooth[b] = rtaSmooth[b] * 0.62f + bands[b] * 0.38f
            }
            bassEnergy /= 10f

            // Push onset sample into ring history
            val insertAt = (histStart + histCount) % MAX_HISTORY_FRAMES
            onsetFlux[insertAt] = flux
            onsetBass[insertAt] = bassEnergy
            onsetTimeMs[insertAt] = posMs
            if (histCount < MAX_HISTORY_FRAMES) {
                histCount++
            } else {
                histStart = (histStart + 1) % MAX_HISTORY_FRAMES
            }

            // Re-run multi-lag BPM & 3/4 vs 4/4 vs 6/8 meter inference every ~420 ms once >= 2.2s exists
            if (histCount >= 55 && (lastAnalyzeMs == Long.MIN_VALUE || posMs - lastAnalyzeMs >= 420L)) {
                lastAnalyzeMs = posMs
                solveTempoAndMeterLocked(posMs)
            }

            val pitchMidi = estimatePitchMidi(analysisWindow, available, sr.toFloat())
            _snapshot.value = LivePcmSnapshot(
                active = true,
                sampleRateHz = sr,
                rms = rms,
                rtaBands = rtaSmooth.copyOf(),
                waveform = wave,
                pitchMidi = pitchMidi,
                bpm = curExactBpm.roundToInt(),
                exactBpm = curExactBpm,
                beatsPerBar = curMeter,
                firstBeatOffsetMs = curFirstBeatMs,
                tempoConfidence = curConfidence,
                timestampMs = posMs,
                meterLocked = curMeterLocked,
            )
        }
    }

    private fun computeGoertzelBands(samples: FloatArray, count: Int, sr: Float): FloatArray {
        val out = FloatArray(31)
        if (count < 64) return out
        val nyquist = sr * 0.48f
        val winScale = (WINDOW_SAMPLES - 1).toFloat() / (count - 1).coerceAtLeast(1)
        for (b in 0 until 31) {
            val freq = BAND_FREQS[b].coerceAtMost(nyquist)
            val omega = (2.0 * PI * freq / sr).toFloat()
            val coeff = 2f * cos(omega)
            var s0 = 0f
            var s1 = 0f
            var s2 = 0f
            for (n in 0 until count) {
                val winIdx = (n * winScale).toInt().coerceIn(0, WINDOW_SAMPLES - 1)
                s0 = samples[n] * HANN_WINDOW[winIdx] + coeff * s1 - s2
                s2 = s1
                s1 = s0
            }
            val power = max(0f, s1 * s1 + s2 * s2 - coeff * s1 * s2)
            // Compensate Hann coherent gain (0.5) so band scale matches HybridInstrumentClassifier
            val mag = sqrt(power) / (count * 0.25f)
            out[b] = (mag * 4.2f).coerceIn(0f, 1.8f)
        }
        return out
    }

    private fun solveTempoAndMeterLocked(nowMs: Long) {
        val n = histCount
        if (n < 50) return
        val t0 = onsetTimeMs[histStart]
        val tEnd = onsetTimeMs[(histStart + n - 1) % MAX_HISTORY_FRAMES]
        val spanMs = (tEnd - t0).coerceAtLeast(0L)
        if (spanMs < 2_200L) return

        // Uniform 20 ms resampled onset & bass accent grids
        val stepMs = 20L
        val gSize = (spanMs / stepMs).toInt() + 1
        if (gSize < 100) return
        val grid = FloatArray(gSize)
        val bassGrid = FloatArray(gSize)
        var src = 0
        for (i in 0 until gSize) {
            val targetT = t0 + i * stepMs
            while (src + 1 < n && onsetTimeMs[(histStart + src + 1) % MAX_HISTORY_FRAMES] < targetT) src++
            val p1 = (histStart + src) % MAX_HISTORY_FRAMES
            val p2 = (histStart + minOf(n - 1, src + 1)) % MAX_HISTORY_FRAMES
            val dt = (onsetTimeMs[p2] - onsetTimeMs[p1]).coerceAtLeast(1L)
            val frac = ((targetT - onsetTimeMs[p1]).toFloat() / dt).coerceIn(0f, 1f)
            grid[i] = onsetFlux[p1] + (onsetFlux[p2] - onsetFlux[p1]) * frac
            bassGrid[i] = onsetBass[p1] + (onsetBass[p2] - onsetBass[p1]) * frac
        }

        // Remove mean & rectify so autocorrelation emphasizes genuine rhythmic attacks
        var mean = 0f
        for (v in grid) mean += v
        mean /= gSize
        var energyCheck = 0f
        for (i in 0 until gSize) {
            grid[i] = max(0f, grid[i] - mean * 0.85f)
            energyCheck += grid[i]
        }
        if (energyCheck < 1.0f) return

        // Multi-lag autocorrelation strictly across 60 - 200 BPM (NO 120 BPM bias!)
        val minLag = (60_000.0 / (200.0 * stepMs)).toInt().coerceAtLeast(2) // 15 frames = 200 BPM
        val maxLag = minOf((gSize * 0.48).toInt(), (60_000.0 / (60.0 * stepMs)).toInt()) // 50 frames = 60 BPM
        if (maxLag <= minLag + 2) return

        val scores = DoubleArray(maxLag + 1)
        var bestLag = minLag
        var bestScore = -1.0
        for (lag in minLag..maxLag) {
            var acc = 0.0
            val count = gSize - lag
            for (i in 0 until count) {
                acc += grid[i] * grid[i + lag]
            }
            val raw = acc / count.coerceAtLeast(1)
            scores[lag] = raw
            if (raw > bestScore) {
                bestScore = raw
                bestLag = lag
            }
        }
        if (bestScore <= 1e-6) return

        // Fold double-time subdivisions (> 138 BPM, e.g. 156 BPM eighth-note grid on a 78 BPM ballad)
        // back down to the true felt fundamental beat when the 2x lag is comparably strong.
        val rawCandidateBpm = 60_000.0 / (bestLag * stepMs)
        val subLagCenter = bestLag * 2
        if (rawCandidateBpm > 138.0 && subLagCenter <= maxLag) {
            var bestSubLag = subLagCenter
            var bestSubScore = -1.0
            val lo = (subLagCenter - 1).coerceAtLeast(minLag)
            val hi = (subLagCenter + 1).coerceAtMost(maxLag)
            for (sl in lo..hi) {
                if (scores[sl] > bestSubScore) {
                    bestSubScore = scores[sl]
                    bestSubLag = sl
                }
            }
            if (bestSubScore >= bestScore * 0.70) {
                bestLag = bestSubLag
                bestScore = bestSubScore
            }
        }

        var secondScore = 0.0
        for (lag in minLag..maxLag) {
            if (abs(lag - bestLag) >= 3 && scores[lag] > secondScore) {
                secondScore = scores[lag]
            }
        }

        // Parabolic sub-frame interpolation for exact floating-point BPM
        val refinedLag = if (bestLag in (minLag + 1) until maxLag) {
            val y1 = scores[bestLag - 1]
            val y2 = scores[bestLag]
            val y3 = scores[bestLag + 1]
            val denom = y1 - 2.0 * y2 + y3
            if (abs(denom) > 1e-9) (bestLag + (0.5 * (y1 - y3) / denom).coerceIn(-0.5, 0.5)) else bestLag.toDouble()
        } else {
            bestLag.toDouble()
        }

        val exactBpm = (60_000.0 / (refinedLag * stepMs)).coerceIn(60.0, 200.0)
        val beatPeriodMs = 60_000.0 / exactBpm
        val conf = (bestScore / (bestScore + secondScore + 1e-9)).toFloat().coerceIn(0f, 1f)

        // Exact phase lock on [0, beatPeriodMs) maximizing real onset + bass downbeat alignment
        val periodFrames = beatPeriodMs / stepMs
        val maxPhase = periodFrames.toInt().coerceAtLeast(1)
        var bestPhase = 0
        var bestPhaseVal = -1.0
        for (p in 0 until maxPhase) {
            var e = 0.0
            var k = 0
            while (true) {
                val idx = (p + k * periodFrames).roundToInt()
                if (idx >= gSize) break
                e += grid[idx] + bassGrid[idx] * 0.65
                k++
            }
            if (e > bestPhaseVal) {
                bestPhaseVal = e
                bestPhase = p
            }
        }
        val firstBeatAnchor = t0 + bestPhase * stepMs
        val firstBeatOffsetMs = ((firstBeatAnchor % beatPeriodMs) + beatPeriodMs).rem(beatPeriodMs).roundToLong()

        // True meter discrimination: 3/4 vs 4/4 vs 6/8 using periodic accent contrast over real beats
        val beatCount = ((gSize - bestPhase) / periodFrames).toInt()
        var chosenMeter = curMeter
        var meterLocked = false
        if (beatCount >= 6) {
            val beatAccents = FloatArray(beatCount) { k ->
                val idx = (bestPhase + k * periodFrames).roundToInt().coerceIn(0, gSize - 1)
                grid[idx] * 0.65f + bassGrid[idx] * 0.35f
            }
            fun meterContrast(m: Int): Double {
                if (beatAccents.size < m * 2) return -1.0
                var bestM = -1.0
                for (phase in 0 until m) {
                    var down = 0.0
                    var downN = 0
                    var other = 0.0
                    var otherN = 0
                    for (i in beatAccents.indices) {
                        if ((i - phase).mod(m) == 0) {
                            down += beatAccents[i]
                            downN++
                        } else {
                            other += beatAccents[i]
                            otherN++
                        }
                    }
                    if (downN > 0 && otherN > 0) {
                        val c = (down / downN) - (other / otherN)
                        if (c > bestM) bestM = c
                    }
                }
                return bestM
            }
            val c3 = meterContrast(3)
            val c4 = meterContrast(4)
            val c6 = if (exactBpm >= 112.0) meterContrast(6) else -1.0
            val rawMeter = when {
                c6 > c4 * 1.18 && c6 > c3 * 1.15 && c6 > 0.025 -> 6
                c3 > c4 * 1.08 && c3 > 0.015 -> 3
                else -> 4
            }
            if (!curMeterLocked) {
                chosenMeter = rawMeter
                pendingMeter = rawMeter
                pendingMeterVotes = 1
                meterLocked = true
            } else if (rawMeter == curMeter) {
                chosenMeter = curMeter
                pendingMeter = curMeter
                pendingMeterVotes = 0
                meterLocked = true
            } else {
                // Require 3 consecutive analyses favoring a different meter so 4/4 <-> 3/4 never flickers
                if (rawMeter == pendingMeter) {
                    pendingMeterVotes++
                } else {
                    pendingMeter = rawMeter
                    pendingMeterVotes = 1
                }
                if (pendingMeterVotes >= 3) {
                    chosenMeter = rawMeter
                    pendingMeterVotes = 0
                } else {
                    chosenMeter = curMeter
                }
                meterLocked = true
            }
        } else if (curExactBpm == 0.0 || abs(exactBpm - curExactBpm) > 18.0) {
            // Reset meter when BPM shifts across an octave or new track before enough beats accumulate
            chosenMeter = 4
            meterLocked = false
            pendingMeter = 4
            pendingMeterVotes = 0
        }

        curExactBpm = if (curExactBpm == 0.0 || abs(exactBpm - curExactBpm) > 12.0) {
            exactBpm
        } else {
            curExactBpm * 0.60 + exactBpm * 0.40
        }
        curMeter = chosenMeter
        curFirstBeatMs = firstBeatOffsetMs
        curConfidence = conf
        curMeterLocked = meterLocked

        if (nowMs - lastLogMs >= LOG_INTERVAL_MS) {
            lastLogMs = nowMs
            val meterLabel = if (curMeter == 6) "6/8" else "${curMeter}/4"
            Log.i(
                TAG,
                "PCM LOCK bpm=%.2f (%d) meter=%s locked=%b firstBeat=%dms conf=%.2f beats=%d".format(
                    curExactBpm,
                    curExactBpm.roundToInt(),
                    meterLabel,
                    curMeterLocked,
                    curFirstBeatMs,
                    curConfidence,
                    beatCount,
                ),
            )
        }
    }

    private fun estimatePitchMidi(samples: FloatArray, count: Int, sr: Float): Int? {
        if (count < 256) return null
        val minLag = (sr / 1_100f).toInt().coerceAtLeast(8)
        val maxLag = minOf(count / 2, (sr / 60f).toInt().coerceAtLeast(minLag + 8))
        var energy = 0f
        for (i in 0 until maxLag step 4) energy += samples[i] * samples[i]
        if (energy < 0.0008f) return null
        var coarseLag = -1
        var bestCorr = 0f
        for (lag in minLag until maxLag step 4) {
            var corr = 0f
            val limit = count - lag
            for (i in 0 until limit step 4) corr += samples[i] * samples[i + lag]
            if (corr > bestCorr) {
                bestCorr = corr
                coarseLag = lag
            }
        }
        if (coarseLag <= 0) return null
        var bestLag = coarseLag
        var bestFine = -1f
        val lo = (coarseLag - 3).coerceAtLeast(minLag)
        val hi = (coarseLag + 3).coerceAtMost(maxLag - 1)
        for (lag in lo..hi) {
            var corr = 0f
            val limit = count - lag
            for (i in 0 until limit step 2) corr += samples[i] * samples[i + lag]
            if (corr > bestFine) {
                bestFine = corr
                bestLag = lag
            }
        }
        val hz = sr / bestLag
        if (hz < 55f || hz > 1_200f) return null
        return (69.0 + 12.0 * log2(hz / 440.0)).roundToInt().coerceIn(28, 88)
    }
}
