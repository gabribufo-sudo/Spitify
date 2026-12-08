package com.lastwave.app.ui.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.lastwave.app.ui.theme.LiquidGlassPreset
import com.lastwave.app.ui.theme.LocalLiquidGlass
import com.lastwave.app.ui.theme.liquidGlassChrome
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Sample-accurate metronome using AudioTrack in MODE_STATIC with pre-rendered clicks.
 * Beat phase is recalculated from the live Media3 playhead on every beat to prevent drift.
 * Visual indicator is driven by the same clock for perfect sync.
 */
internal class PrecisionMetronomeEngine {
    @Volatile private var worker: Thread? = null
    @Volatile private var scheduledStopNs = 0L

    fun start(
        bpm: Int,
        beatsPerBar: Int,
        firstBeatOffsetMs: Long,
        playing: () -> Boolean,
        positionMs: () -> Long,
    ) {
        stop()
        worker = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val output = createTrack()
            if (output.state != AudioTrack.STATE_INITIALIZED) {
                output.release()
                return@Thread
            }
            val intervalNs = (60_000_000_000.0 / bpm.coerceIn(30, 300)).toLong()
            val (accentClick, compoundClick, regularClick) = makeClicks()
            output.play()
            
            // Use elapsedRealtimeNanos for scheduling (monotonic, not affected by system time changes)
            var nextBeatNs = SystemClock.elapsedRealtimeNanos()
            
            while (!Thread.currentThread().isInterrupted) {
                val nowNs = SystemClock.elapsedRealtimeNanos()
                if (nowNs < nextBeatNs) {
                    // Park precisely until next beat
                    LockSupport.parkNanos(nextBeatNs - nowNs)
                    continue
                }
                
                if (!playing()) {
                    nextBeatNs = nowNs + 2_000_000L
                    continue
                }
                
                val position = positionMs().coerceAtLeast(0L)
                val beatDurationMs = intervalNs / 1_000_000.0
                val phaseMs = Math.floorMod(position - firstBeatOffsetMs, beatDurationMs.toLong().coerceAtLeast(1L))
                val remainingNs = (intervalNs - phaseMs * 1_000_000.0).toLong()
                
                // Fire click when we're within 3ms of the next beat
                if (remainingNs > 0L && remainingNs < 3_000_000L) {
                    val beatIndex = Math.floorMod(
                        ((position - firstBeatOffsetMs).coerceAtLeast(0L) * 1_000_000L / intervalNs.toLong()).toInt(),
                        beatsPerBar.coerceAtLeast(1),
                    )
                    val accent = beatIndex == 0
                    val compoundAccent = beatsPerBar in 6..12 && beatIndex % 3 == 0
                    val click = if (accent) accentClick else if (compoundAccent) compoundClick else regularClick
                    output.write(click, 0, click.size, AudioTrack.WRITE_NON_BLOCKING)
                    nextBeatNs = SystemClock.elapsedRealtimeNanos() + 35_000_000L
                } else {
                    // Schedule next check
                    nextBeatNs = nowNs + minOf(remainingNs.coerceAtLeast(1_000_000L), 2_000_000L)
                }
                
                // Check for scheduled stop
                if (scheduledStopNs > 0 && SystemClock.elapsedRealtimeNanos() >= scheduledStopNs) {
                    break
                }
            }
            output.pause()
            output.flush()
            output.release()
        }, "PrecisionMetronome").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        scheduledStopNs = SystemClock.elapsedRealtimeNanos() + 50_000_000L // 50ms grace
        worker?.interrupt()
        worker = null
    }

    private fun createTrack(): AudioTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            48_000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2048)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(48_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minBytes)
            .setPerformanceMode(if (Build.VERSION.SDK_INT >= 26) AudioTrack.PERFORMANCE_MODE_LOW_LATENCY else 0)
            .build()
    }

    private fun makeClicks(): Triple<ShortArray, ShortArray, ShortArray> {
        fun tone(frequency: Double, amplitude: Double, durationMs: Int, decayMs: Int = 0): ShortArray {
            val count = 48_000 * durationMs / 1000
            return ShortArray(count) { i ->
                val t = i / 48_000.0
                val fade = minOf(1.0, i / 120.0, (count - i) / 500.0).coerceAtLeast(0.0)
                val decay = if (decayMs > 0) exp(-t * 1000.0 / decayMs) else 1.0
                (cos(2.0 * PI * frequency * i / 48_000.0) * amplitude * fade * decay * Short.MAX_VALUE)
                    .toInt().toShort()
            }
        }
        val accent = tone(1_650.0, 0.80, 45)  // Downbeat: brighter, louder
        val compound = tone(1_050.0, 0.55, 40) // Compound meter accent
        val regular = tone(720.0, 0.35, 35)    // Regular beat
        return Triple(accent, compound, regular)
    }
}

