package com.gabribu.spitify.data.friends

import android.net.Uri
import com.gabribu.spitify.data.local.SettingsPreferences
import com.gabribu.spitify.data.repository.HomeRepository
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.data.ytmusic.YtMusicAuthManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class SelfWrappedSnapshot(
    val username: String,
    val displayName: String,
    val totalMinutes: Long,
    val topArtists: List<String>,
    val topTracks: List<String>,
    val avatarUrl: String? = null,
)

@Singleton
class FriendsRepository @Inject constructor(
    private val friendDao: SpitifyFriendDao,
    private val localStatsRepository: LocalStatsRepository,
    private val homeRepository: HomeRepository,
    private val settingsPreferences: SettingsPreferences,
    private val ytAuthManager: YtMusicAuthManager,
    private val profileImagePreferences: com.gabribu.spitify.data.local.ProfileImagePreferences,
) {
    val friends: Flow<List<SpitifyFriendEntity>> = friendDao.observeAll()

    private val _incomingInvite = MutableSharedFlow<SpitifyFriendEntity>(extraBufferCapacity = 4)
    val incomingInvite: SharedFlow<SpitifyFriendEntity> = _incomingInvite.asSharedFlow()

    suspend fun getAllFriends(): List<SpitifyFriendEntity> = friendDao.getAll()

    suspend fun loadSelfSnapshot(): SelfWrappedSnapshot = withContext(Dispatchers.IO) {
        val settings = settingsPreferences.settings.first()
        val yt = ytAuthManager.connection.value
        val local = localStatsRepository.load()
        val minutes = (local.knownListeningMs / 60_000L).coerceAtLeast(
            local.stats.timerBaseSeconds / 60L,
        )
        val topArtists = local.topArtists.take(10).map { it.name }.filter { it.isNotBlank() }
        val topTracks = local.topTracks.take(10).map { "${it.name} • ${it.artist}" }.filter { it.isNotBlank() }
        val ytName = yt.accountName.takeIf { yt.isConnected && it.isNotBlank() }
        val name = ytName ?: settings.jamDisplayName.takeIf { it.isNotBlank() && it != "Listener" } ?: "Tu"
        val customImage = profileImagePreferences.image.first()
        val avatarUrl = customImage ?: yt.photoUrl?.takeIf { yt.isConnected && it.isNotBlank() }
        SelfWrappedSnapshot(
            username = normalizeFriendId(yt.channelHandle?.removePrefix("@")?.takeIf { yt.isConnected && it.isNotBlank() } ?: name),
            displayName = name,
            totalMinutes = minutes,
            topArtists = topArtists,
            topTracks = topTracks,
            avatarUrl = avatarUrl,
        )
    }

    suspend fun buildMyInviteLink(): String {
        val self = loadSelfSnapshot()
        return FriendInviteCodec.buildDeepLink(
            username = self.username,
            displayName = self.displayName,
            totalMinutes = self.totalMinutes,
            topArtists = self.topArtists,
            topTracks = self.topTracks,
            avatarUrl = self.avatarUrl,
        )
    }

    suspend fun addFromUri(uri: Uri): SpitifyFriendEntity? {
        val entity = FriendInviteCodec.parseUri(uri) ?: return null
        friendDao.upsert(entity)
        _incomingInvite.emit(entity)
        return entity
    }

    suspend fun setSelfDisplayName(name: String) {
        val clean = name.trim()
        if (clean.isNotEmpty()) {
            settingsPreferences.setJamDisplayName(clean)
        }
    }

    /**
     * Adds a friend strictly from an invite URL or @username (zero private emails collected).
     * Tries enriching real top artists/tracks from HomeRepository when a handle is supplied.
     */
    suspend fun addByQuery(rawQuery: String): Result<SpitifyFriendEntity> = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Inserisci un nome utente (@utente) o un link invito."))
        }

        FriendInviteCodec.parseTextInput(trimmed)?.let { parsed ->
            val sanitized = parsed.copy(email = "")
            friendDao.upsert(sanitized)
            return@withContext Result.success(sanitized)
        }

        val looksLikeEmail = trimmed.contains("@") && trimmed.contains(".") && !trimmed.startsWith("@")
        if (looksLikeEmail) {
            return@withContext Result.failure(
                IllegalArgumentException("Per la tua privacy usa solo @username o link invito Spitify (niente email private)."),
            )
        }

        val cleanHandle = trimmed.removePrefix("@").trim()
        val display = cleanHandle
        var minutes = 0L
        var topArtists: List<String> = emptyList()
        var topTracks: List<String> = emptyList()

        runCatching {
            val artists = homeRepository.fetchTopArtistsForPeriod("12month", limit = 10, username = cleanHandle).getOrNull().orEmpty()
            val tracks = homeRepository.fetchTopTracksForPeriod("12month", limit = 10, username = cleanHandle).getOrNull().orEmpty()
            if (artists.isNotEmpty() || tracks.isNotEmpty()) {
                topArtists = artists.map { it.name }.filter { it.isNotBlank() }
                topTracks = tracks.map { "${it.name} • ${it.artist}" }.filter { it.isNotBlank() }
                val plays = tracks.sumOf { it.playCount.toLong() }.coerceAtLeast(artists.sumOf { it.playCount })
                minutes = (plays * 3.5).toLong()
            }
        }

        val entity = SpitifyFriendEntity(
            id = normalizeFriendId(cleanHandle),
            username = cleanHandle,
            displayName = display,
            email = "",
            source = "search",
            totalMinutes = minutes,
            topTracksJson = encodeStringList(topTracks),
            topArtistsJson = encodeStringList(topArtists),
            addedAtMillis = System.currentTimeMillis(),
        )
        friendDao.upsert(entity)
        Result.success(entity)
    }

    suspend fun togglePinned(friend: SpitifyFriendEntity) {
        friendDao.setPinned(friend.id, !friend.isPinned)
    }

    suspend fun remove(id: String) {
        friendDao.deleteById(id)
    }
}
