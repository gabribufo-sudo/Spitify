package com.gabribu.spitify.data.recognition

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sqrt

/** Records a short clip from the microphone or internal playback as mono 16-bit PCM. */
object MicCapture {

    /** 44.1 kHz is the one rate every Android device must support for capture. */
    const val CAPTURE_RATE = 44_100

    /** Higher rate for better fingerprint quality (16kHz is Shazam standard). */
    const val FINGERPRINT_RATE = 16_000

    class Clip(val samples: ShortArray, val sampleRate: Int)

    class CaptureException(message: String, cause: Throwable? = null) : Exception(message, cause)

    /** Progressive recognition result - allows early returns. */
    sealed interface ProgressiveResult {
        data class Partial(val clip: Clip, val progress: Float) : ProgressiveResult // progress 0..1
        data class Final(val clip: Clip) : ProgressiveResult
        data class Failed(val error: CaptureException) : ProgressiveResult
    }

    fun shouldUseInternalPlaybackCapture(context: Context): Boolean =
        AudioSourceDetector.shouldUseInternalPlaybackCapture(context)

    fun shouldUseInternalPlaybackCapture(audioManager: AudioManager): Boolean =
        AudioSourceDetector.shouldUseInternalPlaybackCapture(audioManager)

    fun shouldUseInternalPlaybackCapture(devices: Array<AudioDeviceInfo>): Boolean =
        AudioSourceDetector.shouldUseInternalPlaybackCapture(devices)

    /**
     * Records an audio clip of [durationMs] with progressive callbacks.
     * If [mediaProjection] is provided on API 29+, captures internal playback audio.
     * Otherwise, captures from the device microphone.
     * Caller must already hold RECORD_AUDIO.
     */
    @SuppressLint("MissingPermission")
    suspend fun record(
        durationMs: Long,
        mediaProjection: MediaProjection? = null,
        context: Context? = null,
        onProgress: (ProgressiveResult) -> Unit = {},
    ): Clip = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(
            CAPTURE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) throw CaptureException("Microphone is not available")

        var usedProjection = false
        val recorder = try {
            if (mediaProjection != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                usedProjection = true
                createPlaybackCaptureRecord(mediaProjection, minBuffer)
            } else {
                createMicRecord(minBuffer)
            }
        } catch (e: Exception) {
            if (mediaProjection != null) {
                // Fall back gracefully to microphone if internal playback capture fails
                try {
                    usedProjection = false
                    createMicRecord(minBuffer)
                } catch (fallbackEx: Exception) {
                    throw CaptureException("Microphone is not available", fallbackEx)
                }
            } else {
                throw CaptureException("Microphone is not available", e)
            }
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            if (usedProjection) {
                // Fall back gracefully to microphone
                return@withContext record(durationMs, null, context, onProgress)
            }
            throw CaptureException("Microphone is busy or unavailable")
        }

        val projectionCallback = if (mediaProjection != null) {
            object : MediaProjection.Callback() {
                override fun onStop() {
                    // Projection stopped by system or user
                }
            }
        } else {
            null
        }

        if (mediaProjection != null && projectionCallback != null) {
            runCatching {
                mediaProjection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
            }
        }

