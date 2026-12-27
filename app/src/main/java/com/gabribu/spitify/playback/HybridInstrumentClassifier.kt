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
import kotlin.math.exp
import kotlin.math.max

/**
 * Full catalog of real acoustic, orchestral, band, electronic, and vocal sources.
 * Sources are shown strictly when confirmed by MusicBrainz credits, verified track/artist
 * context, or unmistakable real-time PCM spectral signatures (never invented arbitrarily).
 */
internal enum class InstrumentKind(
    val id: String,
    val displayName: String,
    val shortName: String,
    val scoreSubtitle: String,
    val icon: ImageVector,
    val isVocal: Boolean = false,
) {
    VOCALS("vocals", "Voce", "Voce", "Linea melodica & tonalità", Icons.Rounded.Mic, isVocal = true),
    CHOIR("choir", "Coro", "Coro", "Voci & armonie corali", Icons.Rounded.Mic, isVocal = true),
    VIOLIN("violin", "Violini", "Violini", "Chiave di Sol • archi acuti", Icons.Rounded.AutoAwesome),
    VIOLA("viola", "Viole", "Viole", "Chiave di Sol • registro medio", Icons.Rounded.AutoAwesome),
    CELLO("cello", "Violoncelli", "Violoncelli", "Chiave di Fa • archi gravi", Icons.Rounded.Waves),
    CONTRABASS("contrabass", "Contrabbasso", "Contrabbasso", "Chiave di Fa • registro profondo", Icons.Rounded.Waves),
    STRINGS_SYNTH("strings", "Archi", "Archi", "Chiave di Sol • sezione d'archi", Icons.Rounded.AutoAwesome),
    FLUTE("flute", "Flauto", "Flauto", "Chiave di Sol • legni acuti", Icons.Rounded.MusicNote),
    OBOE("oboe", "Oboe", "Oboe", "Chiave di Sol • ancia doppia", Icons.Rounded.MusicNote),
    CLARINET("clarinet", "Clarinetto", "Clarinetto", "Chiave di Sol • legni", Icons.Rounded.MusicNote),
    BASSOON("bassoon", "Fagotto", "Fagotto", "Chiave di Fa • legni gravi", Icons.Rounded.Waves),
    HORN("horn", "Corno", "Corno", "Chiave di Sol • ottoni", Icons.Rounded.MusicNote),
    TRUMPET("trumpet", "Tromba", "Tromba", "Chiave di Sol • ottoni acuti", Icons.Rounded.MusicNote),
    TROMBONE("trombone", "Trombone", "Trombone", "Chiave di Fa • ottoni gravi", Icons.Rounded.Waves),
    SAXOPHONE("saxophone", "Sassofono", "Sassofono", "Chiave di Sol • fiati", Icons.Rounded.MusicNote),
    HARP("harp", "Arpa", "Arpa", "Doppio pentagramma Sol+Fa", Icons.Rounded.AutoAwesome),
    PIANO("piano", "Pianoforte", "Pianoforte", "Doppio pentagramma Sol+Fa", Icons.Rounded.Piano),
    ORGAN("organ", "Organo", "Organo", "Doppio pentagramma Sol+Fa", Icons.Rounded.Piano),
    ACCORDION("accordion", "Fisarmonica", "Fisarmonica", "Chiave di Sol • mantici", Icons.Rounded.Piano),
    GUITAR("guitar", "Chitarra", "Chitarra", "Chiave di Sol • EADGBE", Icons.Rounded.MusicNote),
    BASS("bass", "Basso", "Basso", "Chiave di Fa • 4 corde", Icons.Rounded.Waves),
    DRUMS("drums", "Batteria", "Batteria", "Rigo ritmico & groove", Icons.Rounded.GraphicEq),
    PERCUSSION("percussion", "Percussioni", "Percussioni", "Rigo ritmico & accenti", Icons.Rounded.GraphicEq),
    TIMPANI("timpani", "Timpani", "Timpani", "Chiave di Fa • percussioni intonate", Icons.Rounded.GraphicEq),
    SYNTH_LEAD("synth_lead", "Synth", "Synth", "Chiave di Sol • linea synth", Icons.Rounded.AutoAwesome),
    DJ_DECK("dj_deck", "Console DJ", "DJ / FX", "Pattern elettronico & sweep", Icons.Rounded.GraphicEq),
}

internal data class DetectedInstrumentState(
    val kind: InstrumentKind,
    val confidence: Float,
)

/**
 * Legacy compatibility shim kept strictly for deterministic unit-test coverage of feature scoring
 * and 4-band native DSP stem routing.
 */
internal class HybridInstrumentClassifier(@Suppress("UNUSED_PARAMETER") context: Context? = null) {

