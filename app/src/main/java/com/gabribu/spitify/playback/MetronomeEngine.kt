package com.gabribu.spitify.playback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import com.gabribu.spitify.ui.player.BeatMode
import com.gabribu.spitify.ui.player.ClickSound
import com.gabribu.spitify.ui.player.Subdivision
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hardware-locked cyclic PCM metronome (`AudioTrack.MODE_STREAM` @ `44,100 Hz` mono 16-bit).
 *
 * Pre-renders a single exact measure cycle (`totalCycleSamples = samplesPerBeat * beatsPerBar`):
 * - Sample `0` (Beat 1 accent): crystalline `1200 Hz` click (`35 ms`, fast exponential decay)
 * - Exact multiples `b * samplesPerBeat` (`2, 3, 4...`): secondary `800 Hz` click (`30 ms`)
 * - Exact zero silence between clicks.
 *
 * Feeding chunks directly out of that pre-computed cycle into `AudioTrack.WRITE_BLOCKING`
 * on a `THREAD_PRIORITY_URGENT_AUDIO` thread guarantees zero drift at ANY BPM (30-300) and
 * ANY meter (2/4..12/8), without hitting Android `MODE_STATIC` shared-memory size caps.
 */
internal class MetronomeEngine {
    private val running = AtomicBoolean(false)
    private val resetCursorFlag = AtomicBoolean(false)
    private val resetTargetSample = AtomicInteger(0)
    private val lastBeatIdx = AtomicLong(-1L)

    @Volatile private var audioTrack: AudioTrack? = null
    @Volatile private var audioThread: Thread? = null
    @Volatile private var activeConfig: LoopConfig? = null

    private data class LoopConfig(
        val bpm: Double,
        val beatsPerBar: Int,
        val subdivision: Subdivision,
        val clickSound: ClickSound,
        val beatModes: List<BeatMode>,
        val onBeat: ((beatIndex: Int, isAccent: Boolean) -> Unit)?,
        val onError: ((Throwable) -> Unit)?,
    )

    fun samplesPerBeat(bpm: Double): Int =
        (SAMPLE_RATE_HZ * 60.0 / bpm.coerceIn(30.0, 300.0)).roundToInt().coerceAtLeast(8_820)

    /** Free-running cyclic hardware PCM loop (used by MetronomeScreen). */
    fun startLoop(
        bpm: Double,
        beatsPerBar: Int = 4,
        subdivision: Subdivision = Subdivision.QUARTER,
        clickSound: ClickSound = ClickSound.WOOD,
        beatModes: List<BeatMode> = emptyList(),
        onBeat: ((beatIndex: Int, isAccent: Boolean) -> Unit)? = null,
        onError: ((Throwable) -> Unit)? = null,
    ) {
        stop()
        val cfg = LoopConfig(
            bpm = bpm.coerceIn(30.0, 300.0),
            beatsPerBar = beatsPerBar.coerceIn(1, 16),
            subdivision = subdivision,
            clickSound = clickSound,
            beatModes = beatModes,
            onBeat = onBeat,
            onError = onError,
        )
        activeConfig = cfg
        launchCyclicStream(cfg, startSampleOffset = 0)
    }

