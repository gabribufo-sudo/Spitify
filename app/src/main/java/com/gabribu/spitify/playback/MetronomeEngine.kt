package com.gabribu.spitify.playback

import com.gabribu.spitify.ui.player.BeatMode
import com.gabribu.spitify.ui.player.ClickSound
import com.gabribu.spitify.ui.player.MetronomeSampleClock
import com.gabribu.spitify.ui.player.PrecisionMetronomeEngine
import com.gabribu.spitify.ui.player.Subdivision
import kotlin.math.roundToInt

/**
 * Sample-accurate 44,100 Hz hardware PCM metronome engine (`AudioTrack.MODE_STREAM`)
 * synchronized directly to playback position with zero coroutine `delay()` scheduling.
 */
internal class MetronomeEngine {
    private val pcmEngine = PrecisionMetronomeEngine()

    fun samplesPerBeat(bpm: Double): Int =
        MetronomeSampleClock.computeSamplesPerBeat(SAMPLE_RATE_HZ, bpm)

    fun startSynced(
        player: MusicPlayer,
        bpm: Double,
        beatsPerBar: Int = 4,
        subdivision: Subdivision = Subdivision.QUARTER,
        clickSound: ClickSound = ClickSound.WOOD,
        beatModes: List<BeatMode> = emptyList(),
        firstBeatOffsetMs: Long = 0L,
        onBeat: ((beatIndex: Int, isAccent: Boolean) -> Unit)? = null,
    ) {
        val safeBpm = bpm.coerceIn(30.0, 300.0)
        pcmEngine.start(
            bpm = safeBpm.roundToInt(),
            exactBpm = safeBpm,
            beatsPerBar = beatsPerBar.coerceIn(1, 16),
            subdivision = subdivision,
            clickSound = clickSound,
            beatModes = beatModes,
            firstBeatOffsetMs = firstBeatOffsetMs,
            playing = { player.state.value.isPlaying },
            positionMs = { player.currentPositionMs() },
            playbackSpeed = { player.state.value.speed },
            syncToPlayer = true,
            onBeatCallback = onBeat,
        )
    }

    fun stop() = pcmEngine.stop()

    companion object {
        const val SAMPLE_RATE_HZ: Int = 44_100
    }
}
