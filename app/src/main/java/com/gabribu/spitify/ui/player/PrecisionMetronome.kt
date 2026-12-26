package com.gabribu.spitify.ui.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import com.gabribu.spitify.ui.common.MetronomeIcons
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gabribu.core.analysis.DownloadedTrackProvider
import com.gabribu.core.analysis.InternalTrackAnalyzer
import com.gabribu.core.analysis.TrackProvider
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.LockSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

enum class ClickSound(val label: String) {
    WOOD("Legno Classico"),
    BEEP("Studio Beep"),
    RIMSHOT("Rimshot"),
    COWBELL("Cowbell")
}

enum class BeatMode(val label: String) {
    ACCENT("Accento forte"),
    NORMAL("Battito normale"),
    MUTE("Silenzio / Muto")
}

internal data class ActiveClickVoice(
    val samples: ShortArray,
    var readOffset: Int = 0,
    var startInChunk: Int = 0,
)

/**
 * Pure math & sample-accurate PCM scheduler at fixed DAC sample rate (default 44,100 Hz).
 * Eliminates coroutine/wall-clock drift by expressing every beat as an exact sample index.
 */
internal object MetronomeSampleClock {

    fun computeSamplesPerBeat(sampleRateHz: Int, bpm: Double): Int {
        val safeBpm = bpm.coerceIn(30.0, 300.0)
        return (sampleRateHz.toDouble() * 60.0 / safeBpm).roundToInt()
    }

    fun exactSamplesPerSubdivision(
        sampleRateHz: Int,
        bpm: Double,
        divisions: Int,
        speed: Float = 1f,
    ): Double {
        val safeBpm = bpm.coerceIn(30.0, 300.0)
        val safeSpeed = speed.coerceIn(0.25f, 3.0f)
        val safeDiv = divisions.coerceAtLeast(1)
        return (sampleRateHz.toDouble() * 60.0) / (safeBpm * safeSpeed * safeDiv)
    }

    fun computeSmartAnchor(
        writtenSamples: Long,
        sampleRateHz: Int,
        trackPositionMs: Long,
        firstBeatOffsetMs: Long,
        bpm: Double,
        divisions: Int,
        speed: Float,
    ): Pair<Long, Double> {
        val safeBpm = bpm.coerceIn(30.0, 300.0)
        val safeSpeed = speed.coerceIn(0.25f, 3.0f)
        val safeDiv = divisions.coerceAtLeast(1)
        val subIntervalMs = 60_000.0 / (safeBpm * safeSpeed * safeDiv)
        val elapsedMs = trackPositionMs - firstBeatOffsetMs
        val stepIndex = kotlin.math.ceil((elapsedMs / subIntervalMs) - 1e-6).toLong()
        val nextSubTrackMs = firstBeatOffsetMs + stepIndex * subIntervalMs
        val deltaMs = (nextSubTrackMs - trackPositionMs).coerceAtLeast(0.0)
        val nextSample = writtenSamples.toDouble() + (deltaMs * sampleRateHz.toDouble() / 1000.0)
        return stepIndex to nextSample
    }

    fun renderVoicesIntoBuffer(
        voices: MutableList<ActiveClickVoice>,
        outBuffer: ShortArray,
        chunkFrames: Int,
    ) {
        val accum = IntArray(chunkFrames)
        val it = voices.iterator()
        while (it.hasNext()) {
            val voice = it.next()
            val startOut = voice.startInChunk.coerceIn(0, chunkFrames - 1)
            val avail = voice.samples.size - voice.readOffset
            val room = chunkFrames - startOut
            val copyLen = minOf(avail, room)
            if (copyLen > 0) {
                for (k in 0 until copyLen) {
                    accum[startOut + k] += voice.samples[voice.readOffset + k].toInt()
                }
                voice.readOffset += copyLen
            }
            voice.startInChunk = 0
            if (voice.readOffset >= voice.samples.size) {
                it.remove()
            }
        }
        for (i in 0 until chunkFrames) {
            outBuffer[i] = accum[i]
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }
}

/**
 * Sample-accurate metronome using AudioTrack in MODE_STREAM with hardware-paced PCM generation.
 * Clicks are placed at exact sample indices computed at 44.1 kHz (`samplesPerBeat = 44100 * 60 / bpm`),
 * making timing drift physically impossible. Supports both standalone playhead and Smart Sync lock.
 */
internal class PrecisionMetronomeEngine {

    private val lifecycleLock = Any()
    private val sessionSeq = AtomicLong(0L)
    @Volatile private var worker: Thread? = null

    // Audio configuration (44.1 kHz hardware PCM stream priority)
    private val preferredSampleRates = intArrayOf(44_100, 48_000)
    private val channelConfig = AudioFormat.CHANNEL_OUT_MONO
    private val encoding = AudioFormat.ENCODING_PCM_16BIT

    // Click generation cache
    private val clickCache = mutableMapOf<ClickKey, ShortArray>()

    data class ClickKey(
        val frequency: Double,
        val amplitude: Double,
        val durationMs: Int,
        val decayMs: Int,
        val frequency2: Double = 0.0,
        val sampleRate: Int = 44_100,
    )

