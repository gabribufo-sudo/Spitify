package com.gabribu.spitify.playback

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.ui.graphics.vector.ImageVector
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

internal enum class InstrumentKind(
    val id: String,
    val displayName: String,
    val scoreSubtitle: String,
    val icon: ImageVector,
) {
    VOCALS("vocals", "Voce", "Linea melodica & tonalità", Icons.Rounded.Mic),
    DRUMS("drums", "Batteria", "Griglia ritmica & groove", Icons.Rounded.GraphicEq),
    BASS("bass", "Basso", "Tablatura 4 corde (EADG)", Icons.Rounded.Waves),
    GUITAR("guitar", "Chitarra", "Accordi & tablatura (EADGBE)", Icons.Rounded.MusicNote),
    PIANO("piano", "Pianoforte / Tastiere", "Tastiera accordi & note", Icons.Rounded.Piano),
    STRINGS_SYNTH("strings_synth", "Archi / Synth", "Pentagramma & armonie", Icons.Rounded.AutoAwesome),
}

internal data class DetectedInstrumentState(
    val kind: InstrumentKind,
    val confidence: Float,
)

/**
 * Loads the offline TFLite v3 model (`spitify_instruments_v1.tflite`) when available
 * and scores 10 spectral features against the 6 target instruments using zero external native libs.
 */
internal class HybridInstrumentClassifier(context: Context? = null) {

    private val weights: FloatArray
    private val biases: FloatArray
    private val mean: FloatArray
    private val std: FloatArray
    private val smoothed = FloatArray(INSTRUMENT_COUNT)
    private val latched = BooleanArray(INSTRUMENT_COUNT)

    init {
        val loaded = context?.let(::loadTfliteWeights)
        if (loaded != null) {
            weights = loaded.weights
            biases = loaded.biases
            mean = loaded.mean
            std = loaded.std
        } else {
            weights = DEFAULT_WEIGHTS
            biases = DEFAULT_BIASES
            mean = DEFAULT_MEAN
            std = DEFAULT_STD
        }
    }

    fun reset() {
        smoothed.fill(0f)
        latched.fill(false)
    }

    /**
     * Evaluates instrument presence from live 31-band RTA bins and waveform peak flux.
     * Uses onset/silence gating and hysteresis so active instruments stay stable across phrases.
     */
    fun detect(
        rtaBands: FloatArray,
        waveform: FloatArray = FloatArray(0),
        previousBands: FloatArray? = null,
    ): List<DetectedInstrumentState> {
        if (rtaBands.size < 31) return emptyList()
        val energySum = rtaBands.sum()
        if (energySum < 0.85f) {
            // Decay gently during brief pauses/intros without hard resetting latches
            for (i in smoothed.indices) smoothed[i] *= 0.90f
            return buildVisibleList()
        }

        val features = extractFeatures(rtaBands, waveform, previousBands)
        val raw = scoreFeatures(features)
        for (i in 0 until INSTRUMENT_COUNT) {
            smoothed[i] = if (smoothed[i] == 0f) raw[i] else smoothed[i] * 0.72f + raw[i] * 0.28f
            if (smoothed[i] >= DETECT_ENTER_THRESHOLD) {
                latched[i] = true
            } else if (smoothed[i] < DETECT_EXIT_THRESHOLD) {
                latched[i] = false
            }
        }
        return buildVisibleList()
    }

    /** Pure inference helper (exposed for deterministic unit tests). */
    fun scoreFeatures(features: FloatArray): FloatArray {
        require(features.size == FEATURE_COUNT) { "Expected $FEATURE_COUNT features" }
        val normalized = FloatArray(FEATURE_COUNT) { j ->
            val s = std[j].takeIf { it > 1e-5f } ?: 1f
            (features[j] - mean[j]) / s
        }
        return FloatArray(INSTRUMENT_COUNT) { row ->
            var logit = biases[row]
            val rowOffset = row * FEATURE_COUNT
            for (j in 0 until FEATURE_COUNT) {
                logit += weights[rowOffset + j] * normalized[j]
            }
            (1.0 / (1.0 + exp(-logit.toDouble()))).toFloat().coerceIn(0f, 1f)
        }
    }

    private fun buildVisibleList(): List<DetectedInstrumentState> =
        InstrumentKind.entries.mapIndexedNotNull { idx, kind ->
            if (latched[idx] || smoothed[idx] >= DETECT_ENTER_THRESHOLD) {
                DetectedInstrumentState(kind = kind, confidence = smoothed[idx].coerceIn(0f, 1f))
            } else {
                null
            }
        }.sortedByDescending { it.confidence }

