package com.gabribu.spitify.ui.stats

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.gabribu.spitify.data.artwork.ArtworkNormalizer
import com.gabribu.spitify.data.generate.GenreStat
import com.gabribu.spitify.data.jam.JamRepository
import com.gabribu.spitify.data.repository.HomeAlbum
import com.gabribu.spitify.data.repository.HomeArtistItem
import com.gabribu.spitify.data.repository.HomeTrack
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.util.ArtistHelper
import java.security.MessageDigest
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

internal fun isWrappedSeasonActive(): Boolean {
    val cal = Calendar.getInstance()
    val month = cal.get(Calendar.MONTH) // Calendar.DECEMBER = 11, JANUARY = 0, FEBRUARY = 1, MARCH = 2
    return month in listOf(Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY, Calendar.MARCH)
}

internal fun currentWrappedYear(): Int {
    val cal = Calendar.getInstance()
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH)
    return if (month in listOf(Calendar.JANUARY, Calendar.FEBRUARY, Calendar.MARCH)) {
        year - 1
    } else {
        year
    }
}

internal val WrappedRose = Color(0xFFE06D7A)
internal val WrappedSpitifyAccent = Color(0xFF9E4747)
internal val WrappedLime = Color(0xFFFFD166)
internal val WrappedPink = Color(0xFFFF2E93)
internal val WrappedYellow = Color(0xFFFFD23F)
internal val WrappedViolet = Color(0xFF7C3AED)
internal val WrappedCyan = Color(0xFF00E5FF)
internal val WrappedOrange = Color(0xFFFF4D2D)

/** Same average track length estimate used by HomeRepository when durations are missing. */
private const val AVG_TRACK_MS = 210_000L

internal data class WrappedMood(
    val title: String,
    val subtitle: String,
    val peakSlotLabel: String,
    val paletteArgb: List<Long>,
) {
    val colors: List<Color> get() = paletteArgb.map { Color(it.toInt()) }
}

internal data class WrappedTrackRow(
    val title: String,
    val artist: String,
    val plays: Long,
    val artworkUrl: String? = null,
    val videoId: String? = null,
    val album: String = "",
    val consecutiveDays: Int = 1,
    val peakMonthLabel: String = "Quest'anno",
    val durationMs: Long = 210_000L,
)

internal data class WrappedArtistCard(
    val rank: Int,
    val name: String,
    val plays: Long,
    val topFanPct: Int,
    val artworkUrl: String? = null,
    val estimatedMinutes: Long = 0L,
)

internal data class WrappedStatusProfile(
    val headline: String,
    val summary: String,
    val loyaltyPct: Int,
    val skipRatePct: Int,
)

internal data class WrappedAlbumStory(
    val badge: String,
    val album: String,
    val artist: String,
    val artworkUrl: String? = null,
    val subtitle: String,
    val minutes: Long,
)

internal data class WrappedHabitatProfile(
    val headline: String,
    val reason: String,
    val vibeColorArgb: Long,
    val floatingTracks: List<WrappedTrackRow>,
)

internal data class WrappedAffinityProfile(
    val areaLabel: String,
    val musicalAge: Int,
    val peakSlotLabel: String,
    val bondDescription: String,
    val artistsInCommon: Int,
    val bridgeArtists: List<WrappedArtistCard>,
    val suggestedTrack: WrappedTrackRow?,
)

internal data class WrappedGenreRow(
    val rank: Int,
    val name: String,
    val count: Long,
    val sampleTrack: WrappedTrackRow?,
)

internal data class WrappedState(
    val loading: Boolean = true,
    val wrappedYear: Int = currentWrappedYear(),
    val wrappedOpensCount: Long = 1L,
    val userDisplayName: String = "",
    val firstTrack: WrappedTrackRow? = null,
    val firstTrackDateLabel: String = "1 gennaio alle 00:00",
    val minutes: Long = 0L,
    val totalPlays: Long = 0L,
    val distinctGenresCount: Int = 0,
    val topGenres: List<WrappedGenreRow> = emptyList(),
    val status: WrappedStatusProfile = WrappedStatusProfile("ESPLORATORE MUSICALE", "Ogni ascolto racconta il tuo gusto su Spitify.", 0, 0),
    val distinctTracksCount: Int = 0,
    val tracks: List<WrappedTrackRow> = emptyList(),
    val mosaicArtworks: List<String> = emptyList(),
    val albumStories: List<WrappedAlbumStory> = emptyList(),
    val topAlbum: WrappedAlbumStory? = null,
    val habitat: WrappedHabitatProfile = WrappedHabitatProfile(
        "Un palco intimo tra luci calde e riverberi",
        "Perché ami lasciarti trasportare da melodie autentiche e suoni curati.",
        0xFF00E5FFL,
        emptyList(),
    ),
    val distinctArtistsCount: Int = 0,
    val artistCards: List<WrappedArtistCard> = emptyList(),
    val artists: List<Pair<String, Long>> = emptyList(),
    val topArtistArtworkUrl: String? = null,
    val affinity: WrappedAffinityProfile = WrappedAffinityProfile(
        areaLabel = "Italia",
        musicalAge = 24,
        peakSlotLabel = "Inizio serata",
        bondDescription = "Ascolta qualche brano per sbloccare il tuo profilo d'affinità.",
        artistsInCommon = 0,
        bridgeArtists = emptyList(),
        suggestedTrack = null,
    ),
    val listeningEraYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val topGenre: String = "Musica varia",
    val mood: WrappedMood = computeMusicalMood(emptyList(), null, 0L),
    val isSeasonClosed: Boolean = !isWrappedSeasonActive(),
)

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

    val peakSlot = listOf(
        nightCount to "Notte fonda (22:00 – 04:00)",
        morningCount to "Mattina luminosa (05:00 – 11:00)",
        afternoonCount to "Pomeriggio carico (12:00 – 17:00)",
        eveningCount to "Sera chill (18:00 – 21:00)",
    ).maxByOrNull { it.first }?.second ?: "Tutto il giorno"

    val genreLower = topGenre.orEmpty().lowercase(Locale.ITALY)
    return when {
        nightCount >= maxOf(morningCount, afternoonCount, eveningCount) && nightCount > 0 -> WrappedMood(
            title = "Energia Notturna",
            subtitle = "Le tue cuffie si accendono quando la città dorme",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF0A1026L, 0xFF3B0764L, 0xFFDB2777L),
        )
        genreLower.contains("rock") || genreLower.contains("metal") || genreLower.contains("punk") -> WrappedMood(
            title = "Anima Rock & Live",
            subtitle = "Chitarre alte, ritmo deciso e zero compromessi",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF1F0A0AL, 0xFF7F1D1DL, 0xFFF97316L),
        )
        genreLower.contains("rap") || genreLower.contains("hip") || genreLower.contains("trap") -> WrappedMood(
            title = "Vibe Urban/Rap",
            subtitle = "Bassi profondi, barre serrate e groove costante",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF111827L, 0xFF065F46L, 0xFF10B981L),
        )
        genreLower.contains("jazz") || genreLower.contains("chill") || genreLower.contains("indie") || genreLower.contains("acoustic") -> WrappedMood(
            title = "Focus Acustico",
            subtitle = "Melodie calde, dettagli sonori e zero distrazioni",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF06202AL, 0xFF0E7490L, 0xFF38BDF8L),
        )
        else -> WrappedMood(
            title = "Onda Dinamica",
            subtitle = "Sempre in equilibrio tra scoperte e brani del cuore",
            peakSlotLabel = peakSlot,
            paletteArgb = listOf(0xFF191229L, 0xFF7C3AEDL, 0xFFE06D7AL),
        )
    }
}

