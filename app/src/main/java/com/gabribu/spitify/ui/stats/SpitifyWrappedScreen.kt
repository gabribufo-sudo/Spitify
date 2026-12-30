package com.gabribu.spitify.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gabribu.spitify.R
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import coil.Coil
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.gabribu.spitify.data.artwork.ArtworkRepository
import com.gabribu.spitify.data.generate.GenresRepository
import com.gabribu.spitify.data.local.SessionPreferences
import com.gabribu.spitify.data.local.awaitLoadedSession
import com.gabribu.spitify.data.playlist.PlaylistRepository
import com.gabribu.spitify.data.repository.HomeAlbum
import com.gabribu.spitify.data.repository.HomeArtistItem
import com.gabribu.spitify.data.repository.HomeRepository
import com.gabribu.spitify.data.repository.HomeTrack
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.data.scrobbler.ExtraScrobblerPreferences
import com.gabribu.spitify.data.scrobbler.ExtraService
import com.gabribu.spitify.data.scrobbler.ExtraStatsRepository
import com.gabribu.spitify.data.ytmusic.YtMusicPreferences
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.PlayableTrack
import com.gabribu.spitify.util.FileExportHelper
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

private const val WRAPPED_SLIDE_COUNT = 12
private const val WRAPPED_DEFAULT_DURATION_MS = 7_500

@HiltViewModel
class SpitifyWrappedViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val localStats: LocalStatsRepository,
    private val genres: GenresRepository,
    private val ytMusicPreferences: YtMusicPreferences,
    private val sessionPreferences: SessionPreferences,
    private val homeRepository: HomeRepository,
    private val extraScrobblerPreferences: ExtraScrobblerPreferences,
    private val extraStatsRepository: ExtraStatsRepository,
    private val playlistRepository: PlaylistRepository,
    private val artworkRepository: ArtworkRepository,
    private val okHttpClient: OkHttpClient,
    private val fileExport: FileExportHelper,
    private val musicPlayer: MusicPlayer,
) : ViewModel() {

    private val _state = MutableStateFlow(WrappedState())
    internal val state = _state.asStateFlow()

    val isPlayingSoundtrack: StateFlow<Boolean> = musicPlayer.state
        .map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), musicPlayer.state.value.isPlaying)

    val currentTrackInfo: StateFlow<Pair<String, String>?> = musicPlayer.state
        .map { st -> st.current?.let { it.title to it.artist } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _muted = MutableStateFlow(false)
    val isAudioMuted: StateFlow<Boolean> = _muted.asStateFlow()

    private var soundtrackStarted = false

    init {
        viewModelScope.launch {
            if (!isWrappedSeasonActive()) {
                _state.value = WrappedState(loading = false, isSeasonClosed = true)
                return@launch
            }

            val ytConn = runCatching { ytMusicPreferences.connection.first() }.getOrNull()
            val lastFm = runCatching { sessionPreferences.awaitLoadedSession() }.getOrNull()
            val accountName = ytConn?.takeIf { it.isConnected }?.accountName
                ?.substringBefore(' ')
                ?.takeIf { it.isNotBlank() }
                ?: lastFm?.username?.takeIf { it.isNotBlank() }
            val uniqueKey = ytConn?.channelHandle
                ?: ytConn?.accountName?.takeIf { it.isNotBlank() }
                ?: lastFm?.username

            val initialOpens = withContext(Dispatchers.IO) {
                WrappedOpenCounter.recordUniqueOpen(appContext, uniqueKey)
            }

            val savedSnapshot = withContext(Dispatchers.IO) {
                WrappedSnapshotStore.loadSnapshot(appContext, currentWrappedYear())
            }

            if (savedSnapshot != null) {
                _state.value = savedSnapshot.copy(loading = false, wrappedOpensCount = initialOpens)
                startTopTrackSoundtrack()
                return@launch
            }

            val local = withContext(Dispatchers.IO) { localStats.load() }
            val genreStats = runCatching {
                withContext(Dispatchers.IO) { genres.fetchGenreStats("overall") }
            }.getOrDefault(emptyList())

            val fallbackTracks = ArrayList<HomeTrack>()
            val fallbackArtists = ArrayList<HomeArtistItem>()
            val fallbackAlbums = ArrayList<HomeAlbum>()

            // Backfill strictly from real user accounts / local & saved playlists when local history is short
            if (local.topTracks.size < 5 || local.topArtists.size < 5 || local.knownListeningMs < 60_000L) {
                if (lastFm != null && lastFm.isAuthenticated && lastFm.hasApiKey) {
                    withContext(Dispatchers.IO) {
                        runCatching { homeRepository.fetchTopTracksForPeriod("12month", 15, lastFm.username).getOrNull() }
                            .getOrNull()?.let { fallbackTracks.addAll(it) }
                        runCatching { homeRepository.fetchTopArtistsForPeriod("12month", 15, lastFm.username).getOrNull() }
                            .getOrNull()?.let { fallbackArtists.addAll(it) }
                        runCatching { homeRepository.fetchTopAlbums("12month", 10, lastFm.username).getOrNull() }
                            .getOrNull()?.let { fallbackAlbums.addAll(it) }
                    }
                }
                if (fallbackTracks.size < 5 || fallbackArtists.size < 5) {
                    for (service in listOf(ExtraService.LISTENBRAINZ, ExtraService.LIBREFM)) {
                        val acc = runCatching { extraScrobblerPreferences.current(service) }.getOrNull() ?: continue
                        if (!acc.connected) continue
                        val extra = runCatching {
                            withContext(Dispatchers.IO) { extraStatsRepository.fetch(service, acc).getOrNull() }
                        }.getOrNull() ?: continue
                        fallbackTracks.addAll(extra.topTracks)
                        fallbackArtists.addAll(extra.topArtists)
                        fallbackAlbums.addAll(extra.topAlbums)
                        if (fallbackTracks.size >= 5 && fallbackArtists.size >= 5) break
                    }
                }
                if (local.topTracks.size + fallbackTracks.size < 5 || local.topArtists.size + fallbackArtists.size < 5) {
                    withContext(Dispatchers.IO) {
                        val playlists = runCatching { playlistRepository.playlists.first() }.getOrDefault(emptyList())
                        val localPlaylist = runCatching { playlistRepository.getLocalSongs() }.getOrNull()
                        val orderedTracks = buildList {
                            // Prefer user's liked/custom playlists first, then imported Local songs.
                            playlists.filter { it.mode != "local" }.forEach { addAll(it.tracks) }
                            localPlaylist?.tracks?.let(::addAll)
                        }
                        orderedTracks.forEach { t ->
                            if (t.name.isBlank()) return@forEach
                            fallbackTracks.add(
                                HomeTrack(
                                    name = t.name,
                                    artist = t.artist,
                                    artworkUrl = t.artworkUrl,
                                    timestampMillis = null,
                                    playCount = (t.playcount ?: 1L).coerceAtLeast(1L).toInt(),
                                    album = t.album.orEmpty(),
                                    durationMs = (t.durationMs ?: 0L).coerceAtLeast(0L),
                                ),
                            )
                            val alb = t.album?.trim().orEmpty()
                            if (alb.isNotBlank()) {
                                fallbackAlbums.add(HomeAlbum(alb, t.artist, t.artworkUrl, 1L))
                            }
                        }
                    }
                }
            }

            fun rebuild(artMap: Map<String, String>, opensCount: Long): WrappedState =
                buildWrappedState(
                    local = local,
                    genres = genreStats,
                    userDisplayName = accountName,
                    wrappedOpensCount = opensCount,
                    fallbackTracks = fallbackTracks,
                    fallbackArtists = fallbackArtists,
                    fallbackAlbums = fallbackAlbums,
                    artworkMap = artMap,
                )

            val initialState = withContext(Dispatchers.Default) {
                rebuild(artworkRepository.resolved.value, initialOpens)
            }
            _state.value = initialState.copy(loading = false)
            withContext(Dispatchers.IO) {
                WrappedSnapshotStore.saveSnapshot(appContext, initialState)
            }
            startTopTrackSoundtrack()

            // Enrich missing real Artist photos & Track covers concurrently via ArtworkRepository
            launch(Dispatchers.IO) {
                val snap = _state.value
                supervisorScope {
                    val jobs = buildList {
                        snap.artistCards.forEach { card ->
                            add(async { runCatching { artworkRepository.resolveArtist(card.name) } })
                        }
                        snap.tracks.forEach { tr ->
                            if (tr.artworkUrl.isNullOrBlank()) {
                                add(async { runCatching { artworkRepository.resolve(tr.title, tr.artist) } })
                            }
                        }
                        snap.firstTrack?.let { first ->
                            if (first.artworkUrl.isNullOrBlank()) {
                                add(async { runCatching { artworkRepository.resolve(first.title, first.artist) } })
                            }
                        }
                        snap.albumStories.forEach { alb ->
                            if (alb.artworkUrl.isNullOrBlank() && alb.artist.isNotBlank()) {
                                add(async { runCatching { artworkRepository.resolve(alb.album, alb.artist) } })
                            }
                        }
                    }
                    jobs.awaitAll()
                }
                currentCoroutineContext().ensureActive()
                val updated = withContext(Dispatchers.Default) {
                    rebuild(artworkRepository.resolved.value, _state.value.wrappedOpensCount)
                }
                _state.value = updated
            }

            // Live observe artwork cache updates so Artist #1 photo appears immediately as soon as resolved
            launch {
                artworkRepository.resolved.collect { artMap ->
                    if (artMap.isEmpty() || _state.value.loading) return@collect
                    val current = _state.value
                    val needsArt = current.topArtistArtworkUrl.isNullOrBlank() ||
                        current.artistCards.any { it.artworkUrl.isNullOrBlank() } ||
                        current.tracks.any { it.artworkUrl.isNullOrBlank() }
                    if (!needsArt) return@collect
                    val refreshed = withContext(Dispatchers.Default) {
                        rebuild(artMap, current.wrappedOpensCount)
                    }
                    if (refreshed.topArtistArtworkUrl != current.topArtistArtworkUrl ||
                        refreshed.artistCards != current.artistCards ||
                        refreshed.tracks != current.tracks
                    ) {
                        _state.value = refreshed
                    }
                }
            }

            // Non-blocking sync with Spitify's real remote Wrapped counter
            launch(Dispatchers.IO) {
                val remoteSynced = WrappedOpenCounter.syncWithSpitifyServer(appContext, okHttpClient, uniqueKey)
                if (remoteSynced != null && remoteSynced > _state.value.wrappedOpensCount) {
                    _state.value = _state.value.copy(wrappedOpensCount = remoteSynced)
                }
            }
        }
    }

    private var lastSlideTrackKey: String? = null
    private var crossfadeJob: kotlinx.coroutines.Job? = null

    fun playSoundtrackForSlide(slideIndex: Int) {
        val st = _state.value
        val tracks = st.tracks
        val firstTrack = st.firstTrack
        val top1 = tracks.getOrNull(0) ?: firstTrack ?: return
        val top2 = tracks.getOrNull(1) ?: top1
        val top3 = tracks.getOrNull(2) ?: top2
        val topAlbum = st.topAlbum
        val albumLead = if (topAlbum != null) {
            tracks.firstOrNull { it.album.equals(topAlbum.album, ignoreCase = true) }
                ?: tracks.firstOrNull { it.artist.equals(topAlbum.artist, ignoreCase = true) }
                ?: top2
        } else {
            top2
        }
        val artist1Name = st.artists.firstOrNull()?.first
        val artist1Lead = if (artist1Name != null) {
            tracks.firstOrNull { it.artist.equals(artist1Name, ignoreCase = true) } ?: top1
        } else {
            top1
        }
        val artist2Name = st.artists.getOrNull(1)?.first
        val artist2Lead = if (artist2Name != null) {
            tracks.firstOrNull { it.artist.equals(artist2Name, ignoreCase = true) } ?: top2
        } else {
            top3
        }

        val target = when (slideIndex) {
            1 -> firstTrack ?: top1
            2 -> top2
            3 -> top3
            4 -> top1
            5 -> albumLead
            6 -> top2
            7 -> artist2Lead
            8 -> artist1Lead
            9 -> top3
            10 -> artist1Lead
            11 -> top1
            else -> top1
        }
        val targetKey = "${target.artist.lowercase()}|${target.title.lowercase()}"
        if (lastSlideTrackKey == targetKey && soundtrackStarted) return
        lastSlideTrackKey = targetKey
        soundtrackStarted = true

        // Soft volume crossfade between slides (respecting user mute state)
        crossfadeJob?.cancel()
        crossfadeJob = viewModelScope.launch {
            if (!_muted.value && musicPlayer.state.value.isPlaying) {
                for (step in 4 downTo 1) {
                    musicPlayer.setAppVolume(step * 0.20f)
                    kotlinx.coroutines.delay(45L)
                }
            }
            playTrackRow(target)
            if (!_muted.value) {
                for (step in 1..5) {
                    musicPlayer.setAppVolume(step * 0.20f)
                    kotlinx.coroutines.delay(55L)
                }
            }
        }
    }

    fun startTopTrackSoundtrack() {
        if (soundtrackStarted) return
        playSoundtrackForSlide(0)
    }

    internal fun playTrackRow(row: WrappedTrackRow) {
        val current = musicPlayer.state.value.current
        val samePlaying = musicPlayer.state.value.isPlaying && current != null &&
            current.title.equals(row.title, ignoreCase = true) &&
            current.artist.equals(row.artist, ignoreCase = true)
        if (samePlaying) return

        // Chorus start position (~64 seconds / ~32% into the song, never 0 ms)
        val chorusMs = 64_000L

        musicPlayer.play(
            track = PlayableTrack(
                title = row.title,
                artist = row.artist,
                album = row.album.takeIf { it.isNotBlank() },
                artworkUrl = row.artworkUrl,
                videoId = row.videoId,
            ),
            sourceLabel = "Spitify Wrapped ${_state.value.wrappedYear}",
            startRadio = false,
            startPositionMs = chorusMs,
            playWhenReady = true,
        )
    }

    fun playTopPlaylist() {
        val rows = _state.value.tracks
        if (rows.isEmpty()) return
        val tracks = rows.map { row ->
            PlayableTrack(
                title = row.title,
                artist = row.artist,
                album = row.album.takeIf { it.isNotBlank() },
                artworkUrl = row.artworkUrl,
                videoId = row.videoId,
            )
        }
        musicPlayer.playQueue(
            tracks = tracks,
            startIndex = 0,
            sourceLabel = "I tuoi brani più ascoltati ${_state.value.wrappedYear}",
        )
    }

    fun setPausedForStories(paused: Boolean) {
        val currentlyPlaying = musicPlayer.state.value.isPlaying
        if (paused && currentlyPlaying) {
            musicPlayer.togglePlayPause()
        } else if (!paused && !currentlyPlaying && musicPlayer.state.value.current != null) {
            musicPlayer.togglePlayPause()
        }
    }

    fun toggleAudioMute() {
        val next = !_muted.value
        _muted.value = next
        musicPlayer.setAppVolume(if (next) 0f else 1f)
    }

    fun stopSoundtrack() {
        crossfadeJob?.cancel()
        lastSlideTrackKey = null
        if (_muted.value) {
            musicPlayer.setAppVolume(1f)
        }
        if (soundtrackStarted && musicPlayer.state.value.isPlaying) {
            musicPlayer.togglePlayPause()
        }
        soundtrackStarted = false
    }

    override fun onCleared() {
        stopSoundtrack()
        super.onCleared()
    }

    fun share(context: Context, slideIndex: Int = 10) {
        val snapshot = _state.value
        viewModelScope.launch {
            val targetUrl = when (slideIndex) {
                8, 10 -> snapshot.topArtistArtworkUrl
                2 -> snapshot.firstTrack?.artworkUrl
                4 -> snapshot.tracks.firstOrNull()?.artworkUrl
                5 -> snapshot.topAlbum?.artworkUrl
                else -> snapshot.topArtistArtworkUrl ?: snapshot.tracks.firstOrNull()?.artworkUrl
            }
            val heroBitmap = withContext(Dispatchers.IO) {
                loadShareHeroBitmap(context, targetUrl)
            }
            val bitmap = withContext(Dispatchers.Default) {
                renderWrappedCardBitmap(snapshot, heroBitmap, slideIndex)
            }
            fileExport.shareImage(context, bitmap, "Spitify_Wrapped_${snapshot.wrappedYear}_Slide_$slideIndex")
        }
    }
}

