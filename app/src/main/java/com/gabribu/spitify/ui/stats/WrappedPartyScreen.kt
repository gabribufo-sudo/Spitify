package com.gabribu.spitify.ui.stats

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.gabribu.spitify.data.friends.FriendsRepository
import com.gabribu.spitify.data.friends.SelfWrappedSnapshot
import com.gabribu.spitify.data.friends.SpitifyFriendEntity
import com.gabribu.spitify.ui.friends.FriendAvatar
import com.gabribu.spitify.util.FileExportHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val RibbonPurple = Color(0xFF3B1D8E)
private val RibbonMidnight = Color(0xFF1E1B4B)
private const val PARTY_PREFS = "spitify_wrapped_parties_v1"
private const val PARTY_KEY = "parties_json"
private const val MAX_PARTY_SIZE = 10

enum class WrappedPartyStep {
    WELCOME,
    HOST_SETUP,
    LOBBY,
    MY_PARTIES,
    PODIUM,
}

data class SavedWrappedParty(
    val id: String,
    val title: String,
    val hostName: String,
    val year: Int,
    val friendIds: List<String>,
    val isFinished: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class PartyChatEntry(
    val id: Long,
    val sender: String,
    val text: String,
)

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
    val step: WrappedPartyStep = WrappedPartyStep.WELCOME,
    val year: Int = currentWrappedYear(),
    val hostName: String = "Tu",
    val hostAvatarUrl: String? = null,
    val activePartyId: String? = null,
    val partyTitle: String = "",
    val selectedFriendIds: List<String> = emptyList(),
    val savedParties: List<SavedWrappedParty> = emptyList(),
    val participants: List<WrappedPartyParticipant> = emptyList(),
    val commonTracks: List<String> = emptyList(),
    val commonArtists: List<String> = emptyList(),
    val affinityPercent: Int = 0,
    val activePartyFinished: Boolean = false,
)