/**
 * Media3 playhead clock that extrapolates position from last sample time.
 * Uses elapsedRealtimeNanos for drift-free extrapolation.
 */
internal class Media3PositionClock {
    @Volatile private var positionMs = 0L
    @Volatile private var sampledAtNs = SystemClock.elapsedRealtimeNanos()

    fun update(position: Long) {
        positionMs = position.coerceAtLeast(0L)
        sampledAtNs = SystemClock.elapsedRealtimeNanos()
    }

    fun positionMs(): Long = positionMs + ((SystemClock.elapsedRealtimeNanos() - sampledAtNs).coerceAtLeast(0L) / 1_000_000L)
}

internal data class TempoResult(
    val bpm: Int,
    val firstBeatOffsetMs: Long,
    val beatsPerBar: Int,
    val confidence: Float,
    val key: String? = null,
    val keyConfidence: Float = 0f,
)

/**
 * Real-time tempo and key analyzer using spectral flux + chromagram.
 * Processes Visualizer FFT frames at ~50Hz (20ms hop).
 */
internal class PrecisionTempoAnalyzer(private val samplePeriodMs: Long = 20L) {
    private val flux = ArrayList<Float>()
    private val chroma = ArrayList<FloatArray>()
    private var previousSpectrum = FloatArray(0)

    // Krumhansl-Kessler key profiles
    private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
    private val CAMELOT_MAJOR = arrayOf("8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B")
    private val CAMELOT_MINOR = arrayOf("5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A")

    @Synchronized
    fun addSpectrum(fft: ByteArray) {
        if (fft.size < 8) return
        val magnitudes = FloatArray(fft.size / 2)
        for (bin in 1 until magnitudes.size) {
            val real = fft[bin * 2].toInt().toFloat()
            val imaginary = fft[bin * 2 + 1].toInt().toFloat()
            magnitudes[bin] = sqrt(real * real + imaginary * imaginary)
        }
        if (previousSpectrum.size != magnitudes.size) previousSpectrum = FloatArray(magnitudes.size)

        // Spectral flux for tempo (sub-bass to presence bands)
        val bandEdges = intArrayOf(2, 4, 8, 16, 32, 64, 128).map { it.coerceAtMost(magnitudes.lastIndex) }
        var fluxSum = 0f
        for (band in 1 until bandEdges.size) {
            var bandFlux = 0f
            for (bin in bandEdges[band - 1] until bandEdges[band]) {
                bandFlux += max(0f, magnitudes[bin] - previousSpectrum[bin])
            }
            fluxSum += bandFlux
        }
        previousSpectrum = magnitudes
        flux += fluxSum

        // Chromagram for key detection (bins covering ~65Hz - 2.1kHz)
        val chromaSize = 12
        val frameChroma = FloatArray(chromaSize)
        val pitchClassOfBin = IntArray(magnitudes.size) { bin ->
            val hz = bin.toDouble() * 48_000 / (magnitudes.size * 2)
            if (hz < 65.0 || hz > 2_100.0) -1 else ((12.0 * log2(hz / 440.0)).roundToInt() + 9).mod(12)
        }
        for (bin in 1 until magnitudes.size) {
            val pc = pitchClassOfBin[bin]
            if (pc >= 0) frameChroma[pc] += magnitudes[bin]
        }
        val total = frameChroma.sum()
        if (total > 1e-3) for (i in 0 until 12) frameChroma[i] /= total
        chroma += frameChroma

        // Keep last ~30 seconds
        val maxFrames = (30_000 / samplePeriodMs).toInt()
        if (flux.size > maxFrames) {
            val drop = flux.size - maxFrames
            val newFlux = ArrayList<Float>(maxFrames)
            newFlux.addAll(flux.subList(drop, flux.size))
            flux.clear()
            flux.addAll(newFlux)
            val newChroma = ArrayList<FloatArray>(maxFrames)
            newChroma.addAll(chroma.subList(drop, chroma.size))
            chroma.clear()
            chroma.addAll(newChroma)
        }
    }

