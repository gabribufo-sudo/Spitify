package com.gabribu.spitify.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.gabribu.spitify.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Liquid Glass 4x2 Live Lyrics home-screen widget displaying the active synced
 * lyric line and the next line, updated automatically as playback advances.
 */
class LiveLyricsWidgetReceiver : AppWidgetProvider() {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (appWidgetId in ids) {
            runCatching { manager.updateAppWidget(appWidgetId, buildViews(context)) }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WidgetActions.ACTION_TOGGLE -> {
                val pending = goAsync()
                ioScope.launch {
                    try {
                        WidgetActions.performToggle(context)
                    } finally {
                        runCatching { pending.finish() }
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ioScope.launch { runCatching { WidgetUpdater.sync(context) } }
    }

    companion object {
        internal fun buildViews(context: Context, memoryArt: Bitmap? = WidgetUpdater.memoryArtBitmap): RemoteViews {
            val snapshot = WidgetSnapshot.read(context)
            val themed = WidgetTheme.resolve(snapshot.artPath, memoryArt)
            val views = RemoteViews(context.packageName, R.layout.widget_live_lyrics)

            val hasSession = snapshot.hasSession && snapshot.title.isNotBlank()
            views.setTextViewText(
                R.id.widget_lyrics_title,
                if (hasSession) snapshot.title else context.getString(R.string.app_name),
            )
            views.setTextViewText(
                R.id.widget_lyrics_artist,
                if (hasSession) snapshot.artist.ifBlank { context.getString(R.string.app_name) } else "Spitify Lyrics",
            )
            val currentLine = snapshot.currentLyricLine.trim()
            views.setTextViewText(
                R.id.widget_lyrics_current,
                currentLine.ifBlank { context.getString(R.string.widget_live_lyrics_empty) },
            )
            views.setTextViewText(
                R.id.widget_lyrics_next,
                snapshot.nextLyricLine.trim(),
            )
            views.setImageViewResource(
                R.id.widget_lyrics_play_pause,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            if (themed.art != null) {
                views.setImageViewBitmap(R.id.widget_lyrics_art, themed.art)
            } else {
                views.setImageViewResource(R.id.widget_lyrics_art, R.drawable.widget_art_placeholder)
            }

            views.setOnClickPendingIntent(R.id.widget_root, WidgetActions.openAppPending(context))
            views.setOnClickPendingIntent(
                R.id.widget_lyrics_play_pause,
                WidgetActions.togglePending(context, LiveLyricsWidgetReceiver::class.java),
            )
            return views
        }
    }
}
