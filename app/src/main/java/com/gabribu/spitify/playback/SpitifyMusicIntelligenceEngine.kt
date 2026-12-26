package com.gabribu.spitify.playback

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class SpectralFrameMetrics(
    val rmsEnergy: Float,
    val spectralCentroid: Float, // normalized 0..1 (low bass -> bright highs)
    val onsetFlux: Float,
    val harmonicPercussiveRatio: Float, // > 0.5 harmonic, < 0.5 percussive
    val estimatedPitchMidi: Int?, // MIDI 28..88 when pitched signal is present
)

internal data class TrackMetadataPrior(
    val queryKey: String,
    val tags: Set<String>,
    val boostBySource: Map<InstrumentKind, Float>,
)

/**
 * 3-tier invisible music intelligence pipeline:
 * 1) Async public metadata lookup (MusicBrainz) with disk/memory cache for real instrumentation hints.
 * 2) Real-time multi-band RMS, spectral centroid, onset flux, HPSS ratio, and fundamental pitch tracking.
 * 3) Compact offline neural model (`spitify_instruments_v1.tflite`) fused with tiers 1 & 2.
 * Returns strictly the active sources present in the live audio (zero fixed/static lists).
 */
internal class SpitifyMusicIntelligenceEngine(private val context: Context? = null) {
    private val classifier = HybridInstrumentClassifier(context)
    private val cacheDir: File? = context?.cacheDir?.let { File(it, "music_intel_cache").apply { mkdirs() } }
    @Volatile private var activePrior: TrackMetadataPrior? = null

    fun reset() {
        classifier.reset()
        activePrior = null
    }

