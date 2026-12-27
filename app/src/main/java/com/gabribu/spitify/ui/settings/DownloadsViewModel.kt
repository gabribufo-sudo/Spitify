package com.gabribu.spitify.ui.settings

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gabribu.spitify.data.download.TrackDownloadManager
import com.gabribu.spitify.data.local.db.DownloadedTrackDao
import com.gabribu.spitify.data.local.db.DownloadedTrackEntity
import com.gabribu.spitify.data.network.NetworkMonitor
import com.gabribu.spitify.playback.MusicPlayer
import com.gabribu.spitify.playback.PlayableTrack
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.math.abs

private fun <T> Flow<T>.withDownloadsFallback(fallback: T): Flow<T> =
    catch { error ->
        android.util.Log.e("DownloadsViewModel", "Downloads storage unavailable", error)
        emit(fallback)
    }

fun DownloadedTrackEntity.toPlayableTrack(): PlayableTrack {
    val bestUrl = when {
        filePath.startsWith("/") && java.io.File(filePath).let { it.exists() && it.canRead() } -> filePath
        !mediaStoreUri.isNullOrBlank() -> mediaStoreUri
        else -> filePath
    }
    val mime = when {
        filePath.endsWith(".flac", ignoreCase = true) || formatBadge.contains("FLAC") -> "audio/flac"
        filePath.endsWith(".m4a", ignoreCase = true) || filePath.endsWith(".mp4", ignoreCase = true) || formatBadge.contains("M4A") -> "audio/mp4"
        filePath.endsWith(".opus", ignoreCase = true) || formatBadge.contains("OPUS") -> "audio/ogg"
        filePath.endsWith(".ogg", ignoreCase = true) || formatBadge.contains("OGG") -> "audio/ogg"
        filePath.endsWith(".wav", ignoreCase = true) || formatBadge.contains("WAV") -> "audio/wav"
        filePath.endsWith(".aac", ignoreCase = true) || formatBadge.contains("AAC") -> "audio/aac"
        filePath.endsWith(".mp3", ignoreCase = true) || formatBadge.contains("MP3") -> "audio/mpeg"
        else -> "audio/mpeg"
    }
    return PlayableTrack(
        title = title,
        artist = artist,
        album = album.takeIf { it.isNotBlank() },
        artworkUrl = artworkUrl,
        playbackUrl = bestUrl,
        playbackMimeType = mime,
        durationMs = durationMs.takeIf { it > 0L },
    )
}

data class DownloadedArtist(
    val name: String,
    val tracks: List<DownloadedTrackEntity>,
    val albumCount: Int,
    val artworkUrl: String?,
    val totalSizeBytes: Long,
)

data class DownloadedAlbum(
    val title: String,
    val artist: String,
    val tracks: List<DownloadedTrackEntity>,
    val artworkUrl: String?,
    val totalSizeBytes: Long,
    val totalDurationMs: Long,
)

enum class SongSortOption(val id: String, val label: String) {
    RECENT("recent", "Recently Added"),
    OLDEST("oldest", "Oldest First"),
    TITLE_AZ("title_az", "Title (A-Z)"),
    ARTIST_AZ("artist_az", "Artist (A-Z)"),
    SIZE_DESC("size_desc", "File Size");

    companion object {
        fun fromId(id: String?): SongSortOption = entries.firstOrNull { it.id == id } ?: RECENT
    }
}

enum class ArtistSortOption(val id: String, val label: String) {
    NAME_AZ("name_az", "Name (A-Z)"),
    MOST_SONGS("most_songs", "Most Songs"),
    STORAGE_SIZE("storage_size", "Storage Size");

    companion object {
        fun fromId(id: String?): ArtistSortOption = entries.firstOrNull { it.id == id } ?: NAME_AZ
    }
}

enum class AlbumSortOption(val id: String, val label: String) {
    TITLE_AZ("title_az", "Title (A-Z)"),
    ARTIST_AZ("artist_az", "Artist (A-Z)"),
    MOST_TRACKS("most_tracks", "Most Tracks"),
    RECENT("recent", "Recently Added");

