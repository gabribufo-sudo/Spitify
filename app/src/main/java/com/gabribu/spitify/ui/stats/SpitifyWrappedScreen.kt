package com.gabribu.spitify.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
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
import com.gabribu.spitify.data.generate.GenresRepository
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.util.FileExportHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Calendar
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

internal data class WrappedTrackRow(val title: String, val artist: String, val plays: Long)

internal data class WrappedState(
    val loading: Boolean = true,
    val minutes: Long = 0L,
    val totalPlays: Long = 0L,
    val artists: List<Pair<String, Long>> = emptyList(),
    val tracks: List<WrappedTrackRow> = emptyList(),
    val topGenre: String = "Non disponibile",
    val mood: WrappedMood = computeMusicalMood(emptyList(), null, 0L),
)

@HiltViewModel
class SpitifyWrappedViewModel @Inject constructor(
    private val localStats: LocalStatsRepository,
    private val genres: GenresRepository,
    private val fileExport: FileExportHelper,
) : ViewModel() {
    private val _state = MutableStateFlow(WrappedState())
    internal val state = _state.asStateFlow()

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
            _state.value = WrappedState(
                loading = false,
                minutes = local.knownListeningMs / 60_000L,
                totalPlays = totalPlays,
                artists = local.topArtists.take(5).map { it.name to it.playCount },
                tracks = local.topTracks.take(5).map { WrappedTrackRow(it.name, it.artist, it.playCount.toLong()) },
                topGenre = genre ?: "Non disponibile",
                mood = computeMusicalMood(hours, genre, totalPlays),
            )
        }
    }

    fun share(context: Context) {
        val snapshot = _state.value
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                val image = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(image)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                val gradColors = snapshot.mood.colors.map { it.toArgb() }.toIntArray()
                bgPaint.shader = LinearGradient(
                    0f, 0f, 1080f, 1350f,
                    gradColors, null, Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, 1080f, 1350f, bgPaint)

                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.color = android.graphics.Color.argb(210, 255, 255, 255)
                paint.textSize = 40f
                paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                canvas.drawText("SPITIFY WRAPPED · MOOD FOR YOU", 72f, 118f, paint)

                paint.color = android.graphics.Color.WHITE
                paint.textSize = 72f
                canvas.drawText(snapshot.mood.title, 72f, 208f, paint)

                paint.textSize = 96f
                canvas.drawText("${snapshot.minutes}", 72f, 345f, paint)
                paint.textSize = 30f
                paint.color = android.graphics.Color.argb(220, 255, 255, 255)
                canvas.drawText("MINUTI ASCOLTATI · ${snapshot.totalPlays} ASCOLTI", 76f, 392f, paint)

                var y = 490f
                paint.color = android.graphics.Color.WHITE
                paint.textSize = 36f
                canvas.drawText("TOP 5 ARTISTI", 72f, y, paint)
                y += 52f
                snapshot.artists.forEachIndexed { i, item ->
                    paint.textSize = 30f
                    canvas.drawText("${i + 1}. ${item.first} (${item.second})", 84f, y, paint)
                    y += 46f
                }

                y += 30f
                paint.textSize = 36f
                canvas.drawText("TOP 5 BRANI", 72f, y, paint)
                y += 52f
                snapshot.tracks.forEachIndexed { i, item ->
                    paint.textSize = 29f
                    canvas.drawText("${i + 1}. ${item.title}", 84f, y, paint)
                    paint.textSize = 22f
                    paint.color = android.graphics.Color.argb(200, 255, 255, 255)
                    canvas.drawText(item.artist, 108f, y + 28f, paint)
                    paint.color = android.graphics.Color.WHITE
                    y += 66f
                }

                paint.textSize = 28f
                paint.color = android.graphics.Color.argb(220, 255, 255, 255)
                canvas.drawText("GENERE TOP · ${snapshot.topGenre}", 72f, 1265f, paint)
                image
            }
            fileExport.shareImage(context, bitmap, "Spitify_Wrapped")
        }
    }
}

private const val STORY_SLIDE_COUNT = 5
private const val STORY_DURATION_MS = 6_500