private suspend fun loadShareHeroBitmap(context: Context, url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val req = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .size(1080, 1080)
            .build()
        val result = Coil.imageLoader(context).execute(req)
        (result as? SuccessResult)?.drawable?.toBitmap()
    }.getOrNull()
}

private fun renderWrappedCardBitmap(
    snapshot: WrappedState,
    heroBitmap: Bitmap?,
    slideIndex: Int,
): Bitmap {
    val w = 1080
    val h = 1920
    val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)

    // Matte obsidian 9:16 backdrop with neon thermal corner glows
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(0xFF090A10.toInt(), 0xFF15192E.toInt(), 0xFF090A10.toInt()),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

    val glowTop = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            w * 0.22f, h * 0.14f, 650f,
            intArrayOf(0x5500E5FF, 0x00000000),
            null, Shader.TileMode.CLAMP,
        )
    }
    val glowBot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.RadialGradient(
            w * 0.80f, h * 0.86f, 700f,
            intArrayOf(0x55FF2E93, 0x00000000),
            null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowTop)
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowBot)

    // 9:16 Liquid Glass main card frame
    val cardRect = RectF(60f, 120f, w - 60f, h - 140f)
    val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
            intArrayOf(0xD91A1F30.toInt(), 0xD910131E.toInt(), 0xD9181A28.toInt()),
            null, Shader.TileMode.CLAMP,
        )
    }
    val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        shader = LinearGradient(
            cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
            intArrayOf(0xAAFFFFFF.toInt(), 0x8800E5FF.toInt(), 0x88FF2E93.toInt(), 0x66FFD166),
            null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRoundRect(cardRect, 52f, 52f, cardFill)
    canvas.drawRoundRect(cardRect, 52f, 52f, cardStroke)

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }
    val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAAFFFFFF.toInt()
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFD166.toInt()
        textSize = 36f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }
    val rowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 32f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }

    // Header Badge: SPITIFY WRAPPED <YEAR>
    titlePaint.color = 0xFF00E5FF.toInt()
    titlePaint.textSize = 32f
    canvas.drawText("SPITIFY WRAPPED ${snapshot.wrappedYear}", 112f, 200f, titlePaint)

    when (slideIndex) {
        1 -> {
            // SLIDE 1: Minuti ascoltati
            labelPaint.textSize = 28f
            canvas.drawText("TEMPO TOTALE DI ASCOLTO", 112f, 320f, labelPaint)
            titlePaint.color = android.graphics.Color.WHITE
            titlePaint.textSize = 110f
            canvas.drawText(formatItalianNumber(snapshot.minutes), 112f, 440f, titlePaint)
            titlePaint.color = 0xFFFFD166.toInt()
            titlePaint.textSize = 42f
            canvas.drawText("MINUTI IN MUSICA", 112f, 510f, titlePaint)

            val equivalentHours = snapshot.minutes / 60
            val equivalentDays = String.format(Locale.ITALY, "%.1f", snapshot.minutes / 1440f)
            labelPaint.textSize = 30f
            canvas.drawText("Equivalenti a ~${equivalentHours} ore (${equivalentDays} giorni continui)", 112f, 620f, labelPaint)
            canvas.drawText("Hai ascoltato ${snapshot.distinctTracksCount} brani distinti e ${snapshot.distinctArtistsCount} artisti.", 112f, 680f, labelPaint)
        }
        2 -> {
            // SLIDE 2: Primo Brano Dell'Anno
            labelPaint.textSize = 28f
            canvas.drawText("IL TUO PRIMO BRANO DELL'ANNO", 112f, 320f, labelPaint)
            snapshot.firstTrack?.let { ft ->
                titlePaint.color = android.graphics.Color.WHITE
                titlePaint.textSize = 58f
                val titleClip = TextUtils.ellipsize(ft.title, titlePaint, 850f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(titleClip, 112f, 430f, titlePaint)
                titlePaint.color = 0xFF00E5FF.toInt()
                titlePaint.textSize = 40f
                val artistClip = TextUtils.ellipsize(ft.artist, titlePaint, 850f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(artistClip, 112f, 490f, titlePaint)
                labelPaint.textSize = 28f
                canvas.drawText("Ascoltato il ${snapshot.firstTrackDateLabel}", 112f, 570f, labelPaint)
            }
        }
        3 -> {
            // SLIDE 3: Mood Musicale
            labelPaint.textSize = 28f
            canvas.drawText("IL TUO MOOD MUSICALE", 112f, 320f, labelPaint)
            titlePaint.color = 0xFFFFD166.toInt()
            titlePaint.textSize = 72f
            canvas.drawText(snapshot.mood.title, 112f, 420f, titlePaint)
            labelPaint.textSize = 32f
            canvas.drawText(snapshot.mood.subtitle, 112f, 490f, labelPaint)
            labelPaint.textSize = 28f
            canvas.drawText("Fascia di picco: ${snapshot.mood.peakSlotLabel}", 112f, 570f, labelPaint)
        }
        4 -> {
            // SLIDE 4: Top 5 Brani
            labelPaint.textSize = 28f
            canvas.drawText("I TUOI 5 BRANI PREFERITI", 112f, 320f, labelPaint)
            var y = 400f
            snapshot.tracks.take(5).forEachIndexed { idx, tr ->
                canvas.drawText("#${idx + 1}", 112f, y, numPaint)
                val titleClip = TextUtils.ellipsize(tr.title, rowPaint, 600f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(titleClip, 180f, y, rowPaint)
                labelPaint.textSize = 24f
                val artistClip = TextUtils.ellipsize("${tr.artist} • ${tr.plays} ascolti", labelPaint, 600f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(artistClip, 180f, y + 36f, labelPaint)
                y += 105f
            }
        }
        5 -> {
            // SLIDE 5: Top Album
            labelPaint.textSize = 28f
            canvas.drawText("L'ALBUM COLONNA SONORA", 112f, 320f, labelPaint)
            snapshot.topAlbum?.let { alb ->
                titlePaint.color = android.graphics.Color.WHITE
                titlePaint.textSize = 64f
                val albClip = TextUtils.ellipsize(alb.album, titlePaint, 850f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(albClip, 112f, 430f, titlePaint)
                titlePaint.color = 0xFF00E5FF.toInt()
                titlePaint.textSize = 42f
                val artClip = TextUtils.ellipsize(alb.artist, titlePaint, 850f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(artClip, 112f, 495f, titlePaint)
                labelPaint.textSize = 28f
                canvas.drawText("${alb.minutes} minuti di ascolto dedicati a questo album", 112f, 575f, labelPaint)
            }
        }
        8 -> {
            // SLIDE 8: Top Artista
            labelPaint.textSize = 28f
            canvas.drawText("IL TUO ARTISTA #1", 112f, 320f, labelPaint)
            snapshot.artistCards.firstOrNull()?.let { top1 ->
                titlePaint.color = android.graphics.Color.WHITE
                titlePaint.textSize = 72f
                val nameClip = TextUtils.ellipsize(top1.name, titlePaint, 850f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(nameClip, 112f, 420f, titlePaint)
                titlePaint.color = 0xFFFFD166.toInt()
                titlePaint.textSize = 42f
                canvas.drawText("${top1.plays} riproduzioni • Top ${top1.topFanPct}% dei fan", 112f, 490f, titlePaint)
            }
        }
        9 -> {
            // SLIDE 9: Top Generi
            labelPaint.textSize = 28f
            canvas.drawText("I TUOI GENERI GUIDA", 112f, 320f, labelPaint)
            var y = 400f
            snapshot.topGenres.take(5).forEachIndexed { idx, g ->
                canvas.drawText("#${idx + 1}", 112f, y, numPaint)
                val gClip = TextUtils.ellipsize(g.name, rowPaint, 650f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(gClip, 180f, y, rowPaint)
                y += 85f
            }
        }
        else -> {
            // SLIDE 10 / DEFAULT: Full Final Summary Poster
            labelPaint.textSize = 28f
            canvas.drawText("IL TUO ANNO IN MUSICA", 112f, 300f, labelPaint)

            // Top Artist Photo Frame
            val heroRect = RectF(112f, 340f, w - 112f, 820f)
            val heroPath = AndroidPath().apply { addRoundRect(heroRect, 38f, 38f, AndroidPath.Direction.CW) }
            canvas.save()
            canvas.clipPath(heroPath)
            if (heroBitmap != null) {
                val scale = maxOf(heroRect.width() / heroBitmap.width, heroRect.height() / heroBitmap.height)
                val sw = heroBitmap.width * scale
                val sh = heroBitmap.height * scale
                val left = heroRect.centerX() - sw * 0.5f
                val top = heroRect.centerY() - sh * 0.5f
                canvas.drawBitmap(heroBitmap, null, RectF(left, top, left + sw, top + sh), Paint(Paint.FILTER_BITMAP_FLAG))
                val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, heroRect.bottom - 200f, 0f, heroRect.bottom,
                        intArrayOf(0x00000000, 0xDD090B12.toInt()),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(heroRect, scrim)
            } else {
                val fallbackName = snapshot.artistCards.firstOrNull()?.name ?: "Spitify"
                val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        heroRect.left, heroRect.top, heroRect.right, heroRect.bottom,
                        intArrayOf(0xFF00E5FF.toInt(), 0xFF7C3AED.toInt(), 0xFFFF2E93.toInt()),
                        null, Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(heroRect, grad)
                titlePaint.color = android.graphics.Color.WHITE
                titlePaint.textSize = 160f
                titlePaint.textAlign = Paint.Align.CENTER
                canvas.drawText(artistInitials(fallbackName), heroRect.centerX(), heroRect.centerY() + 55f, titlePaint)
                titlePaint.textAlign = Paint.Align.LEFT
            }
            snapshot.artistCards.firstOrNull()?.let { top1 ->
                titlePaint.color = android.graphics.Color.WHITE
                titlePaint.textSize = 52f
                val clipped = TextUtils.ellipsize(top1.name, titlePaint, heroRect.width() - 60f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(clipped, heroRect.left + 36f, heroRect.bottom - 40f, titlePaint)
            }
            canvas.restore()

            // Top Artists & Top Tracks Lists
            labelPaint.textSize = 26f
            canvas.drawText("Artisti più ascoltati", 112f, 890f, labelPaint)
            canvas.drawText("Brani più ascoltati", 560f, 890f, labelPaint)

            val colWidth = 360f
            var y = 945f
            snapshot.artists.take(5).forEachIndexed { idx, (name, _) ->
                canvas.drawText("${idx + 1}", 112f, y, numPaint)
                val clipped = TextUtils.ellipsize(name, rowPaint, colWidth, TextUtils.TruncateAt.END).toString()
                canvas.drawText(clipped, 155f, y, rowPaint)
                y += 65f
            }

            y = 945f
            snapshot.tracks.take(5).forEachIndexed { idx, track ->
                canvas.drawText("${idx + 1}", 560f, y, numPaint)
                val clipped = TextUtils.ellipsize(track.title, rowPaint, colWidth, TextUtils.TruncateAt.END).toString()
                canvas.drawText(clipped, 600f, y, rowPaint)
                y += 65f
            }

            // Bottom Metrics
            labelPaint.textSize = 26f
            canvas.drawText("Minuti ascoltati", 112f, 1340f, labelPaint)
            canvas.drawText("Genere più ascoltato", 560f, 1340f, labelPaint)
            titlePaint.color = android.graphics.Color.WHITE
            titlePaint.textSize = 64f
            canvas.drawText(formatItalianNumber(snapshot.minutes), 112f, 1420f, titlePaint)
            titlePaint.color = 0xFFFFD166.toInt()
            titlePaint.textSize = 44f
            val genreClip = TextUtils.ellipsize(snapshot.topGenre, titlePaint, 420f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(genreClip, 560f, 1410f, titlePaint)
        }
    }

    // Official 5-bar Spitify mark + wordmark footer
    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, h - 120f, 0f, h - 50f,
            intArrayOf(0xFF00E5FF.toInt(), 0xFF7C3AED.toInt(), 0xFFFF2E93.toInt()),
            null, Shader.TileMode.CLAMP,
        )
    }
    val heights = floatArrayOf(24f, 48f, 72f, 48f, 24f)
    var bx = 112f
    val by = h - 80f
    for (i in 0..4) {
        val bh = heights[i]
        canvas.drawRoundRect(RectF(bx, by - bh * 0.5f, bx + 12f, by + bh * 0.5f), 6f, 6f, barPaint)
        bx += 20f
    }
    titlePaint.color = android.graphics.Color.WHITE
    titlePaint.textSize = 40f
    titlePaint.textAlign = Paint.Align.LEFT
    canvas.drawText("Spitify", bx + 16f, by + 13f, titlePaint)

    val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAAFFFFFF.toInt()
        textSize = 24f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
    }
    canvas.drawText("vivify-download.vercel.app", w - 112f, by + 10f, subPaint)

    return image
}

@Composable
fun SpitifyWrappedScreen(
    onBack: () -> Unit,
    onOpenJam: () -> Unit,
    initialSlide: Int? = null,
    forceStories: Boolean = false,
    viewModel: SpitifyWrappedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlayingSoundtrack.collectAsStateWithLifecycle()
    val trackInfo by viewModel.currentTrackInfo.collectAsStateWithLifecycle()
    val isAudioMuted by viewModel.isAudioMuted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentIndex by remember { mutableIntStateOf((initialSlide ?: 0).coerceIn(0, WRAPPED_SLIDE_COUNT - 1)) }
    var showReplayHub by remember(initialSlide, forceStories) {
        mutableStateOf(
            initialSlide == null && !forceStories && WrappedOpenCounter.isWatched(context),
        )
    }
    var isManuallyPaused by remember { mutableStateOf(false) }
    var isHolding by remember { mutableStateOf(false) }
    var isResumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val progress = remember { Animatable(0f) }
    val latestIndex by rememberUpdatedState(currentIndex)
    val latestPaused by rememberUpdatedState(isManuallyPaused || isHolding || !isResumed)
    val latestPlaying by rememberUpdatedState(isPlaying)
    val sfx = remember { WrappedSoundEffects() }
    val exitWrapped: () -> Unit = {
        viewModel.stopSoundtrack()
        onBack()
    }

    LaunchedEffect(isAudioMuted) {
        sfx.muted = isAudioMuted
    }

    DisposableEffect(Unit) {
        onDispose {
            sfx.release()
            viewModel.stopSoundtrack()
        }
    }

    if (state.isSeasonClosed) {
        WrappedSeasonClosedScreen(onBack = exitWrapped)
        return
    }

    LaunchedEffect(state.loading, currentIndex, showReplayHub) {
        if (state.loading || showReplayHub) return@LaunchedEffect
        viewModel.playSoundtrackForSlide(currentIndex)
        when (currentIndex) {
            0 -> sfx.playOpenChime()
            4 -> sfx.playSpotlightZoom()
            9 -> sfx.playWarpRiser()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // True 120Hz frame-clock states read ONLY inside Canvas/graphicsLayer, suspended while paused/hidden.
    val continuousPhase = remember { mutableFloatStateOf(0f) }
    val warpPhase = remember { mutableFloatStateOf(0f) }
    val beatPulse = remember { mutableFloatStateOf(0.35f) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNs = 0L
            var elapsed = 0f
            while (true) {
                withFrameNanos { nowNs ->
                    val dt = if (lastNs == 0L) 0f else ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    lastNs = nowNs
                    elapsed += dt
                    continuousPhase.floatValue = (elapsed * (2f * PI.toFloat()) / 8.5f) % (2f * PI.toFloat())
                    warpPhase.floatValue = (elapsed / 2.0f) % 1f
                    beatPulse.floatValue = if (latestPlaying) {
                        (0.5f + 0.5f * sin(elapsed * 2f * PI.toFloat() * 1.92f))
                    } else {
                        0.22f + 0.14f * (0.5f + 0.5f * sin(elapsed * 1.5f))
                    }
                }
            }
        }
    }

    val slideDurationMs = when (currentIndex) {
        4, 7, 8 -> 10_500
        10 -> 14_000
        else -> WRAPPED_DEFAULT_DURATION_MS
    }

    LaunchedEffect(currentIndex, state.loading, showReplayHub) {
        if (state.loading || showReplayHub) return@LaunchedEffect
        progress.snapTo(0f)
        if (currentIndex >= 10) {
            WrappedOpenCounter.markWatched(context, state.wrappedYear)
        }
    }

    LaunchedEffect(currentIndex, isManuallyPaused, isHolding, isResumed, state.loading, showReplayHub) {
        if (state.loading || showReplayHub || isManuallyPaused || isHolding || !isResumed) return@LaunchedEffect
        if (currentIndex >= WRAPPED_SLIDE_COUNT - 1) {
            progress.animateTo(1f, animationSpec = tween(2600, easing = LinearEasing))
            return@LaunchedEffect
        }
        val remaining = (1f - progress.value).coerceIn(0f, 1f)
        if (remaining <= 0.002f) {
            currentIndex = (currentIndex + 1).coerceAtMost(WRAPPED_SLIDE_COUNT - 1)
            return@LaunchedEffect
        }
        val animDuration = (slideDurationMs * remaining).toInt().coerceAtLeast(120)
        progress.animateTo(1f, animationSpec = tween(animDuration, easing = LinearEasing))
        if (!latestPaused && latestIndex < WRAPPED_SLIDE_COUNT - 1) {
            currentIndex = latestIndex + 1
        }
    }

    val topWaveColors = remember(currentIndex, showReplayHub) {
        if (showReplayHub) return@remember listOf(Color(0xFF2563EB), WrappedCyan, WrappedPink)
        when (currentIndex) {
            0 -> listOf(Color(0xFF1D4ED8), Color(0xFF7C3AED), Color(0xFF00E5FF)) // Electric blue + violet + cyan
            1 -> listOf(Color(0xFFFF4D2D), Color(0xFFFFD166), Color(0xFF7C3AED)) // Coral red + warm gold + violet
            2 -> listOf(Color(0xFF84CC16), Color(0xFF00E5FF), Color(0xFF2563EB)) // Acid green + cyan + electric blue
            3 -> listOf(Color(0xFF9333EA), Color(0xFFFF2E93), Color(0xFF38BDF8)) // Violet + magenta + sky
            4 -> listOf(Color(0xFFFF5A36), Color(0xFFFF2E93), Color(0xFF00E5FF)) // Coral + pink + cyan
            5 -> listOf(Color(0xFF6366F1), Color(0xFFEC4899), Color(0xFFFFD166)) // Indigo + rose + gold
            6 -> listOf(Color(0xFF06B6D4), Color(0xFF84CC16), Color(0xFF4F46E5)) // Cyan + acid green + indigo
            7 -> listOf(Color(0xFFE11D48), Color(0xFF7C3AED), Color(0xFF00E5FF)) // Crimson + violet + cyan
            8 -> listOf(Color(0xFFFF4D2D), Color(0xFF9333EA), Color(0xFFFFD166)) // Stage coral + purple + gold
            9 -> listOf(Color(0xFF2563EB), Color(0xFF00E5FF), Color(0xFFA855F7)) // Warp electric blue + cyan
            10 -> listOf(Color(0xFF7C3AED), Color(0xFFFF2E93), Color(0xFF00E5FF)) // Poster glass glow
            else -> listOf(Color(0xFF9E4747), Color(0xFFFF4D2D), Color(0xFF7C3AED)) // Spitify Party (zero Spotify green)
        }
    }
    val bottomWaveColors = remember(currentIndex, showReplayHub) {
        if (showReplayHub) return@remember listOf(WrappedPink, WrappedOrange, WrappedViolet)
        when (currentIndex) {
            0 -> listOf(Color(0xFF84CC16), Color(0xFF00E5FF), Color(0xFF6366F1))
            1 -> listOf(Color(0xFF00E5FF), Color(0xFFFF2E93), Color(0xFF2563EB))
            2 -> listOf(Color(0xFFFF4D2D), Color(0xFF9333EA), Color(0xFFFFD166))
            3 -> listOf(Color(0xFF00E5FF), Color(0xFF84CC16), Color(0xFF4F46E5))
            4 -> listOf(Color(0xFFFFD166), Color(0xFF7C3AED), Color(0xFFFF4D2D))
            5 -> listOf(Color(0xFF00E5FF), Color(0xFFFF2E93), Color(0xFF84CC16))
            6 -> listOf(Color(0xFF7C3AED), Color(0xFFFF4D2D), Color(0xFF00E5FF))
            7 -> listOf(Color(0xFFFFD166), Color(0xFFEC4899), Color(0xFF2563EB))
            8 -> listOf(Color(0xFF00E5FF), Color(0xFFFF2E93), Color(0xFF84CC16))
            9 -> listOf(Color(0xFFFF2E93), Color(0xFFFFD166), Color(0xFF7C3AED))
            10 -> listOf(Color(0xFFFF4D2D), Color(0xFF00E5FF), Color(0xFF84CC16))
            else -> listOf(Color(0xFF7C3AED), Color(0xFFFF2E93), Color(0xFF00E5FF))
        }
    }

    fun goToSlide(target: Int) {
        showReplayHub = false
        currentIndex = target.coerceIn(0, WRAPPED_SLIDE_COUNT - 1)
    }

    // Shared LayerBackdrop capturing animated background ONLY (never self-capturing glass overlays)
    val backdrop = rememberLayerBackdrop()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090A0F))
            .pointerInput(currentIndex, state.loading, showReplayHub) {
                if (state.loading || showReplayHub) return@pointerInput
                detectTapGestures(
                    onPress = {
                        isHolding = true
                        tryAwaitRelease()
                        isHolding = false
                    },
                    onTap = { pos ->
                        when {
                            pos.x < size.width * 0.24f && currentIndex > 0 -> goToSlide(currentIndex - 1)
                            pos.x > size.width * 0.76f && currentIndex < WRAPPED_SLIDE_COUNT - 1 -> goToSlide(currentIndex + 1)
                        }
                    },
                )
            },
    ) {
        // ── CAPTURED BACKGROUND LAYER FOR REAL LIQUID GLASS REFRACTION ──────
        Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            WrappedThermalGrainBackdrop(
                phaseProvider = { continuousPhase.floatValue },
                beatProvider = { beatPulse.floatValue },
                topColors = topWaveColors,
                bottomColors = bottomWaveColors,
                intensifyWaves = showReplayHub || (currentIndex != 6 && currentIndex != 7 && currentIndex != 10),
                slideSeed = if (showReplayHub) 99 else currentIndex,
            )
            FloatingParticles3DCanvas(
                phaseProvider = { continuousPhase.floatValue },
                tint = topWaveColors.first(),
                count = if (showReplayHub || currentIndex == 10) 20 else 28,
            )
            if (!showReplayHub && currentIndex == 8) {
                StageSpotlightCanvas(
                    phaseProvider = { continuousPhase.floatValue },
                    beatProvider = { beatPulse.floatValue },
                )
            } else if (!showReplayHub && currentIndex == 9) {
                WarpSpeedBeamsCanvas(warpProvider = { warpPhase.floatValue })
            }
        }

        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SpitifyEmblem(size = 56.dp, thermalGradient = true)
                    Spacer(Modifier.height(16.dp))
                    CircularProgressIndicator(color = WrappedCyan)
                }
            }
        } else if (showReplayHub) {
            WrappedReplayHub(
                state = state,
                backdrop = backdrop,
                onBack = exitWrapped,
                onSelectSlide = { idx -> goToSlide(idx) },
                onReplayAll = {
                    isManuallyPaused = false
                    goToSlide(0)
                },
                onSharePoster = { viewModel.share(context, 10) },
            )
        } else {
            // ── MAIN SLIDE STAGE ─────────────────────────────────────────────
            AnimatedContent(
                targetState = currentIndex,
                transitionSpec = {
                    val fwd = targetState >= initialState
                    when (targetState % 4) {
                        0 -> (fadeIn(tween(180, easing = FastOutSlowInEasing)) + androidx.compose.animation.scaleIn(tween(210, easing = FastOutSlowInEasing), initialScale = 0.92f)) togetherWith
                            (fadeOut(tween(150, easing = FastOutSlowInEasing)) + androidx.compose.animation.scaleOut(tween(160, easing = FastOutSlowInEasing), targetScale = 1.05f))
                        1 -> (fadeIn(tween(180, easing = FastOutSlowInEasing)) + androidx.compose.animation.slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { if (fwd) it / 4 else -it / 4 }) togetherWith
                            (fadeOut(tween(150, easing = FastOutSlowInEasing)) + androidx.compose.animation.slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { if (fwd) -it / 5 else it / 5 })
                        2 -> (fadeIn(tween(180, easing = FastOutSlowInEasing)) + slideInVertically(tween(200, easing = FastOutSlowInEasing)) { if (fwd) it / 6 else -it / 6 }) togetherWith
                            (fadeOut(tween(150, easing = FastOutSlowInEasing)) + slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { if (fwd) -it / 7 else it / 7 })
                        else -> (fadeIn(tween(180, easing = FastOutSlowInEasing)) + androidx.compose.animation.scaleIn(tween(200, easing = FastOutSlowInEasing), initialScale = 1.05f)) togetherWith
                            (fadeOut(tween(150, easing = FastOutSlowInEasing)) + slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { if (fwd) -it / 8 else it / 8 })
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 60.dp, bottom = 78.dp),
                label = "wrappedSlideStage",
            ) { slideIdx ->
                when (slideIdx) {
                    0 -> IntroGlobeCounterSlide(
                        state = state,
                        phaseProvider = { continuousPhase.floatValue },
                        backdrop = backdrop,
                    )
                    1 -> FirstSongOfYearSlide(
                        state = state,
                        phaseProvider = { continuousPhase.floatValue },
                        onPlayFirst = { state.firstTrack?.let(viewModel::playTrackRow) },
                    )
                    2 -> MinutesAndGenresSlide(
                        state = state,
                        backdrop = backdrop,
                        onPlayGenre = { row -> row.sampleTrack?.let(viewModel::playTrackRow) },
                    )
                    3 -> MusicalStatus3DSlide(
                        state = state,
                        phaseProvider = { continuousPhase.floatValue },
                        backdrop = backdrop,
                    )
                    4 -> SongsMosaicAndTop5Slide(
                        state = state,
                        backdrop = backdrop,
                        onPlayTrack = viewModel::playTrackRow,
                        onPlayPlaylist = viewModel::playTopPlaylist,
                    )
                    5 -> AlbumDeck3DSlide(
                        state = state,
                        backdrop = backdrop,
                        onPageSwipeSfx = sfx::playPaperWhoosh,
                        onPlayAlbumSample = {
                            (state.tracks.firstOrNull { t -> t.album.equals(it.album, true) }
                                ?: state.tracks.firstOrNull())?.let(viewModel::playTrackRow)
                        },
                    )
                    6 -> MusicalHabitatInteractiveSlide(
                        state = state,
                        phaseProvider = { continuousPhase.floatValue },
                        beatProvider = { beatPulse.floatValue },
                        backdrop = backdrop,
                        onPlayTrack = viewModel::playTrackRow,
                    )
                    7 -> ArtistCardPack3DSlide(
                        state = state,
                        phaseProvider = { continuousPhase.floatValue },
                        backdrop = backdrop,
                        onFoilRipSfx = { sfx.playFoilRipTick(it) },
                        onCardSwipeSfx = sfx::playPaperWhoosh,
                        onCardSwipeNextSlide = { goToSlide(8) },
                    )
                    8 -> ArtistOneAndStageSlide(
                        state = state,
                        phaseProvider = { continuousPhase.floatValue },
                        beatProvider = { beatPulse.floatValue },
                        backdrop = backdrop,
                    )
                    9 -> TimeMachineSpitifySlide(
                        state = state,
                        phaseProvider = { continuousPhase.floatValue },
                        backdrop = backdrop,
                    )
                    10 -> FinalLiquidGlassPosterSlide(
                        state = state,
                        backdrop = backdrop,
                    )
                    else -> WrappedPartyFinalSlide(
                        year = state.wrappedYear,
                        phaseProvider = { continuousPhase.floatValue },
                        backdrop = backdrop,
                        onOpenJam = onOpenJam,
                    )
                }
            }

            // ── TOP CHROME HUD: ← | Spitify emblem / live pill | Audio 🔊 ───
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                WrappedCircleIconBtn(onClick = exitWrapped, backdrop = backdrop) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.wrapped_close),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 8.dp)
                        .wrappedLiquidGlass(
                            shape = CircleShape,
                            backdrop = backdrop,
                            tintAlpha = 0.42f,
                            borderAlpha = 0.30f,
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpitifyEmblem(
                            size = 18.dp,
                            thermalGradient = trackInfo == null,
                            tint = Color.White,
                        )
                        val info = trackInfo
                        if (info != null) {
                            SpitifyLiveEqBars(
                                playing = isPlaying && !isAudioMuted,
                                phaseProvider = { continuousPhase.floatValue },
                                color = WrappedLime,
                            )
                            Text(
                                text = "${info.first} • ${info.second}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = "Spitify",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }

                WrappedCircleIconBtn(onClick = viewModel::toggleAudioMute, backdrop = backdrop) {
                    Icon(
                        if (isAudioMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isAudioMuted) "Riattiva audio" else "Silenzia audio",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // ── RIGHT FLOATING VERTICAL 3 BUTTONS (Prev, Next, Pause/Play) ──
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WrappedCircleIconBtn(
                    onClick = { goToSlide(currentIndex - 1) },
                    enabled = currentIndex > 0,
                    backdrop = backdrop,
                    sizeDp = 36,
                ) {
                    Icon(
                        Icons.Rounded.VerticalAlignTop,
                        contentDescription = "Slide precedente",
                        tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                WrappedCircleIconBtn(
                    onClick = { goToSlide(currentIndex + 1) },
                    enabled = currentIndex < WRAPPED_SLIDE_COUNT - 1,
                    backdrop = backdrop,
                    sizeDp = 36,
                ) {
                    Icon(
                        Icons.Rounded.VerticalAlignBottom,
                        contentDescription = "Slide successiva",
                        tint = if (currentIndex < WRAPPED_SLIDE_COUNT - 1) Color.White else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                WrappedCircleIconBtn(
                    onClick = {
                        val nextPaused = !isManuallyPaused
                        isManuallyPaused = nextPaused
                        viewModel.setPausedForStories(nextPaused)
                    },
                    backdrop = backdrop,
                    sizeDp = 36,
                ) {
                    Icon(
                        if (isManuallyPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (isManuallyPaused) "Riprendi" else "Pausa",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // ── BOTTOM HUD: Single thin progress line + ↓ Avanti + Condividi ─
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                            .background(Color.White),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (currentIndex < WRAPPED_SLIDE_COUNT - 1) {
                        Row(
                            modifier = Modifier.clickable { goToSlide(currentIndex + 1) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .wrappedLiquidGlass(CircleShape, backdrop, tintAlpha = 0.36f, borderAlpha = 0.28f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowDownward,
                                    contentDescription = stringResource(R.string.wrapped_next),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                stringResource(R.string.wrapped_next),
                                color = Color.White.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    val showShare = currentIndex in setOf(1, 3, 4, 5, 6, 8, 9, 10)
                    if (showShare) {
                        Button(
                            onClick = { viewModel.share(context, currentIndex) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = if (currentIndex == 10) {
                                    stringResource(R.string.wrapped_share)
                                } else {
                                    stringResource(R.string.wrapped_share_story)
                                },
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedCircleIconBtn(
    onClick: () -> Unit,
    backdrop: Backdrop?,
    enabled: Boolean = true,
    sizeDp: Int = 40,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .wrappedLiquidGlass(
                shape = CircleShape,
                backdrop = backdrop,
                tintAlpha = if (enabled) 0.44f else 0.22f,
                borderAlpha = if (enabled) 0.32f else 0.14f,
                interactive = enabled,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

// ── SLIDE 0: Intro + 3D Rotating Thermal Globe + Real Spitify Open Counter ───
@Composable
private fun IntroGlobeCounterSlide(
    state: WrappedState,
    phaseProvider: () -> Float,
    backdrop: Backdrop,
) {
    val openAnim = remember(state.wrappedOpensCount) { Animatable(0f) }
    LaunchedEffect(state.wrappedOpensCount) {
        openAnim.animateTo(state.wrappedOpensCount.toFloat(), tween(1100, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val greeting = if (state.userDisplayName.isNotBlank()) {
            "Allaccia le cinture, ${state.userDisplayName}"
        } else {
            "Allaccia le cinture"
        }
        Text(
            text = greeting,
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))

        Box(contentAlignment = Alignment.Center) {
            ThermalGlobe3DCanvas(
                rotationProvider = phaseProvider,
                modifier = Modifier.size(236.dp),
            )
            Box(
                modifier = Modifier.wrappedLiquidGlass(
                    shape = RoundedCornerShape(18.dp),
                    backdrop = backdrop,
                    tintAlpha = 0.56f,
                    borderAlpha = 0.55f,
                ),
            ) {
                Text(
                    text = formatItalianNumber(openAnim.value.roundToLong().coerceAtLeast(1L)),
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 9.dp),
                )
            }
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = if (state.wrappedOpensCount == 1L) {
                "persona ha aperto il suo Wrapped su Spitify.\nOra tocca a te."
            } else {
                "persone hanno aperto il loro Wrapped su Spitify.\nOra tocca a te."
            },
            color = Color.White.copy(alpha = 0.90f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

// ── SLIDE 1: Partiamo dall'inizio -> Primo brano reale (masked slide-up) ─────
@Composable
private fun FirstSongOfYearSlide(
    state: WrappedState,
    phaseProvider: () -> Float,
    onPlayFirst: () -> Unit,
) {
    val first = state.firstTrack
    val line1 = remember { Animatable(1f) }
    val line2 = remember { Animatable(1f) }
    val line3 = remember { Animatable(1f) }
    LaunchedEffect(state.firstTrack?.title) {
        line1.snapTo(1f); line2.snapTo(1f); line3.snapTo(1f)
        line1.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
        line2.animateTo(0f, tween(460, easing = FastOutSlowInEasing))
        line3.animateTo(0f, tween(500, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(start = 24.dp, end = 52.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.clipToBounds()) {
            Text(
                text = "Partiamo dall'inizio",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.graphicsLayer { translationY = line1.value * 64f },
            )
        }
        Box(modifier = Modifier.clipToBounds()) {
            Text(
                text = "All'inizio del tuo ${state.wrappedYear}",
                color = WrappedLime,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { translationY = line2.value * 72f },
            )
        }
        Spacer(Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .width(240.dp)
                .height(176.dp)
                .clickable { onPlayFirst() },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1A222E),
                border = iridescentBorder(0.6f),
                modifier = Modifier
                    .size(138.dp)
                    .offset(x = (-32).dp, y = (-6).dp)
                    .graphicsLayer {
                        val p = phaseProvider()
                        rotationZ = -7f + sin(p) * 2.5f
                        translationY = sin(p) * 5f
                    },
            ) {
                ArtworkOrMonogram(first?.artworkUrl, first?.artist ?: "Spitify")
            }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF121620),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.78f)),
                modifier = Modifier
                    .size(148.dp)
                    .offset(x = 30.dp, y = 8.dp)
                    .graphicsLayer {
                        val p = phaseProvider()
                        rotationZ = 4.5f - sin(p) * 2.2f
                        translationY = -sin(p) * 6f
                    },
            ) {
                ArtworkOrMonogram(first?.artworkUrl, first?.title ?: "Spitify")
            }
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = state.firstTrackDateLabel,
            color = WrappedOrange,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Il tuo primo brano del ${state.wrappedYear}",
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(4.dp))
        Box(modifier = Modifier.clipToBounds()) {
            Text(
                text = if (first != null) "${first.title} di ${first.artist}" else "Nessun ascolto ancora registrato",
                color = Color.White,
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { translationY = line3.value * 84f },
            )
        }
    }
}

// ── SLIDE 2: Minuti Ascoltati & Top 5 Generi cliccabili ──────────────────────
@Composable
private fun MinutesAndGenresSlide(
    state: WrappedState,
    backdrop: Backdrop,
    onPlayGenre: (WrappedGenreRow) -> Unit,
) {
    val minAnim = remember(state.minutes) { Animatable(0f) }
    LaunchedEffect(state.minutes) {
        minAnim.animateTo(state.minutes.toFloat(), tween(1200, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 56.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Hai ascoltato un sacco di musica quest'anno",
            color = WrappedLime,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = formatItalianNumber(minAnim.value.roundToLong()),
            color = Color.White,
            fontSize = 66.sp,
            lineHeight = 68.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-2).sp,
        )
        Text(
            text = "minuti ascoltati  •  ${state.distinctGenresCount} generi esplorati",
            color = Color.White.copy(alpha = 0.84f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(20.dp))

        Text(
            text = "I tuoi generi più ascoltati",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.topGenres.forEach { genreRow ->
                val isFirst = genreRow.rank == 1
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrappedLiquidGlass(
                            shape = RoundedCornerShape(16.dp),
                            backdrop = backdrop,
                            tintAlpha = if (isFirst) 0.56f else 0.36f,
                            borderAlpha = if (isFirst) 0.58f else 0.22f,
                        )
                        .clickable { onPlayGenre(genreRow) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${genreRow.rank}",
                            color = if (isFirst) Color.White else WrappedOrange,
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.width(26.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = genreRow.name,
                                color = if (isFirst) Color.White else WrappedOrange,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isFirst) {
                                Text(
                                    text = "Tocca per ascoltare",
                                    color = Color.White.copy(alpha = 0.72f),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Riproduci genere",
                            tint = if (isFirst) WrappedLime else WrappedOrange,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

// ── SLIDE 3: Status Musicale 3D (Heart, Cherries, Dice, Padlock, Cubes) ──────
@Composable
private fun MusicalStatus3DSlide(
    state: WrappedState,
    phaseProvider: () -> Float,
    backdrop: Backdrop,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(start = 18.dp, end = 52.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Tra te e la tua musica c'è intesa",
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Il tuo status musicale",
            color = WrappedCyan,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.2.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = state.status.headline,
            color = Color.White,
            fontSize = 40.sp,
            lineHeight = 42.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1).sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier.fillMaxWidth().height(250.dp),
            contentAlignment = Alignment.Center,
        ) {
            IridescentDice3DCanvas(
                phaseProvider = phaseProvider,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 4.dp)
                    .size(64.dp)
                    .graphicsLayer { translationY = sin(phaseProvider()) * 9f },
            )
            ChromeHeart3DCanvas(
                phaseProvider = phaseProvider,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 10.dp, top = 2.dp)
                    .size(68.dp)
                    .graphicsLayer { translationY = -sin(phaseProvider()) * 10f },
            )
            IridescentPadlock3DCanvas(
                phaseProvider = phaseProvider,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 18.dp, bottom = 10.dp)
                    .size(56.dp)
                    .graphicsLayer { translationY = -sin(phaseProvider() + 0.8f) * 8f },
            )
            FloatingIridescentCubeCanvas(
                phaseProvider = phaseProvider,
                colorSeed = 1,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 12.dp)
                    .size(48.dp)
                    .graphicsLayer { translationY = sin(phaseProvider() + 1.2f) * 9f },
            )
            MetallicCherries3DCanvas(
                phaseProvider = phaseProvider,
                modifier = Modifier
                    .size(204.dp)
                    .graphicsLayer {
                        val p = phaseProvider()
                        translationY = sin(p) * 6f
                        scaleX = 1f + sin(p * 1.4f) * 0.025f
                        scaleY = 1f + sin(p * 1.4f) * 0.025f
                    },
            )
        }

        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrappedLiquidGlass(RoundedCornerShape(20.dp), backdrop, tintAlpha = 0.44f, borderAlpha = 0.36f),
        ) {
            Text(
                text = state.status.summary,
                color = Color.White.copy(alpha = 0.90f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
    }
}

// ── SLIDE 4: Mosaico Brani + #1 + Top 5 + Playlist ──────────────────────────
@Composable
private fun SongsMosaicAndTop5Slide(
    state: WrappedState,
    backdrop: Backdrop,
    onPlayTrack: (WrappedTrackRow) -> Unit,
    onPlayPlaylist: () -> Unit,
) {
    var subView by remember { mutableIntStateOf(1) } // Show complete Top 5 immediately; user can toggle Mosaic & #1
    val top1 = state.tracks.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "${state.distinctTracksCount} brani ti hanno tenuto compagnia",
            color = WrappedLime,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("Mosaico & #1", "Top 5 & Playlist").forEachIndexed { idx, label ->
                val selected = subView == idx
                Surface(
                    onClick = { subView = idx },
                    shape = RoundedCornerShape(50),
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.Black else Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        if (subView == 0) {
            val tiles = state.mosaicArtworks
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 304.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (row in 0 until 2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (col in 0 until 4) {
                            val idx = row * 4 + col
                            val url = tiles.getOrNull(idx % maxOf(1, tiles.size))
                            val fallbackLabel = state.tracks.getOrNull(idx % maxOf(1, state.tracks.size))?.artist ?: "S"
                            val highlighted = idx == 2 || idx == 5
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = if (highlighted) BorderStroke(1.6.dp, WrappedCyan) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .alpha(if (highlighted) 1f else 0.56f),
                            ) {
                                ArtworkOrMonogram(url, fallbackLabel)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            if (top1 != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrappedLiquidGlass(RoundedCornerShape(22.dp), backdrop, tintAlpha = 0.48f, borderAlpha = 0.52f)
                        .clickable { onPlayTrack(top1) },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(shape = RoundedCornerShape(14.dp), modifier = Modifier.size(68.dp)) {
                            ArtworkOrMonogram(top1.artworkUrl, top1.artist)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "IL TUO BRANO PIÙ ASCOLTATO (#1)",
                                color = WrappedLime,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Black,
                            )
                            Text(
                                top1.title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${top1.artist} • ${top1.plays} ascolti (${top1.peakMonthLabel})",
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                state.tracks.take(5).forEachIndexed { idx, track ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrappedLiquidGlass(
                                shape = RoundedCornerShape(14.dp),
                                backdrop = backdrop,
                                tintAlpha = if (idx == 0) 0.54f else 0.36f,
                                borderAlpha = if (idx == 0) 0.54f else 0.22f,
                            )
                            .clickable { onPlayTrack(track) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                "${idx + 1}",
                                color = if (idx == 0) WrappedLime else Color.White.copy(alpha = 0.85f),
                                fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.width(20.dp),
                            )
                            Surface(shape = RoundedCornerShape(8.dp), modifier = Modifier.size(42.dp)) {
                                ArtworkOrMonogram(track.artworkUrl, track.artist)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    track.artist,
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                "${track.plays}",
                                color = WrappedCyan,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(WrappedPink.copy(alpha = 0.58f), WrappedCyan.copy(alpha = 0.44f)),
                            ),
                        )
                        .border(iridescentBorder(0.72f), RoundedCornerShape(20.dp))
                        .clickable { onPlayPlaylist() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SpitifyEmblem(size = 28.dp, thermalGradient = true)
                        Column(Modifier.weight(1f)) {
                            Text(
                                "I tuoi brani più ascoltati ${state.wrappedYear}",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                            )
                            Text(
                                "Tocca per riprodurre la tua Top 5",
                                color = Color.White.copy(alpha = 0.84f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                    }
                }
            }
        }
    }
}

// ── SLIDE 5: Mazzo Album Interattivo 3D ──────────────────────────────────────
@Composable
private fun AlbumDeck3DSlide(
    state: WrappedState,
    backdrop: Backdrop,
    onPageSwipeSfx: () -> Unit = {},
    onPlayAlbumSample: (WrappedAlbumStory) -> Unit,
) {
    val cards = state.albumStories
    val pagerState = rememberPagerState(initialPage = cards.lastIndex.coerceAtLeast(0)) {
        maxOf(1, cards.size)
    }
    var lastPage by remember { mutableIntStateOf(pagerState.currentPage) }
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage != lastPage) {
            lastPage = pagerState.currentPage
            onPageSwipeSfx()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Alcuni album ti hanno davvero conquistato",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "← Scorri per esplorare →",
            color = Color.White.copy(alpha = 0.72f),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )

        if (cards.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .wrappedLiquidGlass(RoundedCornerShape(24.dp), backdrop),
            ) {
                Text(
                    "Ascolta album completi su Spitify per sbloccare il mazzo 3D degli album.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 26.dp),
                pageSpacing = 14.dp,
                modifier = Modifier.fillMaxWidth().height(352.dp),
            ) { pageIdx ->
                val story = cards[pageIdx]
                val offset = ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction).absoluteValue
                val scale = (1f - offset * 0.14f).coerceIn(0.84f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            rotationY = (pagerState.currentPage - pageIdx + pagerState.currentPageOffsetFraction) * -14f
                            cameraDistance = 14 * density
                        }
                        .wrappedLiquidGlass(RoundedCornerShape(26.dp), backdrop, tintAlpha = 0.56f, borderAlpha = 0.62f)
                        .clickable { onPlayAlbumSample(story) },
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Surface(shape = RoundedCornerShape(18.dp), modifier = Modifier.size(168.dp)) {
                            ArtworkOrMonogram(story.artworkUrl, story.artist.ifBlank { story.album })
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = story.badge,
                            color = WrappedCyan,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            text = story.album,
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = story.artist,
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = story.subtitle,
                            color = Color.White.copy(alpha = 0.74f),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}

// ── SLIDE 6: Habitat Musicale Interattivo Liquid Glass ───────────────────────
@Composable
private fun MusicalHabitatInteractiveSlide(
    state: WrappedState,
    phaseProvider: () -> Float,
    beatProvider: () -> Float,
    backdrop: Backdrop,
    onPlayTrack: (WrappedTrackRow) -> Unit,
) {
    var panOffsetPx by remember { mutableFloatStateOf(0f) }
    val vibeColor = Color(state.habitat.vibeColorArgb.toInt())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    panOffsetPx = (panOffsetPx + dragAmount).coerceIn(-340f, 340f)
                }
            },
    ) {
        StageSpotlightCanvas(
            phaseProvider = { phaseProvider() + (panOffsetPx * 0.004f) },
            beatProvider = beatProvider,
            modifier = Modifier.graphicsLayer { translationX = panOffsetPx * 0.35f },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Il tuo habitat musicale",
                    color = vibeColor,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    state.habitat.headline,
                    color = Color.White,
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { translationX = panOffsetPx * 0.50f },
            ) {
                Text(
                    "← Guardati intorno →",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium,
                )
                state.habitat.floatingTracks.forEachIndexed { idx, track ->
                    val stagger = if (idx % 2 == 0) -16f else 16f
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(stagger.roundToInt(), 0) }
                            .wrappedLiquidGlass(RoundedCornerShape(18.dp), backdrop, tintAlpha = 0.48f, borderAlpha = 0.46f)
                            .clickable { onPlayTrack(track) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(shape = RoundedCornerShape(10.dp), modifier = Modifier.size(40.dp)) {
                                ArtworkOrMonogram(track.artworkUrl, track.artist)
                            }
                            Column {
                                Text(
                                    track.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    track.artist,
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = vibeColor, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Text(
                state.habitat.reason,
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

// ── SLIDE 7: Busta Olografica Foil + 5 Carte 3D (n. 5 -> n. 1 -> Riepilogo) ──
@Composable
private fun ArtistCardPack3DSlide(
    state: WrappedState,
    phaseProvider: () -> Float,
    backdrop: Backdrop,
    onFoilRipSfx: (Float) -> Unit = {},
    onCardSwipeSfx: () -> Unit = {},
    onCardSwipeNextSlide: () -> Unit,
) {
    var foilOpened by remember { mutableStateOf(false) }
    var tearProgress by remember { mutableFloatStateOf(0f) }
    val burstProgress = remember { Animatable(0f) }
    LaunchedEffect(foilOpened) {
        if (foilOpened) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
        }
    }

    val descendingCards = remember(state.artistCards) { state.artistCards.reversed() }
    var cardCursor by remember { mutableIntStateOf(0) } // 0..lastIndex = n.5..n.1, lastIndex+1 = Top 5 summary card
    var flipped by remember { mutableStateOf(false) }
    val flipRotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "card3dFlip",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (foilOpened && burstProgress.value < 1f) {
            FoilTearBurstCanvas(progressProvider = { burstProgress.value })
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (!foilOpened) {
                Text(
                    "Hai ascoltato ${state.distinctArtistsCount} artisti",
                    color = WrappedCyan,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(14.dp))

                // Holographic Silver/Iridescent Foil Pack with Spitify emblem & vertical strip
                Box(
                    modifier = Modifier
                        .width(256.dp)
                        .height(344.dp)
                        .graphicsLayer {
                            val p = phaseProvider()
                            translationY = -tearProgress * 34f + sin(p) * 5f
                            rotationZ = -tearProgress * 2.5f
                            rotationY = sin(p * 0.9f) * 6f
                            cameraDistance = 14 * density
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFE8EEF6),
                                    Color(0xFFB4F4FF),
                                    Color(0xFFF6C6F7),
                                    Color(0xFFD2FFD8),
                                    Color(0xFFDFE6EE),
                                ),
                            ),
                        )
                        .border(iridescentBorder(0.95f), RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, drag ->
                                if (drag < -8f || drag > 8f) {
                                    tearProgress = (tearProgress + 0.25f).coerceAtMost(1f)
                                    onFoilRipSfx(tearProgress)
                                    if (tearProgress >= 0.65f) {
                                        onCardSwipeSfx()
                                        foilOpened = true
                                    }
                                }
                            }
                        }
                        .clickable {
                            onFoilRipSfx(1f)
                            onCardSwipeSfx()
                            foilOpened = true
                        },
                ) {
                    // Crimped top & bottom foil seal bars
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .align(Alignment.TopCenter)
                            .background(Color.White.copy(alpha = 0.45f)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .align(Alignment.BottomCenter)
                            .background(Color.Black.copy(alpha = 0.14f)),
                    )

                    Row(
                        modifier = Modifier.fillMaxSize().padding(start = 18.dp, top = 22.dp, bottom = 22.dp, end = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "I tuoi\nartisti più\nascoltati",
                                color = Color(0xFF0A0C10),
                                fontSize = 31.sp,
                                lineHeight = 33.sp,
                                fontWeight = FontWeight.Black,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Text(
                                    text = "PACCHETTO DI CARTE",
                                    color = Color(0xFF141820),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    text = "N.1–5",
                                    color = Color(0xFF141820),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                        }

                        // Official Spitify vertical holographic foil spine
                        Column(
                            modifier = Modifier
                                .width(34.dp)
                                .fillMaxHeight()
                                .padding(start = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            SpitifyEmblem(size = 20.dp, tint = Color(0xFF0A0C10))
                            Text(
                                text = "S\nP\nI\nT\nI\nF\nY",
                                color = Color(0xFF0A0C10),
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "${state.wrappedYear}",
                                color = Color(0xFF0A0C10),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Scorri o tocca per scartare\n*cric cric*",
                    color = Color.White.copy(alpha = 0.80f),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            } else if (descendingCards.isEmpty()) {
                Text("Nessun artista ancora", color = Color.White)
            } else if (cardCursor >= descendingCards.size) {
                // Reference #45: Combined Top 5 Artists Summary Card!
                Box(
                    modifier = Modifier
                        .width(286.dp)
                        .wrappedLiquidGlass(RoundedCornerShape(24.dp), backdrop, tintAlpha = 0.56f, borderAlpha = 0.65f),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "I tuoi artisti più ascoltati",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                        )
                        // Overlapping circular real artist avatars (centered dynamically for 1..5 artists)
                        val topFive = state.artistCards.take(5)
                        Box(modifier = Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.Center) {
                            topFive.forEachIndexed { idx, card ->
                                val offsetX = ((idx - (topFive.size - 1) * 0.5f) * 38f).dp
                                val sz = if (idx == 0) 82.dp else 56.dp
                                val accent = cardAccentColor(card.rank)
                                Surface(
                                    shape = CircleShape,
                                    border = BorderStroke(2.dp, accent),
                                    modifier = Modifier.size(sz).offset(x = offsetX, y = if (idx == 0) (-10).dp else 16.dp),
                                ) {
                                    ArtworkOrMonogram(card.artworkUrl, card.name, isCircle = true)
                                }
                            }
                        }
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            state.artistCards.take(5).forEach { card ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("${card.rank}", color = cardAccentColor(card.rank), fontWeight = FontWeight.Black)
                                    Text(
                                        card.name,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text("Top ${card.topFanPct}%", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SpitifyEmblem(size = 16.dp, thermalGradient = true)
                            Text("SPITIFY WRAPPED ${state.wrappedYear}", color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = { cardCursor = (descendingCards.size - 1).coerceAtLeast(0) },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Text("Rivedi carte", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                    Surface(
                        onClick = onCardSwipeNextSlide,
                        shape = CircleShape,
                        color = Color.White,
                    ) {
                        Text("Scopri il #1", color = Color.Black, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            } else {
                val activeCard = descendingCards[cardCursor.coerceIn(0, descendingCards.lastIndex)]
                val cardAccent = cardAccentColor(activeCard.rank)
                val nextCard = descendingCards.getOrNull(cardCursor + 1)

                Text(
                    text = "n. ${activeCard.rank}",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(10.dp))

                // Stacked deck peek behind active 3D trading card (matches ref #40)
                Box(contentAlignment = Alignment.Center) {
                    if (nextCard != null) {
                        Box(
                            modifier = Modifier
                                .width(268.dp)
                                .height(352.dp)
                                .offset(x = 18.dp, y = 8.dp)
                                .graphicsLayer {
                                    rotationZ = 4.5f
                                    scaleX = 0.94f
                                    scaleY = 0.94f
                                    alpha = 0.65f
                                }
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color(0xFF141824))
                                .border(BorderStroke(1.2.dp, cardAccentColor(nextCard.rank).copy(alpha = 0.6f)), RoundedCornerShape(22.dp)),
                        )
                    }

                    Surface(
                        onClick = { flipped = !flipped },
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF0D0F16),
                        border = BorderStroke(1.8.dp, cardAccent.copy(alpha = 0.88f)),
                        modifier = Modifier
                            .width(268.dp)
                            .height(352.dp)
                            .graphicsLayer {
                                rotationY = flipRotation + sin(phaseProvider()) * 4.5f
                                cameraDistance = 14 * density
                            }
                            .pointerInput(cardCursor, descendingCards.size) {
                                var sum = 0f
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (sum < -40f) {
                                            flipped = false
                                            if (cardCursor < descendingCards.size) cardCursor++ else onCardSwipeNextSlide()
                                        } else if (sum > 40f && cardCursor > 0) {
                                            flipped = false
                                            cardCursor--
                                        }
                                        sum = 0f
                                    },
                                    onHorizontalDrag = { _, dragAmount -> sum += dragAmount },
                                )
                            },
                    ) {
                        if (flipRotation <= 90f) {
                            Row(Modifier.fillMaxSize()) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(16.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        border = BorderStroke(2.2.dp, cardAccent),
                                        modifier = Modifier.size(166.dp),
                                    ) { ArtworkOrMonogram(activeCard.artworkUrl, activeCard.name, isCircle = true) }

                                    Text(
                                        text = activeCard.name,
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = FontWeight.Black,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column {
                                            Text("TOP FAN", color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text("${activeCard.topFanPct}%", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("ASCOLTI", color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text("${activeCard.plays}", color = cardAccent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                                        }
                                    }
                                }

                                // Side vertical Spitify collectible spine
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .fillMaxHeight()
                                        .background(Brush.verticalGradient(listOf(cardAccent, WrappedViolet)))
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxHeight(),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        SpitifyEmblem(size = 18.dp, tint = Color.Black)
                                        Text("${activeCard.rank}°", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 13.sp)
                                        Text("${state.wrappedYear}", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationY = 180f }
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                SpitifyEmblem(size = 36.dp, thermalGradient = true)
                                Spacer(Modifier.height(12.dp))
                                Text("SPITIFY WRAPPED ${state.wrappedYear}", color = cardAccent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                                Spacer(Modifier.height(10.dp))
                                Text(activeCard.name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${activeCard.plays} riproduzioni • ~${activeCard.estimatedMinutes} min\nTop ${activeCard.topFanPct}% dei tuoi ascolti",
                                    color = Color.White.copy(alpha = 0.80f),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = {
                            flipped = false
                            onCardSwipeSfx()
                            cardCursor = (cardCursor - 1).coerceAtLeast(0)
                        },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        enabled = cardCursor > 0,
                    ) {
                        Text("Precedente", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                    Text("Tocca per girare", color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall)
                    Surface(
                        onClick = {
                            flipped = false
                            onCardSwipeSfx()
                            cardCursor++
                        },
                        shape = CircleShape,
                        color = Color.White,
                    ) {
                        Text(
                            if (cardCursor < descendingCards.lastIndex) "Prossima" else "Top 5",
                            color = Color.Black,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun cardAccentColor(rank: Int): Color = when (rank) {
    1 -> WrappedYellow
    2 -> WrappedPink
    3 -> WrappedCyan
    4 -> WrappedViolet
    else -> WrappedLime
}

// ── SLIDE 8: Artista #1 + Stage Lights Pulsanti + Oggetti 3D ─────────────────
@Composable
private fun ArtistOneAndStageSlide(
    state: WrappedState,
    phaseProvider: () -> Float,
    beatProvider: () -> Float,
    backdrop: Backdrop,
) {
    val top1 = state.artistCards.firstOrNull()

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "L'artista che hai ascoltato di più",
            color = WrappedLime,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (top1 != null) {
                val minsStr = formatItalianNumber(top1.estimatedMinutes)
                if (top1.estimatedMinutes == 1L) {
                    stringResource(R.string.wrapped_minutes_together_one, minsStr, top1.topFanPct)
                } else {
                    stringResource(R.string.wrapped_minutes_together_other, minsStr, top1.topFanPct)
                }
            } else {
                "Ascolta i tuoi artisti preferiti su Spitify"
            },
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))

        Box(modifier = Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            FloatingIridescentCubeCanvas(
                phaseProvider = phaseProvider,
                colorSeed = 0,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(44.dp)
                    .graphicsLayer { translationY = sin(phaseProvider()) * 11f },
            )
            FloatingIridescentCubeCanvas(
                phaseProvider = { phaseProvider() + 1.4f },
                colorSeed = 1,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .graphicsLayer { translationY = -sin(phaseProvider()) * 11f },
            )
            ChromeHeart3DCanvas(
                phaseProvider = phaseProvider,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(58.dp)
                    .graphicsLayer { translationY = -sin(phaseProvider()) * 8f },
            )

            Surface(
                shape = CircleShape,
                border = iridescentBorder(0.92f),
                color = Color.Black,
                modifier = Modifier
                    .size(196.dp)
                    .graphicsLayer {
                        val breathe = 1f + beatProvider() * 0.045f
                        scaleX = breathe
                        scaleY = breathe
                    },
            ) {
                ArtworkOrMonogram(
                    url = state.topArtistArtworkUrl,
                    fallbackLabel = top1?.name ?: "Spitify",
                    isCircle = true,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = top1?.name ?: "Il tuo Artista #1",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier.wrappedLiquidGlass(RoundedCornerShape(18.dp), backdrop, tintAlpha = 0.44f, borderAlpha = 0.40f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SpitifyEmblem(size = 20.dp, thermalGradient = true)
                Text(
                    text = if (top1 != null) {
                        "Grazie da Spitify: ${top1.plays} ascolti di ${top1.name} quest'anno"
                    } else {
                        "Pronto a creare nuovi ricordi su Spitify"
                    },
                    color = Color.White.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ── SLIDE 9: Macchina del Tempo & Simbolo Ufficiale Spitify {anno} ──────────
@Composable
private fun TimeMachineSpitifySlide(
    state: WrappedState,
    phaseProvider: () -> Float,
    backdrop: Backdrop,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(start = 24.dp, end = 52.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Abbiamo costruito una macchina del tempo",
            color = WrappedLime,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Box(modifier = Modifier.wrappedLiquidGlass(CircleShape, backdrop, tintAlpha = 0.44f, borderAlpha = 0.36f)) {
            Text(
                text = "Era musicale: ${state.listeningEraYear}",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
            )
        }
        Spacer(Modifier.height(28.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.graphicsLayer {
                val pulse = 1f + sin(phaseProvider()) * 0.045f
                scaleX = pulse
                scaleY = pulse
            },
        ) {
            SpitifyEmblem(size = 86.dp, thermalGradient = true)
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "Spitify",
                    color = WrappedCyan,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                )
                Text(
                    text = "${state.wrappedYear}",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 62.sp,
                        lineHeight = 62.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-2).sp,
                        brush = Brush.linearGradient(
                            listOf(WrappedCyan, WrappedPink, WrappedYellow, WrappedOrange),
                        ),
                    ),
                )
            }
        }
    }
}

// ── SLIDE 11: Card Poster Finale Liquid Glass "Il tuo anno in musica" ────────
@Composable
private fun FinalLiquidGlassPosterSlide(
    state: WrappedState,
    backdrop: Backdrop,
) {
    val top1Name = state.artistCards.firstOrNull()?.name ?: "Spitify"
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Il tuo anno in musica",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrappedLiquidGlass(
                    shape = RoundedCornerShape(28.dp),
                    backdrop = backdrop,
                    tintAlpha = 0.52f,
                    borderAlpha = 0.62f,
                ),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hero real Artist #1 portrait (with Track #1 fallback inside WrappedDataEngine!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(186.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)), RoundedCornerShape(18.dp)),
                ) {
                    ArtworkOrMonogram(
                        url = state.topArtistArtworkUrl,
                        fallbackLabel = top1Name,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Transparent, Color(0xCC090B12)),
                                ),
                            ),
                    )
                    Text(
                        text = top1Name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                    )
                }

                // Side-by-side Complete Top 5 Artists & Top 5 Tracks
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Artisti più ascoltati", color = Color.White.copy(alpha = 0.66f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        state.artists.take(5).forEachIndexed { idx, (name, _) ->
                            Text(
                                "${idx + 1} $name",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Brani più ascoltati", color = Color.White.copy(alpha = 0.66f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        state.tracks.take(5).forEachIndexed { idx, track ->
                            Text(
                                "${idx + 1} ${track.title}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Minuti ascoltati", color = Color.White.copy(alpha = 0.66f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            formatItalianNumber(state.minutes),
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Genere più ascoltato", color = Color.White.copy(alpha = 0.66f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            state.topGenre,
                            color = WrappedLime,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Pure Spitify branding ONLY
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpitifyEmblem(size = 20.dp, thermalGradient = true)
                        Text(
                            text = "Spitify",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    Text(
                        text = "WRAPPED ${state.wrappedYear}",
                        color = Color.White.copy(alpha = 0.74f),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Scorri per altro...",
            color = Color.White.copy(alpha = 0.68f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

// ── SLIDE 11: Avvia Wrapped Party (Zero verde Spotify — puro Liquid Glass) ──
@Composable
private fun WrappedPartyFinalSlide(
    year: Int,
    phaseProvider: () -> Float,
    backdrop: Backdrop,
    onOpenJam: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(start = 24.dp, end = 52.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .wrappedLiquidGlass(CircleShape, backdrop, tintAlpha = 0.46f, borderAlpha = 0.48f)
                .graphicsLayer {
                    val pulse = 1f + sin(phaseProvider()) * 0.04f
                    scaleX = pulse
                    scaleY = pulse
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SpitifyEmblem(size = 26.dp, thermalGradient = true)
                Text(
                    text = "Spitify Party",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Black,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "Avvia Wrapped Party",
            color = Color.White,
            fontSize = 30.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Riunisci i tuoi amici e metti a confronto i vostri ascolti del $year.",
            color = Color.White.copy(alpha = 0.84f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onOpenJam,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
            ),
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
        ) {
            Text(
                "Avvia un party",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

// ── Schermata "Rivivi il tuo Wrapped" (riapertura dopo visione) ──────────────
@Composable
private fun WrappedReplayHub(
    state: WrappedState,
    backdrop: Backdrop,
    onBack: () -> Unit,
    onSelectSlide: (Int) -> Unit,
    onReplayAll: () -> Unit,
    onSharePoster: () -> Unit,
) {
    val storyItems = remember(state.wrappedYear) {
        listOf(
            0 to "Intro & Globo",
            1 to "Primo brano",
            2 to "Minuti & Generi",
            3 to "Status musicale",
            4 to "Top 5 Brani",
            5 to "Mazzo Album",
            6 to "Habitat musicale",
            7 to "Bustina Artisti",
            8 to "Artista #1",
            9 to "Era & Tempo",
            10 to "Il tuo poster",
            11 to "Wrapped Party",
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            WrappedCircleIconBtn(onClick = onBack, backdrop = backdrop) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.wrapped_close),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpitifyEmblem(size = 20.dp, thermalGradient = true)
                Text(
                    text = stringResource(R.string.wrapped_replay_title),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                )
            }
            Spacer(Modifier.size(40.dp))
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 660.dp
            val summaryPoster: @Composable (Modifier) -> Unit = { mod ->
                Box(
                    modifier = mod
                        .wrappedLiquidGlass(RoundedCornerShape(26.dp), backdrop, tintAlpha = 0.56f, borderAlpha = 0.58f)
                        .clickable { onSelectSlide(10) },
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.wrapped_replay_summary),
                            color = WrappedCyan,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Black,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (wide) 190.dp else 132.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        ) {
                            ArtworkOrMonogram(
                                url = state.topArtistArtworkUrl,
                                fallbackLabel = state.artistCards.firstOrNull()?.name ?: "Spitify",
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC090B12)))),
                            )
                            Column(
                                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                            ) {
                                Text(
                                    text = state.artistCards.firstOrNull()?.name ?: "Spitify",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${formatItalianNumber(state.minutes)} min • ${state.topGenre}",
                                    color = Color.White.copy(alpha = 0.84f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SpitifyEmblem(size = 16.dp, thermalGradient = true)
                                Text(
                                    "SPITIFY ${state.wrappedYear}",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                            Surface(
                                onClick = onSharePoster,
                                shape = CircleShape,
                                color = Color.White,
                            ) {
                                Text(
                                    stringResource(R.string.wrapped_share),
                                    color = Color.Black,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            val storiesGrid: @Composable (Modifier) -> Unit = { mod ->
                Column(
                    modifier = mod.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_replay_stories),
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    storyItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { (idx, label) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .wrappedLiquidGlass(
                                            shape = RoundedCornerShape(18.dp),
                                            backdrop = backdrop,
                                            tintAlpha = 0.42f,
                                            borderAlpha = 0.32f,
                                        )
                                        .clickable { onSelectSlide(idx) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = "0${idx + 1}".takeLast(2),
                                                color = cardAccentColor((idx % 5) + 1),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Black,
                                            )
                                            Text(
                                                text = label,
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.78f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (wide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    summaryPoster(Modifier.weight(0.45f))
                    storiesGrid(Modifier.weight(0.55f).fillMaxHeight())
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    summaryPoster(Modifier.fillMaxWidth())
                    storiesGrid(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }

        // Bottom white "Riproduci di nuovo" button
        Button(
            onClick = onReplayAll,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
            ),
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(R.string.wrapped_replay_again),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

/**
 * Loads real artist/track artwork with Coil crossfade; falls back to a bespoke vibrant
 * gradient monogram (never an empty box or lone ♪ glyph) when offline or unavailable.
 */
@Composable
private fun ArtworkOrMonogram(
    url: String?,
    fallbackLabel: String,
    isCircle: Boolean = false,
) {
    val context = LocalContext.current
    val shapeModifier = if (isCircle) Modifier.clip(CircleShape) else Modifier
    if (!url.isNullOrBlank()) {
        val request = remember(url) {
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(260)
                .build()
        }
        SubcomposeAsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().then(shapeModifier),
            loading = { MonogramFallbackBox(fallbackLabel, isCircle) },
            error = { MonogramFallbackBox(fallbackLabel, isCircle) },
        )
    } else {
        MonogramFallbackBox(fallbackLabel, isCircle)
    }
}

@Composable
private fun MonogramFallbackBox(label: String, isCircle: Boolean) {
    val colors = remember(label) { monogramGradientFor(label) }
    val initials = remember(label) { artistInitials(label) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isCircle) Modifier.clip(CircleShape) else Modifier)
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = 26.sp,
            letterSpacing = 1.sp,
        )
    }
}

@Composable
internal fun WrappedSeasonClosedScreen(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0914),
                        Color(0xFF140D2B),
                        Color(0xFF0A0914),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(280.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            WrappedViolet.copy(alpha = 0.45f),
                            WrappedCyan.copy(alpha = 0.20f),
                            Color.Transparent,
                        )
                    ),
                    shape = CircleShape
                )
        )

        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.90f)
                .background(
                    color = Color.White.copy(alpha = 0.09f),
                    shape = RoundedCornerShape(28.dp)
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(WrappedCyan.copy(alpha = 0.6f), WrappedPink.copy(alpha = 0.4f))
                    ),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(WrappedViolet.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "🎉", style = MaterialTheme.typography.headlineLarge)
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Wrapped e Wrapped Party",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Wrapped e Wrapped Party sono terminati — ci rivediamo a Dicembre!",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = WrappedViolet),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth(0.8f),
            ) {
                Text("Torna alla Home", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