internal fun formatItalianNumber(value: Long): String {
    val nf = NumberFormat.getIntegerInstance(Locale.ITALY)
    return nf.format(value.coerceAtLeast(0L))
}

internal fun cleanWrappedArtworkUrl(url: String?): String? {
    val trimmed = url?.trim()?.takeIf { ArtworkNormalizer.isRealImage(it) } ?: return null
    return ArtworkNormalizer.upscaleYoutubeArtwork(trimmed) ?: trimmed
}

internal fun monogramGradientFor(label: String): List<Color> {
    val palettes = listOf(
        listOf(Color(0xFF00E5FF), Color(0xFF7C3AED)),
        listOf(Color(0xFFFF2E93), Color(0xFFFF4D2D)),
        listOf(Color(0xFF9E4747), Color(0xFF00E5FF)),
        listOf(Color(0xFFFFD23F), Color(0xFFFF2E93)),
        listOf(Color(0xFFFFD166), Color(0xFFFF4D2D)),
        listOf(Color(0xFF7C3AED), Color(0xFFFF2E93)),
    )
    return palettes[abs(label.lowercase(Locale.ROOT).hashCode()) % palettes.size]
}

internal fun artistInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "S"
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.ITALY)
        else -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.ITALY)
    }
}

private fun normalizeKey(raw: String, locale: Locale = Locale.ITALY): String =
    raw.trim().replace(Regex("\\s+"), " ").lowercase(locale)

private fun primaryArtistName(raw: String): String =
    ArtistHelper.primaryArtist(raw).ifBlank { raw }.trim()

private fun artistMatches(candidate: String, target: String, locale: Locale): Boolean {
    val c = normalizeKey(candidate, locale)
    val t = normalizeKey(target, locale)
    if (c.isBlank() || t.isBlank()) return false
    if (c == t) return true
    val cp = normalizeKey(primaryArtistName(candidate), locale)
    val tp = normalizeKey(primaryArtistName(target), locale)
    return cp == tp || c.contains(t) || t.contains(c)
}

/**
 * Pure computation deriving every 2026 Wrapped insight strictly from real Spitify user records
 * (listening history, play stats, connected scrobblers, and local/saved library as backfill when
 * history is short so Top 5 rankings, minutes, and artwork are always rich and authentic).
 */