    /** Tier 1: non-blocking public metadata lookup with local disk cache (never blocks UI or fails loudly). */
    suspend fun warmTrackMetadata(
        title: String,
        artist: String,
        durationMs: Long,
    ): TrackMetadataPrior? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null
        val key = "${cleanArtist.lowercase()}|${cleanTitle.lowercase()}|${durationMs / 1000L}"
        memoryPriorCache[key]?.let {
            activePrior = it
            return@withContext it
        }
        val diskFile = cacheDir?.let { File(it, "${key.hashCode().toUInt()}.json") }
        if (diskFile != null && diskFile.exists()) {
            runCatching {
                val obj = JSONObject(diskFile.readText())
                val arr = obj.optJSONArray("tags")
                val tags = buildSet {
                    if (arr != null) {
                        for (i in 0 until arr.length()) add(arr.optString(i).lowercase())
                    }
                }
                val prior = buildPriorFromTags(key, tags)
                memoryPriorCache[key] = prior
                activePrior = prior
                return@withContext prior
            }
        }
        // Query open MusicBrainz recordings API quietly with tight timeout
        val remoteTags = runCatching {
            val q = URLEncoder.encode("recording:\"$cleanTitle\" AND artist:\"$cleanArtist\"", "UTF-8")
            val conn = (URL("https://musicbrainz.org/ws/2/recording/?query=$q&limit=1&fmt=json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_200
                readTimeout = 3_200
                setRequestProperty("User-Agent", "Spitify/5.9 (audio-analysis)")
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching emptySet()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val recs = root.optJSONArray("recordings") ?: return@runCatching emptySet()
                if (recs.length() == 0) return@runCatching emptySet()
                val rec = recs.getJSONObject(0)
                buildSet {
                    val tagArr = rec.optJSONArray("tags")
                    if (tagArr != null) {
                        for (i in 0 until tagArr.length()) {
                            val name = tagArr.optJSONObject(i)?.optString("name")?.lowercase().orEmpty()
                            if (name.isNotBlank()) add(name)
                        }
                    }
                    val dis = rec.optString("disambiguation").lowercase()
                    if (dis.isNotBlank()) add(dis)
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptySet())

        val prior = buildPriorFromTags(key, remoteTags)
        if (remoteTags.isNotEmpty()) {
            diskFile?.let { f ->
                runCatching {
                    val json = JSONObject().put("tags", remoteTags.toList())
                    f.writeText(json.toString())
                }
            }
        }
        memoryPriorCache[key] = prior
        activePrior = prior
        prior
    }

    /** Tier 2: RMS, spectral centroid, onset flux, HPSS ratio, and fundamental pitch tracking. */
    fun analyzeFrame(
        rtaBands: FloatArray,
        waveform: FloatArray = FloatArray(0),
        previousBands: FloatArray? = null,
        sampleRateHz: Int = 44_100,
    ): SpectralFrameMetrics {
        if (rtaBands.isEmpty()) return SpectralFrameMetrics(0f, 0f, 0f, 0.5f, null)
        var sumSq = 0f
        var weighted = 0f
        var weightTotal = 0f
        for (i in rtaBands.indices) {
            val v = rtaBands[i].coerceAtLeast(0f)
            sumSq += v * v
            weighted += v * (i.toFloat() / (rtaBands.size - 1).coerceAtLeast(1))
            weightTotal += v
        }
        val rms = sqrt(sumSq / rtaBands.size).coerceIn(0f, 1f)
        val centroid = if (weightTotal > 1e-4f) (weighted / weightTotal).coerceIn(0f, 1f) else 0f

        var flux = 0f
        if (previousBands != null && previousBands.size == rtaBands.size) {
            var pos = 0f
            for (i in rtaBands.indices) pos += max(0f, rtaBands[i] - previousBands[i])
            flux = (pos / 3.8f).coerceIn(0f, 1f)
        } else if (waveform.size > 4) {
            var diff = 0f
            for (i in 1 until waveform.size) diff += abs(waveform[i] - waveform[i - 1])
            flux = (diff / waveform.size * 1.6f).coerceIn(0f, 1f)
        }

        // HPSS proxy: ratio of sustained tonal energy (low inter-frame delta) vs percussive transient energy
        val percussiveEnergy = (flux * 0.85f + if (rtaBands.size > 26) rtaBands[26] * 0.25f else 0f).coerceAtLeast(0.01f)
        val harmonicEnergy = (rms * (1f - (flux * 0.55f).coerceAtMost(0.9f))).coerceAtLeast(0.01f)
        val hpssRatio = (harmonicEnergy / (harmonicEnergy + percussiveEnergy)).coerceIn(0f, 1f)

        val pitchMidi = estimatePitchMidi(waveform, sampleRateHz)
        return SpectralFrameMetrics(
            rmsEnergy = rms,
            spectralCentroid = centroid,
            onsetFlux = flux,
            harmonicPercussiveRatio = hpssRatio,
            estimatedPitchMidi = pitchMidi,
        )
    }

    /** Tier 2 + Tier 3 + Tier 1 fusion returning ONLY active sources detected in live audio. */
    fun detectActiveInstruments(
        rtaBands: FloatArray,
        waveform: FloatArray = FloatArray(0),
        previousBands: FloatArray? = null,
    ): List<DetectedInstrumentState> {
        val metrics = analyzeFrame(rtaBands, waveform, previousBands)
        if (metrics.rmsEnergy < 0.035f) return emptyList()

        val rawDetected = classifier.detect(rtaBands, waveform, previousBands)
        val boost = activePrior?.boostBySource.orEmpty()

        return rawDetected.mapNotNull { item ->
            val priorBoost = boost[item.kind] ?: 0f
            // Attenuate strictly percussive sources during pure harmonic pads and vice versa
            val hpssGate = when (item.kind) {
                InstrumentKind.DRUMS, InstrumentKind.PERCUSSION -> if (metrics.harmonicPercussiveRatio > 0.84f && metrics.onsetFlux < 0.06f) -0.14f else 0f
                InstrumentKind.VOCALS, InstrumentKind.PIANO, InstrumentKind.STRINGS_SYNTH, InstrumentKind.SYNTH_LEAD ->
                    if (metrics.harmonicPercussiveRatio < 0.22f && metrics.rmsEnergy < 0.14f) -0.12f else 0f
                else -> 0f
            }
            val fused = (item.confidence + priorBoost + hpssGate).coerceIn(0f, 1f)
            if (fused >= 0.40f) DetectedInstrumentState(item.kind, fused) else null
        }.sortedWith(
            compareByDescending<DetectedInstrumentState> { it.kind == InstrumentKind.VOCALS }
                .thenBy { it.kind.ordinal },
        )
    }

    fun scoreFeatureVector(features: FloatArray): FloatArray = classifier.scoreFeatures(features)

    fun routeStemLevels(levels: Map<InstrumentKind, Float>): FloatArray =
        computeNativeStemLevels(levels)

    private fun estimatePitchMidi(waveform: FloatArray, sampleRateHz: Int): Int? {
        if (waveform.size < 128) return null
        val minLag = (sampleRateHz / 1_200).coerceAtLeast(8)
        val maxLag = minOf(waveform.size / 2, (sampleRateHz / 60).coerceAtLeast(minLag + 8))
        var bestLag = -1
        var bestCorr = 0f
        var energy0 = 0f
        for (i in 0 until maxLag) energy0 += waveform[i] * waveform[i]
        if (energy0 < 1e-3f) return null
        for (lag in minLag until maxLag) {
            var corr = 0f
            val limit = waveform.size - lag
            for (i in 0 until limit step 2) {
                corr += waveform[i] * waveform[i + lag]
            }
            if (corr > bestCorr) {
                bestCorr = corr
                bestLag = lag
            }
        }
        if (bestLag <= 0) return null
        val hz = sampleRateHz.toFloat() / bestLag
        if (hz < 55f || hz > 1_320f) return null
        return (69.0 + 12.0 * ln(hz / 440.0) / ln(2.0)).roundToInt().coerceIn(28, 88)
    }

    private fun buildPriorFromTags(key: String, tags: Set<String>): TrackMetadataPrior {
        val boosts = mutableMapOf<InstrumentKind, Float>()
        val joined = tags.joinToString(" ")
        if (joined.contains("electronic") || joined.contains("techno") || joined.contains("house") ||
            joined.contains("edm") || joined.contains("dj") || joined.contains("trance")
        ) {
            boosts[InstrumentKind.DJ_DECK] = 0.14f
            boosts[InstrumentKind.SYNTH_LEAD] = 0.12f
        }
        if (joined.contains("rock") || joined.contains("metal") || joined.contains("indie") || joined.contains("guitar")) {
            boosts[InstrumentKind.GUITAR] = 0.12f
            boosts[InstrumentKind.BASS] = 0.08f
            boosts[InstrumentKind.DRUMS] = 0.08f
        }
        if (joined.contains("piano") || joined.contains("classical") || joined.contains("jazz")) {
            boosts[InstrumentKind.PIANO] = 0.12f
            boosts[InstrumentKind.STRINGS_SYNTH] = 0.08f
        }
        if (joined.contains("latin") || joined.contains("afro") || joined.contains("percussion") || joined.contains("salsa")) {
            boosts[InstrumentKind.PERCUSSION] = 0.14f
        }
        if (joined.contains("instrumental") || joined.contains("ambient")) {
            boosts[InstrumentKind.VOCALS] = -0.18f
        }
        return TrackMetadataPrior(key, tags, boosts)
    }

    companion object {
        const val MODEL_ASSET_NAME: String = HybridInstrumentClassifier.ASSET_NAME
        private val memoryPriorCache = ConcurrentHashMap<String, TrackMetadataPrior>()
    }
}
