package com.gabribu.spitify.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextUtils
import android.text.TextPaint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.gabribu.spitify.data.generate.GenresRepository
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.PlayableTrack
import com.gabribu.spitify.ui.player.LocalMiniPlayerScrollClearance
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.util.FileExportHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Calendar
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WRAPPED_SLIDE_COUNT = 7
private const val WRAPPED_SLIDE_DURATION_MS = 6500

private val WrappedGreen = Color(0xFF1DB954)
private val WrappedPink = Color(0xFFFF2E93)
private val WrappedYellow = Color(0xFFFFD23F)
private val WrappedViolet = Color(0xFF7C3AED)
private val WrappedCyan = Color(0xFF00E5FF)
private val WrappedOrange = Color(0xFFFF5E1A)

internal data class WrappedMood(
    val title: String,
    val subtitle: String,
    val peakSlotLabel: String,
    val paletteArgb: List<Long>,
) {
    val colors: List<Color> get() = paletteArgb.map { Color(it.toInt()) }
}

internal fun computeMusicalMood(
    historyHours: List<Int>,
    topGenre: String?,
    totalPlays: Long,
): WrappedMood {
    if (totalPlays <= 0L && historyHours.isEmpty()) {
        return WrappedMood(
            title = "Pronto a Iniziare",
            subtitle = "Ascolta qualche brano per scoprire il tuo Mood personale",
            peakSlotLabel = "Nessuna fascia oraria ancora",
            paletteArgb = listOf(0xFF1A1C2EL, 0xFF2D2E4AL, 0xFF4F46E5L),
        )
    }

    val nightCount = historyHours.count { it in 22..23 || it in 0..4 }
    val morningCount = historyHours.count { it in 5..11 }
    val afternoonCount = historyHours.count { it in 12..17 }
    val eveningCount = historyHours.count { it in 18..21 }
    val peakSlot = when (maxOf(nightCount, morningCount, afternoonCount, eveningCount)) {
        0 -> "Ascolto bilanciato"
        nightCount -> "Fascia preferita: Notte (22–04)"
        morningCount -> "Fascia preferita: Mattina (05–11)"
        afternoonCount -> "Fascia preferita: Pomeriggio (12–17)"
        else -> "Fascia preferita: Sera (18–21)"
    }
    val genre = topGenre.orEmpty().lowercase()
    return when {
        listOf("rap", "trap", "hip", "drill", "urban").any { genre.contains(it) } -> WrappedMood(
            title = "Vibe Urban/Rap",
            subtitle = "Bassline pesanti, barre dirette e ritmo urbano nel DNA.",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF1E1019L, 0xFF7F1D1DL, 0xFFF97316L),
        )
        listOf("acoustic", "folk", "jazz", "classical", "ambient", "indie").any { genre.contains(it) } -> WrappedMood(
            title = "Focus Acustico",
            subtitle = "Atmosfere calde e curate per concentrazione e relax.",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF0F1F1CL, 0xFF115E59L, 0xFF34D399L),
        )
        nightCount > maxOf(morningCount, afternoonCount, eveningCount) && nightCount > 0 -> WrappedMood(
            title = "Energia Notturna",
            subtitle = "Le cuffie si accendono quando la città dorme.",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF0B1026L, 0xFF312E81L, 0xFF8B5CF6L),
        )
        morningCount > maxOf(afternoonCount, eveningCount) && morningCount > 0 -> WrappedMood(
            title = "Risveglio Ritmico",
            subtitle = "Energia positiva e groove fin dal primo caffè.",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF1F160EL, 0xFFB45309L, 0xFFFBBF24L),
        )
        else -> WrappedMood(
            title = "Onda Melodica",
            subtitle = "Equilibrio tra scoperte fresche e brani che non stancano mai.",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF0F172AL, 0xFF1D4ED8L, 0xFF38BDF8L),
        )
    }
}

internal data class WrappedTrackRow(
    val title: String,
    val artist: String,
    val plays: Long,
    val artworkUrl: String? = null,
    val videoId: String? = null,
    val album: String = "",
)

internal data class WrappedArtistRow(
    val name: String,
    val plays: Long,
    val artworkUrl: String? = null,
)