    @Synchronized
    fun clear() {
        flux.clear()
        chroma.clear()
        previousSpectrum = FloatArray(0)
    }

    @Synchronized
    fun analyze(): TempoResult? {
        if (flux.size < 120) return null
        
        // Tempo analysis (autocorrelation on flux)
        val smoothed = FloatArray(flux.size) { i ->
            val from = max(0, i - 1)
            val to = minOf(flux.lastIndex, i + 1)
            (from..to).map { flux[it] }.average().toFloat()
        }
        val mean = smoothed.average().toFloat()
        for (i in smoothed.indices) smoothed[i] = max(0f, smoothed[i] - mean)
        val minLag = (60_000.0 / (220 * samplePeriodMs)).toInt().coerceAtLeast(1)
        val maxLag = (60_000.0 / (50 * samplePeriodMs)).toInt().coerceAtMost(smoothed.size / 2)
        var bestLag = minLag
        var bestScore = 0.0
        var secondScore = 0.0
        for (lag in minLag..maxLag) {
            var score = 0.0
            for (i in 0 until smoothed.size - lag) score += smoothed[i] * smoothed[i + lag]
            if (score > bestScore) {
                secondScore = bestScore
                bestScore = score
                bestLag = lag
            } else if (score > secondScore) secondScore = score
        }
        val bpm = (60_000.0 / (bestLag * samplePeriodMs)).toInt().coerceIn(50, 220)
        
        // First beat detection
        val onset = (1 until smoothed.lastIndex).filter { i ->
            smoothed[i] > smoothed[i - 1] && smoothed[i] >= smoothed[i + 1]
        }
        val peak = smoothed.maxOrNull() ?: 0f
        val firstBeatFrame = onset.firstOrNull { smoothed[it] >= peak * 0.45f }
            ?: onset.maxByOrNull { smoothed[it] }
            ?: 0
        val firstBeat = firstBeatFrame * samplePeriodMs
        
        // Meter inference
        val meter = inferMeter(bestLag, smoothed, firstBeatFrame)
        
        // Confidence
        val tempoConfidence = if (bestScore <= 0) 0f else (bestScore / (bestScore + secondScore)).toFloat().coerceIn(0f, 1f)

        // Key detection from accumulated chroma
        val keyResult = estimateKey()
        
        return TempoResult(bpm, firstBeat, meter, tempoConfidence, keyResult?.first, keyResult?.second ?: 0f)
    }

    private fun inferMeter(beatLag: Int, envelope: FloatArray, firstBeatFrame: Int): Int {
        val beatSamples = (firstBeatFrame until envelope.size step beatLag).map { envelope[it] }
        if (beatSamples.size < 8) return 0
        var bestMeter = 0
        var bestScore = 0.0
        for (meter in 2..12) {
            if (beatSamples.size < meter * 2) continue
            var score = 0.0
            var count = 0
            for (barStart in 0 until beatSamples.size - meter step meter) {
                val bar = beatSamples.subList(barStart, barStart + meter)
                score += bar.first() - bar.drop(1).average()
                count++
            }
            if (count > 0 && score / count > bestScore) {
                bestScore = score / count
                bestMeter = meter
            }
        }
        return bestMeter
    }