@Composable
fun SpitifyWrappedScreen(
    onBack: () -> Unit,
    onOpenJam: () -> Unit = {},
    viewModel: SpitifyWrappedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var slideIndex by remember { mutableIntStateOf(0) }
    var lastSlideIndex by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    val slideProgress = remember { Animatable(0f) }

    LaunchedEffect(slideIndex, state.loading, isPaused) {
        if (slideIndex != lastSlideIndex) {
            slideProgress.snapTo(0f)
            lastSlideIndex = slideIndex
        }
        if (state.loading || isPaused) return@LaunchedEffect
        val remainingFraction = (1f - slideProgress.value).coerceIn(0f, 1f)
        val remainingMs = (STORY_DURATION_MS * remainingFraction).toInt().coerceAtLeast(1)
        slideProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = remainingMs, easing = LinearEasing),
        )
        if (slideIndex < STORY_SLIDE_COUNT - 1) {
            slideIndex++
        }
    }

    fun goPrev() {
        slideIndex = (slideIndex - 1).coerceAtLeast(0)
    }

    fun goNext() {
        slideIndex = (slideIndex + 1).coerceAtMost(STORY_SLIDE_COUNT - 1)
    }

    val slideBrush = remember(slideIndex, state.mood) {
        val base = state.mood.colors
        val colors = when (slideIndex) {
            0 -> base
            1 -> listOf(Color(0xFF101322), Color(0xFF1E293B), Color(0xFF10B981))
            2 -> listOf(Color(0xFF181123), Color(0xFF581C87), Color(0xFFEC4899))
            3 -> listOf(Color(0xFF0C1821), Color(0xFF1E3A8A), Color(0xFF06B6D4))
            else -> base
        }
        Brush.verticalGradient(colors)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(slideBrush)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTimeMs = android.os.SystemClock.elapsedRealtime()
                    val startPos = down.position
                    var moved = false
                    isPaused = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if ((change.position - startPos).getDistance() > viewConfiguration.touchSlop) {
                                moved = true
                            }
                            if (!change.pressed) {
                                val elapsedMs = android.os.SystemClock.elapsedRealtime() - downTimeMs
                                if (!moved && elapsedMs < 220L) {
                                    if (change.position.x < size.width * 0.35f) goPrev() else goNext()
                                }
                                break
                            }
                        }
                    } finally {
                        isPaused = false
                    }
                }
            }
            .safeDrawingPadding(),
    ) {
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = Color.White)
                    Text("Analizzo i tuoi ascolti reali…", color = Color.White)
                }
            }
        } else {
            // Top segmented story progress bars + header actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(STORY_SLIDE_COUNT) { idx ->
                        val frac = when {
                            idx < slideIndex -> 1f
                            idx > slideIndex -> 0f
                            else -> slideProgress.value
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.28f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(frac)
                                    .height(3.dp)
                                    .background(Color.White),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Spitify Wrapped",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.share(context) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Condividi Card", tint = Color.White)
                    }
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.Close, contentDescription = "Chiudi", tint = Color.White)
                    }
                }
            }

            // Story slide body
            AnimatedContent(
                targetState = slideIndex,
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
                label = "wrappedSlide",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 96.dp),
            ) { idx ->
                when (idx) {
                    0 -> MoodForYouSlide(state)
                    1 -> TopMinuteAndSongSlide(state)
                    2 -> TopTracksSlide(state)
                    3 -> TopArtistsSlide(state)
                    else -> FinalSummarySlide(
                        state = state,
                        onShare = { viewModel.share(context) },
                        onOpenJam = onOpenJam,
                    )
                }
            }

            // Hint footer
            Text(
                text = if (isPaused) "In pausa" else "Tocca sinistra/destra • Tieni premuto per mettere in pausa",
                color = Color.White.copy(alpha = 0.60f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp, start = 20.dp, end = 20.dp),
            )
        }
    }
}

@Composable
private fun MoodForYouSlide(state: WrappedState) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.16f), modifier = Modifier.size(72.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "MOOD FOR YOU",
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            state.mood.title,
            color = Color.White,
            fontSize = 38.sp,
            lineHeight = 44.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            state.mood.subtitle,
            color = Color.White.copy(alpha = 0.88f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f)) {
            Text(
                state.mood.peakSlotLabel,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun TopMinuteAndSongSlide(state: WrappedState) {
    val topTrack = state.tracks.firstOrNull()
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "MINUTI ASCOLTATI",
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            state.minutes.toString(),
            color = Color.White,
            fontSize = 72.sp,
            fontWeight = FontWeight.Black,
        )
        Text(
            "${state.totalPlays} ascolti registrati localmente",
            color = Color.White.copy(alpha = 0.80f),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(36.dp))
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                Text(
                    "BRANO #1",
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    topTrack?.title ?: "Nessun brano registrato",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (topTrack != null) {
                    Text(
                        "${topTrack.artist} • ${topTrack.plays} ascolti",
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopTracksSlide(state: WrappedState) {
    RankedStoryList(
        eyebrow = "LA TUA COLONNA SONORA",
        title = "Top 5 Brani",
        rows = state.tracks.map { it.title to "${it.artist} • ${it.plays} ascolti" },
    )
}

@Composable
private fun TopArtistsSlide(state: WrappedState) {
    RankedStoryList(
        eyebrow = "I TUOI PREFERITI",
        title = "Top 5 Artisti",
        rows = state.artists.map { it.first to "${it.second} ascolti" },
    )
}

@Composable
private fun RankedStoryList(
    eyebrow: String,
    title: String,
    rows: List<Pair<String, String>>,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            eyebrow,
            color = Color.White.copy(alpha = 0.72f),
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.8.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(title, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(20.dp))
        if (rows.isEmpty()) {
            Text(
                "Nessun dato locale disponibile al momento. Ascolta qualche brano per riempire il tuo Wrapped.",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyLarge,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { idx, (primary, secondary) ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                "${idx + 1}",
                                color = Color.White,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Black,
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    primary,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    secondary,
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

@Composable
private fun FinalSummarySlide(
    state: WrappedState,
    onShare: () -> Unit,
    onOpenJam: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "CONDIVIDI & ASCOLTA INSIEME",
            color = Color.White.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelLarge,
            letterSpacing = 1.8.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            state.mood.title,
            color = Color.White,
            fontSize = 36.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "${state.minutes} min • Genere top: ${state.topGenre}",
            color = Color.White.copy(alpha = 0.86f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(34.dp))
        Button(
            onClick = onOpenJam,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color(0xFF111318),
            ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Crea Party d'Ascolto", fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onShare,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Condividi Card", fontWeight = FontWeight.Bold)
        }
    }
}