    fun start(
        bpm: Int,
        beatsPerBar: Int,
        subdivision: Subdivision = Subdivision.QUARTER,
        clickSound: ClickSound = ClickSound.WOOD,
        beatModes: List<BeatMode> = emptyList(),
        firstBeatOffsetMs: Long = 0L,
        playing: () -> Boolean = { true },
        positionMs: () -> Long = { SystemClock.elapsedRealtime() },
        onBeatCallback: ((beatIndex: Int, isAccent: Boolean) -> Unit)? = null, // beatIndex (0-based within bar)
        onError: ((Exception) -> Unit)? = null,
        exactBpm: Double = bpm.toDouble(),
        playbackSpeed: () -> Float = { 1f },
        syncToPlayer: Boolean = false,
    ) {
        val mySeq = sessionSeq.incrementAndGet()
        val prevWorker = worker
        prevWorker?.interrupt()

        val nextWorker = Thread({
            var output: AudioTrack? = null
            try {
                // Ensure any previous AudioTrack finishes releasing before opening a new one.
                if (prevWorker != null && prevWorker !== Thread.currentThread()) {
                    runCatching { prevWorker.join(200L) }
                }
                if (sessionSeq.get() != mySeq || Thread.currentThread().isInterrupted) return@Thread

                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

                val (createdTrack, activeSampleRate) = createTrack()
                output = createdTrack
                if (output.state != AudioTrack.STATE_INITIALIZED) {
                    val exception = IllegalStateException("AudioTrack was not initialized")
                    android.util.Log.e("PrecisionMetronome", exception.message ?: "AudioTrack initialization failed")
                    onError?.invoke(exception)
                    return@Thread
                }
                runCatching { output.setVolume(AudioTrack.getMaxVolume()) }

                val safeBpm = (if (exactBpm.isFinite()) exactBpm else bpm.toDouble()).coerceIn(30.0, 300.0)
                val safeBeatsPerBar = beatsPerBar.coerceAtLeast(1)
                val subDivisions = subdivision.divisions.coerceAtLeast(1)

                // Pre-generate clicks for this session at the resolved AudioTrack rate.
                val clickSet = makeClicks(clickSound, subdivision, activeSampleRate)
                val accentClick = clickSet.accentClick
                val regularClick = clickSet.regularClick
                val subdivisionClick = clickSet.subdivisionClick

                // Stream continuous 44.1 kHz PCM frames (~10 ms blocks) paced by DAC clock.
                val chunkFrames = (activeSampleRate / 100).coerceAtLeast(256)
                val mixBuffer = ShortArray(chunkFrames)
                val activeVoices = ArrayList<ActiveClickVoice>(8)

                var writtenSamples = 0L
                var stepIndex = 0L
                var localStep = 0L
                var anchorBaseSample = 0.0
                var wasPlaying = false

                // Smart Sync anchor coordinates (locked at start/seek/speed-change; drift-free in between).
                var anchorTrackPosMs = 0L
                var anchorWrittenSamples = 0L
                var lastSpeedScale = 1f

                while (!Thread.currentThread().isInterrupted && sessionSeq.get() == mySeq) {
                    val nowPlaying = playing()
                    if (!nowPlaying) {
                        if (wasPlaying) {
                            runCatching {
                                output.pause()
                                output.flush()
                            }
                            activeVoices.clear()
                            wasPlaying = false
                        }
                        LockSupport.parkNanos(10_000_000L)
                        continue
                    }

                    val speedScale = if (syncToPlayer) playbackSpeed().coerceIn(0.25f, 3.0f) else 1f
                    val exactSamplesPerSub = MetronomeSampleClock.exactSamplesPerSubdivision(
                        sampleRateHz = activeSampleRate,
                        bpm = safeBpm,
                        divisions = subDivisions,
                        speed = speedScale,
                    )

                    if (!wasPlaying) {
                        runCatching { output.play() }
                        wasPlaying = true
                        activeVoices.clear()
                        localStep = 0L
                        if (syncToPlayer) {
                            val currentPos = positionMs().coerceAtLeast(0L)
                            val (anchorStep, anchorSample) = MetronomeSampleClock.computeSmartAnchor(
                                writtenSamples = writtenSamples,
                                sampleRateHz = activeSampleRate,
                                trackPositionMs = currentPos,
                                firstBeatOffsetMs = firstBeatOffsetMs,
                                bpm = safeBpm,
                                divisions = subDivisions,
                                speed = speedScale,
                            )
                            stepIndex = anchorStep
                            anchorBaseSample = anchorSample
                            anchorTrackPosMs = currentPos
                            anchorWrittenSamples = writtenSamples
                            lastSpeedScale = speedScale
                        } else {
                            stepIndex = 0L
                            anchorBaseSample = writtenSamples.toDouble()
                        }
                    } else if (syncToPlayer) {
                        // Re-anchor ONLY on track seek jump or playback speed change — never continuously.
                        val currentPos = positionMs().coerceAtLeast(0L)
                        val elapsedAnchoredMs = ((writtenSamples - anchorWrittenSamples) * 1000.0 * lastSpeedScale / activeSampleRate).toLong()
                        val expectedPosMs = anchorTrackPosMs + elapsedAnchoredMs
                        val jumped = abs(currentPos - expectedPosMs) > 160L
                        val speedChanged = abs(speedScale - lastSpeedScale) > 0.01f
                        if (jumped || speedChanged) {
                            runCatching {
                                output.pause()
                                output.flush()
                                output.play()
                            }
                            activeVoices.clear()
                            localStep = 0L
                            val (anchorStep, anchorSample) = MetronomeSampleClock.computeSmartAnchor(
                                writtenSamples = writtenSamples,
                                sampleRateHz = activeSampleRate,
                                trackPositionMs = currentPos,
                                firstBeatOffsetMs = firstBeatOffsetMs,
                                bpm = safeBpm,
                                divisions = subDivisions,
                                speed = speedScale,
                            )
                            stepIndex = anchorStep
                            anchorBaseSample = anchorSample
                            anchorTrackPosMs = currentPos
                            anchorWrittenSamples = writtenSamples
                            lastSpeedScale = speedScale
                        }
                    }

                    // Place every beat whose nearest sample index falls inside
                    // [writtenSamples, writtenSamples + chunkFrames) without rounding overflow.
                    val windowEndSample = writtenSamples + chunkFrames
                    while (true) {
                        val eventSample = (anchorBaseSample + localStep * exactSamplesPerSub).roundToLong()
                        if (eventSample >= windowEndSample) break
                        val offsetInChunk = (eventSample - writtenSamples)
                            .toInt()
                            .coerceIn(0, chunkFrames - 1)
                        val isMainBeat = Math.floorMod(stepIndex, subDivisions.toLong()) == 0L
                        if (isMainBeat) {
                            val beatNumber = stepIndex / subDivisions
                            val currentBeatIndex = Math.floorMod(beatNumber.toInt(), safeBeatsPerBar)
                            val mode = beatModes.getOrElse(currentBeatIndex) {
                                if (currentBeatIndex == 0) BeatMode.ACCENT else BeatMode.NORMAL
                            }
                            if (mode != BeatMode.MUTE) {
                                val clickSamples = if (mode == BeatMode.ACCENT) accentClick else regularClick
                                activeVoices.add(
                                    ActiveClickVoice(
                                        samples = clickSamples,
                                        readOffset = 0,
                                        startInChunk = offsetInChunk,
                                    ),
                                )
                            }
                            onBeatCallback?.invoke(currentBeatIndex, mode == BeatMode.ACCENT)
                        } else {
                            activeVoices.add(
                                ActiveClickVoice(
                                    samples = subdivisionClick,
                                    readOffset = 0,
                                    startInChunk = offsetInChunk,
                                ),
                            )
                        }
                        stepIndex++
                        localStep++
                    }

                    MetronomeSampleClock.renderVoicesIntoBuffer(
                        voices = activeVoices,
                        outBuffer = mixBuffer,
                        chunkFrames = chunkFrames,
                    )

                    // Blocking write paces production 1:1 with the hardware DAC clock.
                    val written = output.write(mixBuffer, 0, chunkFrames, AudioTrack.WRITE_BLOCKING)
                    if (written > 0) {
                        writtenSamples += written
                    } else {
                        LockSupport.parkNanos(2_000_000L)
                    }
                }
            } catch (exception: Exception) {
                if (!Thread.currentThread().isInterrupted && sessionSeq.get() == mySeq) {
                    android.util.Log.e("PrecisionMetronome", "Metronome audio loop error", exception)
                    onError?.invoke(exception)
                }
            } finally {
                output?.let { track ->
                    runCatching {
                        if (track.state == AudioTrack.STATE_INITIALIZED) {
                            track.pause()
                            track.flush()
                        }
                    }
                    runCatching { track.release() }
                }
            }
        }, "PrecisionMetronome").apply {
            isDaemon = true
        }
        synchronized(lifecycleLock) {
            worker = nextWorker
        }
        nextWorker.start()
    }

    fun stop() {
        sessionSeq.incrementAndGet()
        synchronized(lifecycleLock) {
            worker?.interrupt()
            worker = null
        }
    }