internal data class WrappedState(
    val loading: Boolean = true,
    val minutes: Long = 0L,
    val totalPlays: Long = 0L,
    val artists: List<Pair<String, Long>> = emptyList(),
    val artistRows: List<WrappedArtistRow> = emptyList(),
    val topArtistArtworkUrl: String? = null,
    val tracks: List<WrappedTrackRow> = emptyList(),
    val topGenre: String = "Non disponibile",
    val mood: WrappedMood = computeMusicalMood(emptyList(), null, 0L),
)

@HiltViewModel
class SpitifyWrappedViewModel @Inject constructor(
    private val localStats: LocalStatsRepository,
    private val genres: GenresRepository,
    private val fileExport: FileExportHelper,
    private val musicPlayer: MusicPlayer,
) : ViewModel() {
    private val _state = MutableStateFlow(WrappedState())
    internal val state = _state.asStateFlow()

    val isPlayingSoundtrack: StateFlow<Boolean> = musicPlayer.state
        .map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), musicPlayer.state.value.isPlaying)

    private var soundtrackStarted = false

    init {
        viewModelScope.launch {
            val local = withContext(Dispatchers.IO) { localStats.load() }
            val genre = runCatching {
                withContext(Dispatchers.IO) { genres.fetchGenreStats("overall").firstOrNull()?.name }
            }.getOrNull()
            val hours = withContext(Dispatchers.Default) {
                val cal = Calendar.getInstance()
                local.history.mapNotNull { row ->
                    val ts = row.listenedAtMillis
                    if (ts <= 0L) null else {
                        cal.timeInMillis = ts
                        cal.get(Calendar.HOUR_OF_DAY)
                    }
                }
            }
            val totalPlays = local.stats.scrobbles
            val topArtistRows = local.topArtists.take(5).map {
                WrappedArtistRow(it.name, it.playCount, it.artworkUrl)
            }
            val topTrackRows = local.topTracks.take(5).map {
                WrappedTrackRow(
                    title = it.name,
                    artist = it.artist,
                    plays = it.playCount.toLong(),
                    artworkUrl = it.artworkUrl,
                    videoId = it.videoId,
                    album = it.album,
                )
            }
            _state.value = WrappedState(
                loading = false,
                minutes = local.knownListeningMs / 60_000L,
                totalPlays = totalPlays,
                artists = topArtistRows.map { it.name to it.plays },
                artistRows = topArtistRows,
                topArtistArtworkUrl = topArtistRows.firstOrNull()?.artworkUrl
                    ?: topTrackRows.firstOrNull()?.artworkUrl,
                tracks = topTrackRows,
                topGenre = genre ?: "Non disponibile",
                mood = computeMusicalMood(hours, genre, totalPlays),
            )
            startTopTrackSoundtrack()
        }
    }

    fun startTopTrackSoundtrack() {
        if (soundtrackStarted) return
        val top = _state.value.tracks.firstOrNull() ?: return
        soundtrackStarted = true
        val current = musicPlayer.state.value.current
        val alreadyPlayingSame = musicPlayer.state.value.isPlaying && current != null &&
            current.title.equals(top.title, ignoreCase = true) &&
            current.artist.equals(top.artist, ignoreCase = true)
        if (!alreadyPlayingSame) {
            musicPlayer.play(
                track = PlayableTrack(
                    title = top.title,
                    artist = top.artist,
                    album = top.album.takeIf { it.isNotBlank() },
                    artworkUrl = top.artworkUrl,
                    videoId = top.videoId,
                ),
                sourceLabel = "Spitify Wrapped",
                startRadio = false,
                playWhenReady = true,
            )
        }
    }

    fun toggleSoundtrack() {
        val current = musicPlayer.state.value
        if (current.current == null) {
            soundtrackStarted = false
            startTopTrackSoundtrack()
        } else {
            musicPlayer.togglePlayPause()
        }
    }

    fun share(context: Context) {
        val snapshot = _state.value
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.Default) { renderWrappedPosterBitmap(snapshot) }
            fileExport.shareImage(context, bitmap, "Spitify_Wrapped_2026")
        }
    }
}

