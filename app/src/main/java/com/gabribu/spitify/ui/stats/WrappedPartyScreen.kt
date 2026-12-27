package com.gabribu.spitify.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.gabribu.spitify.R
import com.gabribu.spitify.util.FileExportHelper
import com.gabribu.spitify.data.friends.FriendsRepository
import com.gabribu.spitify.ui.friends.FriendAvatar
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val RibbonPurple = Color(0xFF3B1D8E)
private val RibbonMidnight = Color(0xFF1E1B4B)

data class WrappedPartyParticipant(
    val id: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String?,
    val totalMinutes: Long,
    val topTracks: List<String>,
    val topArtists: List<String>,
    val isSelf: Boolean = false,
)

data class WrappedPartyUiState(
    val loading: Boolean = true,
    val year: Int = currentWrappedYear(),
    val participants: List<WrappedPartyParticipant> = emptyList(),
    val commonTracks: List<String> = emptyList(),
    val commonArtists: List<String> = emptyList(),
    val affinityPercent: Int = 0,
)

@HiltViewModel
class WrappedPartyViewModel @Inject constructor(
    private val friendsRepository: FriendsRepository,
    private val fileExport: FileExportHelper,
) : ViewModel() {
    private val _state = MutableStateFlow(WrappedPartyUiState())
    val state: StateFlow<WrappedPartyUiState> = _state.asStateFlow()

    fun load(selectedFriendIds: List<String>) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            val snapshot = withContext(Dispatchers.IO) {
                val self = friendsRepository.loadSelfSnapshot()
                val allFriends = friendsRepository.getAllFriends()
                val chosenFriends = if (selectedFriendIds.isNotEmpty()) {
                    val set = selectedFriendIds.toSet()
                    allFriends.filter { it.id in set }.ifEmpty { allFriends }
                } else {
                    allFriends
                }
                val participants = buildList {
                    add(
                        WrappedPartyParticipant(
                            id = "self",
                            displayName = self.displayName.ifBlank { "Tu" },
                            username = self.username,
                            avatarUrl = self.avatarUrl,
                            totalMinutes = self.totalMinutes,
                            topTracks = self.topTracks,
                            topArtists = self.topArtists,
                            isSelf = true,
                        ),
                    )
                    chosenFriends.forEach { f ->
                        add(
                            WrappedPartyParticipant(
                                id = f.id,
                                displayName = f.displayName,
                                username = f.username,
                                avatarUrl = f.avatarUrl,
                                totalMinutes = f.totalMinutes,
                                topTracks = f.topTracks,
                                topArtists = f.topArtists,
                            ),
                        )
                    }
                }.sortedByDescending { it.totalMinutes }

                val others = participants.filterNot { it.isSelf }
                val selfArtists = self.topArtists.associateBy { it.lowercase(Locale.ROOT) }
                val selfTracks = self.topTracks.associateBy { it.lowercase(Locale.ROOT) }

                val commonArtists = if (others.isEmpty()) {
                    emptyList()
                } else {
                    val counts = LinkedHashMap<String, Pair<String, Int>>()
                    others.forEach { other ->
                        other.topArtists.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }
                            .forEach { artist ->
                                val k = artist.lowercase(Locale.ROOT)
                                if (k in selfArtists) {
                                    val prev = counts[k]
                                    counts[k] = (selfArtists[k] ?: artist) to ((prev?.second ?: 0) + 1)
                                }
                            }
                    }
                    counts.values.sortedByDescending { it.second }.map { it.first }
                }

                val commonTracks = if (others.isEmpty()) {
                    emptyList()
                } else {
                    val counts = LinkedHashMap<String, Pair<String, Int>>()
                    others.forEach { other ->
                        other.topTracks.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }
                            .forEach { track ->
                                val k = track.lowercase(Locale.ROOT)
                                if (k in selfTracks) {
                                    val prev = counts[k]
                                    counts[k] = (selfTracks[k] ?: track) to ((prev?.second ?: 0) + 1)
                                }
                            }
                    }
                    counts.values.sortedByDescending { it.second }.map { it.first }
                }

                val affinityPct = computePartyAffinity(self, others, commonArtists.size, commonTracks.size)

                WrappedPartyUiState(
                    loading = false,
                    year = currentWrappedYear(),
                    participants = participants,
                    commonTracks = commonTracks,
                    commonArtists = commonArtists,
                    affinityPercent = affinityPct,
                )
            }
            _state.value = snapshot
        }
    }

    fun sharePoster(context: Context) {
        val snap = _state.value
        if (snap.loading || snap.participants.isEmpty()) return
        viewModelScope.launch {
            val avatars = withContext(Dispatchers.IO) {
                snap.participants.take(3).associate { p ->
                    p.id to loadAvatarBitmap(context, p.avatarUrl)
                }
            }
            val bitmap = withContext(Dispatchers.Default) {
                renderWrappedPartyPosterBitmap(snap, avatars)
            }
            fileExport.shareImage(context, bitmap, "Spitify_Wrapped_Party_${snap.year}")
        }
    }
}