    private fun createTrack(): Pair<AudioTrack, Int> {
        val nativeRate = runCatching {
            AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
        }.getOrDefault(44_100).takeIf { it in 8_000..192_000 } ?: 44_100

        val candidates = (preferredSampleRates.toList() + nativeRate).distinct()
        var chosenRate = candidates.first()
        var chosenMinBytes = 0
        for (rate in candidates) {
            val min = AudioTrack.getMinBufferSize(rate, channelConfig, encoding)
            if (min > 0) {
                chosenRate = rate
                chosenMinBytes = min
                break
            }
        }
        if (chosenMinBytes <= 0) {
            throw IllegalStateException("AudioTrack minimum buffer size unavailable for metronome")
        }
        val rawBufferBytes = chosenMinBytes.coerceAtLeast(2048)
        val safeBufferBytes = (rawBufferBytes + 1) and 1.inv()

        fun build(performanceMode: Int): AudioTrack {
            val builder = AudioTrack.Builder()
                // USAGE_MEDIA ensures clicks stay loud & clear over ExoPlayer without ducking
                // or routing to muted notification/sonification volume.
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(chosenRate)
                        .setChannelMask(channelConfig)
                        .setEncoding(encoding)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(safeBufferBytes)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(performanceMode)
            }
            return builder.build()
        }

        val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { build(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY) }
                .takeIf { it.getOrNull()?.state == AudioTrack.STATE_INITIALIZED }
                ?.getOrNull()
                ?: build(AudioTrack.PERFORMANCE_MODE_NONE)
        } else {
            build(AudioTrack.PERFORMANCE_MODE_NONE)
        }
        return track to chosenRate
    }

    private fun makeClicks(clickSound: ClickSound, subdivision: Subdivision, activeRate: Int): ClickSet {
        fun tone(frequency: Double, amplitude: Double, durationMs: Int, decayMs: Int = 0, frequency2: Double = 0.0): ShortArray {
            val key = ClickKey(frequency, amplitude, durationMs, decayMs, frequency2, activeRate)
            return synchronized(clickCache) {
                clickCache.getOrPut(key) {
                    val count = (activeRate * durationMs / 1000).coerceAtLeast(1)
                    val attackSamples = maxOf(1.0, activeRate * 0.0003) // crisp 0.3 ms wood transient
                    val releaseSamples = maxOf(1.0, activeRate * 0.003)
                    ShortArray(count) { i ->
                        val t = i / activeRate.toDouble()
                        val fadeIn = minOf(1.0, i / attackSamples)
                        val fadeOut = minOf(1.0, (count - i) / releaseSamples).coerceAtLeast(0.0)
                        val decay = if (decayMs > 0) exp(-t * 1000.0 / decayMs) else 1.0
                        val signal = if (frequency2 > 0.0) {
                            (cos(2.0 * PI * frequency * t) * 0.68 + cos(2.0 * PI * frequency2 * t) * 0.32) * amplitude
                        } else {
                            cos(2.0 * PI * frequency * t) * amplitude
                        }
                        (signal * fadeIn * fadeOut * decay * Short.MAX_VALUE)
                            .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                }
            }
        }

        return when (clickSound) {
            ClickSound.WOOD -> ClickSet(
                accentClick = tone(1520.0, 0.95, 42, 16, frequency2 = 2280.0),
                compoundClick = tone(1220.0, 0.85, 36, 14, frequency2 = 1830.0),
                regularClick = tone(1040.0, 0.78, 34, 13, frequency2 = 1560.0),
                subdivisionClick = tone(1920.0, 0.42, 20, 9, frequency2 = 2880.0),
            )
            ClickSound.BEEP -> ClickSet(
                accentClick = tone(2000.0, 0.85, 50, 80),
                compoundClick = tone(1500.0, 0.65, 40, 60),
                regularClick = tone(1200.0, 0.50, 35, 50),
                subdivisionClick = tone(2400.0, 0.25, 20, 30)
            )
            ClickSound.RIMSHOT -> ClickSet(
                accentClick = tone(2400.0, 0.90, 35, 30, frequency2 = 1200.0),
                compoundClick = tone(2000.0, 0.70, 30, 25, frequency2 = 1000.0),
                regularClick = tone(1600.0, 0.55, 25, 20, frequency2 = 800.0),
                subdivisionClick = tone(3000.0, 0.25, 15, 15)
            )
            ClickSound.COWBELL -> ClickSet(
                accentClick = tone(800.0, 0.85, 60, 70, frequency2 = 540.0),
                compoundClick = tone(720.0, 0.65, 50, 60, frequency2 = 480.0),
                regularClick = tone(640.0, 0.50, 45, 50, frequency2 = 430.0),
                subdivisionClick = tone(1100.0, 0.25, 25, 30)
            )
        }
    }
}

/**
 * Subdivision types for metronome
 */
enum class Subdivision(val divisions: Int, val label: String) {
    QUARTER(1, "¼"),
    EIGHTH(2, "⅛"),
    TRIPLET(3, "⅜"),
    SIXTEENTH(4, "⅟₁₆"),
}

/**
 * Data class to hold four click sounds (since Kotlin doesn't have Quadruple).
 */
internal data class ClickSet(
    val accentClick: ShortArray,
    val compoundClick: ShortArray,
    val regularClick: ShortArray,
    val subdivisionClick: ShortArray
)

/**
 * Media3 playhead clock that extrapolates position from last sample time.
 * Uses elapsedRealtimeNanos for drift-free extrapolation.
 */
internal class Media3PositionClock(
    private val nanoClock: () -> Long = SystemClock::elapsedRealtimeNanos,
) {
    @Volatile private var positionMs = 0L
    @Volatile private var sampledAtNs = nanoClock()
    @Volatile private var isPlaying = false
    @Volatile private var speed = 1f

    fun update(position: Long, playing: Boolean = true, speed: Float = 1f) {
        positionMs = position.coerceAtLeast(0L)
        sampledAtNs = nanoClock()
        isPlaying = playing
        this.speed = if (speed.isFinite()) speed.coerceIn(0.25f, 3.0f) else 1f
    }

    fun positionMs(): Long {
        if (!isPlaying) return positionMs
        val elapsedMs = ((nanoClock() - sampledAtNs).coerceAtLeast(0L) / 1_000_000.0) * speed
        return (positionMs + elapsedMs).toLong().coerceAtLeast(0L)
    }
}

internal data class TempoResult(
    val bpm: Int,
    val firstBeatOffsetMs: Long,
    val beatsPerBar: Int,
    val confidence: Float,
    val key: String? = null,
    val keyConfidence: Float = 0f,
    val exactBpm: Double = bpm.toDouble(),
)

/**
 * Real-time tempo and key analyzer using timestamp-resampled spectral flux + chromagram.
 */
internal class PrecisionTempoAnalyzer(private val samplePeriodMs: Long = 20L) {
    private val flux = ArrayList<Float>()
    private val timestampsMs = ArrayList<Long>()
    private val chroma = ArrayList<FloatArray>()
    private var previousSpectrum = FloatArray(0)
    private var syntheticClockMs = 0L

    // Krumhansl-Kessler key profiles
    private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
    private val CAMELOT_MAJOR = arrayOf("8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B")
    private val CAMELOT_MINOR = arrayOf("5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A")

    @Synchronized
    fun addSpectrum(fft: ByteArray) {
        val ts = syntheticClockMs
        syntheticClockMs += samplePeriodMs.coerceAtLeast(1L)
        addSpectrum(fft, ts)
    }