    companion object {
        fun fromId(id: String?): AlbumSortOption = entries.firstOrNull { it.id == id } ?: TITLE_AZ
    }
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadedTrackDao: DownloadedTrackDao,
    private val downloadManager: TrackDownloadManager,
    private val musicPlayer: MusicPlayer,
    private val settingsPreferences: com.gabribu.spitify.data.local.SettingsPreferences,
    private val networkMonitor: NetworkMonitor,
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    sealed interface DeleteEvent {
        /** Android needs the user to approve deleting a file the app doesn't own. */
        class NeedsConsent(val track: DownloadedTrackEntity, val request: android.content.IntentSender) : DeleteEvent

        object Failed : DeleteEvent
    }

    private val _deleteEvents = MutableSharedFlow<DeleteEvent>(extraBufferCapacity = 4)
    val deleteEvents: SharedFlow<DeleteEvent> = _deleteEvents.asSharedFlow()

    val downloadedTracks: StateFlow<List<DownloadedTrackEntity>> =
        downloadedTrackDao.getAll().withDownloadsFallback(emptyList()).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )

    private val _deviceAudioTracks = MutableStateFlow<List<DownloadedTrackEntity>>(emptyList())
    private val _hasAudioPermission = MutableStateFlow(checkDeviceAudioPermission())
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    /**
     * Combined list of app downloads (Room) + all audio tracks discovered on the device
     * (MediaStore.Audio and Music/Download/Spitify directories), deduplicated by path/URI.
     */
    val allDownloadedTracks: StateFlow<List<DownloadedTrackEntity>> =
        combine(downloadedTracks, _deviceAudioTracks) { appTracks, deviceTracks ->
            val seenPaths = HashSet<String>(appTracks.size + deviceTracks.size)
            val seenUris = HashSet<String>(appTracks.size + deviceTracks.size)
            val seenKeys = HashSet<String>(appTracks.size + deviceTracks.size)
            val merged = ArrayList<DownloadedTrackEntity>(appTracks.size + deviceTracks.size)

            appTracks.forEach { t ->
                merged += t
                if (t.filePath.isNotBlank()) seenPaths += t.filePath.lowercase()
                if (!t.mediaStoreUri.isNullOrBlank()) seenUris += t.mediaStoreUri
                seenKeys += "${t.title.trim().lowercase()}|${t.artist.trim().lowercase()}|${t.fileSizeBytes}"
            }
            deviceTracks.forEach { d ->
                val normPath = d.filePath.lowercase()
                val key = "${d.title.trim().lowercase()}|${d.artist.trim().lowercase()}|${d.fileSizeBytes}"
                val dup = (normPath.isNotBlank() && normPath in seenPaths) ||
                    (!d.mediaStoreUri.isNullOrBlank() && d.mediaStoreUri in seenUris) ||
                    key in seenKeys
                if (!dup) {
                    merged += d
                    if (normPath.isNotBlank()) seenPaths += normPath
                    if (!d.mediaStoreUri.isNullOrBlank()) seenUris += d.mediaStoreUri
                    seenKeys += key
                }
            }
            merged.sortedByDescending { it.downloadedAtMillis }
        }.flowOn(Dispatchers.Default).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )

    val allTotalBytes: StateFlow<Long> = allDownloadedTracks
        .map { list -> list.sumOf { it.fileSizeBytes.coerceAtLeast(0L) } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun checkDeviceAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, requiredAudioPermission()) == PackageManager.PERMISSION_GRANTED

    fun refreshDeviceDownloads() {
        _hasAudioPermission.value = checkDeviceAudioPermission()
        launchDownloadAction("scan device downloads") {
            val discovered = withContext(Dispatchers.IO) { scanDeviceAudioFiles() }
            _deviceAudioTracks.value = discovered
        }
    }

    private fun scanDeviceAudioFiles(): List<DownloadedTrackEntity> {
        val results = LinkedHashMap<String, DownloadedTrackEntity>()
        val supportedExts = setOf("mp3", "flac", "m4a", "mp4", "opus", "ogg", "wav", "aac", "alac", "aiff", "webm")

        fun badgeFromNameOrMime(name: String, mime: String?): Pair<String, Boolean> {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when {
                ext == "flac" || mime?.contains("flac", true) == true -> "FLAC" to true
                ext == "wav" || mime?.contains("wav", true) == true -> "WAV" to true
                ext == "alac" || ext == "aiff" -> ext.uppercase() to true
                ext == "m4a" || ext == "mp4" || mime?.contains("mp4", true) == true -> "M4A" to false
                ext == "opus" || mime?.contains("opus", true) == true -> "OPUS" to false
                ext == "ogg" || mime?.contains("ogg", true) == true -> "OGG" to false
                ext == "aac" || mime?.contains("aac", true) == true -> "AAC" to false
                ext == "mp3" || mime?.contains("mpeg", true) == true -> "MP3" to false
                ext.isNotBlank() -> ext.uppercase() to false
                else -> "AUDIO" to false
            }
        }

        // 1) MediaStore.Audio scan (discovers Music, Download, Spitify & all local audio tracks)
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.IS_MUSIC,
            MediaStore.Audio.Media.IS_RINGTONE,
            MediaStore.Audio.Media.IS_ALARM,
            MediaStore.Audio.Media.IS_NOTIFICATION,
            @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection += MediaStore.Audio.Media.RELATIVE_PATH
        }

        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                null,
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )?.use { c ->
                val idxId = c.getColumnIndex(MediaStore.Audio.Media._ID)
                val idxName = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val idxTitle = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val idxArtist = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val idxAlbum = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val idxDur = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val idxSize = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val idxAlbumId = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val idxMime = c.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val idxDate = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val idxMusic = c.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
                val idxRing = c.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
                val idxAlarm = c.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
                val idxNotif = c.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
                @Suppress("DEPRECATION")
                val idxData = c.getColumnIndex(MediaStore.Audio.Media.DATA)
                val idxRel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                while (c.moveToNext()) {
                    val mediaId = if (idxId >= 0) c.getLong(idxId) else continue
                    if (idxRing >= 0 && c.getInt(idxRing) != 0) continue
                    if (idxAlarm >= 0 && c.getInt(idxAlarm) != 0) continue
                    if (idxNotif >= 0 && c.getInt(idxNotif) != 0) continue

                    val sizeBytes = if (idxSize >= 0 && !c.isNull(idxSize)) c.getLong(idxSize) else 0L
                    val durationMs = if (idxDur >= 0 && !c.isNull(idxDur)) c.getLong(idxDur) else 0L
                    val dataPath = if (idxData >= 0) c.getString(idxData)?.takeIf { it.isNotBlank() } else null
                    val relPath = if (idxRel >= 0) c.getString(idxRel).orEmpty() else ""
                    val displayName = (if (idxName >= 0) c.getString(idxName) else null)
                        ?: dataPath?.substringAfterLast('/')
                        ?: continue
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    if (ext.isNotBlank() && ext !in supportedExts) continue

                    val isMusic = idxMusic < 0 || c.isNull(idxMusic) || c.getInt(idxMusic) != 0
                    val inMusicOrDownloads = relPath.contains("Music", ignoreCase = true) ||
                        relPath.contains("Download", ignoreCase = true) ||
                        relPath.contains("Spitify", ignoreCase = true) ||
                        (dataPath?.contains("/Music/", ignoreCase = true) == true) ||
                        (dataPath?.contains("/Download/", ignoreCase = true) == true) ||
                        (dataPath?.contains("Spitify", ignoreCase = true) == true)
                    if (!isMusic && !inMusicOrDownloads) continue
                    if (durationMs in 1L..4_999L && !inMusicOrDownloads) continue

                    val resolvedSize = if (sizeBytes > 0L) sizeBytes else dataPath?.let { File(it).length() } ?: 0L
                    if (resolvedSize <= 0L) continue

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId).toString()
                    val title = (if (idxTitle >= 0) c.getString(idxTitle) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.')
                    val rawArtist = if (idxArtist >= 0) c.getString(idxArtist) else null
                    val artist = rawArtist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Dispositivo"
                    val rawAlbum = if (idxAlbum >= 0) c.getString(idxAlbum) else null
                    val album = rawAlbum?.takeIf { it.isNotBlank() && it != "<unknown>" }.orEmpty()
                    val albumId = if (idxAlbumId >= 0 && !c.isNull(idxAlbumId)) c.getLong(idxAlbumId) else 0L
                    val artworkUrl = if (albumId > 0L) {
                        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()
                    } else null
                    val mime = if (idxMime >= 0) c.getString(idxMime) else null
                    val (badge, lossless) = badgeFromNameOrMime(displayName, mime)
                    val dateAddedMs = (if (idxDate >= 0 && !c.isNull(idxDate)) c.getLong(idxDate) * 1000L else 0L)
                        .takeIf { it > 0L } ?: System.currentTimeMillis()
                    val dedupKey = (dataPath ?: contentUri).lowercase()
                    results[dedupKey] = DownloadedTrackEntity(
                        id = -mediaId.coerceAtLeast(1L),
                        trackKey = "device:$mediaId",
                        title = title,
                        artist = artist,
                        album = album,
                        artworkUrl = artworkUrl,
                        filePath = dataPath ?: contentUri,
                        mediaStoreUri = contentUri,
                        fileSizeBytes = resolvedSize,
                        formatBadge = badge,
                        durationMs = durationMs,
                        isLossless = lossless,
                        downloadedAtMillis = dateAddedMs,
                    )
                }
            }
        }

        // 2) Direct directory scan (Music, Download, Spitify, and app external music folder)
        val candidateDirs = listOfNotNull(
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC) }.getOrNull(),
            runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) }.getOrNull(),
            runCatching { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Spitify") }.getOrNull(),
            runCatching { File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Spitify") }.getOrNull(),
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC),
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
        ).distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }

        for (dir in candidateDirs) {
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) continue
            runCatching {
                dir.walkTopDown().maxDepth(3).forEach { file ->
                    if (!file.isFile || !file.canRead()) return@forEach
                    val ext = file.extension.lowercase()
                    if (ext !in supportedExts) return@forEach
                    val size = file.length()
                    if (size <= 16_384L) return@forEach
                    val key = file.absolutePath.lowercase()
                    if (key in results) return@forEach
                    val baseName = file.nameWithoutExtension
                    val (artist, title) = if (" - " in baseName) {
                        val parts = baseName.split(" - ", limit = 2)
                        parts[0].trim().ifBlank { "Dispositivo" } to parts[1].trim().ifBlank { baseName }
                    } else {
                        "Dispositivo" to baseName
                    }
                    val (badge, lossless) = badgeFromNameOrMime(file.name, null)
                    val stableId = -(abs(file.absolutePath.hashCode().toLong()) + 10_000_000L)
                    results[key] = DownloadedTrackEntity(
                        id = stableId,
                        trackKey = "localfile:$key",
                        title = title,
                        artist = artist,
                        album = dir.name,
                        artworkUrl = null,
                        filePath = file.absolutePath,
                        mediaStoreUri = null,
                        fileSizeBytes = size,
                        formatBadge = badge,
                        durationMs = 0L,
                        isLossless = lossless,
                        downloadedAtMillis = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
                    )
                }
            }
        }

        return results.values.sortedByDescending { it.downloadedAtMillis }
    }

    // Counter strings ("15 ml listens", "Track 16", ...) must never surface as
    // artists/albums. They collapse to "Unknown Artist" so one corrupted album
    // can't fan out into N artists / N single-track albums in the UI.
    private fun displayArtist(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isBlank() ||
            com.gabribu.spitify.util.ArtistHelper.isPlayCountOrStat(trimmed)
        ) {
            "Unknown Artist"
        } else {
            trimmed
        }
    }

    private fun isUsableAlbum(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isNotBlank() &&
            !trimmed.equals("Singles", ignoreCase = true) &&
            !com.gabribu.spitify.util.ArtistHelper.isPlayCountOrStat(trimmed)
    }

    val downloadedArtists: StateFlow<List<DownloadedArtist>> = downloadedTracks.map { tracks ->
        tracks.groupBy { displayArtist(it.artist) }
            .map { (artistName, artistTracks) ->
                val uniqueAlbums = artistTracks.map { it.album.trim() }
                    .filter { isUsableAlbum(it) }
                    .map { it.lowercase() }
                    .distinct()
                val latestArtwork = artistTracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
                val totalSize = artistTracks.sumOf { it.fileSizeBytes }
                DownloadedArtist(
                    name = artistName,
                    tracks = artistTracks,
                    albumCount = uniqueAlbums.size,
                    artworkUrl = latestArtwork,
                    totalSizeBytes = totalSize,
                )
            }
            .sortedBy { it.name.lowercase() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedAlbums: StateFlow<List<DownloadedAlbum>> = downloadedTracks.map { tracks ->
        val albumsList = mutableListOf<DownloadedAlbum>()
        val tracksWithAlbum = tracks.filter { isUsableAlbum(it.album) }
        val byTitle = tracksWithAlbum.groupBy { it.album.trim().lowercase() }
        for ((_, sameTitleTracks) in byTitle) {
            val artistClusters = mutableListOf<MutableList<DownloadedTrackEntity>>()
            for (track in sameTitleTracks) {
                // Stat artists all normalize to the same bucket so they never
                // split one album into N single-track albums.
                val normArtist = displayArtist(track.artist).lowercase()
                val cluster = artistClusters.firstOrNull { cluster ->
                    cluster.any { existing ->
                        val existingNorm = displayArtist(existing.artist).lowercase()
                        if (normArtist == "unknown artist" || existingNorm == "unknown artist") {
                            true
                        } else {
                            existingNorm == normArtist ||
                                existingNorm.contains(normArtist) ||
                                normArtist.contains(existingNorm)
                        }
                    }
                }
                if (cluster != null) {
                    cluster.add(track)
                } else {
                    artistClusters.add(mutableListOf(track))
                }
            }
            for (clusterTracks in artistClusters) {
                val albumTitle = clusterTracks.first().album.trim()
                val dominantArtist = clusterTracks.groupBy { displayArtist(it.artist) }
                    .maxByOrNull { it.value.size }?.key ?: displayArtist(clusterTracks.first().artist)
                val latestArtwork = clusterTracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
                val totalSize = clusterTracks.sumOf { it.fileSizeBytes }
                val totalDuration = clusterTracks.sumOf { it.durationMs }
                albumsList.add(
                    DownloadedAlbum(
                        title = albumTitle,
                        artist = dominantArtist,
                        tracks = clusterTracks,
                        artworkUrl = latestArtwork,
                        totalSizeBytes = totalSize,
                        totalDurationMs = totalDuration,
                    ),
                )
            }
        }
        albumsList.sortedBy { it.title.lowercase() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totalBytes: StateFlow<Long?> =
        downloadedTrackDao.totalBytes().withDownloadsFallback(0L).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            0L,
        )

    val activeDownloads: StateFlow<Map<String, com.gabribu.spitify.data.download.DownloadProgress>> =
        downloadManager.downloads

    val downloadLyrics: StateFlow<Boolean> =
        settingsPreferences.settings
            .map { it.downloadLyrics }
            .withDownloadsFallback(true)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                true,
            )

    val songSort: StateFlow<SongSortOption> =
        settingsPreferences.settings
            .map { SongSortOption.fromId(it.downloadSongSort) }
            .withDownloadsFallback(SongSortOption.RECENT)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                SongSortOption.RECENT,
            )

    val artistSort: StateFlow<ArtistSortOption> =
        settingsPreferences.settings
            .map { ArtistSortOption.fromId(it.downloadArtistSort) }
            .withDownloadsFallback(ArtistSortOption.NAME_AZ)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                ArtistSortOption.NAME_AZ,
            )

    val albumSort: StateFlow<AlbumSortOption> =
        settingsPreferences.settings
            .map { AlbumSortOption.fromId(it.downloadAlbumSort) }
            .withDownloadsFallback(AlbumSortOption.TITLE_AZ)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                AlbumSortOption.TITLE_AZ,
            )

    val downloadFolder: StateFlow<String> =
        settingsPreferences.settings
            .map { it.downloadFolder }
            .withDownloadsFallback(com.gabribu.spitify.data.local.DEFAULT_DOWNLOAD_FOLDER)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                com.gabribu.spitify.data.local.DEFAULT_DOWNLOAD_FOLDER,
            )

    fun setDownloadFolder(name: String) {
        launchDownloadAction("update download folder") {
            settingsPreferences.setDownloadFolder(name)
        }
    }

    /** Persisted SAF tree Uri for the custom download location
     *  (e.g. a folder on the SD card). Blank = default Music/<folder>. */
    val downloadTreeUri: StateFlow<String> =
        settingsPreferences.settings
            .map { it.downloadTreeUri }
            .withDownloadsFallback("")
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                "",
            )

    fun setDownloadTreeUri(uriString: String) {
        launchDownloadAction("update download location") {
            settingsPreferences.setDownloadTreeUri(uriString)
        }
    }

    fun clearDownloadTreeUri() {
        launchDownloadAction("reset download location") {
            com.gabribu.spitify.data.download.SafTreeFiles.releasePersistedAccess(
                context,
                downloadTreeUri.value,
            )
            settingsPreferences.setDownloadTreeUri("")
        }
    }

    /** Synchronous persisted-grant check for the custom location. */
    fun isCustomLocationUsableNow(): Boolean =
        com.gabribu.spitify.data.download.SafTreeFiles.hasPersistedAccess(
            context,
            downloadTreeUri.value,
        )

    /** Human-readable label ("SD card ”º Music/Spitify"), or null when the
     *  default location is active or the grant was lost. */
    fun describeCustomLocation(): String? =
        com.gabribu.spitify.data.download.SafTreeFiles.describeLocation(
            context,
            downloadTreeUri.value,
        )

    val downloadStructure: StateFlow<com.gabribu.spitify.data.local.DownloadFolderStructure> =
        settingsPreferences.settings
            .map { it.downloadStructure }
            .withDownloadsFallback(com.gabribu.spitify.data.local.DownloadFolderStructure.FLAT)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                com.gabribu.spitify.data.local.DownloadFolderStructure.FLAT,
            )

    val useAlbumArtistForFolders: StateFlow<Boolean> =
        settingsPreferences.settings
            .map { it.useAlbumArtistForFolders }
            .withDownloadsFallback(true)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val primaryArtistOnly: StateFlow<Boolean> =
        settingsPreferences.settings
            .map { it.primaryArtistOnly }
            .withDownloadsFallback(true)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setDownloadStructure(structure: com.gabribu.spitify.data.local.DownloadFolderStructure) {
        launchDownloadAction("update folder structure") {
            settingsPreferences.setDownloadStructure(structure)
        }
    }

    fun setUseAlbumArtistForFolders(enabled: Boolean) {
        launchDownloadAction("update album-artist folders") {
            settingsPreferences.setUseAlbumArtistForFolders(enabled)
        }
    }

    fun setPrimaryArtistOnly(enabled: Boolean) {
        launchDownloadAction("update primary-artist filter") {
            settingsPreferences.setPrimaryArtistOnly(enabled)
        }
    }

    init {
        launchDownloadAction("sync downloads from storage") {
            downloadManager.restoreDownloadsAfterReinstall()
            downloadManager.syncDownloadsFromStorage()
        }
        refreshDeviceDownloads()
    }

    fun setDownloadLyrics(enabled: Boolean) {
        launchDownloadAction("toggle download lyrics") {
            settingsPreferences.setDownloadLyrics(enabled)
        }
    }

    fun setSongSort(option: SongSortOption) {
        launchDownloadAction("update song sort") {
            settingsPreferences.setDownloadSongSort(option.id)
        }
    }

    fun setArtistSort(option: ArtistSortOption) {
        launchDownloadAction("update artist sort") {
            settingsPreferences.setDownloadArtistSort(option.id)
        }
    }

    fun setAlbumSort(option: AlbumSortOption) {
        launchDownloadAction("update album sort") {
            settingsPreferences.setDownloadAlbumSort(option.id)
        }
    }

    private fun launchDownloadAction(action: String, block: suspend () -> Unit) =
        viewModelScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                android.util.Log.e("DownloadsViewModel", "Failed to $action", error)
            } catch (error: LinkageError) {
                android.util.Log.e("DownloadsViewModel", "Unsupported platform action: $action", error)
            }
        }

    fun pauseDownload(key: String) {
        try {
            downloadManager.pauseDownload(key)
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Failed to pause download", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Download pause unsupported", error)
        }
    }

    fun resumeDownload(key: String) {
        try {
            downloadManager.resumeDownload(key)
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Failed to resume download", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Download resume unsupported", error)
        }
    }

    fun cancelDownload(key: String) {
        try {
            downloadManager.cancelDownload(key)
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Failed to cancel download", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Download cancellation unsupported", error)
        }
    }

    fun cancelAllDownloads() {
        try {
            downloadManager.cancelAllDownloads()
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Failed to cancel all downloads", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Download cancellation unsupported", error)
        }
    }

    fun deleteTrack(track: DownloadedTrackEntity) {
        launchDownloadAction("delete download") {
            if (track.id < 0L) {
                // Device local file discovered via MediaStore / folder scan
                val deleted = withContext(Dispatchers.IO) {
                    val f = File(track.filePath)
                    if (f.exists() && f.delete()) {
                        true
                    } else {
                        track.mediaStoreUri?.let { uriStr ->
                            runCatching { context.contentResolver.delete(Uri.parse(uriStr), null, null) > 0 }
                                .getOrDefault(false)
                        } ?: false
                    }
                }
                if (deleted) {
                    refreshDeviceDownloads()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !track.mediaStoreUri.isNullOrBlank()) {
                    val pi = MediaStore.createDeleteRequest(
                        context.contentResolver,
                        listOf(Uri.parse(track.mediaStoreUri)),
                    )
                    _deleteEvents.emit(DeleteEvent.NeedsConsent(track, pi.intentSender))
                } else {
                    _deleteEvents.emit(DeleteEvent.Failed)
                }
                return@launchDownloadAction
            }
            when (val result = downloadManager.deleteDownloadedTrack(track)) {
                TrackDownloadManager.DeleteDownloadResult.Deleted -> Unit
                is TrackDownloadManager.DeleteDownloadResult.NeedsUserConsent ->
                    _deleteEvents.emit(DeleteEvent.NeedsConsent(track, result.request))
                TrackDownloadManager.DeleteDownloadResult.Failed -> _deleteEvents.emit(DeleteEvent.Failed)
            }
        }
    }

    fun onDeleteConsentResult(track: DownloadedTrackEntity, approved: Boolean) {
        if (!approved) return
        launchDownloadAction("finish delete") {
            if (track.id < 0L) {
                refreshDeviceDownloads()
            } else if (!downloadManager.finishConsentedDelete(track)) {
                _deleteEvents.emit(DeleteEvent.Failed)
            }
        }
    }

    fun deleteHistoryRecordOnly(track: DownloadedTrackEntity) {
        launchDownloadAction("delete download history") {
            downloadManager.removeFromHistoryOnly(track)
        }
    }

    fun clearAll() {
        launchDownloadAction("clear downloads") {
            downloadManager.clearAllDownloads()
        }
    }

    fun clearHistoryOnly() {
        launchDownloadAction("clear download history") {
            downloadManager.clearHistoryOnly()
        }
    }

    fun playTrack(track: DownloadedTrackEntity, queue: List<DownloadedTrackEntity>? = null) {
        val currentTracks = queue ?: downloadedTracks.value
        val playables = currentTracks.map { it.toPlayableTrack() }
        val startIndex = currentTracks.indexOfFirst { it.id == track.id }
            .takeIf { it >= 0 }
            ?: currentTracks.indexOfFirst {
                it.title.equals(track.title, ignoreCase = true) &&
                it.artist.equals(track.artist, ignoreCase = true)
            }.coerceAtLeast(0)

        try {
            if (playables.isNotEmpty()) {
                musicPlayer.playQueue(
                    tracks = playables,
                    startIndex = startIndex,
                    sourceLabel = "Downloads",
                )
            } else {
                musicPlayer.play(track.toPlayableTrack(), sourceLabel = "Downloads")
            }
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Could not play download", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Playback unsupported on this device", error)
        }
    }

    fun playTracks(tracks: List<DownloadedTrackEntity>, startIndex: Int = 0, startShuffled: Boolean = false) {
        if (tracks.isEmpty()) return
        val playables = tracks.map { it.toPlayableTrack() }
        val actualStartIndex = if (startShuffled) playables.indices.random() else startIndex.coerceIn(0, playables.size - 1)
        try {
            musicPlayer.playQueue(
                tracks = playables,
                startIndex = actualStartIndex,
                sourceLabel = "Downloads",
                startShuffled = startShuffled,
            )
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Could not play tracks queue", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Playback unsupported on this device", error)
        }
    }

    fun playNext(track: DownloadedTrackEntity) {
        try {
            musicPlayer.playNext(track.toPlayableTrack())
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Could not add to play next", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Playback unsupported on this device", error)
        }
    }

    fun addToQueue(track: DownloadedTrackEntity) {
        try {
            musicPlayer.addToQueue(track.toPlayableTrack())
        } catch (error: Exception) {
            android.util.Log.e("DownloadsViewModel", "Could not add to queue", error)
        } catch (error: LinkageError) {
            android.util.Log.e("DownloadsViewModel", "Playback unsupported on this device", error)
        }
    }

    fun playAll(startShuffled: Boolean = false) {
        val currentTracks = downloadedTracks.value
        if (currentTracks.isEmpty()) return
        playTracks(currentTracks, startIndex = 0, startShuffled = startShuffled)
    }

    fun openInFileManager() {
        // Custom SAF location: hand its tree Uri to a file manager instead
        // of the default Music/<folder> path.
        val tree = downloadTreeUri.value
        if (tree.isNotBlank() &&
            com.gabribu.spitify.data.download.SafTreeFiles.hasPersistedAccess(context, tree)
        ) {
            try {
                val treeUri = Uri.parse(tree)
                val label = describeCustomLocation() ?: tree
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(treeUri, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(
                    Intent.createChooser(intent, context.getString(com.gabribu.spitify.R.string.dl_open_location, label))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: Exception) {
                // No handler installed — stay put rather than opening the
                // wrong (default) folder.
            } catch (error: LinkageError) {
                // Some custom ROMs omit the expected storage activity.
            }
            return
        }
        try {
            val folder = com.gabribu.spitify.data.local.sanitizeDownloadFolderName(downloadFolder.value)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).path + "/$folder"), "resource/folder")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(Intent.createChooser(intent, context.getString(com.gabribu.spitify.R.string.dl_open_folder, folder)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            // Fallback
        } catch (error: LinkageError) {
            // Some custom ROMs omit the expected storage activity.
        }
    }
}