    fun reset() = Unit

    fun scoreFeatures(features: FloatArray): FloatArray {
        require(features.size == FEATURE_COUNT) { "Expected $FEATURE_COUNT features" }
        return FloatArray(INSTRUMENT_COUNT) { row ->
            var logit = DEFAULT_BIASES[row]
            val off = row * FEATURE_COUNT
            for (j in 0 until FEATURE_COUNT) {
                val n = (features[j] - DEFAULT_MEAN[j]) / DEFAULT_STD[j]
                logit += DEFAULT_WEIGHTS[off + j] * n
            }
            (1.0 / (1.0 + exp(-logit.toDouble()))).toFloat().coerceIn(0f, 1f)
        }
    }

    fun detect(
        rtaBands: FloatArray,
        waveform: FloatArray = FloatArray(0),
        previousBands: FloatArray? = null,
    ): List<DetectedInstrumentState> {
        if (rtaBands.size < 31) return emptyList()
        val avgEnergy = rtaBands.average().toFloat()
        if (avgEnergy < 0.08f) return emptyList()
        fun avg(from: Int, to: Int): Float {
            var s = 0f
            for (i in from..to) s += rtaBands[i.coerceIn(0, 30)]
            return s / (to - from + 1)
        }
        var flux = 0f
        if (previousBands != null && previousBands.size == rtaBands.size) {
            for (i in rtaBands.indices) flux += max(0f, rtaBands[i] - previousBands[i])
            flux = (flux / 4f).coerceIn(0f, 1f)
        } else if (waveform.size > 4) {
            var d = 0f
            for (i in 1 until waveform.size) d += kotlin.math.abs(waveform[i] - waveform[i - 1])
            flux = (d / waveform.size * 1.6f).coerceIn(0f, 1f)
        }
        val vocalBand = avg(16, 22)
        val bassBand = avg(0, 10)
        val presenceBand = avg(23, 27)
        val out = mutableListOf<DetectedInstrumentState>()
        if (vocalBand >= 0.35f) out += DetectedInstrumentState(InstrumentKind.VOCALS, vocalBand.coerceIn(0f, 1f))
        if (flux >= 0.25f && presenceBand >= 0.25f) out += DetectedInstrumentState(InstrumentKind.DRUMS, ((flux + presenceBand) * 0.5f).coerceIn(0f, 1f))
        if (bassBand >= 0.35f) out += DetectedInstrumentState(InstrumentKind.BASS, bassBand.coerceIn(0f, 1f))
        return out
    }

    companion object {
        const val ASSET_NAME = "spitify_instruments_v1.tflite"
        const val INSTRUMENT_COUNT = 6
        const val FEATURE_COUNT = 10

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
 * Maps independent volume levels of every real detected instrument onto the 4 native
 * real-time complementary DSP bands (`kDrums=0`, `kVocals=1`, `kBass=2`, `kOther=3`).
 */
internal fun computeNativeStemLevels(levels: Map<InstrumentKind, Float>): FloatArray {
    if (levels.isEmpty()) return floatArrayOf(1f, 1f, 1f, 1f)
    fun avgGroup(kinds: List<InstrumentKind>): Float {
        val present = kinds.mapNotNull { levels[it]?.coerceIn(0f, 1f) }
        return if (present.isEmpty()) 1f else (present.sum() / present.size).coerceIn(0f, 1f)
    }
    val rhythm = avgGroup(listOf(InstrumentKind.DRUMS, InstrumentKind.PERCUSSION, InstrumentKind.TIMPANI))
    val vocals = avgGroup(listOf(InstrumentKind.VOCALS, InstrumentKind.CHOIR))
    val bass = avgGroup(
        listOf(
            InstrumentKind.BASS,
            InstrumentKind.CONTRABASS,
            InstrumentKind.CELLO,
            InstrumentKind.TROMBONE,
            InstrumentKind.BASSOON,
        ),
    )
    val other = avgGroup(
        listOf(
            InstrumentKind.VIOLIN,
            InstrumentKind.VIOLA,
            InstrumentKind.STRINGS_SYNTH,
            InstrumentKind.FLUTE,
            InstrumentKind.OBOE,
            InstrumentKind.CLARINET,
            InstrumentKind.HORN,
            InstrumentKind.TRUMPET,
            InstrumentKind.SAXOPHONE,
            InstrumentKind.HARP,
            InstrumentKind.PIANO,
            InstrumentKind.ORGAN,
            InstrumentKind.ACCORDION,
            InstrumentKind.GUITAR,
            InstrumentKind.SYNTH_LEAD,
            InstrumentKind.DJ_DECK,
        ),
    )
    return floatArrayOf(rhythm, vocals, bass, other)
}
