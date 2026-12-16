/*
 * Copyright (C) 2026 Spitify Authors (https://github.com/Gabribu/Spitify)
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of Spitify.
 *
 * Spitify is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Spitify is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Spitify. If not, see <https://www.gnu.org/licenses/>.
 */

package com.gabribu.core.analysis

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interface for providing the currently playing track info to the analyzer.
 */
interface TrackProvider {
    val currentTrack: TrackInfo?
    
    data class TrackInfo(
        val artist: String,
        val title: String,
    )
}

/**
 * Interface for accessing downloaded track files.
 */
interface DownloadedTrackProvider {
    fun findTrackFile(artist: String, title: String): File?
}

/**
 * Internal track analyzer for offline analysis of downloaded tracks.
 * Decodes local audio files to extract precise onset/beat positions,
 * BPM curve over time, rhythm stability metrics, and instrument stem levels.
 */
class InternalTrackAnalyzer(
    private val context: Context,
    private val trackProvider: TrackProvider,
    private val downloadedTrackProvider: DownloadedTrackProvider,
) {

    data class TrackAnalysisResult(
        val bpm: Int,
        val firstBeatOffsetMs: Long,
        val beatsPerBar: Int,
        val confidence: Float,
        val key: String? = null,
        val keyConfidence: Float = 0f,
        val onsetPositionsMs: List<Long> = emptyList(),
        val bpmCurve: List<Pair<Long, Float>> = emptyList(), // (positionMs, bpm)
        val rhythmStability: Float = 0f, // 0-1, higher = more stable
        val averageDeviationMs: Float = 0f, // Average deviation from grid in ms
        // Instrument stem levels (0.0 - 1.0) from spectral analysis
        val drumsLevel: Float = 0.85f,
        val vocalsLevel: Float = 0.85f,
        val bassLevel: Float = 0.85f,
        val otherLevel: Float = 0.85f,
    )

    /**
     * Analyzes the currently playing track if it's a downloaded local file.
     * Returns null if the track is not downloaded or analysis fails.
     */
    suspend fun analyzeCurrentTrack(): TrackAnalysisResult? {
        val currentTrack = trackProvider.currentTrack
            ?: return null

        // Check if this track is downloaded locally
        val file = downloadedTrackProvider.findTrackFile(currentTrack.artist, currentTrack.title)
            ?: return null

        if (!file.exists() || !file.canRead()) return null

        return withContext(Dispatchers.IO) {
            // Add 30-second timeout for the entire analysis
            withTimeoutOrNull(30_000) {
                analyzeAudioFile(file)
            } ?: run {
                // Timeout occurred
                null
            }
        }
    }

    /**
     * Analyzes a local audio file and extracts detailed rhythm information.
     * Limits analysis to first 30 seconds for performance.
     */
    private fun analyzeAudioFile(file: File): TrackAnalysisResult? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val pcm = ArrayList<Float>(48_000 * 30) // Up to 30 seconds at 48kHz
        return try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime).also { it.configure(inputFormat, null, null, 0); it.start() }
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var sampleCount = 0
            val maxSamples = 48_000 * 30 // 30 seconds max
            while (!outputDone && sampleCount < maxSamples) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val buffer = codec.getInputBuffer(inputIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outputIndex >= 0) {
                    val buffer = codec.getOutputBuffer(outputIndex)!!
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    while (buffer.remaining() >= 2) {
                        val value = buffer.short.toInt() / 32768f
                        pcm.add(value)
                        sampleCount++
                    }
                    codec.releaseOutputBuffer(outputIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }

            if (pcm.size < 48_000 * 5) return null // Need at least 5 seconds

            // Compute spectral analysis for instrument detection
            val sampleRate = 48_000
            val hop = 960 // 20ms at 48kHz
            val fftSize = 512
            val window = FloatArray(fftSize) { i -> (0.5f * (1f - cos((2f * PI * i / (fftSize - 1)).toFloat()))).toFloat() }
            val real = FloatArray(fftSize)
            val imag = FloatArray(fftSize)
            var previousMag = FloatArray(fftSize / 2)
            val flux = ArrayList<Float>()
            val bandFluxSums = Array(4) { ArrayList<Float>() } // [drums, vocals, bass, other]
            val bandRanges = listOf(
                20..200,    // Bass/Sub-bass
                200..2000,  // Vocals/Mid
                2000..8000, // Drums/Presence
                8000..16000 // Other/High
            ).map { range ->
                val rangeStart = range.start.toDouble()
                val rangeEnd = range.endInclusive.toDouble()
                IntArray(fftSize / 2) { bin ->
                    val hz = bin.toDouble() * sampleRate / fftSize
                    if (hz in rangeStart..rangeEnd) 1 else 0
                }
            }
            val maxFrames = minOf((pcm.size - fftSize) / hop, 1500)

            for ((frameIdx, start) in (0 until pcm.size - fftSize step hop).withIndex()) {
                if (frameIdx >= maxFrames) break
                // Apply window
                for (i in 0 until fftSize) {
                    real[i] = pcm[start + i] * window[i]
                    imag[i] = 0f
                }
                // DFT
                val mag = FloatArray(fftSize / 2)
                for (k in 0 until fftSize / 2) {
                    var re = 0f
                    var im = 0f
                    for (n in 0 until fftSize) {
                        val angle = (-2f * PI * k * n / fftSize).toFloat()
                        re += real[n] * cos(angle).toFloat()
                        im -= real[n] * sin(angle).toFloat()
                    }
                    mag[k] = sqrt(re * re + im * im)
                }
                // Spectral flux per band
                var totalFlux = 0f
                var currentPreviousMag = previousMag
                for (band in 0..3) {
                    var bandFlux = 0f
                    for (bin in 0 until mag.size) {
                        if (bandRanges[band][bin] == 1 && bin < currentPreviousMag.size) {
                            bandFlux += max(0f, mag[bin] - currentPreviousMag[bin])
                        }
                    }
                    bandFluxSums[band] += bandFlux
                    totalFlux += bandFlux
                }
                previousMag = mag.copyOf()
                flux += totalFlux
            }

            // Compute BPM from flux autocorrelation
            val fluxArray = flux.toFloatArray()
            val smoothedFlux = smoothFlux(fluxArray)
            val bpm = estimateBpmFromFlux(smoothedFlux, hop, sampleRate)
            val (beatsPerBar, firstBeatOffsetMs) = estimateMeterAndOffset(smoothedFlux, hop, sampleRate, bpm)

            // Detect onsets from flux peaks
            val onsetFrames = (1 until smoothedFlux.lastIndex).filter { i ->
                smoothedFlux[i] > smoothedFlux[i - 1] && smoothedFlux[i] >= smoothedFlux[i + 1] && smoothedFlux[i] > smoothedFlux.average() * 1.5
            }
            val onsetPositions = onsetFrames.map { it.toLong() * hop * 1000 / sampleRate } // Convert to ms

            // Compute BPM curve over time using sliding window autocorrelation
            val bpmCurve = computeBpmCurve(smoothedFlux, hop, sampleRate)

            // Compute instrument levels from band energy
            val totalEnergy = bandFluxSums.map { it.sum() }.sum()
            val drumsLevel = if (totalEnergy > 0) (bandFluxSums[2].sum() / totalEnergy).coerceIn(0.3f, 1f) else 0.7f
            val vocalsLevel = if (totalEnergy > 0) (bandFluxSums[1].sum() / totalEnergy).coerceIn(0.3f, 1f) else 0.7f
            val bassLevel = if (totalEnergy > 0) (bandFluxSums[0].sum() / totalEnergy).coerceIn(0.3f, 1f) else 0.7f
            val otherLevel = if (totalEnergy > 0) (bandFluxSums[3].sum() / totalEnergy).coerceIn(0.3f, 1f) else 0.7f

            // Estimate key from chroma
            val keyResult = estimateKeyFromPcm(pcm, sampleRate, hop)

            TrackAnalysisResult(
                bpm = bpm,
                firstBeatOffsetMs = firstBeatOffsetMs,
                beatsPerBar = beatsPerBar,
                confidence = 0.95f,
                key = keyResult?.first,
                keyConfidence = keyResult?.second ?: 0.7f,
                onsetPositionsMs = onsetPositions,
                bpmCurve = bpmCurve,
                rhythmStability = computeRhythmStability(smoothedFlux, hop, sampleRate, bpm),
                drumsLevel = drumsLevel,
                vocalsLevel = vocalsLevel,
                bassLevel = bassLevel,
                otherLevel = otherLevel,
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun smoothFlux(flux: FloatArray): FloatArray {
        val smoothed = FloatArray(flux.size)
        for (i in flux.indices) {
            val from = max(0, i - 2)
            val to = min(flux.lastIndex, i + 2)
            var sum = 0f
            for (j in from..to) sum += flux[j]
            smoothed[i] = sum / (to - from + 1)
        }
        val mean = smoothed.average().toFloat()
        for (i in smoothed.indices) smoothed[i] = max(0f, smoothed[i] - mean)
        return smoothed
    }

    private fun estimateBpmFromFlux(flux: FloatArray, hop: Int, sampleRate: Int): Int {
        val minLag = (60_000.0 / (220 * 20.0)).toInt().coerceAtLeast(1)
        val maxLag = (60_000.0 / (50 * 20.0)).toInt().coerceAtMost(flux.size / 2)
        var bestLag = minLag
        var bestScore = 0.0
        var secondScore = 0.0
        for (lag in minLag..maxLag) {
            var score = 0.0
            for (i in 0 until flux.size - lag) score += flux[i] * flux[i + lag]
            if (score > bestScore) {
                secondScore = bestScore
                bestScore = score
                bestLag = lag
            } else if (score > secondScore) secondScore = score
        }
        return (60_000.0 / (bestLag * 20.0)).toInt().coerceIn(50, 220)
    }

    private fun estimateMeterAndOffset(flux: FloatArray, hop: Int, sampleRate: Int, bpm: Int): Pair<Int, Long> {
        val beatIntervalMs = 60_000.0 / bpm
        val beatFrames = (beatIntervalMs / (hop * 1000.0 / sampleRate)).toInt().coerceAtLeast(1)
        val onsetFrames = (1 until flux.lastIndex).filter { i ->
            flux[i] > flux[i - 1] && flux[i] >= flux[i + 1] && flux[i] > flux.average() * 1.5
        }
        val firstBeatFrame = onsetFrames.firstOrNull() ?: 0
        val firstBeatOffsetMs = (firstBeatFrame.toLong() * hop * 1000 / sampleRate)

        // Infer meter from beat strength pattern
        var bestMeter = 4
        var bestScore = 0.0
        for (meter in 2..12) {
            var score = 0.0
            var count = 0
            for (barStart in 0 until onsetFrames.size - meter step meter) {
                val barOnsets = onsetFrames.subList(barStart, min(barStart + meter, onsetFrames.size))
                if (barOnsets.isNotEmpty()) {
                    score += flux[barOnsets.first()] - barOnsets.drop(1).map { flux[it] }.average()
                    count++
                }
            }
            if (count > 0 && score / count > bestScore) {
                bestScore = score / count
                bestMeter = meter
            }
        }
        return Pair(bestMeter, firstBeatOffsetMs)
    }

    private fun computeRhythmStability(flux: FloatArray, hop: Int, sampleRate: Int, bpm: Int): Float {
        val beatIntervalMs = 60_000.0 / bpm
        val onsetFrames = (1 until flux.lastIndex).filter { i ->
            flux[i] > flux[i - 1] && flux[i] >= flux[i + 1] && flux[i] > flux.average() * 1.5
        }
        if (onsetFrames.size < 4) return 0.5f
        val deviations = mutableListOf<Float>()
        var prevOnset: Long? = null
        for (onset in onsetFrames) {
            val onsetMs = onset.toLong() * hop * 1000 / sampleRate
            prevOnset?.let { prev ->
                val interval = onsetMs - prev
                val expectedBeats = (interval / beatIntervalMs).roundToInt().coerceAtLeast(1)
                val expectedInterval = expectedBeats * beatIntervalMs
                val deviation = abs(interval - expectedInterval).toFloat()
                deviations.add(deviation)
            }
            prevOnset = onsetMs
        }
        if (deviations.isEmpty()) return 0.5f
        val avgDeviation = deviations.average().toFloat()
        return (1.0 - (avgDeviation / beatIntervalMs).coerceIn(0.0, 1.0)).toFloat()
    }

    private fun computeBpmCurve(flux: FloatArray, hop: Int, sampleRate: Int): List<Pair<Long, Float>> {
        val windowFrames = 250 // ~5 seconds at 20ms hop
        val stepFrames = 50 // ~1 second step
        val curve = ArrayList<Pair<Long, Float>>()
        val minLag = (60_000.0 / (220 * 20.0)).toInt().coerceAtLeast(1)
        val maxLag = (60_000.0 / (50 * 20.0)).toInt().coerceAtMost(flux.size / 2)
        for (start in 0 until flux.size - windowFrames step stepFrames) {
            val window = flux.copyOfRange(start, start + windowFrames)
            if (window.size < windowFrames / 2) break
            var bestLag = minLag
            var bestScore = 0.0
            for (lag in minLag..maxLag) {
                var score = 0.0
                for (i in 0 until window.size - lag) score += window[i] * window[i + lag]
                if (score > bestScore) {
                    bestScore = score
                    bestLag = lag
                }
            }
            val bpm = (60_000.0 / (bestLag * 20.0)).coerceIn(50.0, 220.0).toFloat()
            val positionMs = (start.toLong() * hop * 1000 / sampleRate)
            curve.add(positionMs to bpm)
        }
        return curve
    }

    private fun estimateKeyFromPcm(pcm: List<Float>, sampleRate: Int, hop: Int): Pair<String, Float>? {
        val fftSize = 512
        val window = FloatArray(fftSize) { i -> (0.5f * (1f - cos((2f * PI * i / (fftSize - 1)).toFloat()))).toFloat() }
        val real = FloatArray(fftSize)
        val imag = FloatArray(fftSize)
        val pitchClassOfBin = IntArray(fftSize / 2) { bin ->
            val hz = bin.toDouble() * sampleRate / fftSize
            if (hz < 65.0 || hz > 2_100.0) -1 else ((12.0 * log2(hz / 440.0)).roundToInt() + 9).mod(12)
        }
        val chromaSum = DoubleArray(12)
        var frameCount = 0
        val maxFrames = minOf((pcm.size - fftSize) / hop, 1500)

        for (start in 0 until pcm.size - fftSize step hop) {
            if (frameCount >= maxFrames) break
            for (i in 0 until fftSize) {
                real[i] = pcm[start + i] * window[i]
                imag[i] = 0f
            }
            val frameChroma = DoubleArray(12)
            for (k in 0 until fftSize / 2) {
                var re = 0f
                var im = 0f
                for (n in 0 until fftSize) {
                    val angle = (-2f * PI * k * n / fftSize).toFloat()
                    re += real[n] * cos(angle).toFloat()
                    im -= real[n] * sin(angle).toFloat()
                }
                val mag = sqrt(re * re + im * im)
                val pc = pitchClassOfBin[k]
                if (pc >= 0) frameChroma[pc] += mag
            }
            val total = frameChroma.sum()
            if (total > 1e-3) {
                for (i in 0..11) chromaSum[i] += frameChroma[i] / total
                frameCount++
            }
        }
        if (frameCount == 0) return null
        for (i in 0..11) chromaSum[i] /= frameCount
        if (chromaSum.sum() <= 0.0) return null

        val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
        val CAMELOT_MAJOR = arrayOf("8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B")
        val CAMELOT_MINOR = arrayOf("5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A")

        data class Candidate(val code: String, val score: Double)
        val candidates = (0 until 12).flatMap { tonic ->
            listOf(false, true).mapNotNull { minor ->
                val profile = if (minor) MINOR else MAJOR
                val rotated = DoubleArray(12) { pc -> profile[(pc - tonic).mod(12)] }
                val code = if (minor) CAMELOT_MINOR[tonic] else CAMELOT_MAJOR[tonic]
                Candidate(code, pearson(chromaSum, rotated))
            }
        }.sortedByDescending { it.score }
        val best = candidates.first()
        val number = best.code.dropLast(1)
        val rival = candidates.firstOrNull { it.code.dropLast(1) != number } ?: return null
        val confidence = if (best.score < 0.45) 0.0 else ((best.score - rival.score) / 0.1).coerceIn(0.0, 1.0)
        return best.code to confidence.toFloat()
    }

    private fun pearson(a: DoubleArray, b: DoubleArray): Double {
        val meanA = a.average()
        val meanB = b.average()
        var numerator = 0.0
        var sumA = 0.0
        var sumB = 0.0
        for (i in a.indices) {
            val da = a[i] - meanA
            val db = b[i] - meanB
            numerator += da * db
            sumA += da * da
            sumB += db * db
        }
        val denominator = sqrt(sumA * sumB)
        return if (denominator == 0.0) 0.0 else numerator / denominator
    }

    companion object {
        fun makeDownloadKey(artist: String, title: String): String {
            return "${normalize(artist)}_${normalize(title)}"
        }

        private fun normalize(s: String): String {
            return s.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
        }
    }
}