        val target = (CAPTURE_RATE * durationMs / 1000).toInt()
        val pcm = ShortArray(target)
        var filled = 0
        try {
            recorder.startRecording()
            val chunk = ShortArray(minBuffer / 2)
            val chunkDurationMs = (chunk.size * 1000L / CAPTURE_RATE).toInt()
            var lastProgressUpdate = 0L
            while (filled < target) {
                currentCoroutineContext().ensureActive()
                val read = recorder.read(chunk, 0, minOf(chunk.size, target - filled))
                if (read < 0) throw CaptureException("Microphone read failed ($read)")
                System.arraycopy(chunk, 0, pcm, filled, read)
                filled += read

                // Emit progressive result every ~500ms for early recognition
                val elapsedMs = filled * 1000L / CAPTURE_RATE
                if (elapsedMs - lastProgressUpdate >= 500 || filled >= target) {
                    lastProgressUpdate = elapsedMs
                    val progress = filled.toFloat() / target
                    onProgress(ProgressiveResult.Partial(Clip(pcm.copyOf(filled), CAPTURE_RATE), progress))
                }
            }
            onProgress(ProgressiveResult.Final(Clip(pcm, CAPTURE_RATE)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: CaptureException) {
            onProgress(ProgressiveResult.Failed(e))
            throw e
        } catch (e: Exception) {
            val captureEx = CaptureException("Could not record audio", e)
            onProgress(ProgressiveResult.Failed(captureEx))
            throw captureEx
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            if (mediaProjection != null) {
                if (projectionCallback != null) {
                    runCatching { mediaProjection.unregisterCallback(projectionCallback) }
                }
                runCatching { mediaProjection.stop() }
            }
            if (context != null) {
                AudioPlaybackCaptureService.stop(context)
            }
        }
        Clip(pcm, CAPTURE_RATE)
    }

    /**
     * Records audio optimized for Shazam-style fingerprinting at 16kHz.
     * Uses VOICE_RECOGNITION source for built-in noise suppression and AGC.
     * Emits progressive clips for early recognition (after ~3-4 seconds).
     */
    @SuppressLint("MissingPermission")
    suspend fun recordForFingerprint(
        maxDurationMs: Long = 12_000L,
        minDurationMs: Long = 3_000L,
        onProgress: (ProgressiveResult) -> Unit = {},
    ): Clip = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(
            FINGERPRINT_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) throw CaptureException("Microphone is not available")

        // VOICE_RECOGNITION enables platform noise suppression + AGC
        val recorder = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(FINGERPRINT_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuffer * 4)
                    .build()
            } else {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    FINGERPRINT_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer * 4,
                )
            }
        } catch (e: Exception) {
            throw CaptureException("Microphone is not available", e)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw CaptureException("Microphone is busy or unavailable")
        }

        val targetSamples = (FINGERPRINT_RATE * maxDurationMs / 1000).toInt()
        val minSamples = (FINGERPRINT_RATE * minDurationMs / 1000).toInt()
        val pcm = ShortArray(targetSamples)
        var filled = 0
        var hasAudio = false
        var rmsAccum = 0.0
        var rmsCount = 0

        try {
            recorder.startRecording()
            val chunk = ShortArray(minBuffer / 2)
            var lastProgressUpdate = 0L
            while (filled < targetSamples) {
                currentCoroutineContext().ensureActive()
                val read = recorder.read(chunk, 0, minOf(chunk.size, targetSamples - filled))
                if (read < 0) throw CaptureException("Microphone read failed ($read)")
                if (read == 0) continue

                System.arraycopy(chunk, 0, pcm, filled, read)
                filled += read

                // Track audio level for silence detection
                var sumSquares = 0.0
                for (i in 0 until read) {
                    val sample = chunk[i].toDouble()
                    sumSquares += sample * sample
                }
                rmsAccum += sumSquares / read
                rmsCount++
                if (rmsAccum / rmsCount > 250.0 * 250.0) hasAudio = true

                // Emit progressive result every ~500ms after minimum duration
                val elapsedMs = filled * 1000L / FINGERPRINT_RATE
                if (elapsedMs >= minDurationMs && (elapsedMs - lastProgressUpdate >= 500 || filled >= targetSamples)) {
                    lastProgressUpdate = elapsedMs
                    val progress = filled.toFloat() / targetSamples
                    onProgress(ProgressiveResult.Partial(Clip(pcm.copyOf(filled), FINGERPRINT_RATE), progress))
                }
            }
            if (!hasAudio) {
                onProgress(ProgressiveResult.Failed(CaptureException("No audible audio captured")))
                throw CaptureException("No audible audio captured")
            }
            onProgress(ProgressiveResult.Final(Clip(pcm.copyOf(filled), FINGERPRINT_RATE)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: CaptureException) {
            onProgress(ProgressiveResult.Failed(e))
            throw e
        } catch (e: Exception) {
            val captureEx = CaptureException("Could not record audio", e)
            onProgress(ProgressiveResult.Failed(captureEx))
            throw captureEx
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        Clip(pcm.copyOf(filled), FINGERPRINT_RATE)
    }

    @SuppressLint("MissingPermission")
    private fun createMicRecord(minBuffer: Int): AudioRecord {
        return AudioRecord(
            MediaRecorder.AudioSource.MIC,
            CAPTURE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuffer * 2,
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun createPlaybackCaptureRecord(
        mediaProjection: MediaProjection,
        minBuffer: Int,
    ): AudioRecord {
        val config = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(CAPTURE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()

        return AudioRecord.Builder()
            .setAudioPlaybackCaptureConfig(config)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(minBuffer * 2)
            .build()
    }

    /**
     * Records mono 16-bit PCM at 44.1 kHz from the device microphone directly into [outputFile]
     * as a valid RIFF/WAVE file while streaming normalized RMS amplitude (`0f..1f`) to [onAmplitude].
     * Returns `true` if audible sound above background floor was captured, `false` if silent.
     * Caller must already hold RECORD_AUDIO.
     */
    @SuppressLint("MissingPermission")
    suspend fun recordWavToFile(
        outputFile: File,
        durationMs: Long = 5_000L,
        onAmplitude: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(
            CAPTURE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) throw CaptureException("Microphone is not available")

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                CAPTURE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer * 2, 4096),
            )
        } catch (e: Exception) {
            throw CaptureException("Microphone is not available", e)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw CaptureException("Microphone is busy or unavailable")
        }

        val targetSamples = ((CAPTURE_RATE * durationMs) / 1000L).toInt().coerceAtLeast(1)
        val chunk = ShortArray((minBuffer / 2).coerceAtLeast(1024))
        var byteBuffer = ByteArray(chunk.size * 2)
        var capturedSamples = 0
        var maxAbs = 0
        var fos: FileOutputStream? = null

        try {
            outputFile.parentFile?.mkdirs()
            fos = FileOutputStream(outputFile)
            // Reserve 44 bytes for the RIFF/WAVE header, filled once PCM length is known.
            fos.write(ByteArray(44))

            recorder.startRecording()
            while (capturedSamples < targetSamples) {
                currentCoroutineContext().ensureActive()
                val toRead = minOf(chunk.size, targetSamples - capturedSamples)
                val read = recorder.read(chunk, 0, toRead)
                if (read < 0) throw CaptureException("Microphone read failed ($read)")
                if (read == 0) continue

                if (byteBuffer.size < read * 2) {
                    byteBuffer = ByteArray(read * 2)
                }

                var sumSquares = 0.0
                for (i in 0 until read) {
                    val sample = chunk[i].toInt()
                    val absSample = abs(sample)
                    if (absSample > maxAbs) maxAbs = absSample
                    sumSquares += sample.toDouble() * sample.toDouble()

                    byteBuffer[i * 2] = (sample and 0xFF).toByte()
                    byteBuffer[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
                }

                fos.write(byteBuffer, 0, read * 2)
                capturedSamples += read

                val rms = sqrt(sumSquares / read)
                val normalized = (rms / 6_000.0).toFloat().coerceIn(0f, 1f)
                onAmplitude(normalized)
            }

            fos.flush()
            fos.close()
            fos = null

            val pcmDataBytes = capturedSamples.toLong() * 2L
            writeWavHeader(outputFile, pcmDataBytes)
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            throw e
        } catch (e: CaptureException) {
            throw e
        } catch (e: Exception) {
            throw CaptureException("Could not record audio", e)
        } finally {
            runCatching { fos?.close() }
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }

        maxAbs >= 250
    }

    /**
     * Records directly to WAV file at 16kHz (fingerprint rate) with VOICE_RECOGNITION source.
     * Better for Shazam-style recognition in noisy environments.
     */
    @SuppressLint("MissingPermission")
    suspend fun recordWavToFile16kHz(
        outputFile: File,
        durationMs: Long = 8_000L,
        onAmplitude: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(
            FINGERPRINT_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) throw CaptureException("Microphone is not available")

        val recorder = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(FINGERPRINT_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuffer * 4)
                    .build()
            } else {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    FINGERPRINT_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer * 4,
                )
            }
        } catch (e: Exception) {
            throw CaptureException("Microphone is not available", e)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw CaptureException("Microphone is busy or unavailable")
        }

        val targetSamples = ((FINGERPRINT_RATE * durationMs) / 1000L).toInt().coerceAtLeast(1)
        val chunk = ShortArray((minBuffer / 2).coerceAtLeast(1024))
        var byteBuffer = ByteArray(chunk.size * 2)
        var capturedSamples = 0
        var maxAbs = 0
        var fos: FileOutputStream? = null

        try {
            outputFile.parentFile?.mkdirs()
            fos = FileOutputStream(outputFile)
            // Reserve 44 bytes for the RIFF/WAVE header
            fos.write(ByteArray(44))

            recorder.startRecording()
            while (capturedSamples < targetSamples) {
                currentCoroutineContext().ensureActive()
                val toRead = minOf(chunk.size, targetSamples - capturedSamples)
                val read = recorder.read(chunk, 0, toRead)
                if (read < 0) throw CaptureException("Microphone read failed ($read)")
                if (read == 0) continue

                if (byteBuffer.size < read * 2) {
                    byteBuffer = ByteArray(read * 2)
                }

                var sumSquares = 0.0
                for (i in 0 until read) {
                    val sample = chunk[i].toInt()
                    val absSample = abs(sample)
                    if (absSample > maxAbs) maxAbs = absSample
                    sumSquares += sample.toDouble() * sample.toDouble()

                    byteBuffer[i * 2] = (sample and 0xFF).toByte()
                    byteBuffer[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
                }

                fos.write(byteBuffer, 0, read * 2)
                capturedSamples += read

                val rms = sqrt(sumSquares / read)
                val normalized = (rms / 6_000.0).toFloat().coerceIn(0f, 1f)
                onAmplitude(normalized)
            }

            fos.flush()
            fos.close()
            fos = null

            val pcmDataBytes = capturedSamples.toLong() * 2L
            writeWavHeader16kHz(outputFile, pcmDataBytes)
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            throw e
        } catch (e: CaptureException) {
            throw e
        } catch (e: Exception) {
            throw CaptureException("Could not record audio", e)
        } finally {
            runCatching { fos?.close() }
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }

        maxAbs >= 250
    }

    private fun writeWavHeader(
        file: File,
        pcmDataSize: Long,
    ) {
        val channels = 1
        val bitsPerSample = 16
        val sampleRate = CAPTURE_RATE
        val totalDataLen = pcmDataSize + 36L
        val byteRate = sampleRate.toLong() * channels * bitsPerSample / 8L
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen.toInt())
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()

        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1.toShort())
        writeShortLE(header, 22, channels.toShort())
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate.toInt())
        writeShortLE(header, 32, blockAlign)
        writeShortLE(header, 34, bitsPerSample.toShort())

        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, pcmDataSize.toInt())

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }

    private fun writeWavHeader16kHz(
        file: File,
        pcmDataSize: Long,
    ) {
        val channels = 1
        val bitsPerSample = 16
        val sampleRate = FINGERPRINT_RATE
        val totalDataLen = pcmDataSize + 36L
        val byteRate = sampleRate.toLong() * channels * bitsPerSample / 8L
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen.toInt())
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()

        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1.toShort())
        writeShortLE(header, 22, channels.toShort())
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate.toInt())
        writeShortLE(header, 32, blockAlign)
        writeShortLE(header, 34, bitsPerSample.toShort())

        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, pcmDataSize.toInt())

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }

    private fun writeIntLE(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = (value and 0xFF).toByte()
        dst[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        dst[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        dst[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(dst: ByteArray, offset: Int, value: Short) {
        val v = value.toInt()
        dst[offset] = (v and 0xFF).toByte()
        dst[offset + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    /** True when the clip never rises above background noise. */
    fun isSilent(samples: ShortArray, threshold: Int = 300): Boolean =
        samples.none { abs(it.toInt()) >= threshold }
}