    /** Hardware cyclic PCM loop phase-aligned to the player's current beat offset. */
    fun startSynced(
        player: MusicPlayer,
        bpm: Double,
        beatsPerBar: Int = 4,
        subdivision: Subdivision = Subdivision.QUARTER,
        clickSound: ClickSound = ClickSound.WOOD,
        beatModes: List<BeatMode> = emptyList(),
        firstBeatOffsetMs: Long = 0L,
        onBeat: ((beatIndex: Int, isAccent: Boolean) -> Unit)? = null,
        onError: ((Throwable) -> Unit)? = null,
    ) {
        stop()
        val safeBpm = bpm.coerceIn(30.0, 300.0)
        val safeBeats = beatsPerBar.coerceIn(1, 16)
        val cfg = LoopConfig(
            bpm = safeBpm,
            beatsPerBar = safeBeats,
            subdivision = subdivision,
            clickSound = clickSound,
            beatModes = beatModes,
            onBeat = onBeat,
            onError = onError,
        )
        activeConfig = cfg

        val beatMs = 60_000.0 / safeBpm
        val cycleMs = beatMs * safeBeats
        val rawPos = player.currentPositionMs().toDouble() - firstBeatOffsetMs.toDouble()
        val phaseMs = ((rawPos % cycleMs) + cycleMs) % cycleMs
        val initialSample = ((phaseMs / 1_000.0) * SAMPLE_RATE_HZ).roundToInt()
        launchCyclicStream(cfg, startSampleOffset = initialSample)
    }

    /** Instantly re-anchors the hardware PCM cycle back to sample `0` (Beat `1`) on tap. */
    fun alignNow() {
        val cfg = activeConfig ?: return
        if (!running.get()) {
            launchCyclicStream(cfg, startSampleOffset = 0)
            return
        }
        resetTargetSample.set(0)
        resetCursorFlag.set(true)
        lastBeatIdx.set(0L)
        runCatching { audioTrack?.pause(); audioTrack?.flush(); audioTrack?.play() }
        cfg.onBeat?.invoke(0, true)
    }

