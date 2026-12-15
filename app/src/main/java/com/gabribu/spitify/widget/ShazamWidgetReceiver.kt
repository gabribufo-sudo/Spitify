package com.gabribu.spitify.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.gabribu.spitify.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shazam / Music Recognition Home Screen Widget.
 *
 * Two-size responsive RemoteViews factory:
 * - Compact (2x2): centered recognition button matching in-app Shazam button design.
 * - Extended (4x2): shows last recognized song with artwork, title, artist,
 *   large recognition button, and play button for the recognized song.
 *
 * Uses the same Liquid Glass red styling as the in-app MusicRecognitionButton.
 */
class ShazamWidgetReceiver : AppWidgetProvider() {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (appWidgetId in ids) {
            runCatching {
                manager.updateAppWidget(appWidgetId, buildShazamWidget(context, appWidgetId))
            }
        }
    }

    companion object {
        internal fun buildShazamWidget(context: Context, appWidgetId: Int): android.widget.RemoteViews {
            // Read the last recognized song from preferences
            val snapshot = ShazamWidgetSnapshot.read(context)
            
            // Determine widget size based on options
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
            val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            
            // Use extended layout if width >= 250dp and height >= 140dp (4x2)
            val isExtended = minWidth >= 250 && minHeight >= 140
            
            val layoutId = if (isExtended) {
                R.layout.widget_shazam_extended
            } else {
                R.layout.widget_shazam_compact
            }
            
            val views = android.widget.RemoteViews(context.packageName, layoutId)
            
            // Bind the widget content
            bindShazamWidget(context, views, snapshot)
            
            return views
        }

        private fun bindShazamWidget(
            context: Context,
            views: android.widget.RemoteViews,
            snapshot: ShazamWidgetSnapshot,
        ) {
            val hasRecognizedSong = snapshot.lastRecognizedTitle.isNotBlank()
            
            if (!hasRecognizedSong) {
                // Empty state: show recognition button
                views.setViewVisibility(R.id.widget_empty_group, android.view.View.VISIBLE)
                views.setViewVisibility(R.id.widget_content_group, android.view.View.GONE)
                
                // The button click launches WidgetRecognitionActivity with autoStart=true
                views.setOnClickPendingIntent(
                    R.id.widget_shazam_button,
                    WidgetActions.recognitionPending(context)
                )
                views.setOnClickPendingIntent(
                    R.id.widget_shazam_button_active,
                    WidgetActions.recognitionPending(context)
                )
            } else {
                // Active state: show recognized song
                views.setViewVisibility(R.id.widget_empty_group, android.view.View.GONE)
                views.setViewVisibility(R.id.widget_content_group, android.view.View.VISIBLE)
                
                // Set song info
                views.setTextViewText(R.id.widget_recognized_title, snapshot.lastRecognizedTitle)
                views.setTextViewText(R.id.widget_recognized_artist, snapshot.lastRecognizedArtist)
                
                // Recognition button still works for new recognition
                views.setOnClickPendingIntent(
                    R.id.widget_shazam_button_active,
                    WidgetActions.recognitionPending(context)
                )
                
                // Play button for the recognized song
                views.setViewVisibility(R.id.widget_play_container, android.view.View.VISIBLE)
                views.setOnClickPendingIntent(
                    R.id.widget_play_container,
                    WidgetActions.shazamPlayPending(context)
                )
                
                // Recognition button still works for new recognition
                views.setOnClickPendingIntent(
                    R.id.widget_shazam_button_active,
                    WidgetActions.recognitionPending(context)
                )
            }
        
        // Root click opens app
        views.setOnClickPendingIntent(
            R.id.widget_root,
            WidgetActions.openAppPending(context)
        )
    }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            "com.gabribu.spitify.widget.shazam.action.PLAY_RECOGNIZED" -> {
                val pending = goAsync()
                ioScope.launch {
                    try {
                        // Trigger playback of the last recognized song
                        ShazamWidgetSnapshot.playLastRecognized(context)
                    } finally {
                        runCatching { pending.finish() }
                    }
                }
                return
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ioScope.launch { runCatching { ShazamWidgetUpdater.sync(context) } }
    }
}