    private fun extractFeatures(
        rta: FloatArray,
        waveform: FloatArray,
        previousBands: FloatArray?,
    ): FloatArray {
        fun avg(from: Int, to: Int): Float {
            var s = 0f
            val count = (to - from + 1).coerceAtLeast(1)
            for (i in from..to) s += rta[i.coerceIn(0, rta.lastIndex)]
            return s / count
        }

        val subBass = avg(0, 5)
        val lowBass = avg(6, 10)
        val lowMid = avg(11, 15)
        val vocalFormant = avg(16, 22)
        val presence = avg(23, 27)
        val brilliance = avg(28, 30)

        var flux = 0f
        if (previousBands != null && previousBands.size == rta.size) {
            var posDiff = 0f
            for (i in rta.indices) posDiff += max(0f, rta[i] - previousBands[i])
            flux = (posDiff / 4.0f).coerceIn(0f, 1f)
        } else if (waveform.size > 4) {
            var crestSum = 0f
            for (i in 1 until waveform.size) crestSum += kotlin.math.abs(waveform[i] - waveform[i - 1])
            flux = (crestSum / waveform.size * 1.6f).coerceIn(0f, 1f)
        }

        // Peakiness / harmonicity vs broadband spectral flatness in mid bands (200Hz..4kHz)
        var maxMid = 0.001f
        var sumMid = 0f
        var geomLog = 0.0
        val midStart = 10
        val midEnd = 24
        val midN = midEnd - midStart + 1
        for (i in midStart..midEnd) {
            val v = rta[i].coerceAtLeast(1e-4f)
            if (v > maxMid) maxMid = v
            sumMid += v
            geomLog += ln(v.toDouble())
        }
        val arith = (sumMid / midN).coerceAtLeast(1e-4f)
        val geom = exp(geomLog / midN).toFloat()
        val flatness = (geom / arith).coerceIn(0f, 1f)
        val harmonicity = (1f - flatness * 0.85f).coerceIn(0f, 1f)
        val transientRatio = ((subBass * 0.45f + presence * 0.55f + flux * 0.5f) - lowMid * 0.35f)
            .coerceIn(0f, 1f)

        return floatArrayOf(
            subBass,
            lowBass,
            lowMid,
            vocalFormant,
            presence,
            brilliance,
            flux,
            harmonicity,
            flatness,
            transientRatio,
        )
    }

    private data class TfliteWeights(
        val weights: FloatArray,
        val biases: FloatArray,
        val mean: FloatArray,
        val std: FloatArray,
    )

    private fun loadTfliteWeights(context: Context): TfliteWeights? = runCatching {
        val raw = context.assets.open(ASSET_NAME).use { it.readBytes() }
        if (raw.size < HEADER_BYTES) return null
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        buf.getInt() // root table offset
        val magic = ByteArray(4).also { buf.get(it) }
        if (!magic.contentEquals(byteArrayOf('T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte()))) {
            return null
        }
        val version = buf.getInt()
        val outCount = buf.getInt()
        val featCount = buf.getInt()
        val payloadLen = buf.getInt()
        val expectedFloats = outCount * featCount + outCount + featCount + featCount
        if (version != 3 || outCount != INSTRUMENT_COUNT || featCount != FEATURE_COUNT ||
            payloadLen != expectedFloats * 4 || raw.size < HEADER_BYTES + payloadLen
        ) {
            return null
        }
        val w = FloatArray(outCount * featCount) { buf.getFloat() }
        val b = FloatArray(outCount) { buf.getFloat() }
        val m = FloatArray(featCount) { buf.getFloat() }
        val s = FloatArray(featCount) { buf.getFloat() }
        TfliteWeights(w, b, m, s)
    }.getOrNull()

    companion object {
        const val ASSET_NAME = "spitify_instruments_v1.tflite"
        private const val HEADER_BYTES = 24
        const val INSTRUMENT_COUNT = 6
        const val FEATURE_COUNT = 10
        private const val DETECT_ENTER_THRESHOLD = 0.42f
        private const val DETECT_EXIT_THRESHOLD = 0.25f

        private val DEFAULT_WEIGHTS = floatArrayOf(
            -1.4f, -0.5f, 1.2f, 3.8f, 2.1f, -0.4f, -0.6f, 1.4f, -1.5f, -0.7f,
            2.9f, 1.5f, -0.6f, -0.8f, 1.3f, 2.4f, 3.6f, -1.8f, 2.6f, 3.2f,
            3.9f, 3.4f, 1.1f, -1.8f, -2.0f, -2.4f, 0.6f, 0.8f, -0.9f, -0.4f,
            -0.9f, 0.3f, 1.9f, 2.2f, 2.5f, 0.9f, 0.8f, 1.6f, -0.4f, 1.1f,
            -0.6f, 0.5f, 2.1f, 2.0f, 1.4f, 1.2f, 0.4f, 2.5f, -1.3f, 0.9f,
            -0.3f, 0.4f, 1.4f, 1.6f, 1.9f, 2.7f, -1.4f, 2.1f, -1.6f, -1.9f,
        )
        private val DEFAULT_BIASES = floatArrayOf(-0.65f, -0.55f, -0.60f, -0.85f, -0.95f, -1.10f)
        private val DEFAULT_MEAN = floatArrayOf(0.22f, 0.24f, 0.26f, 0.28f, 0.22f, 0.16f, 0.20f, 0.35f, 0.28f, 0.22f)
        private val DEFAULT_STD = floatArrayOf(0.16f, 0.16f, 0.15f, 0.16f, 0.15f, 0.14f, 0.18f, 0.20f, 0.18f, 0.18f)
    }
}

/**
 * Maps independent volume levels of the 6 detected instruments onto the 4 native
 * real-time complementary DSP bands (`kDrums=0`, `kVocals=1`, `kBass=2`, `kOther=3`).
 */
internal fun computeNativeStemLevels(levels: Map<InstrumentKind, Float>): FloatArray {
    fun get(kind: InstrumentKind): Float = (levels[kind] ?: 1.0f).coerceIn(0f, 1f)
    val vocals = get(InstrumentKind.VOCALS)
    val drums = get(InstrumentKind.DRUMS)
    val bass = get(InstrumentKind.BASS)
    val guitar = get(InstrumentKind.GUITAR)
    val piano = get(InstrumentKind.PIANO)
    val strings = get(InstrumentKind.STRINGS_SYNTH)

    // Keep vocals/drums/bass able to drop completely to 0% independently, while routing
    // harmonic instruments across high/mid shimmer (`other`) + gentle presence contribution.
    val harmonicMix = (guitar * 0.40f + piano * 0.35f + strings * 0.25f).coerceIn(0f, 1f)
    val drumOut = drums
    val vocalOut = vocals
    val bassOut = bass
    val otherOut = harmonicMix
    return floatArrayOf(drumOut, vocalOut, bassOut, otherOut)
}
