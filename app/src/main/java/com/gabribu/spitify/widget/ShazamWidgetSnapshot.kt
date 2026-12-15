package com.gabribu.spitify.widget

import android.content.Context
import com.gabribu.spitify.data.recognition.RecognizedSong

/**
 * Persistent snapshot of the last recognized song for the Shazam widget.
 * Stored in SharedPreferences for immediate availability on widget placement.
 */
data class ShazamWidgetSnapshot(
    val lastRecognizedTitle: String = "",
    val lastRecognizedArtist: String = "",
    val lastRecognizedArtUrl: String = "",
    val lastRecognizedShazamUrl: String = "",
    val lastRecognizedTimestamp: Long = 0,
) {
    companion object {
        private const val PREFS_NAME = "shazam_widget_snapshot"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_ART_URL = "art_url"
        private const val KEY_SHAZAM_URL = "shazam_url"
        private const val KEY_TIMESTAMP = "timestamp"

        fun read(context: Context): ShazamWidgetSnapshot {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return ShazamWidgetSnapshot(
                lastRecognizedTitle = prefs.getString(KEY_TITLE, "") ?: "",
                lastRecognizedArtist = prefs.getString(KEY_ARTIST, "") ?: "",
                lastRecognizedArtUrl = prefs.getString(KEY_ART_URL, "") ?: "",
                lastRecognizedShazamUrl = prefs.getString(KEY_SHAZAM_URL, "") ?: "",
                lastRecognizedTimestamp = prefs.getLong(KEY_TIMESTAMP, 0),
            )
        }

        fun save(context: Context, song: com.gabribu.spitify.data.recognition.RecognizedSong) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("title", song.title)
                .putString("artist", song.artist)
                .putString("art_url", song.coverUrl ?: "")
                .putString("shazam_url", song.shazamUrl ?: "")
                .putLong("timestamp", System.currentTimeMillis())
                .apply()
        }

        fun playLastRecognized(context: Context) {
            val snapshot = read(context)
            if (snapshot.lastRecognizedShazamUrl.isNotBlank()) {
                // Start the WidgetRecognitionActivity which will handle playback
                val intent = android.content.Intent(context, com.gabribu.spitify.ui.recognition.WidgetRecognitionActivity::class.java)
                    .putExtra("auto_play_shazam_url", snapshot.lastRecognizedShazamUrl)
                    .putExtra("auto_play_title", snapshot.lastRecognizedTitle)
                    .putExtra("auto_play_artist", snapshot.lastRecognizedArtist)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                context.startActivity(intent)
            }
        }
    }
}


