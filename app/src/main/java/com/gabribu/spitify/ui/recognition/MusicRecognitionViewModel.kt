package com.gabribu.spitify.ui.recognition

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gabribu.spitify.data.music.InnerTubeMusicApi
import com.gabribu.spitify.data.recognition.MicCapture
import com.gabribu.spitify.data.recognition.MicCapture.ProgressiveResult
import com.gabribu.spitify.data.recognition.MusicRecognitionService
import com.gabribu.spitify.data.recognition.RecognitionFailure
import com.gabribu.spitify.data.recognition.RecognizedSong
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.PlayableTrack
import com.gabribu.spitify.playback.toPlayableTrack
import com.gabribu.spitify.ui.navigation.AppRouteNavigator
import com.gabribu.spitify.ui.navigation.Screen
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

enum class RecognitionError { PERMISSION, MICROPHONE, SILENCE, NO_MATCH, RATE_LIMITED, NETWORK }

sealed interface RecognitionState {
    data object Idle : RecognitionState
    data object Listening : RecognitionState
    data object Identifying : RecognitionState
    data class Found(val song: RecognizedSong) : RecognitionState
    data class Failed(val error: RecognitionError) : RecognitionState
}

@HiltViewModel
class MusicRecognitionViewModel @Inject constructor(
    private val recognitionService: MusicRecognitionService,
    private val innerTube: InnerTubeMusicApi,
    private val musicPlayer: MusicPlayer,
    private val routeNavigator: AppRouteNavigator,
) : ViewModel() {

    private val _state = MutableStateFlow<RecognitionState>(RecognitionState.Idle)
    val state: StateFlow<RecognitionState> = _state.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _isResolvingPlay = MutableStateFlow(false)
    val isResolvingPlay: StateFlow<Boolean> = _isResolvingPlay.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private var job: Job? = null
    private var playJob: Job? = null

    /**
     * Records audio optimized for Shazam-style recognition at 16kHz with VOICE_RECOGNITION source
     * (built-in noise suppression + AGC). Uses progressive recognition: sends partial clips
     * after 3-4 seconds for early identification, continues up to 12 seconds for difficult matches.
     * Caller must hold RECORD_AUDIO.
     */
    fun start(context: Context) {
        job?.cancel()
        playJob?.cancel()
        _isResolvingPlay.value = false
        _amplitude.value = 0f
        _progress.value = 0f
        val appContext = context.applicationContext

        job = viewModelScope.launch {
            _state.value = RecognitionState.Listening
            val wavFile = File(appContext.cacheDir, "recognition_${System.currentTimeMillis()}.wav")
            _state.value = try {
                var hasAudio = false
                var finalClip: MicCapture.Clip? = null
                
                val result = MicCapture.recordForFingerprint(
                    maxDurationMs = 12_000L,
                    minDurationMs = 3_000L,
                    onProgress = { progressive ->
                        when (progressive) {
                            is ProgressiveResult.Partial -> {
                                _progress.value = progressive.progress
                                _amplitude.value = computeAmplitude(progressive.clip.samples)
                            }
                            is ProgressiveResult.Final -> {
                                _progress.value = 1f
                                _amplitude.value = 0f
                                finalClip = progressive.clip
                                hasAudio = computeAmplitude(progressive.clip.samples) > 0f
                            }
                            is ProgressiveResult.Failed -> {
                                throw progressive.error
                            }
                        }
                    },
                )
                finalClip = result
                hasAudio = computeAmplitude(result.samples) > 0f
                
                if (!hasAudio) {
                    RecognitionState.Failed(RecognitionError.SILENCE)
                } else {
                    _state.value = RecognitionState.Identifying
                    // Write the final clip to WAV for AudD (which expects 44.1kHz)
                    // We'll resample or use the 16kHz WAV directly - AudD accepts various rates
                    writeWav16kHz(wavFile, finalClip!!.samples)
                    RecognitionState.Found(recognitionService.recognizeWav(wavFile))
                }
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                throw e
            } catch (_: MicCapture.CaptureException) {
                RecognitionState.Failed(RecognitionError.MICROPHONE)
            } catch (_: RecognitionFailure.NoMatch) {
                RecognitionState.Failed(RecognitionError.NO_MATCH)
            } catch (_: RecognitionFailure.RateLimited) {
                RecognitionState.Failed(RecognitionError.RATE_LIMITED)
            } catch (_: Exception) {
                RecognitionState.Failed(RecognitionError.NETWORK)
            } finally {
                _amplitude.value = 0f
                _progress.value = 0f
                runCatching { wavFile.delete() }
            }
        }
    }

    private fun computeAmplitude(samples: ShortArray): Float {
        if (samples.isEmpty()) return 0f
        var sumSquares = 0.0
        for (sample in samples) {
            sumSquares += sample.toDouble() * sample.toDouble()
        }
        val rms = sqrt(sumSquares / samples.size)
        return (rms / 6_000.0).toFloat().coerceIn(0f, 1f)
    }

    private fun writeWav16kHz(file: File, samples: ShortArray) {
        val pcmDataBytes = samples.size.toLong() * 2L
        val channels = 1
        val bitsPerSample = 16
        val sampleRate = MicCapture.FINGERPRINT_RATE
        val totalDataLen = pcmDataBytes + 36L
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
        writeIntLE(header, 40, pcmDataBytes.toInt())

        file.outputStream().use { fos ->
            fos.write(header)
            val byteBuffer = ByteArray(samples.size * 2)
            for (i in samples.indices) {
                val sample = samples[i].toInt()
                byteBuffer[i * 2] = (sample and 0xFF).toByte()
                byteBuffer[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
            }
            fos.write(byteBuffer)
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

    fun onPermissionDenied() {
        _amplitude.value = 0f
        _progress.value = 0f
        _state.value = RecognitionState.Failed(RecognitionError.PERMISSION)
    }

    fun playSong(song: RecognizedSong) {
        if (_isResolvingPlay.value) return
        val query = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return

        playJob?.cancel()
        playJob = viewModelScope.launch {
            _isResolvingPlay.value = true
            try {
                val resolved = withContext(Dispatchers.IO) {
                    runCatching {
                        innerTube.searchSongs(query, limit = 5).firstOrNull()?.toPlayableTrack()
                    }.getOrNull()
                }
                val track = resolved ?: PlayableTrack(
                    title = song.title,
                    artist = song.artist,
                    album = song.album,
                    artworkUrl = song.coverUrl,
                )
                musicPlayer.play(track, sourceLabel = "Recognition", startRadio = true)
                dismiss()
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                throw e
            } finally {
                _isResolvingPlay.value = false
            }
        }
    }

    /** Plays a recognized song directly from a YouTube video ID (for widget play button). */
    fun playRecognizedSong(videoId: String, title: String, artist: String) {
        if (_isResolvingPlay.value) return
        if (videoId.isBlank()) return

        playJob?.cancel()
        playJob = viewModelScope.launch {
            _isResolvingPlay.value = true
            try {
                val track = withContext(Dispatchers.IO) {
                    runCatching {
                        innerTube.fetchSongDetails(videoId)?.toPlayableTrack()
                    }.getOrNull() ?: PlayableTrack(
                        title = title,
                        artist = artist,
                        videoId = videoId,
                    )
                }
                musicPlayer.play(track, sourceLabel = "Recognition", startRadio = true)
                dismiss()
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                throw e
            } finally {
                _isResolvingPlay.value = false
            }
        }
    }

    /** Plays a recognized song from a Shazam URL (for widget play button). */
    fun playRecognizedSongFromUrl(shazamUrl: String, title: String, artist: String) {
        if (_isResolvingPlay.value) return
        if (shazamUrl.isBlank()) return

        playJob?.cancel()
        playJob = viewModelScope.launch {
            _isResolvingPlay.value = true
            try {
                // Try to extract video ID from shazamUrl, or fall back to search by title/artist
                val videoId = extractVideoIdFromShazamUrl(shazamUrl)
                val track = withContext(Dispatchers.IO) {
                    if (videoId.isNotBlank()) {
                        runCatching {
                            innerTube.fetchSongDetails(videoId)?.toPlayableTrack()
                        }.getOrNull()
                    } else null
                } ?: runCatching {
                    innerTube.searchSongs("$title $artist", limit = 1).firstOrNull()?.toPlayableTrack()
                }.getOrNull() ?: PlayableTrack(
                    title = title,
                    artist = artist,
                )
                musicPlayer.play(track, sourceLabel = "Recognition", startRadio = true)
                dismiss()
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                throw e
            } finally {
                _isResolvingPlay.value = false
            }
        }
    }

    private fun extractVideoIdFromShazamUrl(url: String): String {
        // Try to extract YouTube video ID from various Shazam URL formats
        // Common formats: https://www.shazam.com/track/123456789/song-name
        // or https://music.youtube.com/watch?v=VIDEO_ID
        return url
            .let { if (it.contains("youtube.com/watch?v=")) it.substringAfter("v=").substringBefore("&") else "" }
            .let { if (it.contains("shazam.com/track/")) it.substringAfterLast("/").substringBefore("-") else "" }
            .takeIf { it.matches("^[a-zA-Z0-9_-]{11}$".toRegex()) } ?: ""
    }

    fun searchFor(song: RecognizedSong, onSearchQuery: ((String) -> Unit)? = null) {
        val query = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" ")
        dismiss()
        if (query.isBlank()) return
        if (onSearchQuery != null) {
            onSearchQuery(query)
        } else {
            routeNavigator.navigateTo(Screen.Search.createRoute(query))
        }
    }

    /** Stops listening or identifying and closes the sheet. */
    fun dismiss() {
        job?.cancel()
        playJob?.cancel()
        _amplitude.value = 0f
        _progress.value = 0f
        _isResolvingPlay.value = false
        _state.value = RecognitionState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        job?.cancel()
        playJob?.cancel()
    }

    private companion object {
        const val LISTEN_MS = 5_000L
    }
}