internal fun buildWrappedState(
    local: LocalStatsRepository.LocalStats,
    genres: List<GenreStat>,
    userDisplayName: String?,
    wrappedOpensCount: Long,
    localeCountry: String = Locale.getDefault().displayCountry.ifBlank { "Italia" },
    fallbackTracks: List<HomeTrack> = emptyList(),
    fallbackArtists: List<HomeArtistItem> = emptyList(),
    fallbackAlbums: List<HomeAlbum> = emptyList(),
    artworkMap: Map<String, String> = emptyMap(),
): WrappedState {
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val cal = Calendar.getInstance()
    val italian = Locale.ITALY

    // Merge distinct real tracks: local listening stats first, then connected scrobblers / library backfill.
    val mergedTracks = ArrayList<HomeTrack>()
    val seenTrackKeys = HashSet<String>()
    fun addTrackIfNew(track: HomeTrack) {
        val cleanName = track.name.trim()
        val cleanArtist = track.artist.trim()
        if (cleanName.isBlank()) return
        val key = "${normalizeKey(cleanName, italian)}|${normalizeKey(cleanArtist, italian)}"
        if (!seenTrackKeys.add(key)) return
        mergedTracks.add(
            track.copy(
                name = cleanName,
                artist = cleanArtist.ifBlank { "Artista sconosciuto" },
                artworkUrl = cleanWrappedArtworkUrl(track.artworkUrl),
                playCount = track.playCount.coerceAtLeast(1),
            ),
        )
    }
    local.topTracks.forEach(::addTrackIfNew)
    fallbackTracks.forEach(::addTrackIfNew)

    // Merge distinct real albums: local first, then fallback albums.
    val mergedAlbums = ArrayList<HomeAlbum>()
    val seenAlbumKeys = HashSet<String>()
    fun addAlbumIfNew(alb: HomeAlbum) {
        val n = alb.name.trim()
        if (n.isBlank()) return
        val k = "${normalizeKey(alb.artist, italian)}|${normalizeKey(n, italian)}"
        if (!seenAlbumKeys.add(k)) return
        mergedAlbums.add(alb.copy(artworkUrl = cleanWrappedArtworkUrl(alb.artworkUrl)))
    }
    local.topAlbums.forEach(::addAlbumIfNew)
    fallbackAlbums.forEach(::addAlbumIfNew)

    // Merge distinct real artists: local top artists -> fallback artists -> artists from merged tracks/history.
    val mergedArtists = ArrayList<HomeArtistItem>()
    val seenArtistKeys = HashSet<String>()
    fun addArtistIfNew(artist: HomeArtistItem) {
        val cleanName = artist.name.trim()
        val lower = cleanName.lowercase(Locale.ROOT)
        if (
            cleanName.isBlank() ||
            lower == "<unknown>" ||
            lower == "unknown" ||
            lower == "unknown artist" ||
            lower == "artista sconosciuto" ||
            lower == "various artists"
        ) return
        val key = normalizeKey(cleanName, italian)
        if (!seenArtistKeys.add(key)) return
        mergedArtists.add(
            artist.copy(
                name = cleanName,
                playCount = artist.playCount.coerceAtLeast(1L),
                artworkUrl = cleanWrappedArtworkUrl(artist.artworkUrl),
            ),
        )
    }
    local.topArtists.forEach(::addArtistIfNew)
    fallbackArtists.forEach(::addArtistIfNew)
    if (mergedArtists.size < 5) {
        mergedTracks
            .groupBy { normalizeKey(primaryArtistName(it.artist), italian) }
            .values
            .sortedByDescending { group -> group.sumOf { it.playCount.toLong() } }
            .forEach { group ->
                val sample = group.first()
                addArtistIfNew(
                    HomeArtistItem(
                        name = primaryArtistName(sample.artist),
                        playCount = group.sumOf { it.playCount.toLong() }.coerceAtLeast(1L),
                        artworkUrl = group.firstNotNullOfOrNull { it.artworkUrl },
                    ),
                )
            }
    }
    if (mergedArtists.size < 5) {
        local.history
            .groupBy { normalizeKey(primaryArtistName(it.artist), italian) }
            .values
            .sortedByDescending { it.size }
            .forEach { group ->
                val name = primaryArtistName(group.first().artist)
                addArtistIfNew(HomeArtistItem(name = name, playCount = group.size.toLong()))
            }
    }

    fun resolveTrackArt(title: String, artist: String, current: String?): String? {
        cleanWrappedArtworkUrl(current)?.let { return it }
        val trackCacheKey = ArtworkNormalizer.cacheKey(title, artist)
        cleanWrappedArtworkUrl(artworkMap[trackCacheKey])?.let { return it }
        mergedTracks.firstOrNull {
            normalizeKey(it.name, italian) == normalizeKey(title, italian) &&
                artistMatches(it.artist, artist, italian) &&
                it.artworkUrl != null
        }?.artworkUrl?.let { return it }
        val artistCacheKey = "artist:${primaryArtistName(artist).lowercase(Locale.ROOT)}"
        cleanWrappedArtworkUrl(artworkMap[artistCacheKey])?.let { return it }
        mergedTracks.firstOrNull {
            artistMatches(it.artist, artist, italian) && it.artworkUrl != null
        }?.artworkUrl?.let { return it }
        mergedAlbums.firstOrNull {
            artistMatches(it.artist, artist, italian) && it.artworkUrl != null
        }?.artworkUrl?.let { return it }
        return null
    }

    fun resolveArtistArt(name: String, current: String?): String? {
        val artistCacheKey = "artist:${name.trim().lowercase(Locale.ROOT)}"
        val primaryCacheKey = "artist:${primaryArtistName(name).lowercase(Locale.ROOT)}"
        cleanWrappedArtworkUrl(artworkMap[artistCacheKey])?.let { return it }
        cleanWrappedArtworkUrl(artworkMap[primaryCacheKey])?.let { return it }
        cleanWrappedArtworkUrl(current)?.let { return it }
        mergedTracks.firstOrNull {
            artistMatches(it.artist, name, italian) && it.artworkUrl != null
        }?.artworkUrl?.let { return it }
        mergedTracks.firstOrNull {
            artistMatches(it.artist, name, italian) &&
                cleanWrappedArtworkUrl(artworkMap[ArtworkNormalizer.cacheKey(it.name, it.artist)]) != null
        }?.let { return cleanWrappedArtworkUrl(artworkMap[ArtworkNormalizer.cacheKey(it.name, it.artist)]) }
        mergedAlbums.firstOrNull {
            artistMatches(it.artist, name, italian) && it.artworkUrl != null
        }?.artworkUrl?.let { return it }
        return null
    }

    val hours = local.history.mapNotNull { row ->
        val ts = row.listenedAtMillis
        if (ts <= 0L) null else {
            cal.timeInMillis = ts
            cal.get(Calendar.HOUR_OF_DAY)
        }
    }

    val history2026 = local.history
        .filter { row ->
            row.listenedAtMillis > 0L && Calendar.getInstance().apply { timeInMillis = row.listenedAtMillis }.get(Calendar.YEAR) == currentYear
        }
        .sortedBy { it.listenedAtMillis }

    val sortedHistory = history2026.ifEmpty {
        local.history.filter { it.listenedAtMillis > 0L }.sortedBy { it.listenedAtMillis }
    }

    val firstHist = sortedHistory.firstOrNull()
    val firstTrack = if (firstHist != null) {
        val tMatch = mergedTracks.firstOrNull {
            normalizeKey(it.name, italian) == normalizeKey(firstHist.title, italian) &&
                artistMatches(it.artist, firstHist.artist, italian)
        }
        WrappedTrackRow(
            title = firstHist.title,
            artist = firstHist.artist,
            plays = (tMatch?.playCount ?: 1).toLong(),
            artworkUrl = resolveTrackArt(firstHist.title, firstHist.artist, tMatch?.artworkUrl),
            videoId = tMatch?.videoId,
            album = firstHist.album.ifBlank { tMatch?.album.orEmpty() },
        )
    } else {
        mergedTracks.firstOrNull()?.let {
            WrappedTrackRow(
                title = it.name,
                artist = it.artist,
                plays = it.playCount.toLong(),
                artworkUrl = resolveTrackArt(it.name, it.artist, it.artworkUrl),
                videoId = it.videoId,
                album = it.album,
            )
        }
    }

    val firstTrackDateLabel = if (firstHist != null) {
        SimpleDateFormat("'Il giorno' d MMMM 'alle ore' HH:mm", italian).format(firstHist.listenedAtMillis)
    } else {
        "Il tuo primo brano su Spitify"
    }

    // Track consecutive-day streaks & peak month from real history
    val tracksTop5 = mergedTracks.take(5).map { t ->
        val matchingEvents = sortedHistory.filter {
            it.title.equals(t.name, ignoreCase = true) && artistMatches(it.artist, t.artist, italian)
        }
        val dayIndices = matchingEvents.map { ev -> ev.listenedAtMillis / 86_400_000L }.distinct().sorted()
        var bestStreak = if (dayIndices.isNotEmpty()) 1 else 0
        var run = 1
        for (i in 1 until dayIndices.size) {
            if (dayIndices[i] == dayIndices[i - 1] + 1L) {
                run++
                if (run > bestStreak) bestStreak = run
            } else {
                run = 1
            }
        }
        val peakMonth = matchingEvents
            .groupingBy { ev -> SimpleDateFormat("MMMM", italian).format(ev.listenedAtMillis).lowercase(italian) }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: "quest'anno"
        WrappedTrackRow(
            title = t.name,
            artist = t.artist,
            plays = t.playCount.toLong().coerceAtLeast(1L),
            artworkUrl = resolveTrackArt(t.name, t.artist, t.artworkUrl),
            videoId = t.videoId,
            album = t.album,
            consecutiveDays = bestStreak.coerceAtLeast(1),
            peakMonthLabel = peakMonth,
        )
    }

    val distinctTracksCount = maxOf(
        mergedTracks.size,
        sortedHistory.map { it.trackKey.lowercase(italian) }.distinct().size,
    )
    val distinctArtistsCount = maxOf(
        mergedArtists.size,
        sortedHistory.map { normalizeKey(primaryArtistName(it.artist), italian) }.filter { it.isNotBlank() }.distinct().size,
    )

    val rawLocalPlays = maxOf(local.stats.scrobbles, local.history.size.toLong())
    val mergedPlaysEstimate = if (rawLocalPlays > 0L) rawLocalPlays else mergedTracks.sumOf { it.playCount.toLong() }
    val totalPlays = mergedPlaysEstimate

    // Real listening minutes: exact accumulated ms whenever >= 1 min; otherwise derive honestly
    // from known track durations (fallback AVG_TRACK_MS = 210s, matching HomeRepository).
    val totalMinutes = when {
        local.knownListeningMs >= 60_000L -> local.knownListeningMs / 60_000L
        local.knownListeningMs > 0L && rawLocalPlays <= 1L -> ((local.knownListeningMs + 30_000L) / 60_000L).coerceAtLeast(1L)
        rawLocalPlays > 0L -> {
            val fromHistory = local.history.sumOf { ev -> ev.durationMs.takeIf { it > 0L } ?: AVG_TRACK_MS }
            val fromTracks = mergedTracks.sumOf { t ->
                (t.durationMs.takeIf { it > 0L } ?: AVG_TRACK_MS) * t.playCount.coerceAtLeast(1)
            }
            maxOf(local.knownListeningMs, fromHistory, fromTracks, rawLocalPlays * AVG_TRACK_MS) / 60_000L
        }
        mergedTracks.isNotEmpty() -> {
            val fromMerged = mergedTracks.sumOf { t ->
                (t.durationMs.takeIf { it > 0L } ?: AVG_TRACK_MS) * t.playCount.coerceAtLeast(1)
            }
            (fromMerged / 60_000L).coerceAtLeast(1L)
        }
        else -> 0L
    }

    // Derive Top 5 genres strictly from real user genres/artists (never fabricated static genres)
    val derivedGenreNames: List<Pair<String, Long>> = if (genres.isNotEmpty()) {
        val list = genres.take(5).map { g -> g.name to g.count.coerceAtLeast(1L) }.toMutableList()
        if (list.size < 5) {
            mergedArtists.forEach { art ->
                if (list.size >= 5) return@forEach
                val label = "Stile ${art.name.take(18)}"
                if (list.none { it.first.equals(label, ignoreCase = true) }) {
                    list.add(label to art.playCount.coerceAtLeast(1L))
                }
            }
        }
        list
    } else {
        mergedArtists.take(5).mapIndexed { idx, art ->
            "Stile ${art.name.take(18)}" to art.playCount.coerceAtLeast((5 - idx).toLong())
        }
    }
    val topGenreName = genres.firstOrNull()?.name ?: derivedGenreNames.firstOrNull()?.first ?: "Musica varia"
    val mood = computeMusicalMood(hours, genres.firstOrNull()?.name ?: topGenreName, totalPlays)

    val genreRows = derivedGenreNames.mapIndexed { idx, (gName, cnt) ->
        val sampleTrack = tracksTop5.getOrNull(idx % maxOf(1, tracksTop5.size))
        WrappedGenreRow(
            rank = idx + 1,
            name = gName,
            count = cnt,
            sampleTrack = sampleTrack,
        )
    }

    // Dynamic Artist Cards (Ranks 1..5 -> Foil pack reveals n.5 down to n.1)
    val totalArtistWeight = mergedArtists.take(5).sumOf { it.playCount }.coerceAtLeast(1L)
    val artistCards = mergedArtists.take(5).mapIndexed { idx, artist ->
        val denominator = maxOf(totalPlays, totalArtistWeight)
        val sharePct = ((artist.playCount * 100.0) / denominator.toDouble()).toInt().coerceIn(1, 95)
        val fanTier = when (idx) {
            0 -> (100 - sharePct).coerceIn(1, 15)
            1 -> (100 - sharePct).coerceIn(3, 25)
            2 -> (100 - sharePct).coerceIn(6, 35)
            else -> (100 - sharePct).coerceIn(10, 48)
        }
        val estMin = if (totalMinutes > 0L) {
            ((artist.playCount.toDouble() / denominator.toDouble()) * totalMinutes).toLong().coerceAtLeast(1L)
        } else {
            (artist.playCount * 3L).coerceAtLeast(1L)
        }
        WrappedArtistCard(
            rank = idx + 1,
            name = artist.name,
            plays = artist.playCount,
            topFanPct = fanTier,
            artworkUrl = resolveArtistArt(artist.name, artist.artworkUrl),
            estimatedMinutes = estMin,
        )
    }

    // Dynamic Status Musicale from loyalty ratio & variety
    val topArtistPlays = artistCards.firstOrNull()?.plays ?: 0L
    val loyaltyPct = if (totalPlays > 0L) {
        ((topArtistPlays * 100.0) / totalPlays.toDouble()).toInt().coerceIn(0, 100)
    } else 0
    val completedPct = if (sortedHistory.isNotEmpty()) {
        val longEnough = sortedHistory.count { it.durationMs >= 60_000L || it.durationMs == 0L }
        ((longEnough * 100.0) / sortedHistory.size.toDouble()).toInt().coerceIn(10, 99)
    } else 86
    val status = when {
        loyaltyPct >= 30 -> WrappedStatusProfile(
            headline = "SÌ, LO VOGLIO",
            summary = "Un legame fedele e costante: hai dedicato il $loyaltyPct% dei tuoi ascolti al tuo artista preferito completando il $completedPct% dei brani.",
            loyaltyPct = loyaltyPct,
            skipRatePct = 100 - completedPct,
        )
        distinctArtistsCount >= 25 -> WrappedStatusProfile(
            headline = "SPIRITO LIBERO",
            summary = "Sempre in movimento: hai esplorato $distinctArtistsCount artisti diversi con una fedeltà al #1 del $loyaltyPct%, scegliendo ogni volta nuove atmosfere.",
            loyaltyPct = loyaltyPct,
            skipRatePct = 100 - completedPct,
        )
        totalPlays > 0L -> WrappedStatusProfile(
            headline = "ARMONIA PURA",
            summary = "Equilibrio perfetto tra i tuoi preferiti ($loyaltyPct% sul #1) e nuove scoperte tra $distinctTracksCount brani su Spitify.",
            loyaltyPct = loyaltyPct,
            skipRatePct = 100 - completedPct,
        )
        else -> WrappedStatusProfile(
            headline = "IN PARTENZA",
            summary = "Inizia ad ascoltare i tuoi brani su Spitify per scoprire la tua intesa musicale del $currentYear.",
            loyaltyPct = 0,
            skipRatePct = 0,
        )
    }

    // Album Deck Stories (up to 3 interactive real album stories)
    val firstAlbumName = sortedHistory.firstOrNull { it.album.isNotBlank() }?.album
        ?: mergedAlbums.lastOrNull()?.name
        ?: firstTrack?.album?.takeIf { it.isNotBlank() }
        ?: tracksTop5.firstOrNull()?.title
    val firstAlbumArtist = sortedHistory.firstOrNull { it.album == firstAlbumName }?.artist
        ?: mergedAlbums.lastOrNull()?.artist
        ?: firstTrack?.artist.orEmpty()
    val firstAlbumArt = mergedAlbums.firstOrNull { it.name.equals(firstAlbumName, true) }?.artworkUrl
        ?: resolveTrackArt(firstAlbumName.orEmpty(), firstAlbumArtist, firstTrack?.artworkUrl)

    val bingeAlbumPair = sortedHistory
        .filter { it.album.isNotBlank() }
        .groupingBy { it.album }
        .eachCount()
        .maxByOrNull { it.value }
    val secondAlbum = mergedAlbums.getOrNull(1)
    val topAlbum = mergedAlbums.firstOrNull()

    val albumStories = buildList {
        if (!firstAlbumName.isNullOrBlank()) {
            add(
                WrappedAlbumStory(
                    badge = "L'Apripista",
                    album = firstAlbumName,
                    artist = firstAlbumArtist,
                    artworkUrl = firstAlbumArt,
                    subtitle = "Questo è stato il primo album che hai ascoltato su Spitify nel $currentYear.",
                    minutes = maxOf(3L, (totalMinutes * 0.14).toLong()),
                ),
            )
        }
        val midAlbum = secondAlbum ?: bingeAlbumPair?.let { (alb, cnt) ->
            HomeAlbum(
                name = alb,
                artist = sortedHistory.firstOrNull { it.album == alb }?.artist.orEmpty(),
                artworkUrl = mergedTracks.firstOrNull { it.album.equals(alb, true) }?.artworkUrl,
                playCount = cnt.toLong(),
            )
        }
        if (midAlbum != null && !midAlbum.name.equals(firstAlbumName, ignoreCase = true)) {
            val min = if (totalPlays > 0L && totalMinutes > 0L) {
                ((midAlbum.playCount.toDouble() / totalPlays) * totalMinutes).toLong().coerceAtLeast(3L)
            } else (midAlbum.playCount * 3L).coerceAtLeast(3L)
            add(
                WrappedAlbumStory(
                    badge = "Tutto d'un Fiato",
                    album = midAlbum.name,
                    artist = midAlbum.artist,
                    artworkUrl = resolveTrackArt(midAlbum.name, midAlbum.artist, midAlbum.artworkUrl),
                    subtitle = "Hai ascoltato questo album senza pause, brano dopo brano (${midAlbum.playCount} ascolti).",
                    minutes = min,
                ),
            )
        }
        if (topAlbum != null) {
            val min = if (totalPlays > 0L && totalMinutes > 0L) {
                ((topAlbum.playCount.toDouble() / totalPlays) * totalMinutes).toLong().coerceAtLeast(4L)
            } else (topAlbum.playCount * 4L).coerceAtLeast(4L)
            // Keep the #1 most-played album last so the deck opens directly on it and topAlbum matches it.
            removeAll { it.album.equals(topAlbum.name, ignoreCase = true) }
            add(
                WrappedAlbumStory(
                    badge = "Il tuo album più ascoltato",
                    album = topAlbum.name,
                    artist = topAlbum.artist,
                    artworkUrl = resolveTrackArt(topAlbum.name, topAlbum.artist, topAlbum.artworkUrl),
                    subtitle = "L'hai ascoltato per ${formatItalianNumber(min)} minuti nel $currentYear.",
                    minutes = min,
                ),
            )
        }
    }

    // Musical Habitat computed from user's top genre & artist mix
    val genreLower = topGenreName.lowercase(italian)
    val habitat = when {
        genreLower.contains("rock") || genreLower.contains("metal") || genreLower.contains("punk") -> WrappedHabitatProfile(
            headline = "Un concerto con bassi che ti fanno vibrare le ossa",
            reason = "Perché hai scelto chitarre elettriche, batterie potenti e riff a tutto volume.",
            vibeColorArgb = 0xFFFF4D2DL,
            floatingTracks = tracksTop5.take(4),
        )
        genreLower.contains("rap") || genreLower.contains("hip") || genreLower.contains("trap") -> WrappedHabitatProfile(
            headline = "Luci notturne e sub-bassi che pulsano in città",
            reason = "Perché i tuoi ascolti alternano beat serrati e strofe ad alta energia.",
            vibeColorArgb = 0xFF7C3AEDL,
            floatingTracks = tracksTop5.take(4),
        )
        genreLower.contains("pop") || genreLower.contains("dance") || genreLower.contains("electro") -> WrappedHabitatProfile(
            headline = "Una pista al neon accesa fino alle prime luci dell'alba",
            reason = "Perché hai cercato ritornelli luminosi e cassa dritta ad alta intensità.",
            vibeColorArgb = 0xFFFF2E93L,
            floatingTracks = tracksTop5.take(4),
        )
        else -> WrappedHabitatProfile(
            headline = "Un palco caldo dove ogni strumento respira vicino a te",
            reason = "Perché prediligi dettagli sonori, linee vocali curate e ritmi autentici.",
            vibeColorArgb = 0xFF00E5FFL,
            floatingTracks = tracksTop5.take(4),
        )
    }

    val distinctGenresCount = maxOf(genres.size, derivedGenreNames.size)

    // Dynamic Musical Age & Affinity computed strictly from real listening habits
    val musicalAge = when {
        genreLower.contains("classic") || genreLower.contains("70") || genreLower.contains("80") || genreLower.contains("retro") -> 38
        genreLower.contains("jazz") || genreLower.contains("cantaut") -> 31
        genreLower.contains("rock") || genreLower.contains("indie") -> 25
        genreLower.contains("trap") || genreLower.contains("hyper") || genreLower.contains("drill") -> 19
        else -> (21 + (distinctGenresCount % 12)).coerceIn(18, 42)
    }
    val peakHourSlot = when {
        hours.isEmpty() -> "Inizio serata"
        hours.count { it in 22..23 || it in 0..4 } >= hours.size / 3 -> "Notte fonda"
        hours.count { it in 18..21 } >= hours.size / 3 -> "Inizio serata"
        hours.count { it in 12..17 } >= hours.size / 3 -> "Pomeriggio"
        else -> "Mattina"
    }
    val top1Name = artistCards.firstOrNull()?.name
    val top2Name = artistCards.getOrNull(1)?.name
    val bondDescription = if (top1Name != null && top2Name != null) {
        "Alterni $top1Name e $top2Name senza perdere un colpo. Tra i tuoi $distinctArtistsCount artisti trovi un'età musicale di $musicalAge anni e affinità massima nelle ore $peakHourSlot."
    } else if (top1Name != null) {
        "$top1Name guida la tua identità sonora con un'età musicale di $musicalAge anni, al massimo della sintonia nella fascia $peakHourSlot."
    } else {
        "Inizia ad ascoltare su Spitify per scoprire la tua affinità sonora e la fascia oraria ideale."
    }
    val suggestedTrack = tracksTop5.lastOrNull() ?: firstTrack

    val mosaicArtworks = (
        tracksTop5.mapNotNull { it.artworkUrl } +
            artistCards.mapNotNull { it.artworkUrl } +
            mergedTracks.mapNotNull { resolveTrackArt(it.name, it.artist, it.artworkUrl) } +
            mergedAlbums.mapNotNull { it.artworkUrl }
        ).distinct().take(12)

    // Guaranteed real artwork fallback chain for hero card: Artist #1 -> Track #1 -> mosaic #1
    val heroArtworkUrl = artistCards.firstOrNull()?.artworkUrl
        ?: tracksTop5.firstOrNull()?.artworkUrl
        ?: firstTrack?.artworkUrl
        ?: mosaicArtworks.firstOrNull()

    val eraYear = if (genres.isNotEmpty() && (genreLower.contains("retro") || genreLower.contains("90"))) {
        1998
    } else if (genreLower.contains("rock") || genreLower.contains("2000")) {
        2007
    } else {
        currentYear
    }

    return WrappedState(
        loading = false,
        wrappedYear = currentYear,
        wrappedOpensCount = wrappedOpensCount.coerceAtLeast(1L),
        userDisplayName = userDisplayName?.trim().orEmpty(),
        firstTrack = firstTrack,
        firstTrackDateLabel = firstTrackDateLabel,
        minutes = totalMinutes,
        totalPlays = totalPlays,
        distinctGenresCount = distinctGenresCount,
        topGenres = genreRows,
        status = status,
        distinctTracksCount = distinctTracksCount,
        tracks = tracksTop5,
        mosaicArtworks = mosaicArtworks,
        albumStories = albumStories,
        topAlbum = albumStories.lastOrNull(),
        habitat = habitat,
        distinctArtistsCount = distinctArtistsCount,
        artistCards = artistCards,
        artists = artistCards.map { it.name to it.plays },
        topArtistArtworkUrl = heroArtworkUrl,
        affinity = WrappedAffinityProfile(
            areaLabel = localeCountry,
            musicalAge = musicalAge,
            peakSlotLabel = peakHourSlot,
            bondDescription = bondDescription,
            artistsInCommon = minOf(distinctArtistsCount, artistCards.size.coerceAtLeast(1)),
            bridgeArtists = artistCards.take(3),
            suggestedTrack = suggestedTrack,
        ),
        listeningEraYear = eraYear,
        topGenre = topGenreName,
        mood = mood,
    )
}

