package com.gabribu.spitify.data.backup

import android.content.Context
import android.os.Build
import android.util.Log
import com.gabribu.spitify.data.friends.FriendsRepository
import com.gabribu.spitify.data.friends.decodeStringList
import com.gabribu.spitify.data.jam.JamRepository
import com.gabribu.spitify.data.local.SettingsPreferences
import com.gabribu.spitify.data.local.db.SavedPlaylistDao
import com.gabribu.spitify.data.music.InnerTubeMusicApi
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.data.scrobbler.ExtraScrobblerPreferences
import com.gabribu.spitify.data.scrobbler.ExtraService
import com.gabribu.spitify.data.spotify.SpotifyPreferences
import com.gabribu.spitify.data.ytmusic.YtMusicAuthManager
import com.gabribu.spitify.playback.remote.DesktopRemoteClient
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class UnifiedAutoBackupStatus(
    val autoBackupEnabled: Boolean = false,
    val isBackingUp: Boolean = false,
    val lastBackupAtMs: Long = 0L,
    val accountName: String = "",
    val accountHandle: String = "",
    val avatarUrl: String? = null,
    val youtubeConnected: Boolean = false,
    val spotifyConnected: Boolean = false,
    val listenBrainzConnected: Boolean = false,
    val listenBrainzUsername: String = "",
    val backupSizeBytes: Long = 0L,
)

/**
 * Coordinates automatic, silent cross-device account backup (profile photo, display name,
 * connected services state, playlists/liked songs, friends, Jam rooms, listening stats, and
 * settings) as soon as the user connects YouTube Music, and pushes fresh snapshots over LAN
 * to a connected Spitify Desktop client.
 *
 * Strictly privacy-safe: never exports private email addresses or raw auth cookies in plain LAN JSON.
 */