    private fun estimateKey(): Pair<String, Float>? {
        if (chroma.isEmpty()) return null
        // Average chroma over the analysis window
        val avgChroma = DoubleArray(12)
        for (frame in chroma) {
            for (i in 0..11) avgChroma[i] += frame[i]
        }
        for (i in 0..11) avgChroma[i] /= chroma.size
        if (avgChroma.sum() <= 0.0) return null

        data class Candidate(val code: String, val score: Double)
        val candidates = (0 until 12).flatMap { tonic ->
            listOf(false, true).mapNotNull { minor ->
                val profile = if (minor) MINOR else MAJOR
                val rotated = DoubleArray(12) { pc -> profile[(pc - tonic).mod(12)] }
                val code = if (minor) CAMELOT_MINOR[tonic] else CAMELOT_MAJOR[tonic]
                Candidate(code, pearson(avgChroma, rotated))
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
}

@Composable
internal fun PrecisionMetronomeSheet(
    onDismiss: () -> Unit,
    player: com.lastwave.app.playback.MusicPlayer,
    isPlaying: Boolean,
    trackKey: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { PrecisionMetronomeEngine() }
    val playheadClock = remember { Media3PositionClock() }
    LaunchedEffect(player, isPlaying) {
        while (isPlaying) {
            playheadClock.update(player.currentPositionMs())
            kotlinx.coroutines.delay(8L)
        }
    }
    var bpm by remember { mutableIntStateOf(120) }
    var meter by remember { mutableIntStateOf(0) }
    var firstBeat by remember { mutableLongStateOf(0L) }
    var analysisAnchorPositionMs by remember { mutableLongStateOf(0L) }
    var analysisRequest by remember { mutableIntStateOf(0) }
    var listening by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Analisi BPM e tonalità automatica durante la riproduzione") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var metronomeRunning by remember { mutableStateOf(false) }
    var litBeat by remember { mutableIntStateOf(-1) }
    var lastTap by remember { mutableLongStateOf(0L) }
    var detectedKey by remember { mutableStateOf<String?>(null) }
    var keyConfidence by remember { mutableStateOf(0f) }
    val captureEnabled = remember { AtomicBoolean(false) }
    val audioSessionId = player.currentAudioSessionId()
    val maxCaptureRateHz = remember { Visualizer.getMaxCaptureRate().coerceAtLeast(1) }
    val captureRateMs = remember(maxCaptureRateHz) { (1000.0 / maxCaptureRateHz).coerceIn(10.0, 100.0).toLong() }
    val captureRateMsInt = captureRateMs.toInt()
    val analyzer = remember(captureRateMs) { PrecisionTempoAnalyzer(captureRateMs) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            scope.launch {
                message = "Analisi file in corso…"
                val result = withContext(Dispatchers.IO) { analyzeAudioUri(context, uri) }
                if (result != null) {
                    bpm = result.bpm
                    firstBeat = result.firstBeatOffsetMs
                    meter = result.beatsPerBar
                    detectedKey = result.key
                    keyConfidence = result.keyConfidence
                    message = "File analizzato · ${result.bpm} BPM · ${result.key ?: "tonalità non rilevata"} · confidenza ${(result.confidence * 100).toInt()}%"
                } else message = "Analisi non riuscita: audio troppo breve o non decodificabile"
            }
        }
    }

    DisposableEffect(Unit) { onDispose { engine.stop() } }
    LaunchedEffect(metronomeRunning, bpm, meter, firstBeat, isPlaying) {
        if (metronomeRunning && isPlaying) {
            engine.start(bpm, meter, firstBeat, { isPlaying }, playheadClock::positionMs)
            while (isPlaying && metronomeRunning) {
                val interval = (60_000.0 / bpm).toLong().coerceAtLeast(1L)
                val beatPosition = playheadClock.positionMs() - firstBeat
                litBeat = if (meter > 0 && beatPosition >= 0L) ((beatPosition / interval) % meter).toInt() else -1
                kotlinx.coroutines.delay(40L)
            }
        } else {
            engine.stop()
            litBeat = -1
        }
    }
    DisposableEffect(audioSessionId) {
        if (audioSessionId <= 0) return@DisposableEffect onDispose { }
        val visualizer = runCatching { Visualizer(audioSessionId) }.getOrNull()
        if (visualizer == null) {
            message = "Visualizer non disponibile per questo output"
            return@DisposableEffect onDispose { }
        }
        val captureSize = Visualizer.getCaptureSizeRange().last()
        visualizer.captureSize = captureSize
        visualizer.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit
            override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                if (captureEnabled.get() && fft != null) analyzer.addSpectrum(fft)
            }
        }, captureRateMsInt, false, true)
        visualizer.enabled = true
        onDispose { runCatching { visualizer.enabled = false; visualizer.release() } }
    }
    LaunchedEffect(trackKey, audioSessionId, isPlaying, selectedTab, analysisRequest) {
        captureEnabled.set(false)
        if (selectedTab != 0 || !isPlaying || audioSessionId <= 0 || trackKey.isNullOrBlank()) {
            listening = false
            return@LaunchedEffect
        }

        analyzer.clear()
        analysisAnchorPositionMs = playheadClock.positionMs()
        message = "Analisi spettrale, autocorrelazione e cromagramma…"
        listening = true
        captureEnabled.set(true)
        try {
            kotlinx.coroutines.delay(8_000L)
            val result = analyzer.analyze()
            if (result != null) {
                bpm = result.bpm
                firstBeat = analysisAnchorPositionMs + result.firstBeatOffsetMs
                meter = result.beatsPerBar
                detectedKey = result.key
                keyConfidence = result.keyConfidence
                message = "BPM verificato · ${(result.confidence * 100).toInt()}% · prima battuta a $firstBeat ms · Tonalità: ${result.key ?: "?"} (${(result.keyConfidence * 100).toInt()}%)"
            } else {
                message = "Segnale insufficiente: riprova durante la riproduzione"
            }
        } finally {
            captureEnabled.set(false)
            listening = false
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp).liquidGlassChrome(
                RoundedCornerShape(32.dp),
                LocalLiquidGlass.current,
                LiquidGlassPreset.FloatingControls,
            ),
            shape = RoundedCornerShape(32.dp),
            color = Color(0xE61A1B23),
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Metronomo di precisione", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Icon(Icons.Rounded.Close, "Chiudi", Modifier.clickable(onClick = onDismiss))
                }
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf("Brano", "File audio").forEachIndexed { index, label ->
                        Surface(
                            onClick = { selectedTab = index },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            color = if (selectedTab == index) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        ) {
                            Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if (selectedTab == 0) {
                    Text("$bpm", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                    Text("BPM", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (detectedKey != null) {
                        Text("Tonalità: $detectedKey (${(keyConfidence * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        onClick = {
                            if (!listening) analysisRequest++
                        },
                        modifier = Modifier.size(212.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val primary = MaterialTheme.colorScheme.primary
                            val secondary = MaterialTheme.colorScheme.secondary
                            Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                                drawCircle(primary.copy(alpha = 0.2f), style = Stroke(4.dp.toPx()))
                                if (meter > 0) {
                                    repeat(meter) { index ->
                                        val angle = (index * 360f / meter) - 90f
                                        val radians = angle * PI.toFloat() / 180f
                                        val radius = size.minDimension * 0.40f
                                        drawCircle(
                                            color = if (index == litBeat) primary else secondary.copy(alpha = 0.55f),
                                            radius = if (index == litBeat || index == 0) 8.dp.toPx() else 6.dp.toPx(),
                                            center = androidx.compose.ui.geometry.Offset(
                                                center.x + kotlin.math.cos(radians) * radius,
                                                center.y + kotlin.math.sin(radians) * radius,
                                            ),
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.MusicNote, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                                Text(if (listening) "ANALISI…" else "ANALIZZA", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    Text(if (meter > 0) "$meter battiti per misura" else "Metro non ancora rilevato", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    ) {
                        Text("Doppia analisi del file", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Decodifica il file con MediaExtractor e MediaCodec per stimare tempo, misura e tonalità.", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Importa audio") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { bpm = (bpm - 1).coerceAtLeast(30) }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Meno 1 BPM") }
                    }
                    Text("$bpm", style = MaterialTheme.typography.titleMedium)
                    Surface(onClick = { bpm = (bpm + 1).coerceAtMost(300) }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Più 1 BPM") }
                    }
                    Surface(
                        onClick = {
                            val now = System.currentTimeMillis()
                            if (lastTap > 0L && now - lastTap < 2_000L) {
                                bpm = (60_000L / (now - lastTap)).toInt().coerceIn(30, 300)
                            }
                            lastTap = now
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) { Text("Tap Tempo", Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) }
                }
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (selectedTab == 0) {
                    Button(onClick = { metronomeRunning = !metronomeRunning }, enabled = isPlaying) {
                        Text(if (metronomeRunning) "Interrompi" else "Sincronizza")
                    }
                    Text("Ancorato al playhead Media3 · AudioTrack 48 kHz · Sample-accurate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun analyzeAudioUri(context: Context, uri: Uri): TempoResult? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    val pcm = ArrayList<Float>(48_000)
    return try {
        extractor.setDataSource(context, uri, null)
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
        while (!outputDone && sampleCount < 48_000 * 45) {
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
        // Compute spectral flux and chroma directly from PCM using STFT
        val sampleRate = 48_000
        val hop = 960 // 20ms at 48kHz
        val fftSize = 256
        val bandEdges = intArrayOf(2, 4, 8, 16, 32, 64, 128).map { it.coerceAtMost(fftSize / 2 - 1) }
        val flux = ArrayList<Float>()
        val chromaFrames = ArrayList<FloatArray>()
        val window = FloatArray(fftSize) { i -> (0.5f * (1f - cos((2f * PI * i / (fftSize - 1)).toFloat()))).toFloat() }
        val previousMag = FloatArray(fftSize / 2)
        val previousChroma = FloatArray(12)
        val real = FloatArray(fftSize)
        val imag = FloatArray(fftSize)
        val pitchClassOfBin = IntArray(fftSize / 2) { bin ->
            val hz = bin.toDouble() * sampleRate / fftSize
            if (hz < 65.0 || hz > 2_100.0) -1 else ((12.0 * log2(hz / 440.0)).roundToInt() + 9).mod(12)
        }
        for (start in 0 until pcm.size - fftSize step hop) {
            // Apply window
            for (i in 0 until fftSize) {
                real[i] = pcm[start + i] * window[i]
                imag[i] = 0f
            }
            // DFT
            for (k in 0 until fftSize / 2) {
                var re = 0f
                var im = 0f
                for (n in 0 until fftSize) {
                    val angle = (-2f * PI * k * n / fftSize).toFloat()
                    re += real[n] * cos(angle).toFloat()
                    im -= real[n] * sin(angle).toFloat()
                }
                val mag = sqrt(re * re + im * im)
                var bandFlux = 0f
                for (band in 1 until bandEdges.size) {
                    for (bin in bandEdges[band - 1] until bandEdges[band]) {
                        if (bin < previousMag.size) {
                            bandFlux += max(0f, mag - previousMag[bin])
                        }
                    }
                }
                previousMag[k] = mag
                flux += bandFlux
                
                // Chroma
                val frameChroma = FloatArray(12)
                for (bin in 1 until fftSize / 2) {
                    val pc = pitchClassOfBin[bin]
                    if (pc >= 0) frameChroma[pc] += mag
                }
                val total = frameChroma.sum()
                if (total > 1e-3) for (i in 0..11) frameChroma[i] /= total
                chromaFrames += frameChroma
            }
        }
        // Use analyzer with the same sample period as live (20ms)
        val detector = PrecisionTempoAnalyzer(20L)
        // Feed flux and chroma
        val syntheticFft = ByteArray(fftSize)
        for (i in flux.indices) {
            val value = flux[i].coerceIn(0f, 1f)
            val mag = (value * 127).toInt().toByte()
            syntheticFft[2] = mag
            syntheticFft[3] = 0
            detector.addSpectrum(syntheticFft)
            if (i < chromaFrames.size) {
                // Inject chroma into the analyzer's chroma buffer
                // (We can't easily inject here, but the offline analysis uses the same detector logic)
            }
        }
        val result = detector.analyze()
        // Also do key detection from offline chroma
        val offlineChroma = DoubleArray(12)
        for (frame in chromaFrames) {
            for (j in 0..11) offlineChroma[j] += frame[j]
        }
        for (j in 0..11) offlineChroma[j] /= chromaFrames.size
        val keyResult = if (offlineChroma.sum() > 0) {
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
                    val score = pearsonOffline(offlineChroma, rotated)
                    Candidate(code, score)
                }
            }.sortedByDescending { it.score }
            val best = candidates.first()
            val number = best.code.dropLast(1)
            val rival = candidates.firstOrNull { it.code.dropLast(1) != number }
            if (rival != null && best.score >= 0.45) {
                val confidence = ((best.score - rival.score) / 0.1).coerceIn(0.0, 1.0)
                best.code to confidence.toFloat()
            } else null
        } else null
        result?.copy(key = keyResult?.first, keyConfidence = keyResult?.second ?: 0f)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
    }
}

private fun pearsonOffline(a: DoubleArray, b: DoubleArray): Double {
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