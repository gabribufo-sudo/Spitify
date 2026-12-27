package com.gabribu.spitify.data.friends

import android.net.Uri
import com.gabribu.spitify.data.local.SettingsPreferences
import com.gabribu.spitify.data.repository.HomeRepository
import com.gabribu.spitify.data.repository.LocalStatsRepository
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
) {
    val friends: Flow<List<SpitifyFriendEntity>> = friendDao.observeAll()

    private val _incomingInvite = MutableSharedFlow<SpitifyFriendEntity>(extraBufferCapacity = 4)
    val incomingInvite: SharedFlow<SpitifyFriendEntity> = _incomingInvite.asSharedFlow()

    suspend fun getAllFriends(): List<SpitifyFriendEntity> = friendDao.getAll()

    suspend fun loadSelfSnapshot(): SelfWrappedSnapshot = withContext(Dispatchers.IO) {
        val settings = settingsPreferences.settings.first()
        val local = localStatsRepository.load()
        val minutes = (local.knownListeningMs / 60_000L).coerceAtLeast(
            local.stats.timerBaseSeconds / 60L,
        )
        val topArtists = local.topArtists.take(10).map { it.name }.filter { it.isNotBlank() }
        val topTracks = local.topTracks.take(10).map { "${it.name} • ${it.artist}" }.filter { it.isNotBlank() }
        val name = settings.jamDisplayName.ifBlank { "Tu" }
        SelfWrappedSnapshot(
            username = normalizeFriendId(name),
            displayName = name,
            totalMinutes = minutes,
            topArtists = topArtists,
            topTracks = topTracks,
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

    suspend fun addFromNearby(peer: NearbyFriendPeer): SpitifyFriendEntity {
        val entity = SpitifyFriendEntity(
            id = peer.id,
            username = peer.username,
            displayName = peer.displayName,
            source = "nearby",
            totalMinutes = peer.totalMinutes,
            addedAtMillis = System.currentTimeMillis(),
        )
        friendDao.upsert(entity)
        return entity
    }

    /**
     * Adds a friend from an invite URL, email, or username. If it looks like a Last.fm
     * username (no '@'), tries enriching real top artists/tracks from HomeRepository.
     */
    suspend fun addByQuery(rawQuery: String): Result<SpitifyFriendEntity> = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Inserisci un nome utente, email o link."))

        FriendInviteCodec.parseTextInput(trimmed)?.let { parsed ->
            friendDao.upsert(parsed)
            return@withContext Result.success(parsed)
        }

        val isEmail = trimmed.contains("@") && trimmed.contains(".") && !trimmed.startsWith("@")
        val cleanHandle = trimmed.removePrefix("@").trim()
        val display = if (isEmail) cleanHandle.substringBefore("@").replaceFirstChar { it.uppercase() } else cleanHandle
        var minutes = 0L
        var topArtists: List<String> = emptyList()
        var topTracks: List<String> = emptyList()

        if (!isEmail) {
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
        }

        val entity = SpitifyFriendEntity(
            id = normalizeFriendId(if (isEmail) cleanHandle else cleanHandle),
            username = if (isEmail) cleanHandle.substringBefore("@") else cleanHandle,
            displayName = display,
            email = if (isEmail) cleanHandle else "",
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