@Singleton
class UnifiedAccountBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appScope: CoroutineScope,
    private val ytAuthManager: YtMusicAuthManager,
    private val spotifyPreferences: SpotifyPreferences,
    private val extraScrobblerPreferences: ExtraScrobblerPreferences,
    private val friendsRepository: FriendsRepository,
    private val jamRepository: JamRepository,
    private val localStatsRepository: LocalStatsRepository,
    private val savedPlaylistDao: SavedPlaylistDao,
    private val settingsPreferences: SettingsPreferences,
    private val innerTube: dagger.Lazy<InnerTubeMusicApi>,
    private val desktopRemoteClient: dagger.Lazy<DesktopRemoteClient>,
    private val musicPlayer: dagger.Lazy<com.gabribu.spitify.playback.MusicPlayer>,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val backupFile: File
        get() = File(context.filesDir, BACKUP_FILE_NAME)

    private val backupMutex = Mutex()
    @Volatile
    private var started = false

    private val _status = MutableStateFlow(loadInitialStatus())
    val status: StateFlow<UnifiedAutoBackupStatus> = _status.asStateFlow()

    private fun loadInitialStatus(): UnifiedAutoBackupStatus {
        val file = backupFile
        val explicitlyDisabled = prefs.getBoolean(KEY_USER_DISABLED_AUTO, false)
        val autoEnabled = if (explicitlyDisabled) false else prefs.getBoolean(KEY_AUTO_ENABLED, true)
        return UnifiedAutoBackupStatus(
            autoBackupEnabled = autoEnabled,
            lastBackupAtMs = prefs.getLong(KEY_LAST_BACKUP_MS, 0L),
            accountName = prefs.getString(KEY_ACCOUNT_NAME, "").orEmpty(),
            accountHandle = prefs.getString(KEY_ACCOUNT_HANDLE, "").orEmpty(),
            avatarUrl = prefs.getString(KEY_AVATAR_URL, null)?.takeIf { it.isNotBlank() },
            backupSizeBytes = if (file.exists()) file.length() else 0L,
        )
    }

    fun start() {
        if (started) return
        started = true

        // 1. Observe YouTube Music connection: enrich real photoUrl/displayName if missing
        //    and automatically enable silent backup on login.
        appScope.launch(Dispatchers.IO) {
            try {
                ytAuthManager.awaitLoadedConnection()
                ytAuthManager.connection.collect { yt ->
                    if (yt.isConnected) {
                        var accountName = yt.accountName
                        var accountHandle = yt.channelHandle.orEmpty()
                        var photoUrl = yt.photoUrl

                        // Backfill photo/name for existing sessions where account_menu wasn't cached yet.
                        if (photoUrl.isNullOrBlank() || accountName.isBlank()) {
                            val fetched = runCatching { innerTube.get().fetchAccountInfo() }.getOrNull()
                            if (fetched != null) {
                                accountName = fetched.accountName.ifBlank { accountName }
                                accountHandle = fetched.channelHandle?.ifBlank { accountHandle } ?: accountHandle
                                photoUrl = fetched.photoUrl?.takeIf { it.isNotBlank() } ?: photoUrl
                                ytAuthManager.updateAccountIdentity(accountName, accountHandle.ifBlank { null }, photoUrl)
                            }
                        }

                        // Sync Jam/Wrapped display name automatically when still unset/default.
                        if (accountName.isNotBlank()) {
                            runCatching {
                                val current = settingsPreferences.settings.first().jamDisplayName
                                if (current.isBlank() || current == "Listener" || current == "Tu") {
                                    settingsPreferences.setJamDisplayName(accountName)
                                }
                            }
                        }

                        // Auto-activate backup upon YouTube Music sign-in unless user explicitly turned it off later.
                        val explicitlyDisabled = prefs.getBoolean(KEY_USER_DISABLED_AUTO, false)
                        val enableAuto = !explicitlyDisabled
                        if (enableAuto && !prefs.getBoolean(KEY_AUTO_ENABLED, false)) {
                            prefs.edit().putBoolean(KEY_AUTO_ENABLED, true).apply()
                        }

                        _status.update {
                            it.copy(
                                autoBackupEnabled = enableAuto,
                                youtubeConnected = true,
                                accountName = accountName.ifBlank { it.accountName },
                                accountHandle = accountHandle.ifBlank { it.accountHandle },
                                avatarUrl = photoUrl?.takeIf { u -> u.isNotBlank() } ?: it.avatarUrl,
                            )
                        }

                        if (enableAuto) {
                            performBackupNow("yt_connected")
                        }
                    } else {
                        _status.update { it.copy(youtubeConnected = false) }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Log.w(TAG, "YouTube account observer stopped", e)
            }
        }

        // 2. Observe Spotify & ListenBrainz connectors and keep snapshot + Desktop in sync.
        appScope.launch(Dispatchers.IO) {
            try {
                combine(
                    spotifyPreferences.isConnected,
                    extraScrobblerPreferences.account(ExtraService.LISTENBRAINZ),
                ) { spotifyOn, lbAccount ->
                    Triple(spotifyOn, lbAccount.connected, lbAccount.user)
                }.distinctUntilChanged().collect { (spotifyOn, lbConnected, lbUser) ->
                    _status.update {
                        it.copy(
                            spotifyConnected = spotifyOn,
                            listenBrainzConnected = lbConnected,
                            listenBrainzUsername = lbUser,
                        )
                    }
                    if (_status.value.autoBackupEnabled) {
                        performBackupNow("connector_changed")
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Log.w(TAG, "Connector observer stopped", e)
            }
        }

        // 3. Observe track/player state for silent background backup.
        appScope.launch(Dispatchers.IO) {
            try {
                musicPlayer.get().state
                    .map { Pair(it.current?.videoId to it.current?.title, it.positionMs / 10000L) }
                    .distinctUntilChanged()
                    .collect {
                        if (_status.value.autoBackupEnabled) {
                            performBackupNow("track_state_changed")
                        }
                    }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
            }
        }

        // 4. Push latest unified backup immediately whenever Desktop connects over LAN WebSocket.
        appScope.launch(Dispatchers.IO) {
            try {
                desktopRemoteClient.get().state
                    .map { it.connected }
                    .distinctUntilChanged()
                    .collect { connected ->
                        if (connected) {
                            pushLatestToDesktop()
                        }
                    }
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                Log.w(TAG, "Desktop remote push observer stopped", e)
            }
        }

        // 5. Silent periodic backup every 15 minutes while auto-backup is active.
        appScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(PERIODIC_INTERVAL_MS)
                if (_status.value.autoBackupEnabled && ytAuthManager.connection.value.isConnected) {
                    performBackupNow("periodic")
                }
            }
        }
    }

    /** Called right after YouTubeLoginViewModel completes sign-in. */
    fun onYouTubeMusicLoggedIn() {
        prefs.edit()
            .putBoolean(KEY_AUTO_ENABLED, true)
            .putBoolean(KEY_USER_DISABLED_AUTO, false)
            .apply()
        _status.update { it.copy(autoBackupEnabled = true, youtubeConnected = true) }
        appScope.launch(Dispatchers.IO) {
            performBackupNow("yt_login_hook")
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_AUTO_ENABLED, enabled)
            .putBoolean(KEY_USER_DISABLED_AUTO, !enabled)
            .apply()
        _status.update { it.copy(autoBackupEnabled = enabled) }
        if (enabled) {
            appScope.launch(Dispatchers.IO) {
                performBackupNow("manual_enable")
            }
        }
    }

    fun triggerBackupAsync(reason: String = "manual") {
        appScope.launch(Dispatchers.IO) {
            performBackupNow(reason)
        }
    }

    suspend fun performBackupNow(reason: String = "manual"): JSONObject? = withContext(Dispatchers.IO) {
        backupMutex.withLock {
            _status.update { it.copy(isBackingUp = true) }
            try {
                val payload = buildSyncPayloadJson()
                val raw = payload.toString()
                val tmp = File(context.filesDir, "$BACKUP_FILE_NAME.tmp")
                tmp.writeText(raw, Charsets.UTF_8)
                val dest = backupFile
                if (!tmp.renameTo(dest)) {
                    dest.writeText(raw, Charsets.UTF_8)
                    tmp.delete()
                }
                val now = payload.optLong("exportedAtMs", System.currentTimeMillis())
                val profile = payload.optJSONObject("profile")
                val name = profile?.optString("displayName").orEmpty()
                val handle = profile?.optString("handle").orEmpty()
                val avatar = profile?.optString("avatarUrl")?.takeIf { it.isNotBlank() }

                prefs.edit()
                    .putLong(KEY_LAST_BACKUP_MS, now)
                    .putString(KEY_ACCOUNT_NAME, name)
                    .putString(KEY_ACCOUNT_HANDLE, handle)
                    .putString(KEY_AVATAR_URL, avatar.orEmpty())
                    .apply()

                _status.update {
                    it.copy(
                        isBackingUp = false,
                        lastBackupAtMs = now,
                        accountName = name.ifBlank { it.accountName },
                        accountHandle = handle.ifBlank { it.accountHandle },
                        avatarUrl = avatar ?: it.avatarUrl,
                        backupSizeBytes = dest.length(),
                    )
                }

                pushPayloadToDesktopIfConnected(payload)
                Log.d(TAG, "Unified auto-backup completed ($reason), ${dest.length()} bytes")
                payload
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                _status.update { it.copy(isBackingUp = false) }
                null
            } catch (e: Exception) {
                Log.w(TAG, "Unified auto-backup failed ($reason)", e)
                _status.update { it.copy(isBackingUp = false) }
                null
            }
        }
    }

    suspend fun getLatestBackupJsonString(): String = withContext(Dispatchers.IO) {
        val fresh = performBackupNow("lan_pull")
        if (fresh != null) return@withContext fresh.toString()
        val existing = backupFile
        if (existing.exists()) {
            runCatching { existing.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?.let { return@withContext it }
        }
        buildSyncPayloadJson().toString()
    }

    private suspend fun pushLatestToDesktop() {
        val payload = performBackupNow("desktop_connected") ?: return
        pushPayloadToDesktopIfConnected(payload)
    }

    private fun pushPayloadToDesktopIfConnected(payload: JSONObject) {
        runCatching {
            val client = desktopRemoteClient.get()
            if (client.state.value.connected) {
                client.sendAccountBackup(payload)
            }
        }
    }

    private suspend fun buildSyncPayloadJson(): JSONObject {
        val now = System.currentTimeMillis()
        val yt = ytAuthManager.connection.value
        val spotifyOn = runCatching { spotifyPreferences.isConnected.first() }.getOrDefault(false)
        val lb = runCatching { extraScrobblerPreferences.current(ExtraService.LISTENBRAINZ) }.getOrNull()
        val settings = runCatching { settingsPreferences.settings.first() }.getOrNull()
        val localStats = runCatching { localStatsRepository.load() }.getOrNull()
        val friends = runCatching { friendsRepository.getAllFriends() }.getOrDefault(emptyList())
        val playlists = runCatching { savedPlaylistDao.getAll() }.getOrDefault(emptyList())
        val jamRooms = jamRepository.savedRooms.value

        val displayName = yt.accountName.takeIf { yt.isConnected && it.isNotBlank() }
            ?: settings?.jamDisplayName?.takeIf { it.isNotBlank() && it != "Listener" }
            ?: prefs.getString(KEY_ACCOUNT_NAME, "").orEmpty()
        val handle = yt.channelHandle?.takeIf { yt.isConnected && it.isNotBlank() }
            ?: prefs.getString(KEY_ACCOUNT_HANDLE, "").orEmpty()
        val avatarUrl = yt.photoUrl?.takeIf { yt.isConnected && it.isNotBlank() }
            ?: prefs.getString(KEY_AVATAR_URL, null)?.takeIf { it.isNotBlank() }

        val profileObj = JSONObject()
            .put("displayName", displayName)
            .put("handle", handle)
            .put("avatarUrl", avatarUrl ?: JSONObject.NULL)

        val connectorsObj = JSONObject()
            .put(
                "youtubeMusic",
                JSONObject()
                    .put("connected", yt.isConnected)
                    .put("username", displayName)
                    .put("handle", handle)
                    .put("avatarUrl", avatarUrl ?: JSONObject.NULL)
                    .put("syncedAtMs", now),
            )
            .put(
                "spotify",
                JSONObject()
                    .put("connected", spotifyOn)
                    .put("syncedAtMs", now),
            )
            .put(
                "listenBrainz",
                JSONObject()
                    .put("connected", lb?.connected == true)
                    .put("username", lb?.user.orEmpty())
                    .put("syncedAtMs", now),
            )

        val likedArray = JSONArray()
        val playlistsArray = JSONArray()
        for (pl in playlists.take(40)) {
            val parsedTracks = runCatching { JSONArray(pl.tracksJson) }.getOrNull()
            val trackCount = parsedTracks?.length() ?: 0
            playlistsArray.put(
                JSONObject()
                    .put("id", pl.id)
                    .put("title", pl.title)
                    .put("subtitle", pl.subtitle)
                    .put("mode", pl.mode)
                    .put("trackCount", trackCount),
            )
            if (pl.mode == "liked" && parsedTracks != null) {
                val limit = minOf(parsedTracks.length(), 150)
                for (i in 0 until limit) {
                    val row = parsedTracks.optJSONObject(i) ?: continue
                    val title = row.optString("name").ifBlank { row.optString("title") }
                    val artist = row.optString("artist")
                    if (title.isBlank()) continue
                    val rawUrl = row.optString("url")
                    val vid = extractVideoId(rawUrl) ?: row.optString("videoId")
                    likedArray.put(
                        JSONObject()
                            .put("videoId", vid)
                            .put("title", title)
                            .put("artist", artist)
                            .put("album", row.optString("album"))
                            .put("thumbnail", row.optString("image").ifBlank { row.optString("artworkUrl") })
                            .put("durationSeconds", (row.optLong("durationMs", 0L) / 1000L).toInt()),
                    )
                }
            }
        }

        val friendsArray = JSONArray()
        for (fr in friends.take(100)) {
            friendsArray.put(
                JSONObject()
                    .put("id", fr.id)
                    .put("username", fr.username)
                    .put("displayName", fr.displayName)
                    .put("avatarUrl", fr.avatarUrl ?: JSONObject.NULL)
                    .put("totalMinutes", fr.totalMinutes)
                    .put("topArtists", JSONArray(decodeStringList(fr.topArtistsJson)))
                    .put("topTracks", JSONArray(decodeStringList(fr.topTracksJson)))
                    .put("isPinned", fr.isPinned),
            )
        }

        val jamRoomsArray = JSONArray()
        for (rm in jamRooms.take(20)) {
            jamRoomsArray.put(
                JSONObject()
                    .put("code", rm.roomCode)
                    .put("name", rm.roomName.ifBlank { "Jam ${rm.roomCode}" })
                    .put("mode", rm.roomMode)
                    .put("participants", JSONArray(rm.participants))
                    .put("lastTrackTitle", rm.lastTrackTitle)
                    .put("lastTrackArtist", rm.lastTrackArtist)
                    .put("updatedAtMs", rm.updatedAtMs),
            )
        }

        val minutes = if (localStats != null) {
            (localStats.knownListeningMs / 60_000L).coerceAtLeast(localStats.stats.timerBaseSeconds / 60L)
        } else {
            0L
        }
        val topArtistsArr = JSONArray()
        localStats?.topArtists?.take(20)?.forEach { a ->
            topArtistsArr.put(
                JSONObject()
                    .put("name", a.name)
                    .put("playCount", a.playCount),
            )
        }
        val topTracksArr = JSONArray()
        localStats?.topTracks?.take(25)?.forEach { t ->
            topTracksArr.put(
                JSONObject()
                    .put("title", t.name)
                    .put("artist", t.artist)
                    .put("playCount", t.playCount)
                    .put("artworkUrl", t.artworkUrl ?: JSONObject.NULL),
            )
        }

        val statsObj = JSONObject()
            .put("totalMinutes", minutes)
            .put("topArtists", topArtistsArr)
            .put("topTracks", topTracksArr)

        val settingsObj = JSONObject()
            .put("liquidGlass", true)
            .put("crossfadeSeconds", settings?.crossfadeSeconds ?: 0)
            .put("gapless", true)

        val playerState = runCatching { musicPlayer.get().state.value }.getOrNull()
        val lastTrackObj = if (playerState?.current != null) {
            val cur = playerState.current
            val queueArray = JSONArray()
            playerState.queue.take(30).forEach { q ->
                queueArray.put(
                    JSONObject()
                        .put("title", q.title)
                        .put("artist", q.artist)
                        .put("album", q.album.orEmpty())
                        .put("artworkUrl", q.artworkUrl.orEmpty())
                        .put("videoId", q.videoId.orEmpty()),
                )
            }
            JSONObject()
                .put("title", cur.title)
                .put("artist", cur.artist)
                .put("album", cur.album.orEmpty())
                .put("artworkUrl", cur.artworkUrl.orEmpty())
                .put("videoId", cur.videoId.orEmpty())
                .put("positionMs", playerState.positionMs)
                .put("durationMs", playerState.durationMs)
                .put("queue", queueArray)
        } else {
            JSONObject.NULL
        }

        return JSONObject()
            .put("schemaVersion", 1)
            .put("exportedAtMs", now)
            .put("sourceDevice", Build.MODEL.takeIf { it.isNotBlank() } ?: "Android")
            .put("autoBackupEnabled", _status.value.autoBackupEnabled)
            .put("profile", profileObj)
            .put("connectors", connectorsObj)
            .put("likedTracks", likedArray)
            .put("playlists", playlistsArray)
            .put("friends", friendsArray)
            .put("jamRooms", jamRoomsArray)
            .put("stats", statsObj)
            .put("settings", settingsObj)
            .put("lastPlayedTrack", lastTrackObj)
    }

    suspend fun applyAccountBackupPayload(payload: JSONObject) = withContext(Dispatchers.IO) {
        val lastTrack = payload.optJSONObject("lastPlayedTrack")
        if (lastTrack != null) {
            val title = lastTrack.optString("title")
            val artist = lastTrack.optString("artist")
            val vid = lastTrack.optString("videoId")
            val posMs = lastTrack.optLong("positionMs", 0L)
            if (title.isNotBlank()) {
                val mp = musicPlayer.get()
                if (mp.state.value.current == null) {
                    val track = com.gabribu.spitify.playback.PlayableTrack(
                        title = title,
                        artist = artist,
                        album = lastTrack.optString("album").takeIf { it.isNotBlank() },
                        artworkUrl = lastTrack.optString("artworkUrl").takeIf { it.isNotBlank() },
                        videoId = vid.takeIf { it.isNotBlank() },
                    )
                    withContext(Dispatchers.Main) {
                        mp.play(track, startPositionMs = posMs, playWhenReady = false)
                    }
                }
            }
        }
    }

    private fun extractVideoId(url: String): String? {
        if (url.isBlank()) return null
        val vParam = Regex("[?&]v=([A-Za-z0-9_-]{11})").find(url)?.groupValues?.getOrNull(1)
        if (!vParam.isNullOrBlank()) return vParam
        val short = Regex("youtu\\.be/([A-Za-z0-9_-]{11})").find(url)?.groupValues?.getOrNull(1)
        if (!short.isNullOrBlank()) return short
        return null
    }

    companion object {
        private const val TAG = "UnifiedAutoBackup"
        private const val PREFS_NAME = "spitify_auto_backup_meta"
        private const val BACKUP_FILE_NAME = "spitify_unified_auto_backup.json"
        private const val KEY_AUTO_ENABLED = "auto_backup_enabled"
        private const val KEY_USER_DISABLED_AUTO = "user_disabled_auto_backup"
        private const val KEY_LAST_BACKUP_MS = "last_backup_ms"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_ACCOUNT_HANDLE = "account_handle"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L
    }
}