@HiltViewModel
class WrappedPartyViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val friendsRepository: FriendsRepository,
    private val fileExport: FileExportHelper,
) : ViewModel() {
    val allFriends: StateFlow<List<SpitifyFriendEntity>> = friendsRepository.friends
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _state = MutableStateFlow(WrappedPartyUiState())
    val state: StateFlow<WrappedPartyUiState> = _state.asStateFlow()

    private var cachedSelf: SelfWrappedSnapshot? = null

    fun initialize(preselectedFriendIds: List<String>) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            val (self, friends, saved) = withContext(Dispatchers.IO) {
                val s = friendsRepository.loadSelfSnapshot()
                val f = friendsRepository.getAllFriends()
                val p = readSavedParties()
                Triple(s, f, p)
            }
            cachedSelf = self
            val hostName = self.displayName.ifBlank { "Tu" }
            val initialIds = preselectedFriendIds.distinct().take(MAX_PARTY_SIZE - 1)
            val startStep = if (initialIds.isNotEmpty()) WrappedPartyStep.HOST_SETUP else WrappedPartyStep.WELCOME
            _state.value = rebuildComparison(
                _state.value.copy(
                    loading = false,
                    step = startStep,
                    year = currentWrappedYear(),
                    hostName = hostName,
                    hostAvatarUrl = self.avatarUrl,
                    partyTitle = appContext.getString(R.string.wrapped_party_room_title, hostName),
                    selectedFriendIds = initialIds,
                    savedParties = saved,
                ),
                self = self,
                allFriends = friends,
            )
        }
    }

    fun goToStep(step: WrappedPartyStep) {
        _state.value = _state.value.copy(step = step)
    }

    fun updateHostName(name: String) {
        val clean = name.trim().ifBlank { "Tu" }
        val cur = _state.value
        val defaultOld = appContext.getString(R.string.wrapped_party_room_title, cur.hostName)
        val nextTitle = if (cur.partyTitle.isBlank() || cur.partyTitle == defaultOld) {
            appContext.getString(R.string.wrapped_party_room_title, clean)
        } else cur.partyTitle
        _state.value = cur.copy(hostName = clean, partyTitle = nextTitle)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { friendsRepository.setSelfDisplayName(clean) }
            cachedSelf = cachedSelf?.copy(displayName = clean)
        }
    }

    fun updatePartyTitle(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val cur = _state.value
        _state.value = cur.copy(partyTitle = clean)
        cur.activePartyId?.let { id ->
            val updated = cur.savedParties.map { if (it.id == id) it.copy(title = clean) else it }
            persistParties(updated)
        }
    }

    fun createAndEnterLobby() {
        val cur = _state.value
        val id = UUID.randomUUID().toString()
        val title = cur.partyTitle.ifBlank { appContext.getString(R.string.wrapped_party_room_title, cur.hostName) }
        val newParty = SavedWrappedParty(
            id = id,
            title = title,
            hostName = cur.hostName,
            year = cur.year,
            friendIds = cur.selectedFriendIds.take(MAX_PARTY_SIZE - 1),
            isFinished = false,
            createdAtMs = System.currentTimeMillis(),
        )
        val updated = listOf(newParty) + cur.savedParties
        persistParties(updated)
        viewModelScope.launch {
            val self = cachedSelf ?: withContext(Dispatchers.IO) { friendsRepository.loadSelfSnapshot() }.also { cachedSelf = it }
            val friends = withContext(Dispatchers.IO) { friendsRepository.getAllFriends() }
            _state.value = rebuildComparison(
                _state.value.copy(
                    step = WrappedPartyStep.LOBBY,
                    activePartyId = id,
                    partyTitle = title,
                    activePartyFinished = false,
                    savedParties = updated,
                ),
                self = self.copy(displayName = cur.hostName),
                allFriends = friends,
            )
        }
    }

    fun openSavedParty(party: SavedWrappedParty, openRecap: Boolean) {
        viewModelScope.launch {
            val self = cachedSelf ?: withContext(Dispatchers.IO) { friendsRepository.loadSelfSnapshot() }.also { cachedSelf = it }
            val friends = withContext(Dispatchers.IO) { friendsRepository.getAllFriends() }
            _state.value = rebuildComparison(
                _state.value.copy(
                    step = if (openRecap || party.isFinished) WrappedPartyStep.PODIUM else WrappedPartyStep.LOBBY,
                    activePartyId = party.id,
                    partyTitle = party.title,
                    hostName = party.hostName,
                    selectedFriendIds = party.friendIds.take(MAX_PARTY_SIZE - 1),
                    activePartyFinished = party.isFinished,
                ),
                self = self.copy(displayName = party.hostName),
                allFriends = friends,
            )
        }
    }

    fun toggleFriendInLobby(friendId: String) {
        val cur = _state.value
        val nextIds = if (friendId in cur.selectedFriendIds) {
            cur.selectedFriendIds - friendId
        } else {
            if (cur.selectedFriendIds.size + 1 >= MAX_PARTY_SIZE) return
            cur.selectedFriendIds + friendId
        }
        val updatedParties = cur.activePartyId?.let { id ->
            cur.savedParties.map { if (it.id == id) it.copy(friendIds = nextIds) else it }
        } ?: cur.savedParties
        if (cur.activePartyId != null) persistParties(updatedParties)
        viewModelScope.launch {
            val self = cachedSelf ?: withContext(Dispatchers.IO) { friendsRepository.loadSelfSnapshot() }.also { cachedSelf = it }
            val friends = withContext(Dispatchers.IO) { friendsRepository.getAllFriends() }
            _state.value = rebuildComparison(
                cur.copy(selectedFriendIds = nextIds, savedParties = updatedParties),
                self = self.copy(displayName = cur.hostName),
                allFriends = friends,
            )
        }
    }

    fun startComparison() {
        viewModelScope.launch {
            val cur = _state.value
            val self = cachedSelf ?: withContext(Dispatchers.IO) { friendsRepository.loadSelfSnapshot() }.also { cachedSelf = it }
            val friends = withContext(Dispatchers.IO) { friendsRepository.getAllFriends() }
            _state.value = rebuildComparison(
                cur.copy(step = WrappedPartyStep.PODIUM),
                self = self.copy(displayName = cur.hostName),
                allFriends = friends,
            )
        }
    }

    fun markActivePartyFinished() {
        val cur = _state.value
        val id = cur.activePartyId ?: return
        val updated = cur.savedParties.map { if (it.id == id) it.copy(isFinished = true) else it }
        persistParties(updated)
        _state.value = cur.copy(savedParties = updated, activePartyFinished = true, step = WrappedPartyStep.MY_PARTIES)
    }

    suspend fun buildInviteLink(): String = friendsRepository.buildMyInviteLink()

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

    fun shareLink(context: Context) {
        val snap = _state.value
        val link = "https://vivify-download.vercel.app/?action=wrapped&id=${snap.activePartyId ?: "party"}&year=${snap.year}&affinity=${snap.affinityPercent}"
        val text = "🎉 Partecipa ed esplora il mio Wrapped Party su Vivify! 🎶\n$link"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Condividi Link Wrapped Party"))
    }

    fun shareVideoStory(context: Context) {
        val snap = _state.value
        if (snap.loading || snap.participants.isEmpty()) return
        viewModelScope.launch {
            val avatars = withContext(Dispatchers.IO) {
                snap.participants.take(3).associate { p ->
                    p.id to loadAvatarBitmap(context, p.avatarUrl)
                }
            }
            val videoFile = WrappedPartyVideoStoryExporter.generateStoryVideo(context, snap, avatars)
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.provider", videoFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Condividi Video Storia Wrapped Party"))
        }
    }

    private fun readSavedParties(): List<SavedWrappedParty> {
        val raw = appContext.getSharedPreferences(PARTY_PREFS, Context.MODE_PRIVATE)
            .getString(PARTY_KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val idsArr = o.optJSONArray("friendIds")
                    val ids = buildList {
                        if (idsArr != null) {
                            for (j in 0 until idsArr.length()) {
                                idsArr.optString(j)?.takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                    }
                    add(
                        SavedWrappedParty(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            hostName = o.optString("hostName", "Tu"),
                            year = o.optInt("year", currentWrappedYear()),
                            friendIds = ids,
                            isFinished = o.optBoolean("isFinished", false),
                            createdAtMs = o.optLong("createdAtMs", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistParties(parties: List<SavedWrappedParty>) {
        val arr = JSONArray()
        parties.take(25).forEach { party ->
            val obj = JSONObject()
                .put("id", party.id)
                .put("title", party.title)
                .put("hostName", party.hostName)
                .put("year", party.year)
                .put("isFinished", party.isFinished)
                .put("createdAtMs", party.createdAtMs)
                .put("friendIds", JSONArray(party.friendIds))
            arr.put(obj)
        }
        appContext.getSharedPreferences(PARTY_PREFS, Context.MODE_PRIVATE)
            .edit().putString(PARTY_KEY, arr.toString()).apply()
    }

    private fun rebuildComparison(
        base: WrappedPartyUiState,
        self: SelfWrappedSnapshot,
        allFriends: List<SpitifyFriendEntity>,
    ): WrappedPartyUiState {
        val chosenFriends = if (base.selectedFriendIds.isNotEmpty()) {
            val set = base.selectedFriendIds.toSet()
            allFriends.filter { it.id in set }
        } else {
            emptyList()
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

        val commonArtists = if (others.isEmpty()) emptyList() else {
            val counts = LinkedHashMap<String, Pair<String, Int>>()
            others.forEach { other ->
                other.topArtists.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }
                    .forEach { artist ->
                        val k = artist.lowercase(Locale.ROOT)
                        if (k in selfArtists) {
                            counts[k] = (selfArtists[k] ?: artist) to ((counts[k]?.second ?: 0) + 1)
                        }
                    }
            }
            counts.values.sortedByDescending { it.second }.map { it.first }
        }

        val commonTracks = if (others.isEmpty()) emptyList() else {
            val counts = LinkedHashMap<String, Pair<String, Int>>()
            others.forEach { other ->
                other.topTracks.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) }
                    .forEach { track ->
                        val k = track.lowercase(Locale.ROOT)
                        if (k in selfTracks) {
                            counts[k] = (selfTracks[k] ?: track) to ((counts[k]?.second ?: 0) + 1)
                        }
                    }
            }
            counts.values.sortedByDescending { it.second }.map { it.first }
        }

        val affinityPct = computePartyAffinity(self, others, commonArtists.size, commonTracks.size)
        return base.copy(
            participants = participants,
            commonTracks = commonTracks,
            commonArtists = commonArtists,
            affinityPercent = affinityPct,
        )
    }
}

private fun computePartyAffinity(
    self: SelfWrappedSnapshot,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WrappedPartyScreen(
    selectedFriendIds: List<String>,
    onBack: () -> Unit,
    viewModel: WrappedPartyViewModel = hiltViewModel(),
) {
    if (!isWrappedSeasonActive()) {
        WrappedSeasonClosedScreen(onBack = onBack)
        return
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val allFriends by viewModel.allFriends.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedFriendIds) {
        viewModel.initialize(selectedFriendIds)
    }

    val phase = remember { mutableFloatStateOf(0f) }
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

    var showInviteSheet by rememberSaveable { mutableStateOf(false) }
    var editingHostName by rememberSaveable { mutableStateOf(false) }
    var editingPartyTitle by rememberSaveable { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }
    val chatEntries = remember { mutableStateListOf<PartyChatEntry>() }

    fun handleBack() {
        when (state.step) {
            WrappedPartyStep.WELCOME -> onBack()
            WrappedPartyStep.HOST_SETUP, WrappedPartyStep.MY_PARTIES -> viewModel.goToStep(WrappedPartyStep.WELCOME)
            WrappedPartyStep.LOBBY -> viewModel.goToStep(WrappedPartyStep.WELCOME)
            WrappedPartyStep.PODIUM -> viewModel.goToStep(
                if (state.activePartyFinished) WrappedPartyStep.MY_PARTIES else WrappedPartyStep.LOBBY,
            )
        }
    }

    var showShareSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0914)),
    ) {
        // Zero-alloc drifting thermal neon backdrop (zero Spotify green)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = phase.floatValue
            val w = size.width
            val h = size.height
            drawRect(Color(0xFF0A0914))
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(RibbonPurple.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(w * (0.28f + 0.12f * sin(t * 0.45f)), h * (0.16f + 0.04f * cos(t * 0.35f))),
                    radius = w * 0.96f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF2E93).copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(w * (0.78f + 0.10f * cos(t * 0.40f)), h * (0.36f + 0.05f * sin(t * 0.30f))),
                    radius = w * 0.85f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00E5FF).copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(w * (0.50f + 0.12f * sin(t * 0.28f)), h * 0.86f),
                    radius = w * 0.95f,
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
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
                    onClick = ::handleBack,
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
                    color = Color.White.copy(alpha = 0.82f),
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
                AnimatedContent(
                    targetState = state.step,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "wrappedPartyStep",
                ) { step ->
                    when (step) {
                        WrappedPartyStep.WELCOME -> PartyWelcomeStage(
                            year = state.year,
                            savedCount = state.savedParties.size,
                            phaseProvider = { phase.floatValue },
                            onHostClick = { viewModel.goToStep(WrappedPartyStep.HOST_SETUP) },
                            onYourPartiesClick = { viewModel.goToStep(WrappedPartyStep.MY_PARTIES) },
                        )

                        WrappedPartyStep.HOST_SETUP -> PartyHostSetupStage(
                            hostName = state.hostName,
                            avatarUrl = state.hostAvatarUrl,
                            phaseProvider = { phase.floatValue },
                            onEditName = {
                                draftName = state.hostName
                                editingHostName = true
                            },
                            onCancel = { viewModel.goToStep(WrappedPartyStep.WELCOME) },
                            onConfirm = { viewModel.createAndEnterLobby() },
                        )

                        WrappedPartyStep.LOBBY -> PartyLobbyStage(
                            state = state,
                            chatEntries = chatEntries,
                            onEditTitle = {
                                draftName = state.partyTitle
                                editingPartyTitle = true
                            },
                            onInviteFriends = { showInviteSheet = true },
                            onStartCompare = { viewModel.startComparison() },
                            onSendChat = { msg ->
                                chatEntries.add(PartyChatEntry(System.nanoTime(), state.hostName, msg))
                                if (chatEntries.size > 30) chatEntries.removeAt(0)
                            },
                        )

                        WrappedPartyStep.MY_PARTIES -> PartyMyPartiesStage(
                            parties = state.savedParties,
                            onOpenParty = { party, recap -> viewModel.openSavedParty(party, recap) },
                            onCreateNew = { viewModel.goToStep(WrappedPartyStep.HOST_SETUP) },
                        )

                        WrappedPartyStep.PODIUM -> PartyPodiumStage(
                            state = state,
                            phaseProvider = { phase.floatValue },
                            onShare = { showShareSheet = true },
                            onFinishParty = { viewModel.markActivePartyFinished() },
                        )
                    }
                }
            }
        }
    }

    if (showShareSheet) {
        WrappedPartyShareBottomSheet(
            onDismissRequest = { showShareSheet = false },
            onShareVideo = { viewModel.shareVideoStory(context) },
            onShareLink = { viewModel.shareLink(context) },
            onSharePoster = { viewModel.sharePoster(context) },
        )
    }

    if (editingHostName) {
        AlertDialog(
            onDismissRequest = { editingHostName = false },
            title = { Text(stringResource(R.string.jam_display_name)) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateHostName(draftName)
                    editingHostName = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { editingHostName = false }) { Text(stringResource(R.string.wrapped_party_cancel)) }
            },
        )
    }

    if (editingPartyTitle) {
        AlertDialog(
            onDismissRequest = { editingPartyTitle = false },
            title = { Text(stringResource(R.string.wrapped_party_title)) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updatePartyTitle(draftName)
                    editingPartyTitle = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { editingPartyTitle = false }) { Text(stringResource(R.string.wrapped_party_cancel)) }
            },
        )
    }

    if (showInviteSheet) {
        ModalBottomSheet(
            onDismissRequest = { showInviteSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_party_invite_friends),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = "${state.selectedFriendIds.size + 1}/$MAX_PARTY_SIZE",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Black,
                    )
                }

                if (allFriends.isEmpty()) {
                    Text(
                        text = stringResource(R.string.wrapped_party_no_friends_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(240.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(allFriends, key = { it.id }) { friend ->
                            val inRoom = friend.id in state.selectedFriendIds
                            Surface(
                                onClick = { viewModel.toggleFriendInLobby(friend.id) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (inRoom) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FriendAvatar(friend.displayName, friend.avatarUrl, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(friend.displayName, fontWeight = FontWeight.Bold, maxLines = 1)
                                        Text(
                                            "@${friend.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(if (inRoom) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .border(2.dp, if (inRoom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (inRoom) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val inviteChooserTitle = stringResource(R.string.wrapped_party_invite_friends)
                Button(
                    onClick = {
                        scope.launch {
                            val link = runCatching { viewModel.buildInviteLink() }.getOrDefault("spitify://friend")
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Unisciti al mio ${state.partyTitle} su Spitify!\n$link",
                                )
                            }
                            context.startActivity(Intent.createChooser(share, inviteChooserTitle))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.friends_share_link), fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

// ── STAGE 1: WELCOME ────────────────────────────────────────────────────────
@Composable
private fun PartyWelcomeStage(
    year: Int,
    savedCount: Int,
    phaseProvider: () -> Float,
    onHostClick: () -> Unit,
    onYourPartiesClick: () -> Unit,
) {
    val ctaBrush = remember {
        Brush.linearGradient(listOf(Color(0xFF00E5FF), RibbonPurple, Color(0xFFFF2E93), Color(0xFFFFD23F)))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .graphicsLayer {
                    val pulse = 1f + sin(phaseProvider() * 2.2f) * 0.045f
                    scaleX = pulse
                    scaleY = pulse
                }
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.5.dp, ctaBrush, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            SpitifyEmblem(size = 46.dp, thermalGradient = true)
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.wrapped_party_welcome_title, year),
            color = Color.White,
            fontSize = 32.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.wrapped_party_welcome_sub, year),
            color = Color.White.copy(alpha = 0.84f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(34.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(50))
                .background(ctaBrush)
                .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(50))
                .clickable(onClick = onHostClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.wrapped_party_host_btn),
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
        }

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(50))
                .clickable(onClick = onYourPartiesClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.wrapped_party_your_parties),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (savedCount > 0) {
                    Text(
                        text = "$savedCount",
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

// ── STAGE 2: HOST SETUP ("Sei tu l'organizzatore!") ─────────────────────────
@Composable
private fun PartyHostSetupStage(
    hostName: String,
    avatarUrl: String?,
    phaseProvider: () -> Float,
    onEditName: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val thermalRing = remember {
        listOf(Color(0xFF00E5FF), RibbonPurple, Color(0xFFFF2E93), Color(0xFFFFD23F), Color(0xFF00E5FF))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(8.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.wrapped_party_you_are_host),
                color = Color.White,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))

            // Central avatar with luminous animated thermal frame
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val deg = (phaseProvider() * 54f) % 360f
                    rotate(deg) {
                        drawCircle(
                            brush = Brush.sweepGradient(thermalRing),
                            radius = size.minDimension * 0.47f,
                            style = Stroke(width = 5.dp.toPx()),
                        )
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFF2E93).copy(alpha = 0.25f), Color.Transparent),
                        ),
                        radius = size.minDimension * 0.50f,
                    )
                }
                FriendAvatar(displayName = hostName, avatarUrl = avatarUrl, size = 112.dp)
            }

            Spacer(Modifier.height(22.dp))

            // Editable name pill with pencil icon (✎)
            Surface(
                onClick = onEditName,
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = hostName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                    )
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "Edit",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                modifier = Modifier.weight(1f).height(50.dp),
            ) {
                Text(stringResource(R.string.wrapped_party_cancel), fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier.weight(1f).height(50.dp),
            ) {
                Text(stringResource(R.string.wrapped_party_lets_go), fontWeight = FontWeight.Black)
            }
        }
    }
}

// ── STAGE 3: LOBBY (1/10 -> 10/10) ──────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartyLobbyStage(
    state: WrappedPartyUiState,
    chatEntries: List<PartyChatEntry>,
    onEditTitle: () -> Unit,
    onInviteFriends: () -> Unit,
    onStartCompare: () -> Unit,
    onSendChat: (String) -> Unit,
) {
    var chatText by rememberSaveable { mutableStateOf("") }
    val reactions = remember { listOf("🔥", "🎵", "💜", "👑", "🤯") }
    val partyBrush = remember { Brush.linearGradient(listOf(RibbonPurple, Color(0xFF7C3AED), Color(0xFFFF2E93))) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Editable room title + 1/10 counter
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onEditTitle)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = state.partyTitle,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Rounded.Edit, contentDescription = "Edit title", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Group, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
                    Text(
                        text = "${state.participants.size}/$MAX_PARTY_SIZE",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Black,
                    )
                }
            }

            // Live participant avatars grid
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
                state.participants.forEach { person ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(74.dp),
                    ) {
                        FriendAvatar(person.displayName, person.avatarUrl, size = 60.dp)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = person.displayName,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (state.participants.size < MAX_PARTY_SIZE) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(74.dp)
                            .clickable(onClick = onInviteFriends),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = stringResource(R.string.friends_add),
                            color = Color.White.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Action CTAs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onInviteFriends,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50)),
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.wrapped_party_invite_friends), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(partyBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(50))
                        .clickable(onClick = onStartCompare),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.wrapped_party_start_compare), color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }

            // Live lobby chat/reactions feed
            if (chatEntries.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    chatEntries.takeLast(5).forEach { entry ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(entry.sender, color = Color(0xFF00E5FF), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
                            Text(entry.text, color = Color.White, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Bottom reactions & chat composer
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                reactions.forEach { emoji ->
                    Surface(
                        onClick = { onSendChat(emoji) },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.size(42.dp).border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(emoji, fontSize = 19.sp)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = chatText,
                    onValueChange = { chatText = it },
                    placeholder = { Text(stringResource(R.string.wrapped_party_chat_hint), color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White.copy(alpha = 0.55f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        val trimmed = chatText.trim()
                        if (trimmed.isNotEmpty()) {
                            onSendChat(trimmed)
                            chatText = ""
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.Black, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

// ── STAGE 4: I TUOI PARTY (Gioca | Vedi il riepilogo) ───────────────────────
@Composable
private fun PartyMyPartiesStage(
    parties: List<SavedWrappedParty>,
    onOpenParty: (SavedWrappedParty, Boolean) -> Unit,
    onCreateNew: () -> Unit,
) {
    var showFinishedOnly by rememberSaveable { mutableStateOf(false) }
    val filtered = remember(parties, showFinishedOnly) {
        parties.filter { it.isFinished == showFinishedOnly }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.wrapped_party_your_parties),
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = { showFinishedOnly = false },
                shape = RoundedCornerShape(50),
                color = if (!showFinishedOnly) Color.White else Color.White.copy(alpha = 0.12f),
                modifier = Modifier.weight(1f).height(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.wrapped_party_filter_play),
                        color = if (!showFinishedOnly) Color.Black else Color.White,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
            Surface(
                onClick = { showFinishedOnly = true },
                shape = RoundedCornerShape(50),
                color = if (showFinishedOnly) Color.White else Color.White.copy(alpha = 0.12f),
                modifier = Modifier.weight(1f).height(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.wrapped_party_filter_recap),
                        color = if (showFinishedOnly) Color.Black else Color.White,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.09f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(24.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wrapped_party_empty_parties),
                        color = Color.White.copy(alpha = 0.82f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = onCreateNew,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(stringResource(R.string.wrapped_party_host_btn), fontWeight = FontWeight.Black)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { party ->
                    Surface(
                        onClick = { onOpenParty(party, party.isFinished) },
                        shape = RoundedCornerShape(22.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(22.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(RibbonPurple, Color(0xFFFF2E93)))),
                                contentAlignment = Alignment.Center,
                            ) {
                                SpitifyEmblem(size = 22.dp, tint = Color.White)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(party.title, color = Color.White, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${party.friendIds.size + 1}/$MAX_PARTY_SIZE • ${party.year}" +
                                        if (party.isFinished) " • ${stringResource(R.string.wrapped_party_ended_badge)}" else "",
                                    color = Color.White.copy(alpha = 0.72f),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White,
                            ) {
                                Text(
                                    text = stringResource(if (party.isFinished) R.string.wrapped_party_filter_recap else R.string.wrapped_party_filter_play),
                                    color = Color.Black,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── STAGE 5: PODIUM & COMPARISON ────────────────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartyPodiumStage(
    state: WrappedPartyUiState,
    phaseProvider: () -> Float,
    onShare: () -> Unit,
    onFinishParty: () -> Unit,
) {
    val countAnim = remember { Animatable(0f) }
    val cardsAnim = remember { Animatable(0f) }

    LaunchedEffect(state.participants.size) {
        countAnim.snapTo(0f)
        cardsAnim.snapTo(0f)
        launch { countAnim.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        launch { cardsAnim.animateTo(1f, tween(280, delayMillis = 80, easing = FastOutSlowInEasing)) }
    }

    val top3 = state.participants.take(3)
    val rest = state.participants.drop(3)

    Column(modifier = Modifier.fillMaxSize()) {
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
                text = state.partyTitle.ifBlank { stringResource(R.string.wrapped_party_subtitle) },
                color = Color.White.copy(alpha = 0.84f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )

            // Podium: 2nd | 1st (elevated) | 3rd — ZERO glowing circles around photos!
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
                        sheenPhase = phaseProvider,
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
                        sheenPhase = phaseProvider,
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
                        sheenPhase = phaseProvider,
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
                            Text("$rank", color = Color.White.copy(alpha = 0.72f), fontWeight = FontWeight.Black, modifier = Modifier.width(22.dp))
                            FriendAvatar(p.displayName, p.avatarUrl, size = 38.dp)
                            Text(p.displayName, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
                        Text(stringResource(R.string.wrapped_party_affinity), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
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
                                .background(Brush.horizontalGradient(listOf(RibbonPurple, Color(0xFFFF2E93), Color(0xFFFFD23F)))),
                        )
                    }
                }
            }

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
            Spacer(Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.activePartyId != null && !state.activePartyFinished) {
                OutlinedButton(
                    onClick = onFinishParty,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    modifier = Modifier.height(50.dp),
                ) {
                    Text(stringResource(R.string.wrapped_party_finish), fontWeight = FontWeight.Bold)
                }
            }
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f).height(50.dp),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.wrapped_party_share), fontWeight = FontWeight.Black, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Top 3 podium slot:
 * - NO glowing ring around the circular profile photo.
 * - Bicolor V-shaped ribbon/collar (#3B1D8E -> #1E1B4B) emerging behind the portrait edges.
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
            // 1. V-shaped purple-blue ribbon/collar + hanging metallic medal drawn behind photo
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
                drawPath(ribbonLeftPath, color = Color.White.copy(alpha = 0.18f), style = Stroke(width = 1.dp.toPx()))
                drawPath(ribbonRightPath, color = Color.White.copy(alpha = 0.18f), style = Stroke(width = 1.dp.toPx()))

                val medCy = knotY + medR + 3.dp.toPx()
                drawCircle(
                    color = medalPalette[1],
                    radius = 4.5.dp.toPx(),
                    center = Offset(cx, knotY + 2.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.42f),
                    radius = medR * 1.03f,
                    center = Offset(cx, medCy + 2.5.dp.toPx()),
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = medalPalette,
                        start = Offset(cx - medR, medCy - medR),
                        end = Offset(cx + medR, medCy + medR),
                    ),
                    radius = medR,
                    center = Offset(cx, medCy),
                )
                drawCircle(color = Color.White.copy(alpha = 0.48f), radius = medR * 0.84f, center = Offset(cx, medCy), style = Stroke(width = 1.2.dp.toPx()))
                drawCircle(color = emblemTint.copy(alpha = 0.35f), radius = medR * 0.78f, center = Offset(cx, medCy), style = Stroke(width = 1.dp.toPx()))

                val embW = medR * 1.05f
                val embH = medR * 0.96f
                val embLeft = cx - embW * 0.5f
                val strokeW = embW * 0.092f
                for (i in barHeights.indices) {
                    val bx = embLeft + embW * barXs[i]
                    val bh = (embH * barHeights[i]) * 0.5f
                    drawLine(Color.White.copy(alpha = 0.36f), Offset(bx, medCy - bh + 1f), Offset(bx, medCy + bh + 1f), strokeWidth = strokeW, cap = StrokeCap.Round)
                    drawLine(emblemTint.copy(alpha = 0.88f), Offset(bx, medCy - bh), Offset(bx, medCy + bh), strokeWidth = strokeW, cap = StrokeCap.Round)
                }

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
        Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
        if (items.isEmpty()) {
            Text(emptyText, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.take(8).forEach { item ->
                    Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.14f)) {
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

        // V-shaped ribbon behind photo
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

        // Avatar circle on top (no glow ring)
        val avatar = avatars[person.id]
        path.reset()
        path.addCircle(cx, cy, avR, AndroidPath.Direction.CW)
        c.save()
        c.clipPath(path)
        if (avatar != null) {
            c.drawBitmap(avatar, null, RectF(cx - avR, cy - avR, cx + avR, cy + avR), p)
        } else {
            p.shader = null
            p.color = 0xFF3B1D8E.toInt()
            c.drawRect(cx - avR, cy - avR, cx + avR, cy + avR, p)
            titlePaint.textSize = avR * 0.62f
            c.drawText(artistInitials(person.displayName), cx, cy + avR * 0.22f, titlePaint)
        }
        c.restore()

        val medCy = knotY + medR + 8f
        val (c1, c2, emb) = when (idx) {
            0 -> Triple(0xFFFFF3B0.toInt(), 0xFFD97706.toInt(), 0xFF6B3E00.toInt())
            1 -> Triple(0xFFFFFFFF.toInt(), 0xFF64748B.toInt(), 0xFF334155.toInt())
            else -> Triple(0xFFFED7AA.toInt(), 0xFF9A3412.toInt(), 0xFF4A1D08.toInt())
        }
        p.shader = LinearGradient(cx - medR, medCy - medR, cx + medR, medCy + medR, c1, c2, Shader.TileMode.CLAMP)
        c.drawCircle(cx, medCy, medR, p)
        p.shader = null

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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun WrappedPartyShareBottomSheet(
    onDismissRequest: () -> Unit,
    onShareVideo: () -> Unit,
    onShareLink: () -> Unit,
    onSharePoster: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = Color(0xFF141326),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Condividi Wrapped Party",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                color = Color.White,
            )
            Text(
                text = "Scegli il formato che preferisci per condividere il tuo Wrapped Party:",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
            )

            // Option 1: Video 9:16
            androidx.compose.material3.Surface(
                onClick = {
                    onDismissRequest()
                    onShareVideo()
                },
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF242240),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFFFF2E93), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Video Storia Animato (9:16 MP4)", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                        Text("Ideale per Instagram Stories, TikTok, WhatsApp e Telegram. Audio dal ritornello!", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            // Option 2: Link
            androidx.compose.material3.Surface(
                onClick = {
                    onDismissRequest()
                    onShareLink()
                },
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF242240),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF00E5FF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.Black)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Link Wrapped Party", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                        Text("Invia il link web per far accedere direttamente i tuoi amici", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            // Option 3: Poster Image
            androidx.compose.material3.Surface(
                onClick = {
                    onDismissRequest()
                    onSharePoster()
                },
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF242240),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFFFFD23F), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.Black)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Immagine Poster (PNG)", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                        Text("Immagine statica ad alta risoluzione con podio e affinità", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
