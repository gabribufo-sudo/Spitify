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

package com.gabribu.spitify.data.analysis

/**
 * Result of internal audio analysis for a specific track.
 * Stores rhythm, key, and 4-stem instrument presence metrics (Drums, Vocals, Bass, Other).
 */
data class TrackAudioAnalysis(
    val trackKey: String,
    val bpm: Int,
    val beatsPerBar: Int = 4,
    val firstBeatOffsetMs: Long = 0L,
    val key: String? = null,
    val keyConfidence: Float = 0.8f,
    val confidence: Float = 0.85f,
    val drumsLevel: Float = 0.85f,
    val vocalsLevel: Float = 0.85f,
    val bassLevel: Float = 0.85f,
    val otherLevel: Float = 0.85f,
    val rhythmStability: Float = 0.9f,
    val timestamp: Long = System.currentTimeMillis(),
)