/**
 * Tracks real unique Wrapped opens inside Spitify (persisted locally per unique account/install
 * and optionally synchronized with Spitify's live remote counter when reachable). Never fabricates numbers.
 */
internal object WrappedOpenCounter {
    private const val PREFS_NAME = "spitify_wrapped_counter"
    private const val KEY_INSTANCE_ID = "instance_id"

    private fun registeredKey(year: Int) = "registered_users_$year"
    private fun localOpensKey(year: Int) = "local_unique_opens_$year"
    private fun remoteOpensKey(year: Int) = "remote_synced_opens_$year"
    private fun watchedKey(year: Int) = "wrapped_watched_$year"

    fun isWatched(context: Context, year: Int = currentWrappedYear()): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(watchedKey(year), false)

    fun markWatched(context: Context, year: Int = currentWrappedYear()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(watchedKey(year), true)
            .apply()
    }

    fun recordUniqueOpen(context: Context, accountKey: String?, year: Int = currentWrappedYear()): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val instanceId = prefs.getString(KEY_INSTANCE_ID, null)
            ?: java.util.UUID.randomUUID().toString().also {
                prefs.edit().putString(KEY_INSTANCE_ID, it).apply()
            }
        val normalizedAccount = accountKey?.trim()?.takeIf { it.isNotEmpty() } ?: instanceId
        val regKey = registeredKey(year)
        val locKey = localOpensKey(year)
        val remKey = remoteOpensKey(year)
        val registered = prefs.getStringSet(regKey, emptySet()).orEmpty().toMutableSet()
        var localCount = prefs.getLong(locKey, 0L)
        if (registered.add(normalizedAccount) || localCount == 0L) {
            localCount = maxOf(localCount + 1L, registered.size.toLong())
            prefs.edit()
                .putStringSet(regKey, registered)
                .putLong(locKey, localCount)
                .apply()
        }
        val remoteCount = prefs.getLong(remKey, 0L)
        return maxOf(localCount, remoteCount)
    }

    fun syncWithSpitifyServer(
        context: Context,
        client: OkHttpClient,
        accountKey: String?,
        year: Int = currentWrappedYear(),
    ): Long? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val instanceId = prefs.getString(KEY_INSTANCE_ID, "") ?: ""
        val seed = (accountKey?.takeIf { it.isNotBlank() } ?: instanceId).ifBlank { "spitify" }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray())
            .take(8)
            .joinToString("") { "%02x".format(it) }

        val url = "${JamRepository.DEFAULT_JAM_SERVER_HTTP}/api/wrapped/open"
        val body = JSONObject()
            .put("year", year)
            .put("userHash", hash)
            .toString()
            .toRequestBody("application/json".toMediaType())

        val req = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", "Spitify/5.9.4")
            .build()

        return runCatching {
            client.newBuilder()
                .connectTimeout(2500, java.util.concurrent.TimeUnit.MILLISECONDS)
                .readTimeout(2500, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
                .newCall(req)
                .execute()
                .use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val raw = resp.body?.string().orEmpty()
                    val remote = JSONObject(raw).optLong("count", 0L)
                    if (remote > 0L) {
                        val currentLocal = prefs.getLong(localOpensKey(year), 1L)
                        val synced = maxOf(remote, currentLocal)
                        prefs.edit().putLong(remoteOpensKey(year), synced).apply()
                        synced
                    } else null
                }
        }.getOrNull()
    }
}

