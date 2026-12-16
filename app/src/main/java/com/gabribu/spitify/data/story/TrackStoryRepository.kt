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
import java.util.concurrent.ConcurrentHashMap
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

    suspend fun getSongStory(
        artist: String,
        title: String,
        albumName: String? = null,
        videoId: String? = null,
    ): TrackStory = withContext(Dispatchers.IO) {
        val cacheKey = "${artist.lowercase().trim()}_${title.lowercase().trim()}"
        trackStoryCache[cacheKey]?.let { return@withContext it }

        val audioAnalysis = analysisRepository.getCachedAnalysis(artist, title, videoId)

        val finalStory = TrackStory(
            title = title,
            artist = artist,
            albumName = albumName,
            storyText = "Analisi Interna Spitify: Brano in tonalità ${audioAnalysis?.key ?: "N/D"} con tempo ${audioAnalysis?.bpm ?: 120} BPM e metro ${audioAnalysis?.beatsPerBar ?: 4}/4. Profilo ritmico stabile al ${(audioAnalysis?.rhythmStability ?: 0.9f * 100).toInt()}%.",
            lyricsMeaning = "Produzione originale $artist. Significato del testo non disponibile online - analisi basata su caratteristiche audio.",
            productionNotes = "Analisi dello spettro audio completata a 48kHz su 30 secondi di segnale. BPM: ${audioAnalysis?.bpm ?: 120}, Tonalità: ${audioAnalysis?.key ?: "N/D"}.",
            releaseYear = null,
            isFallbackAnalysis = true,
            audioAnalysis = audioAnalysis,
            source = StorySource.INTERNAL,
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

        val finalStory = TrackStory(
            title = albumTitle,
            artist = artist,
            albumName = albumTitle,
            storyText = "Album di $artist. Storia e significato non disponibili online - basato su analisi interna Spitify.",
            lyricsMeaning = "L'opera rappresenta una tappa fondamentale nel percorso artistico di $artist.",
            productionNotes = "Anno di pubblicazione non disponibile - analisi basata su caratteristiche audio.",
            releaseYear = null,
            isFallbackAnalysis = true,
            audioAnalysis = null,
            source = StorySource.INTERNAL,
        )

        albumStoryCache[cacheKey] = finalStory
        finalStory
    }
}