package com.lastwave.app.ui.recognition

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lastwave.app.data.music.InnerTubeMusicApi
import com.lastwave.app.data.recognition.MicCapture
import com.lastwave.app.data.recognition.MusicRecognitionService
import com.lastwave.app.data.recognition.RecognitionFailure
import com.lastwave.app.data.recognition.RecognizedSong
import com.lastwave.app.playback.MusicPlayer
import com.lastwave.app.playback.PlayableTrack
import com.lastwave.app.playback.toPlayableTrack
import com.lastwave.app.ui.navigation.AppRouteNavigator
import com.lastwave.app.ui.navigation.Screen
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

    private var job: Job? = null
    private var playJob: Job? = null

    /**
     * Records 5 seconds of real microphone audio to a temporary WAV file while updating [amplitude],
     * then sends it to AudD for music recognition. Caller must hold RECORD_AUDIO.
     */
    fun start(context: Context) {
        job?.cancel()
        playJob?.cancel()
        _isResolvingPlay.value = false
        _amplitude.value = 0f
        val appContext = context.applicationContext

        job = viewModelScope.launch {
            _state.value = RecognitionState.Listening
            val wavFile = File(appContext.cacheDir, "recognition_${System.currentTimeMillis()}.wav")
            _state.value = try {
                val hasAudio = MicCapture.recordWavToFile(
                    outputFile = wavFile,
                    durationMs = LISTEN_MS,
                    onAmplitude = { level -> _amplitude.value = level },
                )
                if (!hasAudio) {
                    RecognitionState.Failed(RecognitionError.SILENCE)
                } else {
                    _amplitude.value = 0f
                    _state.value = RecognitionState.Identifying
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
                runCatching { wavFile.delete() }
            }
        }
    }

    fun onPermissionDenied() {
        _amplitude.value = 0f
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