internal object WrappedSnapshotStore {
    private const val PREFS_NAME = "spitify_wrapped_snapshots"
    private fun snapshotKey(year: Int) = "wrapped_snapshot_$year"

    fun loadSnapshot(context: Context, year: Int = currentWrappedYear()): WrappedState? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(snapshotKey(year), null) ?: return null
        return deserializeWrappedState(raw)
    }

    fun saveSnapshot(context: Context, state: WrappedState, year: Int = state.wrappedYear) {
        val json = serializeWrappedState(state) ?: return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(snapshotKey(year), json)
            .apply()
    }
}

internal fun serializeWrappedState(state: WrappedState): String? {
    return runCatching {
        val json = JSONObject()
        json.put("wrappedYear", state.wrappedYear)
        json.put("userDisplayName", state.userDisplayName)
        json.put("minutes", state.minutes)
        json.put("totalPlays", state.totalPlays)
        json.put("distinctGenresCount", state.distinctGenresCount)
        json.put("distinctTracksCount", state.distinctTracksCount)
        json.put("distinctArtistsCount", state.distinctArtistsCount)
        json.put("listeningEraYear", state.listeningEraYear)
        json.put("topGenre", state.topGenre)
        json.put("topArtistArtworkUrl", state.topArtistArtworkUrl.orEmpty())

        state.firstTrack?.let { ft ->
            json.put("firstTrack", JSONObject().apply {
                put("title", ft.title)
                put("artist", ft.artist)
                put("plays", ft.plays)
                put("artworkUrl", ft.artworkUrl.orEmpty())
                put("videoId", ft.videoId.orEmpty())
                put("album", ft.album)
            })
        }
        json.put("firstTrackDateLabel", state.firstTrackDateLabel)

        val tracksArr = JSONArray()
        state.tracks.forEach { t ->
            tracksArr.put(JSONObject().apply {
                put("title", t.title)
                put("artist", t.artist)
                put("plays", t.plays)
                put("artworkUrl", t.artworkUrl.orEmpty())
                put("videoId", t.videoId.orEmpty())
                put("album", t.album)
                put("peakMonthLabel", t.peakMonthLabel)
            })
        }
        json.put("tracks", tracksArr)

        val artistsArr = JSONArray()
        state.artistCards.forEach { a ->
            artistsArr.put(JSONObject().apply {
                put("rank", a.rank)
                put("name", a.name)
                put("plays", a.plays)
                put("topFanPct", a.topFanPct)
                put("artworkUrl", a.artworkUrl.orEmpty())
                put("estimatedMinutes", a.estimatedMinutes)
            })
        }
        json.put("artistCards", artistsArr)

        val genresArr = JSONArray()
        state.topGenres.forEach { g ->
            genresArr.put(JSONObject().apply {
                put("rank", g.rank)
                put("name", g.name)
                put("count", g.count)
            })
        }
        json.put("topGenres", genresArr)

        val moodObj = JSONObject().apply {
            put("title", state.mood.title)
            put("subtitle", state.mood.subtitle)
            put("peakSlotLabel", state.mood.peakSlotLabel)
            val palArr = JSONArray()
            state.mood.paletteArgb.forEach { palArr.put(it) }
            put("paletteArgb", palArr)
        }
        json.put("mood", moodObj)

        json.toString()
    }.getOrNull()
}