    @Synchronized
    fun addSpectrum(fft: ByteArray, timestampMs: Long) {
        if (fft.size < 8) return
        val magnitudes = FloatArray(fft.size / 2)
        for (bin in 1 until magnitudes.size) {
            val real = fft[bin * 2].toInt().toFloat()
            val imaginary = fft[bin * 2 + 1].toInt().toFloat()
            magnitudes[bin] = sqrt(real * real + imaginary * imaginary)
        }
        if (previousSpectrum.size != magnitudes.size) previousSpectrum = FloatArray(magnitudes.size)

        // Weighted spectral flux for tempo (prioritize kick/bass punch & snare attack)
        val bandEdges = intArrayOf(2, 4, 8, 16, 32, 64, 128).map { it.coerceAtMost(magnitudes.lastIndex) }
        val bandWeights = floatArrayOf(1.45f, 1.35f, 1.15f, 1.0f, 0.85f, 0.65f)
        var fluxSum = 0f
        for (band in 1 until bandEdges.size) {
            var bandFlux = 0f
            for (bin in bandEdges[band - 1] until bandEdges[band]) {
                bandFlux += max(0f, magnitudes[bin] - previousSpectrum[bin])
            }
            fluxSum += bandFlux * bandWeights[(band - 1).coerceAtMost(bandWeights.lastIndex)]
        }
        previousSpectrum = magnitudes
        if (timestampsMs.isNotEmpty() && timestampMs < timestampsMs.last() - 500L) {
            clear()
        }
        flux += fluxSum
        timestampsMs += timestampMs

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
        val maxFrames = (30_000 / samplePeriodMs.coerceAtLeast(1L)).toInt()
        if (flux.size > maxFrames) {
            val drop = flux.size - maxFrames
            flux.subList(0, drop).clear()
            timestampsMs.subList(0, drop).clear()
            chroma.subList(0, drop).clear()
        }
    }

    @Synchronized
    fun clear() {
        flux.clear()
        timestampsMs.clear()
        chroma.clear()
        previousSpectrum = FloatArray(0)
        syntheticClockMs = 0L
    }

    @Synchronized
    fun analyze(): TempoResult? {
        if (flux.size < 20 || timestampsMs.size != flux.size) return null
        val t0 = timestampsMs.first()
        val tEnd = timestampsMs.last()
        val spanMs = (tEnd - t0).coerceAtLeast(0L)
        if (spanMs < 1100L) return null

        // Resample onto a uniform 10 ms grid so 25 Hz (40 ms) Visualizer frames never cause 2x BPM drift.
        val gridStepMs = 10L
        val gridSize = (spanMs / gridStepMs).toInt() + 1
        val grid = FloatArray(gridSize)
        var src = 0
        for (i in 0 until gridSize) {
            val t = t0 + i * gridStepMs
            while (src + 1 < timestampsMs.size && timestampsMs[src + 1] < t) src++
            if (src + 1 >= timestampsMs.size || timestampsMs[src + 1] == timestampsMs[src]) {
                grid[i] = flux[src]
            } else {
                val frac = (t - timestampsMs[src]).toFloat() / (timestampsMs[src + 1] - timestampsMs[src]).toFloat()
                grid[i] = flux[src] + (flux[src + 1] - flux[src]) * frac.coerceIn(0f, 1f)
            }
        }

        // Smooth & zero-mean onset envelope across ±20 ms to bridge 40 ms Visualizer cadence
        val smoothed = FloatArray(gridSize) { i ->
            val from = max(0, i - 2)
            val to = minOf(gridSize - 1, i + 2)
            var sum = 0f
            for (k in from..to) sum += grid[k]
            sum / (to - from + 1)
        }
        val mean = smoothed.average().toFloat()
        for (i in smoothed.indices) smoothed[i] = max(0f, smoothed[i] - mean)

        // Autocorrelation over 60–190 BPM with octave disambiguation prior & parabolic refinement.
        val minLag = (60_000.0 / (190.0 * gridStepMs)).toInt().coerceAtLeast(1)
        val maxLag = maxOf(
            minLag,
            (60_000.0 / (60.0 * gridStepMs)).toInt().coerceAtMost((smoothed.size * 3 / 4).coerceAtLeast(minLag)),
        )
        val rawScores = DoubleArray(maxLag + 1)
        for (lag in minLag..maxLag) {
            var score = 0.0
            val count = smoothed.size - lag
            if (count <= 0) continue
            for (i in 0 until count) score += smoothed[i] * smoothed[i + lag]
            rawScores[lag] = score / count.toDouble()
        }

        var bestLag = minLag
        var bestWeightedScore = -1.0
        var bestRawScore = 0.0
        var secondScore = 0.0
        for (lag in minLag..maxLag) {
            val raw = rawScores[lag]
            if (raw <= 0.0) continue
            val candidateBpm = 60_000.0 / (lag * gridStepMs)
            // Gentle log-normal prior around 118 BPM avoids spurious 60/180 BPM octave flips.
            val octaveDelta = log2(candidateBpm / 118.0)
            val octavePrior = exp(-0.18 * octaveDelta * octaveDelta)
            val harmonicBoost = if (lag * 2 <= maxLag) 0.22 * rawScores[lag * 2] else 0.0
            val weighted = (raw + harmonicBoost) * octavePrior
            if (weighted > bestWeightedScore) {
                secondScore = bestWeightedScore.coerceAtLeast(0.0)
                bestWeightedScore = weighted
                bestRawScore = raw
                bestLag = lag
            } else if (weighted > secondScore) {
                secondScore = weighted
            }
        }
        if (bestRawScore <= 0.0) return null

        val refinedLag = if (bestLag in (minLag + 1) until maxLag) {
            val y1 = rawScores[bestLag - 1]
            val y2 = rawScores[bestLag]
            val y3 = rawScores[bestLag + 1]
            val denom = (y1 - 2.0 * y2 + y3)
            if (abs(denom) > 1e-9) bestLag + (0.5 * (y1 - y3) / denom).coerceIn(-0.5, 0.5) else bestLag.toDouble()
        } else {
            bestLag.toDouble()
        }

        val exactBpm = (60_000.0 / (refinedLag * gridStepMs)).coerceIn(60.0, 190.0)
        val bpm = exactBpm.roundToInt()

        // Grid phase-locking: pick the phase inside [0, beatPeriodMs) maximizing aligned onset energy.
        val periodFrames = 60_000.0 / (exactBpm * gridStepMs)
        val maxPhase = periodFrames.toInt().coerceAtLeast(1)
        var bestPhaseFrames = 0
        var bestPhaseEnergy = -1.0
        for (phase in 0 until maxPhase) {
            var e = 0.0
            var k = 0
            while (true) {
                val idx = (phase + k * periodFrames).roundToInt()
                if (idx >= smoothed.size) break
                e += smoothed[idx]
                k++
            }
            if (e > bestPhaseEnergy) {
                bestPhaseEnergy = e
                bestPhaseFrames = phase
            }
        }
        val rawFirstBeatMs = t0 + (bestPhaseFrames * gridStepMs)
        val beatPeriodMs = 60_000.0 / exactBpm
        val firstBeat = ((rawFirstBeatMs % beatPeriodMs) + beatPeriodMs).rem(beatPeriodMs).roundToLong()

        // Meter inference
        val meter = inferMeter(bestLag, smoothed, bestPhaseFrames)

        // Confidence
        val tempoConfidence = (bestWeightedScore / (bestWeightedScore + secondScore + 1e-9)).toFloat().coerceIn(0f, 1f)

        // Key detection from accumulated chroma
        val keyResult = estimateKey()

        return TempoResult(bpm, firstBeat, meter, tempoConfidence, keyResult?.first, keyResult?.second ?: 0f, exactBpm)
    }