private fun renderWrappedPosterBitmap(snapshot: WrappedState): Bitmap {
    val w = 1080
    val h = 1350
    val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)

    // Bold color-blocked Spotify Wrapped 2026 poster backdrop
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    bgPaint.shader = LinearGradient(
        0f, 0f, w.toFloat(), h.toFloat(),
        intArrayOf(
            0xFF0A0B12.toInt(),
            snapshot.mood.paletteArgb.getOrElse(1) { 0xFF7C3AEDL }.toInt(),
            0xFF0E1117.toInt(),
        ),
        floatArrayOf(0f, 0.52f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

    // Geometric ribbons
    val deco = Paint(Paint.ANTI_ALIAS_FLAG)
    deco.color = 0xFF1DB954.toInt()
    canvas.drawCircle(980f, 160f, 220f, deco)
    deco.color = 0xFFFF2E93.toInt()
    canvas.drawOval(RectF(-160f, 880f, 430f, 1460f), deco)
    deco.color = 0xFFFFD23F.toInt()
    canvas.drawRoundRect(RectF(690f, 1020f, 1140f, 1170f), 80f, 80f, deco)

    // Poster card
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE610131C.toInt() }
    val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0x44FFFFFF
    }
    val cardRect = RectF(64f, 64f, w - 64f, h - 64f)
    canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)
    canvas.drawRoundRect(cardRect, 48f, 48f, cardStroke)

    val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }

    text.color = 0xFF1DB954.toInt()
    text.textSize = 36f
    canvas.drawText("SPITIFY WRAPPED  •  2026", 116f, 152f, text)

    text.color = android.graphics.Color.WHITE
    text.textSize = 72f
    canvas.drawText(snapshot.mood.title, 116f, 250f, text)

    val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        textSize = 30f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    canvas.drawText("${snapshot.minutes} minuti ascoltati  •  ${snapshot.totalPlays} ascolti  •  ${snapshot.topGenre}", 116f, 304f, sub)

    // Two-column Top Artists & Top Songs poster layout
    text.textSize = 28f
    text.color = 0xFFFFD23F.toInt()
    canvas.drawText("TOP ARTISTI", 116f, 404f, text)
    canvas.drawText("TOP BRANI", 564f, 404f, text)

    val rowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 32f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF2E93.toInt()
        textSize = 34f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }
    val colWidth = 370f

    var y = 472f
    snapshot.artists.take(5).forEachIndexed { idx, (name, _) ->
        canvas.drawText("${idx + 1}", 116f, y, numPaint)
        val clipped = TextUtils.ellipsize(name, rowPaint, colWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(clipped, 158f, y, rowPaint)
        y += 84f
    }

    y = 472f
    snapshot.tracks.take(5).forEachIndexed { idx, track ->
        canvas.drawText("${idx + 1}", 564f, y, numPaint)
        val clipped = TextUtils.ellipsize(track.title, rowPaint, colWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(clipped, 606f, y, rowPaint)
        sub.textSize = 22f
        val artistClip = TextUtils.ellipsize(track.artist, sub, colWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(artistClip, 606f, y + 30f, sub)
        y += 84f
    }

    // Bottom highlight ribbon
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            116f, 980f, 964f, 1110f,
            intArrayOf(0xFF1DB954.toInt(), 0xFFFF2E93.toInt()),
            null, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRoundRect(RectF(116f, 980f, 964f, 1126f), 32f, 32f, pillPaint)
    val pillLabel = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAA000000.toInt()
        textSize = 24f
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    canvas.drawText("MINUTI TOTALI", 156f, 1030f, pillLabel)
    text.color = android.graphics.Color.WHITE
    text.textSize = 58f
    canvas.drawText("${snapshot.minutes} min", 156f, 1094f, text)
    canvas.drawText("2026", 760f, 1078f, text)

    sub.textSize = 26f
    sub.color = 0x99FFFFFF.toInt()
    canvas.drawText("Generato con Spitify  •  Mood for you", 116f, 1218f, sub)
    return image
}

@Composable
fun SpitifyWrappedScreen(
    onBack: () -> Unit,
    onOpenJam: () -> Unit,
    viewModel: SpitifyWrappedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlayingSoundtrack.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var currentIndex by remember { mutableIntStateOf(0) }
    var isHolding by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val latestIndex by rememberUpdatedState(currentIndex)
    val latestHolding by rememberUpdatedState(isHolding)

    val slideBackground: List<Color> = when (currentIndex) {
        0 -> listOf(Color(0xFF0A0B10), Color(0xFF1F1147), WrappedPink.copy(alpha = 0.85f))
        1 -> listOf(Color(0xFF061B12), Color(0xFF0D4D32), WrappedGreen.copy(alpha = 0.88f))
        2 -> listOf(Color(0xFF21071C), Color(0xFF6B1152), WrappedOrange.copy(alpha = 0.85f))
        3 -> listOf(Color(0xFF071324), Color(0xFF172D69), WrappedCyan.copy(alpha = 0.72f))
        4 -> listOf(Color(0xFF1C1304), Color(0xFF704200), WrappedYellow.copy(alpha = 0.80f))
        5 -> state.mood.colors
        else -> listOf(Color(0xFF090A10), WrappedViolet.copy(alpha = 0.85f), WrappedPink.copy(alpha = 0.78f))
    }

    // Resets and runs the progress bar; pauses instantly while user holds the screen.
    LaunchedEffect(currentIndex, state.loading) {
        if (state.loading) return@LaunchedEffect
        progress.snapTo(0f)
    }
    LaunchedEffect(currentIndex, isHolding, state.loading) {
        if (state.loading || isHolding) return@LaunchedEffect
        val remaining = (1f - progress.value).coerceIn(0f, 1f)
        if (remaining <= 0.001f) {
            if (currentIndex < WRAPPED_SLIDE_COUNT - 1) currentIndex++
            return@LaunchedEffect
        }
        val durationMs = (WRAPPED_SLIDE_DURATION_MS * remaining).toInt().coerceAtLeast(120)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMs, easing = LinearEasing),
        )
        if (!latestHolding && latestIndex < WRAPPED_SLIDE_COUNT - 1) {
            currentIndex = latestIndex + 1
        }
    }

    val motion = rememberInfiniteTransition(label = "wrappedBgMotion")
    val orbitPhase by motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitPhase",
    )
    val pulsePhase by motion.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulsePhase",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(slideBackground)),
    ) {
        // Animated Spotify Wrapped geometric canvas
        SpotifyWrappedBackdropCanvas(
            slideIndex = currentIndex,
            orbitDeg = orbitPhase,
            pulse = pulsePhase,
            accentColors = slideBackground,
            modifier = Modifier.fillMaxSize(),
        )

        // Story tap/hold gesture layer positioned behind interactive buttons/controls
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(WRAPPED_SLIDE_COUNT) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downTime = System.currentTimeMillis()
                        var becameHold = false
                        val pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            val elapsed = System.currentTimeMillis() - downTime
                            if (!becameHold && elapsed >= 160L) {
                                becameHold = true
                                isHolding = true
                            }
                            if (!change.pressed) {
                                val wasShortTap = !becameHold && elapsed < 260L
                                isHolding = false
                                if (wasShortTap) {
                                    val xFraction = down.position.x / size.width.coerceAtLeast(1)
                                    if (xFraction < 0.32f) {
                                        if (latestIndex > 0) currentIndex = latestIndex - 1
                                    } else {
                                        if (latestIndex < WRAPPED_SLIDE_COUNT - 1) currentIndex = latestIndex + 1
                                    }
                                }
                                break
                            }
                        }
                        isHolding = false
                    }
                },
        )

        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(color = WrappedGreen)
                    Text("Preparazione del tuo Wrapped 2026…", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                // Top segmented progress bars + header controls
                Column(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        for (i in 0 until WRAPPED_SLIDE_COUNT) {
                            val barFill = when {
                                i < currentIndex -> 1f
                                i == currentIndex -> progress.value
                                else -> 0f
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.28f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(barFill)
                                        .height(3.5.dp)
                                        .background(Color.White),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.28f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = WrappedYellow, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "WRAPPED 2026",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.2.sp,
                                )
                                if (isHolding) {
                                    Icon(Icons.Rounded.Pause, contentDescription = "In pausa", tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (state.tracks.isNotEmpty()) {
                            IconButton(onClick = { viewModel.toggleSoundtrack() }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                    contentDescription = if (isPlaying) "Metti in pausa colonna sonora" else "Riproduci Brano #1",
                                    tint = Color.White,
                                )
                            }
                        }
                        IconButton(onClick = onBack) {
                            Icon(Icons.Rounded.Close, contentDescription = "Chiudi", tint = Color.White)
                        }
                    }
                }

                // Story Content (7 sequential slides)
                AnimatedContent(
                    targetState = currentIndex,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        (fadeIn(tween(280)) + scaleIn(tween(340), initialScale = 0.92f) +
                            slideInHorizontally(tween(340)) { if (forward) it / 6 else -it / 6 }) togetherWith
                            (fadeOut(tween(180)) + scaleOut(tween(220), targetScale = 1.05f) +
                                slideOutHorizontally(tween(220)) { if (forward) -it / 10 else it / 10 })
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 66.dp, bottom = 36.dp + LocalMiniPlayerScrollClearance.current),
                    label = "wrappedSlide2026",
                ) { slide ->
                    when (slide) {
                        0 -> IntroWrappedSlide(state)
                        1 -> TotalMinutesSlide(state)
                        2 -> TopSongSlide(state, isPlaying)
                        3 -> TopTracksGlassSlide(state)
                        4 -> TopArtistsSlide(state)
                        5 -> MoodForYouGlassSlide(state)
                        else -> FinalPosterSlide(
                            state = state,
                            onShare = { viewModel.share(context) },
                            onOpenJam = onOpenJam,
                        )
                    }
                }

                // Subtle hint at bottom
                Text(
                    text = if (isHolding) "In pausa — rilascia per continuare"
                    else if (currentIndex < WRAPPED_SLIDE_COUNT - 1) "Tocca a destra o sinistra • Tieni premuto per mettere in pausa"
                    else "Condividi il poster o ascolta insieme in un Party",
                    color = Color.White.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp + LocalMiniPlayerScrollClearance.current),
                )
            }
        }
    }
}