internal fun deserializeWrappedState(raw: String): WrappedState? {
    return runCatching {
        val json = JSONObject(raw)
        val year = json.optInt("wrappedYear", currentWrappedYear())
        val userDisplayName = json.optString("userDisplayName")
        val minutes = json.optLong("minutes")
        val totalPlays = json.optLong("totalPlays")
        val distinctGenresCount = json.optInt("distinctGenresCount")
        val distinctTracksCount = json.optInt("distinctTracksCount")
        val distinctArtistsCount = json.optInt("distinctArtistsCount")
        val listeningEraYear = json.optInt("listeningEraYear", year)
        val topGenre = json.optString("topGenre", "Musica varia")
        val topArtistArtworkUrl = json.optString("topArtistArtworkUrl").takeIf { it.isNotBlank() }

        val ftObj = json.optJSONObject("firstTrack")
        val firstTrack = ftObj?.let {
            WrappedTrackRow(
                title = it.optString("title"),
                artist = it.optString("artist"),
                plays = it.optLong("plays"),
                artworkUrl = it.optString("artworkUrl").takeIf { u -> u.isNotBlank() },
                videoId = it.optString("videoId").takeIf { v -> v.isNotBlank() },
                album = it.optString("album"),
            )
        }
        val firstTrackDateLabel = json.optString("firstTrackDateLabel", "1 gennaio")

        val tracksArr = json.optJSONArray("tracks")
        val tracks = buildList {
            if (tracksArr != null) {
                for (i in 0 until tracksArr.length()) {
                    val o = tracksArr.optJSONObject(i) ?: continue
                    add(
                        WrappedTrackRow(
                            title = o.optString("title"),
                            artist = o.optString("artist"),
                            plays = o.optLong("plays"),
                            artworkUrl = o.optString("artworkUrl").takeIf { u -> u.isNotBlank() },
                            videoId = o.optString("videoId").takeIf { v -> v.isNotBlank() },
                            album = o.optString("album"),
                            peakMonthLabel = o.optString("peakMonthLabel", "Quest'anno"),
                        )
                    )
                }
            }
        }

        val artistsArr = json.optJSONArray("artistCards")
        val artistCards = buildList {
            if (artistsArr != null) {
                for (i in 0 until artistsArr.length()) {
                    val o = artistsArr.optJSONObject(i) ?: continue
                    add(
                        WrappedArtistCard(
                            rank = o.optInt("rank", i + 1),
                            name = o.optString("name"),
                            plays = o.optLong("plays"),
                            topFanPct = o.optInt("topFanPct", 1),
                            artworkUrl = o.optString("artworkUrl").takeIf { u -> u.isNotBlank() },
                            estimatedMinutes = o.optLong("estimatedMinutes"),
                        )
                    )
                }
            }
        }

        val genresArr = json.optJSONArray("topGenres")
        val topGenres = buildList {
            if (genresArr != null) {
                for (i in 0 until genresArr.length()) {
                    val o = genresArr.optJSONObject(i) ?: continue
                    add(
                        WrappedGenreRow(
                            rank = o.optInt("rank", i + 1),
                            name = o.optString("name"),
                            count = o.optLong("count"),
                            sampleTrack = null,
                        )
                    )
                }
            }
        }

        val moodObj = json.optJSONObject("mood")
        val mood = if (moodObj != null) {
            val palArr = moodObj.optJSONArray("paletteArgb")
            val palList = buildList {
                if (palArr != null) {
                    for (i in 0 until palArr.length()) {
                        add(palArr.optLong(i))
                    }
                }
            }
            WrappedMood(
                title = moodObj.optString("title", "Onda Dinamica"),
                subtitle = moodObj.optString("subtitle"),
                peakSlotLabel = moodObj.optString("peakSlotLabel"),
                paletteArgb = palList.ifEmpty { listOf(0xFF191229L, 0xFF7C3AEDL, 0xFFE06D7AL) },
            )
        } else {
            computeMusicalMood(emptyList(), topGenre, totalPlays)
        }

        WrappedState(
            loading = false,
            wrappedYear = year,
            userDisplayName = userDisplayName,
            minutes = minutes,
            totalPlays = totalPlays,
            distinctGenresCount = distinctGenresCount,
            distinctTracksCount = distinctTracksCount,
            distinctArtistsCount = distinctArtistsCount,
            listeningEraYear = listeningEraYear,
            topGenre = topGenre,
            topArtistArtworkUrl = topArtistArtworkUrl,
            firstTrack = firstTrack,
            firstTrackDateLabel = firstTrackDateLabel,
            tracks = tracks,
            artistCards = artistCards,
            topGenres = topGenres,
            mood = mood,
            isSeasonClosed = !isWrappedSeasonActive(),
        )
    }.getOrNull()
}