private fun computePartyAffinity(
    self: com.gabribu.spitify.data.friends.SelfWrappedSnapshot,
    others: List<WrappedPartyParticipant>,
    commonArtistCount: Int,
    commonTrackCount: Int,
): Int {
    if (others.isEmpty()) return 0
    val withStats = others.filter { it.topArtists.isNotEmpty() || it.topTracks.isNotEmpty() }
    if (withStats.isEmpty()) return 0
    val artistPool = (self.topArtists + withStats.flatMap { it.topArtists })
        .map { it.lowercase(Locale.ROOT) }.toSet().size.coerceAtLeast(1)
    val trackPool = (self.topTracks + withStats.flatMap { it.topTracks })
        .map { it.lowercase(Locale.ROOT) }.toSet().size.coerceAtLeast(1)
    val artistRatio = commonArtistCount.toFloat() / artistPool.coerceAtMost(8).toFloat()
    val trackRatio = commonTrackCount.toFloat() / trackPool.coerceAtMost(8).toFloat()
    val score = ((artistRatio * 0.65f + trackRatio * 0.35f) * 100f).roundToInt()
    return score.coerceIn(if (commonArtistCount > 0 || commonTrackCount > 0) 24 else 0, 100)
}

private suspend fun loadAvatarBitmap(context: Context, url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val req = ImageRequest.Builder(context)
            .data(url)
            .allowHardware(false)
            .size(320, 320)
            .build()
        (Coil.imageLoader(context).execute(req) as? SuccessResult)?.drawable?.toBitmap()
    }.getOrNull()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WrappedPartyScreen(
    selectedFriendIds: List<String>,
    onBack: () -> Unit,
    viewModel: WrappedPartyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(selectedFriendIds) {
        viewModel.load(selectedFriendIds)
    }

    val phase = remember { mutableFloatStateOf(0f) }
    val countAnim = remember { Animatable(0f) }
    val cardsAnim = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase.floatValue += dt
                }
                lastNs = ns
            }
        }
    }

    LaunchedEffect(state.loading, state.participants.size) {
        if (!state.loading) {
            countAnim.snapTo(0f)
            cardsAnim.snapTo(0f)
            launch { countAnim.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
            launch { cardsAnim.animateTo(1f, tween(780, delayMillis = 280, easing = FastOutSlowInEasing)) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0914)),
    ) {
        // Zero-alloc drifting thermal backdrop (no hard concentric circles, zero Spotify green)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = phase.floatValue
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF0A0914))
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF3B1D8E).copy(alpha = 0.62f), Color.Transparent),
                    center = Offset(w * (0.30f + 0.12f * sin(t * 0.45f)), h * (0.16f + 0.04f * cos(t * 0.35f))),
                    radius = w * 0.95f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF2E93).copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(w * (0.78f + 0.10f * cos(t * 0.40f)), h * (0.34f + 0.05f * sin(t * 0.30f))),
                    radius = w * 0.85f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1E1B4B).copy(alpha = 0.72f), Color.Transparent),
                    center = Offset(w * 0.50f, h * 0.88f),
                    radius = w * 1.05f,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.wrapped_close),
                        tint = Color.White,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpitifyEmblem(size = 20.dp, thermalGradient = true)
                    Text(
                        text = stringResource(R.string.wrapped_party_title),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                    )
                }

                Text(
                    text = state.year.toString(),
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }

            if (state.loading) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            } else {
                val top3 = state.participants.take(3)
                val rest = state.participants.drop(3)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_party_subtitle),
                        color = Color.White.copy(alpha = 0.80f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )

                    // Podium: 2nd | 1st (elevated) | 3rd — NO glowing circles around photos!
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        if (top3.size >= 2) {
                            PodiumMedalSlot(
                                participant = top3[1],
                                rank = 2,
                                avatarSize = 68.dp,
                                medalSize = 46.dp,
                                progress = countAnim.value,
                                sheenPhase = { phase.floatValue },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (top3.isNotEmpty()) {
                            PodiumMedalSlot(
                                participant = top3[0],
                                rank = 1,
                                avatarSize = 86.dp,
                                medalSize = 56.dp,
                                progress = countAnim.value,
                                sheenPhase = { phase.floatValue },
                                modifier = Modifier.weight(1.15f).offset(y = (-18).dp),
                            )
                        }
                        if (top3.size >= 3) {
                            PodiumMedalSlot(
                                participant = top3[2],
                                rank = 3,
                                avatarSize = 64.dp,
                                medalSize = 44.dp,
                                progress = countAnim.value,
                                sheenPhase = { phase.floatValue },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (state.participants.size == 1) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White.copy(alpha = 0.10f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(20.dp)),
                        ) {
                            Text(
                                text = stringResource(R.string.wrapped_party_no_friends_hint),
                                color = Color.White.copy(alpha = 0.86f),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }

                    // Ranks 4+
                    if (rest.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rest.forEachIndexed { idx, p ->
                                val rank = idx + 4
                                val shownMinutes = (p.totalMinutes * countAnim.value).roundToInt().toLong()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = "$rank",
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.width(22.dp),
                                    )
                                    FriendAvatar(p.displayName, p.avatarUrl, size = 38.dp)
                                    Text(
                                        text = p.displayName,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = stringResource(R.string.friends_minutes_short, formatItalianNumber(shownMinutes)),
                                        color = Color.White.copy(alpha = 0.86f),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    // Sequenced comparison cards
                    val cardAlpha = cardsAnim.value
                    val cardOffset = (1f - cardAlpha) * 28f

                    // Affinity % card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = cardAlpha; translationY = cardOffset }
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                            .padding(18.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.wrapped_party_affinity),
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Black,
                                )
                                Text(
                                    text = "${(state.affinityPercent * countAnim.value).roundToInt()}%",
                                    color = Color(0xFFFFD23F),
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.14f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((state.affinityPercent / 100f) * countAnim.value)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(RibbonPurple, Color(0xFFFF2E93), Color(0xFFFFD23F)),
                                            ),
                                        ),
                                )
                            }
                        }
                    }

                    // Common Artists & Common Tracks cards
                    PartyCommonCard(
                        title = stringResource(R.string.wrapped_party_common_artists),
                        items = state.commonArtists,
                        emptyText = stringResource(R.string.wrapped_party_none_common),
                        modifier = Modifier.graphicsLayer { alpha = cardAlpha; translationY = cardOffset * 1.25f },
                    )
                    PartyCommonCard(
                        title = stringResource(R.string.wrapped_party_common_tracks),
                        items = state.commonTracks,
                        emptyText = stringResource(R.string.wrapped_party_none_common),
                        modifier = Modifier.graphicsLayer { alpha = cardAlpha; translationY = cardOffset * 1.5f },
                    )

                    Spacer(Modifier.height(12.dp))
                }

                // Bottom white Share CTA
                Button(
                    onClick = { viewModel.sharePoster(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .height(52.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.wrapped_party_share),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                    )
                }
            }
        }
    }
}