@Composable
private fun SpotifyWrappedBackdropCanvas(
    slideIndex: Int,
    orbitDeg: Float,
    pulse: Float,
    accentColors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val primary = accentColors.lastOrNull() ?: WrappedGreen
    val secondary = when (slideIndex) {
        0 -> WrappedGreen
        1 -> WrappedYellow
        2 -> WrappedPink
        3 -> WrappedViolet
        4 -> WrappedOrange
        5 -> WrappedCyan
        else -> WrappedYellow
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Big organic Spotify-style circle/orb
        drawCircle(
            brush = Brush.radialGradient(
                listOf(primary.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(w * 0.85f, h * 0.22f),
                radius = w * 0.62f * pulse,
            ),
            radius = w * 0.62f * pulse,
            center = Offset(w * 0.85f, h * 0.22f),
        )

        // Rotating kinetic ribbon stripes
        rotate(degrees = orbitDeg * 0.35f + slideIndex * 28f, pivot = Offset(w * 0.15f, h * 0.78f)) {
            drawRoundRect(
                color = secondary.copy(alpha = 0.20f),
                topLeft = Offset(-w * 0.35f, h * 0.62f),
                size = Size(w * 1.15f, 92.dp.toPx()),
                cornerRadius = CornerRadius(60.dp.toPx(), 60.dp.toPx()),
            )
        }

        // Rhythmic wave ribbon
        val wave = Path().apply {
            val phase = Math.toRadians(orbitDeg.toDouble()).toFloat()
            val yBase = h * (0.28f + (slideIndex % 3) * 0.16f)
            moveTo(-40f, yBase)
            val steps = 8
            for (i in 0..steps) {
                val x = (w + 80f) * (i / steps.toFloat()) - 40f
                val y = yBase + sin(phase + i * 0.9f) * 38.dp.toPx()
                lineTo(x, y)
            }
        }
        drawPath(
            path = wave,
            color = Color.White.copy(alpha = 0.10f),
            style = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round),
        )

        // Starburst lines in opposite corner
        val cx = w * 0.16f
        val cy = h * 0.19f
        val rays = 10
        for (i in 0 until rays) {
            val angle = Math.toRadians((orbitDeg * 0.5f + i * (360f / rays)).toDouble())
            val inner = 16.dp.toPx()
            val outer = 68.dp.toPx() * pulse
            drawLine(
                color = Color.White.copy(alpha = 0.13f),
                start = Offset(cx + (cos(angle) * inner).toFloat(), cy + (sin(angle) * inner).toFloat()),
                end = Offset(cx + (cos(angle) * outer).toFloat(), cy + (sin(angle) * outer).toFloat()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun WrappedLiquidGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val glassEnabled = LocalLiquidGlass.current
    val shape = RoundedCornerShape(28.dp)
    Surface(
        shape = shape,
        color = Color(0xFF0E121A).copy(alpha = if (glassEnabled) 0.44f else 0.62f),
        contentColor = Color.White,
        border = BorderStroke(
            1.dp,
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.36f),
                    Color.White.copy(alpha = 0.08f),
                ),
            ),
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassChrome(shape, glassEnabled, LiquidGlassPreset.Card),
    ) {
        Box(Modifier.padding(20.dp)) {
            content()
        }
    }
}

// Slide 0 — Explosive Intro
@Composable
private fun IntroWrappedSlide(state: WrappedState) {
    val scale = remember { Animatable(0.75f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 260f))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Surface(shape = RoundedCornerShape(50), color = WrappedGreen) {
            Text(
                "EDIZIONE UFFICIALE",
                color = Color(0xFF08140C),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.6.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "IL TUO",
            color = Color.White,
            fontSize = 54.sp,
            lineHeight = 56.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1.5).sp,
        )
        Text(
            "2026",
            color = WrappedYellow,
            fontSize = 92.sp,
            lineHeight = 92.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-3).sp,
        )
        Text(
            "WRAPPED",
            color = WrappedPink,
            fontSize = 60.sp,
            lineHeight = 62.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1.5).sp,
        )
        Spacer(Modifier.height(22.dp))
        Text(
            text = if (state.totalPlays > 0) {
                "Tutte le canzoni, i minuti e il mood che hanno segnato il tuo anno su Spitify."
            } else {
                "Inizia ad ascoltare i tuoi brani preferiti per sbloccare le tue statistiche reali."
            },
            color = Color.White.copy(alpha = 0.88f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

// Slide 1 — Totale Minuti Ascoltati with roll-up counter
@Composable
private fun TotalMinutesSlide(state: WrappedState) {
    val counter = remember(state.minutes) { Animatable(0f) }
    LaunchedEffect(state.minutes) {
        counter.animateTo(state.minutes.toFloat(), tween(1200, easing = FastOutSlowInEasing))
    }
    val hours = state.minutes / 60L
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "TEMPO DI ASCOLTO",
            color = WrappedYellow,
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 2.2.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Quest'anno hai ascoltato",
            color = Color.White.copy(alpha = 0.90f),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            counter.value.roundToLong().toString(),
            color = Color.White,
            fontSize = 96.sp,
            lineHeight = 98.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-3).sp,
        )
        Text(
            "MINUTI",
            color = WrappedGreen,
            fontSize = 34.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 4.sp,
        )
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f)) {
                Text(
                    "$hours ore totali",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f)) {
                Text(
                    "${state.totalPlays} ascolti",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
    }
}

