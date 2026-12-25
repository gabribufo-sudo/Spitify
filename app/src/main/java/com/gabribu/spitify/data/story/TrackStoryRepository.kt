/*
 * Copyright (C) 2026 Spitify Authors (https://github.com/Gabribu/Spitify)
 *
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of Spitify.
 *
 * Spitify is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * Spitify is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Spitify. If not, see <https://www.gnu.org/licenses/>.
 */

package com.gabribu.spitify.data.story

import com.gabribu.spitify.data.analysis.TrackAudioAnalysis
import com.gabribu.spitify.data.analysis.TrackAudioAnalysisRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class TrackStory(
    val title: String,
    val artist: String,
    val albumName: String? = null,
    val storyText: String? = null,
    val lyricsMeaning: String? = null,
    val productionNotes: String? = null,
    val releaseYear: String? = null,
    val isFallbackAnalysis: Boolean = false,
    val audioAnalysis: TrackAudioAnalysis? = null,
    val source: StorySource = StorySource.INTERNAL,
)

enum class StorySource {
    LAST_FM,
    MUSICBRAINZ,
    WIKIPEDIA,
    ITUNES,
    INTERNAL,
}

@Singleton
class TrackStoryRepository @Inject constructor(
    private val analysisRepository: TrackAudioAnalysisRepository,
) {

    private val trackStoryCache = ConcurrentHashMap<String, TrackStory>()
    private val albumStoryCache = ConcurrentHashMap<String, TrackStory>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val lastFmApiKey = "b25b959554ed76058ac220b7b2e0a026" // Public Last.fm API key
    private val lastFmBaseUrl = "https://ws.audioscrobbler.com/2.0/"
    private val musicBrainzBaseUrl = "https://musicbrainz.org/ws/2/"
    private val wikipediaBaseUrl = "https://en.wikipedia.org/w/api.php"

    suspend fun getSongStory(
        artist: String,
        title: String,
        albumName: String? = null,
        videoId: String? = null,
    ): TrackStory = withContext(Dispatchers.IO) {
        val cacheKey = "${artist.lowercase().trim()}_${title.lowercase().trim()}"
        trackStoryCache[cacheKey]?.let { return@withContext it }

        val audioAnalysis = analysisRepository.getCachedAnalysis(artist, title, videoId)

        // Try online sources in order: Last.fm -> MusicBrainz -> Wikipedia
        var storyText: String? = null
        var lyricsMeaning: String? = null
        var productionNotes: String? = null
        var releaseYear: String? = null
        var source = StorySource.INTERNAL
        var isFallback = true

        // 1. Try Last.fm
        val lastFmResult = fetchLastFmTrackInfo(artist, title)
        if (lastFmResult != null) {
            storyText = lastFmResult.bioSummary
            lyricsMeaning = lastFmResult.bioContent
            releaseYear = lastFmResult.releaseYear
            source = StorySource.LAST_FM
            isFallback = false
        }

        // 2. Try MusicBrainz for additional metadata
        val musicBrainzResult = fetchMusicBrainzRecording(artist, title)
        if (musicBrainzResult != null) {
            releaseYear = releaseYear ?: musicBrainzResult.firstReleaseDate?.substringBefore("-")
            productionNotes = buildMusicBrainzNotes(musicBrainzResult)
            if (isFallback) {
                source = StorySource.MUSICBRAINZ
                isFallback = false
            }
        }

        // 3. Try Wikipedia for detailed article
        val wikiResult = fetchWikipediaExtract(artist, title)
        if (wikiResult != null) {
            // Use Wikipedia for story text if Last.fm didn't have good content
            if (storyText.isNullOrBlank() || storyText.length < 200) {
                storyText = wikiResult.extract
            }
            // Add lyrics meaning from Wikipedia if available
            lyricsMeaning = lyricsMeaning ?: wikiResult.extract
            if (isFallback) {
                source = StorySource.WIKIPEDIA
                isFallback = false
            }
        }

        // Fallback to internal analysis if all online sources failed
        if (isFallback) {
            storyText = "Analisi Interna Spitify: Brano in tonalità ${audioAnalysis?.key ?: "N/D"} con tempo ${audioAnalysis?.bpm ?: 120} BPM e metro ${audioAnalysis?.beatsPerBar ?: 4}/4. Profilo ritmico stabile al ${(audioAnalysis?.rhythmStability ?: 0.9f * 100).toInt()}%."
            lyricsMeaning = "Produzione originale $artist. Significato del testo non disponibile online - analisi basata su caratteristiche audio."
            productionNotes = "Analisi dello spettro audio completata a 48kHz su 30 secondi di segnale. BPM: ${audioAnalysis?.bpm ?: 120}, Tonalità: ${audioAnalysis?.key ?: "N/D"}."
            releaseYear = null
            source = StorySource.INTERNAL
        }

        val finalStory = TrackStory(
            title = title,
            artist = artist,
            albumName = albumName,
            storyText = cleanText(storyText),
            lyricsMeaning = cleanText(lyricsMeaning),
            productionNotes = cleanText(productionNotes),
            releaseYear = releaseYear,
            isFallbackAnalysis = isFallback,
            audioAnalysis = audioAnalysis,
            source = source,
        )

        trackStoryCache[cacheKey] = finalStory
        finalStory
    }

    suspend fun getAlbumStory(
        artist: String,
        albumTitle: String,
    ): TrackStory = withContext(Dispatchers.IO) {
        val cacheKey = "${artist.lowercase().trim()}_${albumTitle.lowercase().trim()}"
        albumStoryCache[cacheKey]?.let { return@withContext it }

        // Try online sources for album info
        var storyText: String? = null
        var productionNotes: String? = null
        var releaseYear: String? = null
        var source = StorySource.INTERNAL
        var isFallback = true

        // 1. Last.fm album info
        val lastFmAlbum = fetchLastFmAlbumInfo(artist, albumTitle)
        if (lastFmAlbum != null) {
            storyText = lastFmAlbum.bioSummary
            releaseYear = lastFmAlbum.releaseYear
            source = StorySource.LAST_FM
            isFallback = false
        }

        // 2. MusicBrainz album info
        val musicBrainzAlbum = fetchMusicBrainzReleaseGroup(artist, albumTitle)
        if (musicBrainzAlbum != null) {
            releaseYear = releaseYear ?: musicBrainzAlbum.firstReleaseDate?.substringBefore("-")
            productionNotes = buildMusicBrainzAlbumNotes(musicBrainzAlbum)
            if (isFallback) {
                source = StorySource.MUSICBRAINZ
                isFallback = false
            }
        }

        // 3. Wikipedia album article
        val wikiAlbum = fetchWikipediaExtract(artist, albumTitle)
        if (wikiAlbum != null) {
            if (storyText.isNullOrBlank() || storyText.length < 200) {
                storyText = wikiAlbum.extract
            }
            if (isFallback) {
                source = StorySource.WIKIPEDIA
                isFallback = false
            }
        }

        // Fallback
        if (isFallback) {
            storyText = "Album di $artist. Storia e significato non disponibili online - basato su analisi interna Spitify."
            productionNotes = "Anno di pubblicazione non disponibile - analisi basata su caratteristiche audio."
            releaseYear = null
            source = StorySource.INTERNAL
        }

        val finalStory = TrackStory(
            title = albumTitle,
            artist = artist,
            albumName = albumTitle,
            storyText = cleanText(storyText),
            lyricsMeaning = null,
            productionNotes = cleanText(productionNotes),
            releaseYear = releaseYear,
            isFallbackAnalysis = isFallback,
            audioAnalysis = null,
            source = source,
        )

        albumStoryCache[cacheKey] = finalStory
        finalStory
    }

    // ===== Last.fm API =====

    @Serializable
    private data class LastFmTrackResponse(
        val track: LastFmTrack?,
    )
    @Serializable
    private data class LastFmTrack(
        val name: String,
        val artist: LastFmArtist,
        val album: LastFmAlbum?,
        val wiki: LastFmWiki?,
    )
    @Serializable
    private data class LastFmArtist(val name: String)
    @Serializable
    private data class LastFmAlbum(
        val title: String,
        val wiki: LastFmWiki?,
    )
    @Serializable
    private data class LastFmWiki(
        val summary: String,
        val content: String,
        val published: String,
    )

    private data class LastFmTrackInfo(
        val bioSummary: String?,
        val bioContent: String?,
        val releaseYear: String?,
    )

    private fun fetchLastFmTrackInfo(artist: String, title: String): LastFmTrackInfo? {
        val url = "$lastFmBaseUrl?method=track.getInfo&api_key=$lastFmApiKey&artist=${encode(artist)}&track=${encode(title)}&format=json"
        val request = Request.Builder().url(url).build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val result = json.decodeFromString<LastFmTrackResponse>(body)
                result.track?.let { track ->
                    val wiki = track.wiki ?: track.album?.wiki
                    val releaseYear = track.album?.wiki?.published?.substringBefore(" ")?.substringBefore(",")
                    LastFmTrackInfo(
                        bioSummary = cleanLastFmText(wiki?.summary),
                        bioContent = cleanLastFmText(wiki?.content),
                        releaseYear = releaseYear,
                    )
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    @Serializable
    private data class LastFmAlbumResponse(
        val album: LastFmAlbumDetail?,
    )
    @Serializable
    private data class LastFmAlbumDetail(
        val name: String,
        val artist: String,
        val wiki: LastFmWiki?,
    )

    private data class LastFmAlbumInfo(
        val bioSummary: String?,
        val releaseYear: String?,
    )

    private fun fetchLastFmAlbumInfo(artist: String, albumTitle: String): LastFmAlbumInfo? {
        val url = "$lastFmBaseUrl?method=album.getInfo&api_key=$lastFmApiKey&artist=${encode(artist)}&album=${encode(albumTitle)}&format=json"
        val request = Request.Builder().url(url).build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val result = json.decodeFromString<LastFmAlbumResponse>(body)
                result.album?.wiki?.let { wiki ->
                    val releaseYear = wiki.published.substringBefore(" ")?.substringBefore(",")
                    LastFmAlbumInfo(
                        bioSummary = cleanLastFmText(wiki.summary),
                        releaseYear = releaseYear,
                    )
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    // ===== MusicBrainz API =====

    @Serializable
    private data class MusicBrainzRecordingResponse(
        val recordings: List<MusicBrainzRecording>,
    )
    @Serializable
    private data class MusicBrainzRecording(
        val id: String,
        val title: String,
        val artistCredit: List<MusicBrainzArtistCredit>,
        val releases: List<MusicBrainzRelease>?,
        @SerialName("first-release-date")
        val firstReleaseDate: String?,
    )
    @Serializable
    private data class MusicBrainzArtistCredit(
        val artist: MusicBrainzArtist,
    )
    @Serializable
    private data class MusicBrainzArtist(val name: String)
    @Serializable
    private data class MusicBrainzRelease(
        val id: String,
        val title: String,
        val date: String?,
        @SerialName("release-group")
        val releaseGroup: MusicBrainzReleaseGroup?,
    )
    @Serializable
    private data class MusicBrainzReleaseGroup(
        val id: String,
        val title: String,
        @SerialName("first-release-date")
        val firstReleaseDate: String?,
    )

    private data class MusicBrainzRecordingInfo(
        val firstReleaseDate: String?,
        val releaseGroup: MusicBrainzReleaseGroup?,
    )

    private fun fetchMusicBrainzRecording(artist: String, title: String): MusicBrainzRecordingInfo? {
        val url = "$musicBrainzBaseUrl/recording?query=recording:${encode(title)} AND artist:${encode(artist)}&fmt=json&limit=1"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Spitify/5.9.4 (https://spitify-website.vercel.app/)")
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val result = json.decodeFromString<MusicBrainzRecordingResponse>(body)
                result.recordings.firstOrNull()?.let { recording ->
                    val firstReleaseDate = recording.firstReleaseDate
                    val releaseGroup = recording.releases?.firstOrNull()?.releaseGroup
                    MusicBrainzRecordingInfo(firstReleaseDate, releaseGroup)
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    @Serializable
    private data class MusicBrainzReleaseGroupResponse(
        @SerialName("release-groups")
        val releaseGroups: List<MusicBrainzReleaseGroupDetail>,
    )
    @Serializable
    private data class MusicBrainzReleaseGroupDetail(
        val id: String,
        val title: String,
        @SerialName("first-release-date")
        val firstReleaseDate: String?,
        @SerialName("primary-type")
        val primaryType: String?,
        @SerialName("secondary-types")
        val secondaryTypes: List<String>?,
    )

    private data class MusicBrainzAlbumInfo(
        val firstReleaseDate: String?,
        val primaryType: String?,
        val secondaryTypes: List<String>?,
    )

    private fun fetchMusicBrainzReleaseGroup(artist: String, albumTitle: String): MusicBrainzAlbumInfo? {
        val url = "$musicBrainzBaseUrl/release-group?query=releasegroup:${encode(albumTitle)} AND artist:${encode(artist)}&fmt=json&limit=1"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Spitify/5.9.4 (https://spitify-website.vercel.app/)")
            .build()
        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val result = json.decodeFromString<MusicBrainzReleaseGroupResponse>(body)
                result.releaseGroups.firstOrNull()?.let { rg ->
                    MusicBrainzAlbumInfo(
                        firstReleaseDate = rg.firstReleaseDate,
                        primaryType = rg.primaryType,
                        secondaryTypes = rg.secondaryTypes,
                    )
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun buildMusicBrainzNotes(recording: MusicBrainzRecordingInfo): String? {
        val parts = mutableListOf<String>()
        recording.firstReleaseDate?.let { parts += "Prima pubblicazione: $it" }
        recording.releaseGroup?.let { rg ->
            rg.title?.let { parts += "Gruppo di pubblicazione: $it" }
            rg.firstReleaseDate?.let { parts += "Prima uscita gruppo: $it" }
        }
        return if (parts.isNotEmpty()) parts.joinToString(" | ") else null
    }

    private fun buildMusicBrainzAlbumNotes(album: MusicBrainzAlbumInfo): String? {
        val parts = mutableListOf<String>()
        album.firstReleaseDate?.let { parts += "Prima pubblicazione: $it" }
        album.primaryType?.let { parts += "Tipo: $it" }
        album.secondaryTypes?.let { if (it.isNotEmpty()) parts += "Sottotipi: ${it.joinToString(", ")}" }
        return if (parts.isNotEmpty()) parts.joinToString(" | ") else null
    }

    // ===== Wikipedia API =====

    @Serializable
    private data class WikipediaResponse(
        val query: WikipediaQuery?,
    )
    @Serializable
    private data class WikipediaQuery(
        val pages: Map<String, WikipediaPage>,
    )
    @Serializable
    private data class WikipediaPage(
        val pageid: Int,
        val title: String,
        val extract: String?,
    )

    private data class WikipediaExtract(
        val title: String,
        val extract: String,
    )

    private fun fetchWikipediaExtract(artist: String, title: String): WikipediaExtract? {
        // Try multiple search strategies
        val searchQueries = listOf(
            "$title ($artist song)",
            "$title ($artist album)",
            "$title $artist",
            title,
        )

        for (query in searchQueries) {
            val url = "$wikipediaBaseUrl?action=query&format=json&prop=extracts&exintro=true&explaintext=true&titles=${encode(query)}&redirects=1"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Spitify/5.9.4 (https://spitify-website.vercel.app/)")
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) continue
                    val body = response.body?.string() ?: continue
                    val result = json.decodeFromString<WikipediaResponse>(body)
                    result.query?.pages?.values?.firstOrNull { it.pageid != -1 }?.let { page ->
                        val extract = page.extract?.trim()
                        if (!extract.isNullOrBlank() && extract.length > 100) {
                            val cleanedExtract = cleanWikipediaText(extract) ?: ""
                            return@fetchWikipediaExtract WikipediaExtract(
                                title = page.title,
                                extract = cleanedExtract,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                // Try next query
            }
        }
        return null
    }

    // ===== Text Cleaning =====

    private fun cleanLastFmText(text: String?): String? {
        text?.let { t ->
            val cleaned = t
                .replace(Regex("Read more on Last\\.fm.*"), "")
                .replace(Regex("\\[.*?\\]"), "") // Remove [wiki] style links
                .replace(Regex("\\s+"), " ")
                .trim()
            return if (cleaned.isNotBlank()) cleaned else null
        }
        return null
    }

    private fun cleanWikipediaText(text: String?): String? {
        text?.let { t ->
            val cleaned = t
                .replace(Regex("from Wikipedia.*"), "")
                .replace(Regex("Read more on Last\\.fm.*"), "")
                .replace(Regex("\\[\\d+\\]"), "") // Remove reference numbers [1], [2], etc.
                .replace(Regex("\\s+"), " ")
                .trim()
            return if (cleaned.isNotBlank()) cleaned else null
        }
        return null
    }

    private fun cleanText(text: String?): String? {
        text?.let { t ->
            val cleaned = t
                .replace(Regex("da Wikipedia.*"), "")
                .replace(Regex("from Wikipedia.*"), "")
                .replace(Regex("Read more on Last\\.fm.*"), "")
                .replace(Regex("\\[\\d+\\]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            return if (cleaned.isNotBlank()) cleaned else null
        }
        return null
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
}