/**
 * Top 3 podium slot:
 * - NO glowing ring around the circular profile photo.
 * - Bicolor V-shaped ribbon/collar (#3B1D8E -> #1E1B4B) descending behind the avatar edges.
 * - Hanging round metallic Gold/Silver/Bronze medal with animated sheen and official Spitify emblem.
 */
@Composable
private fun PodiumMedalSlot(
    participant: WrappedPartyParticipant,
    rank: Int,
    avatarSize: Dp,
    medalSize: Dp,
    progress: Float,
    sheenPhase: () -> Float,
    modifier: Modifier = Modifier,
) {
    val shownMinutes = (participant.totalMinutes * progress).roundToInt().toLong()
    val medalPalette = remember(rank) {
        when (rank) {
            1 -> listOf(Color(0xFFFFF3B0), Color(0xFFFFD700), Color(0xFFD97706), Color(0xFF92400E))
            2 -> listOf(Color(0xFFFFFFFF), Color(0xFFDCE3EE), Color(0xFF94A3B8), Color(0xFF475569))
            else -> listOf(Color(0xFFFED7AA), Color(0xFFCD7F32), Color(0xFF9A3412), Color(0xFF6B240E))
        }
    }
    val emblemTint = remember(rank) {
        when (rank) {
            1 -> Color(0xFF6B3E00)
            2 -> Color(0xFF334155)
            else -> Color(0xFF4A1D08)
        }
    }
    val ribbonLeftPath = remember { Path() }
    val ribbonRightPath = remember { Path() }
    val medalClipPath = remember { Path() }
    val barHeights = remember { floatArrayOf(0.24f, 0.54f, 0.84f, 0.54f, 0.24f) }
    val barXs = remember { floatArrayOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f) }

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(avatarSize + 18.dp)
                .height(avatarSize + medalSize + 14.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            // 1. V-shaped purple-blue ribbon/collar + hanging metallic medal drawn BEHIND photo edge
            //    so the straps emerge cleanly from behind the circular portrait (no overlap over face).
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val cx = w * 0.5f
                val avPx = avatarSize.toPx()
                val medR = medalSize.toPx() * 0.5f
                val ribbonTopY = avPx * 0.62f
                val knotY = avPx + 10.dp.toPx()
                val strapW = 10.dp.toPx()
                val avHalf = avPx * 0.44f

                ribbonLeftPath.rewind()
                ribbonLeftPath.moveTo(cx - avHalf - strapW * 0.2f, ribbonTopY)
                ribbonLeftPath.lineTo(cx - avHalf + strapW * 0.72f, ribbonTopY)
                ribbonLeftPath.lineTo(cx + strapW * 0.16f, knotY + 4.dp.toPx())
                ribbonLeftPath.lineTo(cx - strapW * 0.72f, knotY + 4.dp.toPx())
                ribbonLeftPath.close()

                ribbonRightPath.rewind()
                ribbonRightPath.moveTo(cx + avHalf - strapW * 0.72f, ribbonTopY)
                ribbonRightPath.lineTo(cx + avHalf + strapW * 0.2f, ribbonTopY)
                ribbonRightPath.lineTo(cx + strapW * 0.72f, knotY + 4.dp.toPx())
                ribbonRightPath.lineTo(cx - strapW * 0.16f, knotY + 4.dp.toPx())
                ribbonRightPath.close()

                val ribbonBrush = Brush.verticalGradient(
                    colors = listOf(RibbonPurple, RibbonMidnight),
                    startY = ribbonTopY,
                    endY = knotY + 6.dp.toPx(),
                )
                drawPath(ribbonLeftPath, brush = ribbonBrush)
                drawPath(ribbonRightPath, brush = ribbonBrush)

                // Subtle woven center edge highlight on the V-collar
                drawPath(ribbonLeftPath, color = Color.White.copy(alpha = 0.18f), style = Stroke(width = 1.dp.toPx()))
                drawPath(ribbonRightPath, color = Color.White.copy(alpha = 0.18f), style = Stroke(width = 1.dp.toPx()))

                // Metallic bail loop connecting V-knot to hanging medal
                val medCy = knotY + medR + 3.dp.toPx()
                drawCircle(
                    color = medalPalette[1],
                    radius = 4.5.dp.toPx(),
                    center = Offset(cx, knotY + 2.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )

                // Subtle drop shadow behind hanging medal
                drawCircle(
                    color = Color.Black.copy(alpha = 0.42f),
                    radius = medR * 1.03f,
                    center = Offset(cx, medCy + 2.5.dp.toPx()),
                )

                // Metallic medal disc
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = medalPalette,
                        start = Offset(cx - medR, medCy - medR),
                        end = Offset(cx + medR, medCy + medR),
                    ),
                    radius = medR,
                    center = Offset(cx, medCy),
                )

                // Inner embossed groove ring
                drawCircle(
                    color = Color.White.copy(alpha = 0.48f),
                    radius = medR * 0.84f,
                    center = Offset(cx, medCy),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
                drawCircle(
                    color = emblemTint.copy(alpha = 0.35f),
                    radius = medR * 0.78f,
                    center = Offset(cx, medCy),
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Engraved official 5-bar Spitify emblem centered in medal
                val embW = medR * 1.05f
                val embH = medR * 0.96f
                val embLeft = cx - embW * 0.5f
                val strokeW = embW * 0.092f
                for (i in barHeights.indices) {
                    val bx = embLeft + embW * barXs[i]
                    val bh = (embH * barHeights[i]) * 0.5f
                    drawLine(
                        color = Color.White.copy(alpha = 0.36f),
                        start = Offset(bx, medCy - bh + 1f),
                        end = Offset(bx, medCy + bh + 1f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = emblemTint.copy(alpha = 0.88f),
                        start = Offset(bx, medCy - bh),
                        end = Offset(bx, medCy + bh),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }

                // Animated diagonal specular sheen gliding across the medal face
                medalClipPath.rewind()
                medalClipPath.addOval(androidx.compose.ui.geometry.Rect(cx - medR, medCy - medR, cx + medR, medCy + medR))
                clipPath(medalClipPath) {
                    val cycle = ((sheenPhase() * 0.55f + rank * 0.27f) % 1.8f) - 0.4f
                    val sweepX = cx + (cycle - 0.5f) * medR * 4.2f
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                            start = Offset(sweepX - medR * 0.45f, medCy - medR),
                            end = Offset(sweepX + medR * 0.45f, medCy + medR),
                        ),
                        start = Offset(sweepX - medR * 0.35f, medCy - medR * 1.15f),
                        end = Offset(sweepX + medR * 0.35f, medCy + medR * 1.15f),
                        strokeWidth = medR * 0.55f,
                    )
                }
            }

            // 2. Clean circular photo on top — ZERO glowing ring around it!
            FriendAvatar(
                displayName = participant.displayName,
                avatarUrl = participant.avatarUrl,
                size = avatarSize,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = participant.displayName,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.friends_minutes_short, formatItalianNumber(shownMinutes)),
            color = when (rank) {
                1 -> Color(0xFFFFD700)
                2 -> Color(0xFFE2E8F0)
                else -> Color(0xFFF5B076)
            },
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartyCommonCard(
    title: String,
    items: List<String>,
    emptyText: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
        )
        if (items.isEmpty()) {
            Text(
                text = emptyText,
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.take(8).forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = item,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun renderWrappedPartyPosterBitmap(
    snap: WrappedPartyUiState,
    avatars: Map<String, Bitmap?>,
): Bitmap {
    val w = 1080
    val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    c.drawColor(0xFF0A0914.toInt())
    p.shader = RadialGradient(w * 0.30f, h * 0.18f, w * 0.9f, 0xFF3B1D8E.toInt(), 0x000A0914, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    p.shader = RadialGradient(w * 0.78f, h * 0.40f, w * 0.8f, 0x99FF2E93.toInt(), 0x000A0914, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    p.shader = null

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 60f
        textAlign = Paint.Align.CENTER
    }
    c.drawText("WRAPPED PARTY ${snap.year}", w * 0.5f, 128f, titlePaint)

    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        textSize = 28f
        textAlign = Paint.Align.CENTER
    }
    c.drawText("Affinità musicale ${snap.affinityPercent}%", w * 0.5f, 178f, subPaint)

    // Draw Top 3 with V-ribbon (#3B1D8E -> #1E1B4B) and hanging medals
    val top3 = snap.participants.take(3)
    val slotSpecs = listOf(
        Triple(0, w * 0.50f, 360f),
        Triple(1, w * 0.22f, 430f),
        Triple(2, w * 0.78f, 445f),
    )
    val path = AndroidPath()
    slotSpecs.forEach { (idx, cx, cy) ->
        val person = top3.getOrNull(idx) ?: return@forEach
        val avR = if (idx == 0) 92f else 72f
        val medR = if (idx == 0) 58f else 46f

        // Avatar circle (no glow ring)
        val avatar = avatars[person.id]
        path.reset()
        path.addCircle(cx, cy, avR, AndroidPath.Direction.CW)
        c.save()
        c.clipPath(path)
        if (avatar != null) {
            c.drawBitmap(avatar, null, RectF(cx - avR, cy - avR, cx + avR, cy + avR), p)
        } else {
            p.color = 0xFF3B1D8E.toInt()
            c.drawRect(cx - avR, cy - avR, cx + avR, cy + avR, p)
            titlePaint.textSize = avR * 0.62f
            c.drawText(artistInitials(person.displayName), cx, cy + avR * 0.22f, titlePaint)
        }
        c.restore()

        // V-shaped ribbon
        val knotY = cy + avR + 28f
        p.shader = LinearGradient(cx, cy, cx, knotY, 0xFF3B1D8E.toInt(), 0xFF1E1B4B.toInt(), Shader.TileMode.CLAMP)
        path.reset()
        path.moveTo(cx - avR * 0.85f, cy + avR * 0.16f)
        path.lineTo(cx - avR * 0.56f, cy + avR * 0.16f)
        path.lineTo(cx + 8f, knotY)
        path.lineTo(cx - 18f, knotY)
        path.close()
        c.drawPath(path, p)
        path.reset()
        path.moveTo(cx + avR * 0.56f, cy + avR * 0.16f)
        path.lineTo(cx + avR * 0.85f, cy + avR * 0.16f)
        path.lineTo(cx + 18f, knotY)
        path.lineTo(cx - 8f, knotY)
        path.close()
        c.drawPath(path, p)

        // Hanging metallic medal
        val medCy = knotY + medR + 8f
        val (c1, c2, emb) = when (idx) {
            0 -> Triple(0xFFFFF3B0.toInt(), 0xFFD97706.toInt(), 0xFF6B3E00.toInt())
            1 -> Triple(0xFFFFFFFF.toInt(), 0xFF64748B.toInt(), 0xFF334155.toInt())
            else -> Triple(0xFFFED7AA.toInt(), 0xFF9A3412.toInt(), 0xFF4A1D08.toInt())
        }
        p.shader = LinearGradient(cx - medR, medCy - medR, cx + medR, medCy + medR, c1, c2, Shader.TileMode.CLAMP)
        c.drawCircle(cx, medCy, medR, p)
        p.shader = null

        // Engraved 5-bar Spitify mark
        val embP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emb
            strokeWidth = medR * 0.12f
            strokeCap = Paint.Cap.ROUND
        }
        val hs = floatArrayOf(0.24f, 0.54f, 0.84f, 0.54f, 0.24f)
        val xs = floatArrayOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f)
        val ew = medR * 1.1f
        val eh = medR * 0.96f
        for (i in hs.indices) {
            val bx = cx - ew * 0.5f + ew * xs[i]
            val bh = eh * hs[i] * 0.5f
            c.drawLine(bx, medCy - bh, bx, medCy + bh, embP)
        }

        titlePaint.textSize = 30f
        c.drawText(person.displayName.take(16), cx, medCy + medR + 46f, titlePaint)
        subPaint.textSize = 24f
        c.drawText("${formatItalianNumber(person.totalMinutes)} min", cx, medCy + medR + 82f, subPaint)
    }

    // Shared artists/tracks summary card
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1AFFFFFF }
    c.drawRoundRect(RectF(80f, 820f, w - 80f, 1140f), 40f, 40f, cardPaint)
    titlePaint.textAlign = Paint.Align.LEFT
    titlePaint.textSize = 30f
    c.drawText("Artisti in comune", 124f, 892f, titlePaint)
    subPaint.textAlign = Paint.Align.LEFT
    subPaint.textSize = 26f
    c.drawText(snap.commonArtists.take(4).joinToString(" • ").ifBlank { "Aggiungi amici con statistiche" }, 124f, 944f, subPaint)
    titlePaint.textSize = 30f
    c.drawText("Brani in comune", 124f, 1020f, titlePaint)
    subPaint.textSize = 26f
    c.drawText(snap.commonTracks.take(3).joinToString(" • ").ifBlank { "Condividi il tuo link amicizia" }, 124f, 1072f, subPaint)

    // Footer official Spitify brand mark
    val footP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
    }
    val fHs = floatArrayOf(0.24f, 0.54f, 0.84f, 0.54f, 0.24f)
    val fXs = floatArrayOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f)
    for (i in fHs.indices) {
        val bx = 100f + 56f * fXs[i]
        val bh = 56f * fHs[i] * 0.5f
        c.drawLine(bx, 1252f - bh, bx, 1252f + bh, footP)
    }
    titlePaint.textSize = 38f
    c.drawText("Spitify", 174f, 1264f, titlePaint)
    return bmp
}