    private fun inferMeter(beatLag: Int, envelope: FloatArray, firstBeatFrame: Int): Int {
        val beatSamples = (firstBeatFrame until envelope.size step beatLag).map { envelope[it] }
        if (beatSamples.size < 8) return 4 // Default to 4/4
        var bestMeter = 4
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

/**
 * Tap Tempo detector using exponential moving average for smooth, responsive BPM updates.
 * Includes precision analysis: real-time deviation in ms, stability score, and consistency metrics.
 */
internal class TapTempoDetector {
    private var lastTapNs = 0L
    private var intervals = mutableListOf<Long>()
    private var instantBpms = mutableListOf<Double>()
    private var emaBpm: Double = 120.0
    private val alpha = 0.3 // EMA smoothing factor (0.3 = responsive but stable)

    data class PrecisionMetrics(
        val currentBpm: Int,
        val averageDeviationMs: Float, // Average deviation from median interval in ms
        val stability: Float, // 0-1, higher = more consistent tapping
        val tapCount: Int,
        val lastDeviationMs: Float, // Deviation of last tap from expected
    )

    fun tap(): Int {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        if (lastTapNs > 0) {
            val intervalMs = (nowNs - lastTapNs) / 1_000_000L
            if (intervalMs in 200L..3000L) { // 20-300 BPM range
                intervals.add(intervalMs)
                if (intervals.size > 16) intervals.removeAt(0)
                // Calculate BPM from median of recent intervals for robustness
                val sorted = intervals.sorted()
                val medianInterval = if (sorted.size % 2 == 0) {
                    (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
                } else {
                    sorted[sorted.size / 2].toDouble()
                }
                val instantBpm = 60_000.0 / medianInterval
                instantBpms.add(instantBpm)
                if (instantBpms.size > 16) instantBpms.removeAt(0)
                emaBpm = alpha * instantBpm + (1 - alpha) * emaBpm
            }
        }
        lastTapNs = nowNs
        return emaBpm.roundToInt().coerceIn(20, 300)
    }

    fun getPrecisionMetrics(): PrecisionMetrics {
        if (intervals.size < 2) {
            return PrecisionMetrics(
                currentBpm = currentBpm(),
                averageDeviationMs = 0f,
                stability = 0f,
                tapCount = intervals.size + 1,
                lastDeviationMs = 0f,
            )
        }
        val sorted = intervals.sorted()
        val medianInterval = if (sorted.size % 2 == 0) {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        } else {
            sorted[sorted.size / 2].toDouble()
        }
        // Calculate deviations from median
        val deviations = intervals.map { abs(it - medianInterval).toFloat() }
        val avgDeviation = deviations.average().toFloat()
        val lastDeviation = if (intervals.isNotEmpty()) abs(intervals.last() - medianInterval).toFloat() else 0f
        // Stability: inverse of coefficient of variation
        val cv = if (medianInterval > 0) (deviations.average() / medianInterval).toFloat() else 1f
        val stability = (1.0f - cv.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        return PrecisionMetrics(
            currentBpm = emaBpm.roundToInt().coerceIn(20, 300),
            averageDeviationMs = avgDeviation,
            stability = stability,
            tapCount = intervals.size + 1,
            lastDeviationMs = lastDeviation,
        )
    }

    fun reset() {
        lastTapNs = 0L
        intervals.clear()
        instantBpms.clear()
        emaBpm = 120.0
    }

    fun currentBpm(): Int = emaBpm.roundToInt().coerceIn(20, 300)
}

/**
 * Microphone-based auto tempo detector using AudioRecord for low-latency capture.
 */
internal class MicrophoneTempoDetector(
    private val context: Context,
    private val sampleRate: Int = 48000,
    private val bufferSizeMs: Int = 100,
) {
    private var recorder: AudioRecord? = null
    private var captureThread: Thread? = null
    private val analyzer = PrecisionTempoAnalyzer(20L)
    private val captureEnabled = AtomicBoolean(false)
    private val _result = MutableStateFlow<TempoResult?>(null)
    val result: kotlinx.coroutines.flow.StateFlow<TempoResult?> = _result

    fun start(): Boolean {
        if (recorder != null) return true
        val hasPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return false

        val minBuffer = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return false
        val bufferBytes = maxOf(minBuffer, sampleRate * bufferSizeMs / 1000 * 2)
        val created = runCatching {
            AudioRecord.Builder()
                .setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .build()
        }.getOrNull() ?: return false

        if (created.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { created.release() }
            return false
        }

        recorder = created
        analyzer.clear()
        captureEnabled.set(true)
        val started = runCatching { created.startRecording() }.isSuccess
        if (!started) {
            captureEnabled.set(false)
            runCatching { created.release() }
            recorder = null
            return false
        }

        captureThread = Thread({
            val buffer = ByteArray(bufferBytes)
            while (captureEnabled.get() && !Thread.currentThread().isInterrupted) {
                val rec = recorder ?: break
                val read = runCatching { rec.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING) }.getOrDefault(-1)
                if (read > 0) {
                    val fft = ByteArray(read)
                    System.arraycopy(buffer, 0, fft, 0, read)
                    analyzer.addSpectrum(fft)
                } else {
                    try {
                        Thread.sleep(10)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }, "MicTempoCapture").apply { isDaemon = true; start() }
        return true
    }

    fun stop(): TempoResult? {
        captureEnabled.set(false)
        captureThread?.interrupt()
        runCatching { captureThread?.join(500) }
        captureThread = null
        val rec = recorder
        recorder = null
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        val result = analyzer.analyze()
        _result.value = result
        return result
    }
}

/**
 * Internal track analyzer for offline analysis of the currently playing track.
 * Decodes local audio files (downloaded tracks) to extract precise onset/beat positions,
 * BPM curve over time, and rhythm stability metrics.
 */
internal class InternalTrackAnalyzer(
    private val context: Context,
    private val musicPlayer: com.gabribu.spitify.playback.MusicPlayer,
    private val downloadedTrackDao: com.gabribu.spitify.data.local.db.DownloadedTrackDao,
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
    )

    /**
     * Analyzes the currently playing track if it's a downloaded local file.
     * Returns null if the track is not downloaded or analysis fails.
     */
    suspend fun analyzeCurrentTrack(): TrackAnalysisResult? {
        val currentTrack = musicPlayer.state.value.current
            ?: return null

        // Check if this track is downloaded locally
        val downloadKey = makeDownloadKey(currentTrack.artist, currentTrack.title)
        val downloadedTrack = downloadedTrackDao.findByTrackKey(downloadKey)
            ?: return null

        val filePath = downloadedTrack.filePath
        if (filePath.isBlank()) return null

        val file = java.io.File(filePath)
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
    private fun analyzeAudioFile(file: java.io.File): TrackAnalysisResult? {
        val extractor = android.media.MediaExtractor()
        var codec: android.media.MediaCodec? = null
        val pcm = ArrayList<Float>(48_000 * 30) // Up to 30 seconds at 48kHz (reduced from 60s)
        return try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(android.media.MediaFormat.KEY_MIME) ?: return null
            codec = android.media.MediaCodec.createDecoderByType(mime).also { it.configure(inputFormat, null, null, 0); it.start() }
            val info = android.media.MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var sampleCount = 0
            val maxSamples = 48_000 * 30 // 30 seconds max for analysis (reduced from 60s)
            while (!outputDone && sampleCount < maxSamples) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val buffer = codec.getInputBuffer(inputIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0, android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM)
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
                    if (info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }

            if (pcm.size < 48_000 * 5) return null // Need at least 5 seconds

            // Compute STFT-based spectral flux for precise onset detection
            val sampleRate = 48_000
            val hop = 960 // 20ms at 48kHz
            val fftSize = 512
            val bandEdges = intArrayOf(2, 4, 8, 16, 32, 64, 128).map { it.coerceAtMost(fftSize / 2 - 1) }
            val flux = ArrayList<Float>()
            val chromaFrames = ArrayList<FloatArray>()
            val window = FloatArray(fftSize) { i -> (0.5f * (1f - cos((2f * PI * i / (fftSize - 1)).toFloat()))).toFloat() }
            val previousMag = FloatArray(fftSize / 2)
            val real = FloatArray(fftSize)
            val imag = FloatArray(fftSize)
            val pitchClassOfBin = IntArray(fftSize / 2) { bin ->
                val hz = bin.toDouble() * sampleRate / fftSize
                if (hz < 65.0 || hz > 2_100.0) -1 else ((12.0 * log2(hz / 440.0)).roundToInt() + 9).mod(12)
            }
            val onsets = ArrayList<Long>()
            val analysisStartTime = System.currentTimeMillis()
            val maxFrames = minOf((pcm.size - fftSize) / hop, 1500) // Limit to ~30s worth of frames

            for ((frameIdx, start) in (0 until pcm.size - fftSize step hop).withIndex()) {
                // Timeout check every 100 frames (~200ms of audio)
                if (frameIdx % 100 == 0 && System.currentTimeMillis() - analysisStartTime > 25_000) {
                    break // Timeout after 25 seconds
                }
                if (frameIdx >= maxFrames) break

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
                    if (k == 0) flux += bandFlux // Store total flux per frame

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

            // Detect onsets from flux peaks
            val fluxArray = flux.toFloatArray()
            val smoothedFlux = smoothFlux(fluxArray)
            val peakFrames = findPeaks(smoothedFlux, minDistance = 25) // ~500ms minimum
            val onsetPositions = peakFrames.map { it.toLong() * hop * 1000 / sampleRate } // Convert to ms

            // Compute BPM curve over time using sliding window autocorrelation
            val bpmCurve = computeBpmCurve(smoothedFlux, hop, sampleRate)

            // Analyze rhythm stability
            val (rhythmStability, avgDeviation) = analyzeRhythmStability(onsetPositions, bpmCurve.firstOrNull()?.second ?: 120f)

            // Use existing analyzer for overall BPM/meter/key
            val detector = PrecisionTempoAnalyzer(20L)
            val syntheticFft = ByteArray(fftSize)
            for (i in flux.indices) {
                val value = flux[i].coerceIn(0f, 1f)
                val mag = (value * 127).toInt().toByte()
                syntheticFft[2] = mag
                syntheticFft[3] = 0
                detector.addSpectrum(syntheticFft)
            }
            val result = detector.analyze()

            // Offline key detection from chroma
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

            result?.copy(
                key = keyResult?.first,
                keyConfidence = keyResult?.second ?: 0f
            )?.let { tempoResult ->
                TrackAnalysisResult(
                    bpm = tempoResult.bpm,
                    firstBeatOffsetMs = tempoResult.firstBeatOffsetMs,
                    beatsPerBar = tempoResult.beatsPerBar,
                    confidence = tempoResult.confidence,
                    key = tempoResult.key,
                    keyConfidence = tempoResult.keyConfidence,
                    onsetPositionsMs = onsetPositions,
                    bpmCurve = bpmCurve,
                    rhythmStability = rhythmStability,
                    averageDeviationMs = avgDeviation,
                )
            }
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
        // Subtract mean for autocorrelation
        val mean = smoothed.average().toFloat()
        for (i in smoothed.indices) smoothed[i] = max(0f, smoothed[i] - mean)
        return smoothed
    }

    private fun findPeaks(signal: FloatArray, minDistance: Int): List<Int> {
        val peaks = ArrayList<Int>()
        var lastPeak = -minDistance
        for (i in 1 until signal.lastIndex) {
            if (signal[i] > signal[i - 1] && signal[i] >= signal[i + 1] && signal[i] > signal.average() * 1.5) {
                if (i - lastPeak >= minDistance) {
                    peaks.add(i)
                    lastPeak = i
                }
            }
        }
        return peaks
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

    private fun analyzeRhythmStability(onsets: List<Long>, globalBpm: Float): Pair<Float, Float> {
        if (onsets.size < 4) return 0f to 0f
        val beatIntervalMs = 60_000.0 / globalBpm
        val deviations = mutableListOf<Float>()
        var prevOnset: Long? = null
        for (onset in onsets) {
            if (prevOnset != null) {
                val interval = onset - prevOnset!!
                val expectedBeats = (interval / beatIntervalMs).roundToInt().coerceAtLeast(1)
                val expectedInterval = expectedBeats * beatIntervalMs
                val deviation = abs(interval - expectedInterval).toFloat()
                deviations.add(deviation)
            }
            prevOnset = onset
        }
        if (deviations.isEmpty()) return 0f to 0f
        val avgDeviation = deviations.average().toFloat()
        val stability = (1.0 - (avgDeviation / beatIntervalMs).coerceIn(0.0, 1.0)).toFloat()
        return stability to avgDeviation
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

@Composable
internal fun PrecisionMetronomeSheet(
    onDismiss: () -> Unit,
    player: com.gabribu.spitify.playback.MusicPlayer,
    isPlaying: Boolean,
    trackKey: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { PrecisionMetronomeEngine() }
    val playheadClock = remember { Media3PositionClock() }
    val tapDetector = remember { TapTempoDetector() }
    val micDetector = remember(context) { MicrophoneTempoDetector(context.applicationContext) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val downloadedTrackDao = remember { player.downloadedTrackDao.get() }
    val internalAnalyzer = remember {
        InternalTrackAnalyzer(
            context = context,
            trackProvider = object : TrackProvider {
                override val currentTrack: TrackProvider.TrackInfo?
                    get() = player.state.value.current?.let {
                        TrackProvider.TrackInfo(it.artist, it.title)
                    }
            },
            downloadedTrackProvider = object : DownloadedTrackProvider {
                override fun findTrackFile(artist: String, title: String): java.io.File? {
                    val downloadKey = InternalTrackAnalyzer.makeDownloadKey(artist, title)
                    val track = kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                        downloadedTrackDao.findByTrackKey(downloadKey)
                    }
                    val file = track?.filePath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
                    return file?.takeIf { it.exists() && it.canRead() }
                }
            },
        )
    }

    LaunchedEffect(player, isPlaying) {
        while (isPlaying) {
            playheadClock.update(player.currentPositionMs())
            kotlinx.coroutines.delay(8L)
        }
    }

    var bpm by remember { mutableIntStateOf(120) }
    var beatsPerBar by remember { mutableIntStateOf(4) }
    var subdivision by remember { mutableStateOf(Subdivision.QUARTER) }
    var firstBeat by remember { mutableLongStateOf(0L) }
    var analysisAnchorPositionMs by remember { mutableLongStateOf(0L) }
    var analysisRequest by remember { mutableIntStateOf(0) }
    var listening by remember { mutableStateOf(false) }
    var micListening by remember { mutableStateOf(false) }
    var internalAnalyzing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Analisi BPM e tonalità automatica durante la riproduzione") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var metronomeRunning by remember { mutableStateOf(false) }
    var litBeat by remember { mutableIntStateOf(-1) }
    var detectedKey by remember { mutableStateOf<String?>(null) }
    var keyConfidence by remember { mutableStateOf(0f) }
    var internalResult by remember { mutableStateOf<InternalTrackAnalyzer.TrackAnalysisResult?>(null) }
    val captureEnabled = remember { AtomicBoolean(false) }
    val audioSessionId = player.currentAudioSessionId()
    var maxCaptureRateHz by remember { mutableIntStateOf(20_000) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            maxCaptureRateHz = runCatching { Visualizer.getMaxCaptureRate() }.getOrDefault(20_000).coerceAtLeast(1)
        }
    }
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
                    beatsPerBar = result.beatsPerBar
                    detectedKey = result.key
                    keyConfidence = result.keyConfidence
                    message = "File analizzato · ${result.bpm} BPM · ${result.key ?: "tonalità non rilevata"} · confidenza ${(result.confidence * 100).toInt()}%"
                } else message = "Analisi non riuscita: audio troppo breve o non decodificabile"
            }
        }
    }

    // Auto internal analysis on track change — runs in background regardless of selected tab
    LaunchedEffect(trackKey, isPlaying) {
        if (!isPlaying || trackKey.isNullOrBlank()) return@LaunchedEffect
        scope.launch {
            // Small delay to let playback stabilize
            kotlinx.coroutines.delay(1_500L)
            internalAnalyzing = true
            message = "Analisi interna automatica del brano scaricato…"
            val result: InternalTrackAnalyzer.TrackAnalysisResult? = withTimeoutOrNull(30_000) {
                withContext(Dispatchers.IO) {
                    internalAnalyzer.analyzeCurrentTrack()
                }
            }
            internalAnalyzing = false
            if (result != null) {
                internalResult = result
                bpm = result.bpm
                firstBeat = result.firstBeatOffsetMs
                beatsPerBar = result.beatsPerBar
                detectedKey = result.key
                keyConfidence = result.keyConfidence
                message = "Auto-analisi completata: ${result.bpm} BPM · ${result.beatsPerBar}/4 · Stabilità ${(result.rhythmStability * 100).toInt()}% · Deviazione ${result.averageDeviationMs.toInt()}ms · Tonalità: ${result.key ?: "?"} (${(result.keyConfidence * 100).toInt()}%)"
            } else {
                message = "Auto-analisi: brano non scaricato o analisi non completata. Scarica il brano per analisi precisa."
            }
        }
    }

    DisposableEffect(Unit) { onDispose { engine.stop() } }

    LaunchedEffect(metronomeRunning, bpm, beatsPerBar, subdivision, firstBeat) {
        if (metronomeRunning) {
            engine.start(
                bpm = bpm,
                beatsPerBar = beatsPerBar,
                subdivision = subdivision,
                firstBeatOffsetMs = firstBeat,
                playing = { true }, // Metronome runs independently of player
                positionMs = playheadClock::positionMs,
                onBeatCallback = { beatIdx, _ -> mainHandler.post { litBeat = beatIdx } }
            )
            while (metronomeRunning) {
                val interval = (60_000.0 / bpm).toLong().coerceAtLeast(1L)
                val beatPosition = playheadClock.positionMs() - firstBeat
                litBeat = if (beatsPerBar > 0 && beatPosition >= 0L) ((beatPosition / interval) % beatsPerBar).toInt() else -1
                kotlinx.coroutines.delay(40L)
            }
        } else {
            engine.stop()
            litBeat = -1
        }
    }

    // Visualizer for auto-detect from playback
    LaunchedEffect(audioSessionId) {
        if (audioSessionId <= 0) return@LaunchedEffect
        var visualizer: Visualizer? = null
        withContext(Dispatchers.IO) {
            visualizer = runCatching { Visualizer(audioSessionId) }.getOrNull()
            visualizer?.let { vis ->
                runCatching {
                    val captureSize = Visualizer.getCaptureSizeRange().last()
                    vis.captureSize = captureSize
                    vis.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit
                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                            if (captureEnabled.get() && fft != null) analyzer.addSpectrum(fft)
                        }
                    }, captureRateMsInt, false, true)
                    vis.enabled = true
                }
            }
        }
        if (visualizer == null) {
            message = "Visualizer non disponibile per questo output"
        }
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            withContext(Dispatchers.IO) {
                visualizer?.let { vis ->
                    runCatching {
                        vis.enabled = false
                        vis.release()
                    }
                }
            }
        }
    }

    // Auto-detect from playback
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
                beatsPerBar = result.beatsPerBar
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

    // Microphone auto-detect
    LaunchedEffect(micListening) {
        if (micListening) {
            val started = withContext(Dispatchers.Default) { micDetector.start() }
            if (!started) {
                message = "Permesso microfono o buffer audio non disponibile"
                micListening = false
                return@LaunchedEffect
            }
            message = "Ascolto dal microfono… suona o canta il ritmo"
            try {
                kotlinx.coroutines.delay(10_000L)
                val result = withContext(Dispatchers.Default) { micDetector.stop() }
                if (result != null) {
                    bpm = result.bpm
                    beatsPerBar = result.beatsPerBar
                    detectedKey = result.key
                    keyConfidence = result.keyConfidence
                    firstBeat = playheadClock.positionMs() + result.firstBeatOffsetMs
                    message = "Microfono: ${result.bpm} BPM · ${result.beatsPerBar}/4 · confidenza ${(result.confidence * 100).toInt()}%"
                } else {
                    message = "Segnale microfono insufficiente"
                }
            } catch (e: Exception) {
                message = "Errore microfono: ${e.message}"
            } finally {
                micListening = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(32.dp),
            color = Color(0xE61A1B23),
            contentColor = Color.White,
            border = androidx.compose.foundation.BorderStroke(
                0.8.dp,
                Color.White.copy(alpha = 0.20f),
            ),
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
                    listOf("Brano", "File audio", "Microfono", "Analisi Interna").forEachIndexed { index, label ->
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
                    // Main metronome controls
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("$bpm", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                            Text("BPM", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        if (detectedKey != null) {
                            Text("Tonalità: $detectedKey (${(keyConfidence * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        // Time signature picker
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(onClick = { beatsPerBar = (beatsPerBar - 1).coerceIn(2, 12) }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Meno battiti") }
                            }
                            Text("$beatsPerBar/4", style = MaterialTheme.typography.titleMedium)
                            Surface(onClick = { beatsPerBar = (beatsPerBar + 1).coerceIn(2, 12) }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Più battiti") }
                            }
                        }

                        // Subdivision picker
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Suddivisione:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Subdivision.values().forEach { sub ->
                                Surface(
                                    onClick = { subdivision = sub },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (subdivision == sub) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                ) {
                                    Text(sub.label, style = MaterialTheme.typography.labelMedium, color = if (subdivision == sub) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        // Visual beat indicator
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
                                    if (beatsPerBar > 0) {
                                        repeat(beatsPerBar) { index ->
                                            val angle = (index * 360f / beatsPerBar) - 90f
                                            val radians = angle * PI.toFloat() / 180f
                                            val radius = size.minDimension * 0.40f
                                            drawCircle(
                                                color = if (index == litBeat) primary else secondary.copy(alpha = 0.55f),
                                                radius = if (index == litBeat || index == 0) 8.dp.toPx() else 6.dp.toPx(),
                                                center = Offset(
                                                    center.x + kotlin.math.cos(radians) * radius,
                                                    center.y + kotlin.math.sin(radians) * radius,
                                                ),
                                            )
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(MetronomeIcons.Metronome, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(if (listening) "ANALISI…" else "ANALIZZA BRANO", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        // Tap Tempo with precision analysis
                        val tapMetrics = remember { mutableStateOf(tapDetector.getPrecisionMetrics()) }
                        Surface(
                            onClick = {
                                val detected = tapDetector.tap()
                                bpm = detected
                                tapMetrics.value = tapDetector.getPrecisionMetrics()
                                message = "Tap Tempo: $detected BPM · Deviazione: ${tapMetrics.value.lastDeviationMs.toInt()}ms · Stabilità: ${(tapMetrics.value.stability * 100).toInt()}%"
                            },
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Icon(MetronomeIcons.MetronomeCompact, "Tap", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                Text("Tap Tempo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                Spacer(Modifier.width(12.dp))
                                Text("(media: ${tapMetrics.value.currentBpm} BPM)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f))
                            }
                        }
                        // Precision metrics display
                        if (tapMetrics.value.tapCount >= 3) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${tapMetrics.value.averageDeviationMs.toInt()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Text("Dev. media (ms)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${(tapMetrics.value.stability * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                                        Text("Stabilità", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${tapMetrics.value.tapCount}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        Text("Tap", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${tapMetrics.value.lastDeviationMs.toInt()}ms", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                                        Text("Ultima dev.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        // BPM adjust buttons
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(onClick = { bpm = (bpm - 1).coerceAtLeast(20) }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Meno 1 BPM") }
                            }
                            Surface(onClick = { bpm = (bpm + 1).coerceAtMost(300) }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Più 1 BPM") }
                            }
                        }

                        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (selectedTab == 1) {
                    // File audio analysis
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    ) {
                        Text("Analisi file audio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Decodifica il file con MediaExtractor e MediaCodec per stimare tempo, misura e tonalità.", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Importa audio") }
                    }
                } else if (selectedTab == 2) {
                    // Microphone analysis
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    ) {
                        Text("Analisi dal microfono", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Suona, canta o batti il ritmo vicino al microfono per rilevare automaticamente BPM e misura.", style = MaterialTheme.typography.bodyMedium)
                        Surface(
                            onClick = { micListening = true },
                            shape = RoundedCornerShape(24.dp),
                            color = if (micListening) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                            ) {
                                if (micListening) {
                                    androidx.compose.foundation.layout.Box(
                                        modifier = Modifier.size(20.dp),
                                    ) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                } else {
                                    Icon(Icons.Rounded.Mic, "Mic", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(if (micListening) "ASCOLTO…" else "AVVIA RILEVAMENTO MICROFONO", style = MaterialTheme.typography.labelLarge, color = if (micListening) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    // Internal track analysis (Analisi Interna)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    ) {
                        Text("Analisi Interna del Ritmo", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("Decodifica il file audio scaricato del brano in riproduzione per estrarre onset precisi, curva BPM e stabilità ritmica.", style = MaterialTheme.typography.bodyMedium)

                        Surface(
                            onClick = {
                                if (!internalAnalyzing) {
                                    internalAnalyzing = true
                                    scope.launch {
                                        message = "Analisi file scaricato in corso (max 30s)..."
                                        val result: InternalTrackAnalyzer.TrackAnalysisResult? = withTimeoutOrNull(30_000) {
                                            internalAnalyzer.analyzeCurrentTrack()
                                        }
                                        internalAnalyzing = false
                                        if (result != null) {
                                            internalResult = result
                                            bpm = result.bpm
                                            firstBeat = result.firstBeatOffsetMs
                                            beatsPerBar = result.beatsPerBar
                                            detectedKey = result.key
                                            keyConfidence = result.keyConfidence
                                            message = "Analisi completata: ${result.bpm} BPM · ${result.beatsPerBar}/4 · Stabilità ${(result.rhythmStability * 100).toInt()}% · Deviazione media ${result.averageDeviationMs.toInt()}ms · Onset rilevati: ${result.onsetPositionsMs.size}"
                                        } else {
                                            message = "Analisi non completata (timeout o brano non scaricato). Verifica che il brano sia scaricato localmente."
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(24.dp),
                            color = if (internalAnalyzing) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                            ) {
                                if (internalAnalyzing) {
                                    androidx.compose.foundation.layout.Box(
                                        modifier = Modifier.size(20.dp),
                                    ) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                } else {
                                    Icon(MetronomeIcons.Metronome, "Analizza", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(if (internalAnalyzing) "ANALISI…" else "ANALIZZA BRANO SCARICATO", style = MaterialTheme.typography.labelLarge, color = if (internalAnalyzing) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }

                        // Display results if available
                        internalResult?.let { result ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            ) {
                                Text("Risultati Analisi Interna", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${result.bpm}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Text("BPM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${(result.rhythmStability * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.tertiary)
                                        Text("Stabilità", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${result.averageDeviationMs.toInt()}ms", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                                        Text("Deviazione", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${result.onsetPositionsMs.size}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        Text("Onset", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                result.key?.let {
                                    Text("Tonalità: $it (${(result.keyConfidence * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                // BPM Curve visualization (simplified)
                                if (result.bpmCurve.isNotEmpty()) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().height(120.dp).padding(vertical = 8.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text("Curva BPM disponibile (${result.bpmCurve.size} punti)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("BPM min: ${result.bpmCurve.minByOrNull { it.second }?.second?.toInt() ?: 0} · BPM max: ${result.bpmCurve.maxByOrNull { it.second }?.second?.toInt() ?: 0}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }

                                // Onset positions
                                if (result.onsetPositionsMs.isNotEmpty()) {
                                    Text("Onset rilevati: ${result.onsetPositionsMs.take(20).joinToString(", ") { "${it}ms" }}${if (result.onsetPositionsMs.size > 20) "…" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (selectedTab == 0) {
                    Button(onClick = { metronomeRunning = !metronomeRunning }, enabled = isPlaying) {
                        Text(if (metronomeRunning) "Interrompi" else "Sincronizza")
                    }
                    Text("AudioTrack 48 kHz · Sample-accurate · LockSupport.parkNanos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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


