package com.gabribu.spitify.ui.stats

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sample-accurate 44.1 kHz PCM synthesizer for Spitify Wrapped interactive sound design.
 * Runs off the main thread without coroutine delays and respects the Wrapped mute toggle.
 */
internal class WrappedSoundEffects {
    private val sampleRate = 44_100
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "WrappedSfxPCM").apply { isDaemon = true }
    }
    private val released = AtomicBoolean(false)
    @Volatile var muted: Boolean = false

    fun playOpenChime() = enqueue {
        val dur = 0.58f
        val n = (sampleRate * dur).toInt()
        val buf = ShortArray(n)
        // Warm major-9th crystalline shimmer (C5, E5, G5, D6)
        val freqs = floatArrayOf(523.25f, 659.25f, 783.99f, 1174.66f)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            var sample = 0.0
            for (k in freqs.indices) {
                val onset = k * 0.045f
                if (t >= onset) {
                    val lt = t - onset
                    val env = exp(-lt * 6.5f) * (1f - exp(-lt * 160f))
                    sample += sin(2.0 * PI * freqs[k] * lt) * env * 0.16
                }
            }
            buf[i] = (sample.coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
        }
        buf
    }

    fun playFoilRipTick(intensity: Float = 0.8f) = enqueue {
        val dur = 0.085f
        val n = (sampleRate * dur).toInt()
        val buf = ShortArray(n)
        val rng = Random(System.nanoTime())
        var prev = 0f
        val gain = (0.34f + intensity.coerceIn(0f, 1f) * 0.34f)
        for (i in 0 until n) {
            val t = i.toFloat() / sampleRate
            val env = exp(-t * 42f) * (0.65f + 0.35f * sin(t * 280f))
            // High-pass metallic "cric-cric" burst
            val white = rng.nextFloat() * 2f - 1f
            val hp = white - prev * 0.82f
            prev = white
            val crinkle = hp * env * gain
            buf[i] = (crinkle.coerceIn(-0.92f, 0.92f) * Short.MAX_VALUE).toInt().toShort()
        }
        buf
    }

    fun playPaperWhoosh() = enqueue {
        val dur = 0.22f
        val n = (sampleRate * dur).toInt()
        val buf = ShortArray(n)
        val rng = Random(System.nanoTime())
        var lp = 0f
        for (i in 0 until n) {
            val u = i.toFloat() / n
            val env = sin(u * PI.toFloat()) * sin(u * PI.toFloat())
            val white = rng.nextFloat() * 2f - 1f
            // Sweeping low-pass alpha creates airy card/paper swipe feel
            val alpha = 0.06f + u * 0.30f
            lp += alpha * (white - lp)
            buf[i] = ((lp * env * 0.55f).coerceIn(-0.9f, 0.9f) * Short.MAX_VALUE).toInt().toShort()
        }
        buf
    }

    fun playSpotlightZoom() = enqueue {
        val dur = 0.42f
        val n = (sampleRate * dur).toInt()
        val buf = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val u = i.toFloat() / n
            val freq = 340.0 + u * u * 620.0
            phase += 2.0 * PI * freq / sampleRate
            val env = sin(u * PI.toFloat()) * 0.28f
            val bell = sin(2.0 * PI * 1046.5 * (i.toFloat() / sampleRate)) * (u * exp(-(1f - u) * 3f)) * 0.14
            buf[i] = ((sin(phase) * env + bell).coerceIn(-0.9, 0.9) * Short.MAX_VALUE).toInt().toShort()
        }
        buf
    }

    fun playWarpRiser() = enqueue {
        val dur = 0.72f
        val n = (sampleRate * dur).toInt()
        val buf = ShortArray(n)
        val rng = Random(System.nanoTime())
        var phase = 0.0
        var lp = 0f
        for (i in 0 until n) {
            val u = i.toFloat() / n
            val freq = 140.0 + u * u * u * 980.0
            phase += 2.0 * PI * freq / sampleRate
            val white = rng.nextFloat() * 2f - 1f
            lp += (0.04f + u * 0.28f) * (white - lp)
            val env = u * (1f - (u * u * u * 0.35f)) * exp(-if (u > 0.92f) (u - 0.92f) * 38f else 0f)
            val sample = (sin(phase) * 0.26 + lp * 0.24) * env
            buf[i] = (sample.coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
        }
        buf
    }

    private fun enqueue(generator: () -> ShortArray) {
        if (muted || released.get()) return
        runCatching {
            executor.execute {
                if (muted || released.get()) return@execute
                runCatching {
                    val pcm = generator()
                    val minBuf = AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(pcm.size * 2)
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setSampleRate(sampleRate)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        )
                        .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    track.write(pcm, 0, pcm.size)
                    track.play()
                    val waitMs = (pcm.size * 1000L / sampleRate) + 40L
                    Thread.sleep(waitMs)
                    track.stop()
                    track.release()
                }
            }
        }
    }

    fun release() {
        released.set(true)
        executor.shutdownNow()
    }
}