// Slide 2 — Il tuo Brano #1 con contatore ascolti
@Composable
private fun TopSongSlide(state: WrappedState, isPlaying: Boolean) {
    val top = state.tracks.firstOrNull()
    val playsAnim = remember(top?.plays) { Animatable(0f) }
    LaunchedEffect(top?.plays) {
        playsAnim.animateTo((top?.plays ?: 0L).toFloat(), tween(1100, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(shape = RoundedCornerShape(50), color = WrappedYellow) {
            Text(
                "IL TUO BRANO #1",
                color = Color(0xFF1A1200),
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 1.8.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.Black.copy(alpha = 0.30f),
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.35f)),
            modifier = Modifier.size(220.dp),
        ) {
            if (!top?.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = top?.artworkUrl,
                    contentDescription = top?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(72.dp))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            top?.title ?: "Nessun brano ancora",
            color = Color.White,
            fontSize = 30.sp,
            lineHeight = 35.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            top?.artist ?: "Ascolta qualcosa per creare il tuo Wrapped",
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (top != null) {
            Spacer(Modifier.height(20.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isPlaying) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WrappedGreen, modifier = Modifier.size(20.dp))
                }
                Text(
                    "${playsAnim.value.roundToLong()} ascolti",
                    color = WrappedYellow,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

// Slide 3 — Top 5 Brani (Liquid Glass Card)
@Composable
private fun TopTracksGlassSlide(state: WrappedState) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "LA TUA COLONNA SONORA",
            color = WrappedCyan,
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Top 5 Brani",
            color = Color.White,
            fontSize = 40.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.height(18.dp))
        WrappedLiquidGlassCard {
            if (state.tracks.isEmpty()) {
                Text(
                    "Nessun dato locale disponibile al momento. Ascolta qualche brano per riempire la tua Top 5.",
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    state.tracks.forEachIndexed { idx, track ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                "${idx + 1}",
                                color = if (idx == 0) WrappedYellow else Color.White.copy(alpha = 0.85f),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.width(24.dp),
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.size(44.dp),
                            ) {
                                if (!track.artworkUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = track.artworkUrl,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${track.artist} • ${track.plays} ascolti",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Slide 4 — Artista #1 e Top 5 Artisti
@Composable
private fun TopArtistsSlide(state: WrappedState) {
    val topArtist = state.artistRows.firstOrNull()
    val others = state.artistRows.drop(1)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "I TUOI PREFERITI",
            color = WrappedYellow,
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Top 5 Artisti",
            color = Color.White,
            fontSize = 40.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.height(16.dp))

        if (topArtist != null) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color.Black.copy(alpha = 0.34f),
                border = BorderStroke(1.2.dp, WrappedYellow.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = WrappedOrange,
                        modifier = Modifier.size(68.dp),
                    ) {
                        val art = topArtist.artworkUrl ?: state.topArtistArtworkUrl
                        if (!art.isNullOrBlank()) {
                            AsyncImage(
                                model = art,
                                contentDescription = topArtist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    topArtist.name.take(1).uppercase(),
                                    color = Color.White,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Black,
                                )
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "#1 ARTISTA DELL'ANNO",
                            color = WrappedYellow,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp,
                        )
                        Text(
                            topArtist.name,
                            color = Color.White,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${topArtist.plays} ascolti registrati",
                            color = Color.White.copy(alpha = 0.80f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                others.forEachIndexed { idx, artist ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                "${idx + 2}",
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                            )
                            Text(
                                artist.name,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${artist.plays}",
                                color = WrappedYellow,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }
            }
        } else {
            WrappedLiquidGlassCard {
                Text(
                    "Ascolta qualche artista per vedere la tua classifica dell'anno.",
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

// Slide 5 — Mood for you / Personalità d'Ascolto (Liquid Glass Card)
@Composable
private fun MoodForYouGlassSlide(state: WrappedState) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "PERSONALITÀ D'ASCOLTO",
            color = Color.White.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 2.2.sp,
            fontWeight = FontWeight.Black,
        )
        Spacer(Modifier.height(18.dp))
        WrappedLiquidGlassCard {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.20f),
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = WrappedYellow,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                Text(
                    "MOOD FOR YOU",
                    color = WrappedCyan,
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    state.mood.title,
                    color = Color.White,
                    fontSize = 36.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
                Text(
                    state.mood.subtitle,
                    color = Color.White.copy(alpha = 0.88f),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f)) {
                        Text(
                            state.mood.peakSlotLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(50), color = WrappedPink.copy(alpha = 0.85f)) {
                    Text(
                        "Genere top: ${state.topGenre}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

// Slide 6 — Official Spotify Wrapped-style Poster Summary
@Composable
private fun FinalPosterSlide(
    state: WrappedState,
    onShare: () -> Unit,
    onOpenJam: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Poster card
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF0E1118),
            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF151926),
                                Color(0xFF101218),
                            ),
                        ),
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "SPITIFY WRAPPED",
                        color = WrappedGreen,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.6.sp,
                    )
                    Surface(shape = RoundedCornerShape(50), color = WrappedPink) {
                        Text(
                            "2026",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }

                Text(
                    state.mood.title,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("TOP ARTISTI", color = WrappedYellow, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                        if (state.artists.isEmpty()) {
                            Text("—", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            state.artists.take(5).forEachIndexed { idx, (name, _) ->
                                Text(
                                    "${idx + 1}. $name",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("TOP BRANI", color = WrappedCyan, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                        if (state.tracks.isEmpty()) {
                            Text("—", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                        } else {
                            state.tracks.take(5).forEachIndexed { idx, track ->
                                Text(
                                    "${idx + 1}. ${track.title}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(listOf(WrappedGreen, WrappedPink)),
                            RoundedCornerShape(16.dp),
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("MINUTI ASCOLTATI", color = Color.Black.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                            Text("${state.minutes} min", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("GENERE TOP", color = Color.Black.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                            Text(
                                state.topGenre,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = onShare,
            colors = ButtonDefaults.buttonColors(
                containerColor = WrappedGreen,
                contentColor = Color(0xFF071A0E),
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Condividi Immagine", fontWeight = FontWeight.Black)
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onOpenJam,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Crea Party d'Ascolto", fontWeight = FontWeight.Bold)
        }
    }
}