    fun stop() {
        running.set(false)
        val t = audioThread
        audioThread = null
        runCatching { t?.interrupt() }
        val track = audioTrack
        audioTrack = null
        if (track != null) {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                track.flush()
                track.stop()
            }
            runCatching { track.release() }
        }
        runCatching { t?.join(150L) }
        lastBeatIdx.set(-1L)
    }

    private fun launchCyclicStream(cfg: LoopConfig, startSampleOffset: Int) {
        val spb = samplesPerBeat(cfg.bpm)
        val totalSamples = spb * cfg.beatsPerBar
        val cyclePcm = synthesizeCyclePcm16(
            samplesPerBeat = spb,
            beatsPerBar = cfg.beatsPerBar,
            subdivision = cfg.subdivision,
            clickSound = cfg.clickSound,
            beatModes = cfg.beatModes,
        )

        val minBufBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBufBytes <= 0) {
            cfg.onError?.invoke(IllegalStateException("Buffer audio non disponibile ($minBufBytes)"))
            return
        }
        val streamBufBytes = maxOf(minBufBytes * 2, 4_096)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE_HZ)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(streamBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrElse { err ->
            cfg.onError?.invoke(err)
            return
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            cfg.onError?.invoke(IllegalStateException("AudioTrack non inizializzato"))
            return
        }

        runCatching { track.setVolume(AudioTrack.getMaxVolume()) }
        audioTrack = track
        running.set(true)
        resetCursorFlag.set(false)
        lastBeatIdx.set(-1L)

        val initialCursor = ((startSampleOffset % totalSamples) + totalSamples) % totalSamples
        val chunkSamples = minOf(512, maxOf(128, minBufBytes / 4))
        val chunk = ShortArray(chunkSamples)

        audioThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            var cursor = initialCursor
            try {
                track.play()
                while (running.get() && !Thread.currentThread().isInterrupted) {
                    if (resetCursorFlag.compareAndSet(true, false)) {
                        cursor = resetTargetSample.get().coerceIn(0, totalSamples - 1)
                    }
                    // Notify UI beat LED strictly on exact sample-domain beat crossings
                    val beatIdx = (cursor / spb).coerceIn(0, (cfg.beatsPerBar - 1).coerceAtLeast(0))
                    if (beatIdx.toLong() != lastBeatIdx.get()) {
                        lastBeatIdx.set(beatIdx.toLong())
                        cfg.onBeat?.invoke(beatIdx, beatIdx == 0)
                    }
                    for (i in 0 until chunkSamples) {
                        chunk[i] = cyclePcm[cursor]
                        cursor++
                        if (cursor >= totalSamples) cursor = 0
                    }
                    val written = track.write(chunk, 0, chunkSamples, AudioTrack.WRITE_BLOCKING)
                    if (written < 0) {
                        android.util.Log.w("MetronomeEngine", "AudioTrack.write error=$written")
                        break
                    }
                }
            } catch (err: Throwable) {
                if (running.get()) {
                    cfg.onError?.invoke(err)
                }
            } finally {
                if (audioTrack === track) {
                    audioTrack = null
                }
                runCatching {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                    track.flush()
                    track.stop()
                }
                runCatching { track.release() }
            }
        }, "SpitifyPcmMetroLoop").apply {
            isDaemon = true
            start()
        }
    }

    /**
     * Synthesizes one exact 16-bit mono PCM measure cycle at 44,100 Hz:
     * - Beat 1 (sample 0): 1200 Hz, 35 ms crystalline click (or timbre variation)
     * - Beats 2..N (exact `b * samplesPerBeat`): 800 Hz, 30 ms secondary click
     * - Exact zero silence between clicks.
     */
    private fun synthesizeCyclePcm16(
        samplesPerBeat: Int,
        beatsPerBar: Int,
        subdivision: Subdivision,
        clickSound: ClickSound,
        beatModes: List<BeatMode>,
    ): ShortArray {
        val totalSamples = samplesPerBeat * beatsPerBar
        val samples = ShortArray(totalSamples)

        val accentFreq = when (clickSound) {
            ClickSound.WOOD -> 1_200.0
            ClickSound.BEEP -> 1_560.0
            ClickSound.RIMSHOT -> 1_780.0
            ClickSound.COWBELL -> 1_040.0
        }
        val normalFreq = when (clickSound) {
            ClickSound.WOOD -> 800.0
            ClickSound.BEEP -> 1_040.0
            ClickSound.RIMSHOT -> 1_120.0
            ClickSound.COWBELL -> 680.0
        }

        fun stampClick(startSample: Int, freqHz: Double, durationMs: Int, gain: Double, decaySec: Double) {
            val len = ((SAMPLE_RATE_HZ * durationMs) / 1000.0).roundToInt()
            val attackSamples = (SAMPLE_RATE_HZ * 0.0012).roundToInt().coerceAtLeast(1)
            for (i in 0 until len) {
                val idx = startSample + i
                if (idx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE_HZ
                val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
                val env = attack * exp(-t / decaySec)
                val tone = sin(2.0 * PI * freqHz * t) * 0.82 + sin(4.0 * PI * freqHz * t) * 0.18
                val mixed = (samples[idx] / 32767.0) + tone * env * gain
                samples[idx] = (mixed.coerceIn(-0.98, 0.98) * 32767.0).roundToInt().toShort()
            }
        }

        val subsPerBeat = subdivision.divisions.coerceIn(1, 4)
        for (b in 0 until beatsPerBar) {
            val beatStart = b * samplesPerBeat
            val mode = beatModes.getOrNull(b) ?: if (b == 0) BeatMode.ACCENT else BeatMode.NORMAL
            when (mode) {
                BeatMode.ACCENT -> stampClick(beatStart, accentFreq, durationMs = 35, gain = 0.94, decaySec = 0.009)
                BeatMode.NORMAL -> stampClick(beatStart, normalFreq, durationMs = 30, gain = 0.72, decaySec = 0.008)
                BeatMode.MUTE -> Unit
            }
            if (subsPerBeat > 1) {
                val subStep = samplesPerBeat.toDouble() / subsPerBeat
                for (s in 1 until subsPerBeat) {
                    val subStart = (beatStart + s * subStep).roundToInt()
                    stampClick(subStart, freqHz = 600.0, durationMs = 18, gain = 0.34, decaySec = 0.005)
                }
            }
        }
        return samples
    }

    companion object {
        const val SAMPLE_RATE_HZ: Int = 44_100
    }
}
