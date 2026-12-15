package com.gabribu.spitify.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles pushing updates to all Shazam widget instances.
 * Called when a new song is recognized to update the widget immediately.
 */
object ShazamWidgetUpdater {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Called from the recognition flow when a song is successfully identified. */
    fun onSongRecognized(context: Context, song: com.gabribu.spitify.data.recognition.RecognizedSong) {
        scope.launch {
            // Persist the snapshot
            ShazamWidgetSnapshot.save(context, song)
            
            // Update all widget instances
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ShazamWidgetReceiver::class.java)
            val ids = manager.getAppWidgetIds(component)
            
            for (appWidgetId in ids) {
                runCatching {
                    val manager = AppWidgetManager.getInstance(context)
                    manager.updateAppWidget(appWidgetId, ShazamWidgetReceiver.buildShazamWidget(context, appWidgetId))
                }
            }
        }
    }

    /** Full sync: reads the persisted snapshot and updates all widgets. */
    fun sync(context: Context) {
        scope.launch {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, ShazamWidgetReceiver::class.java)
            val ids = manager.getAppWidgetIds(component)
            
            for (appWidgetId in ids) {
                runCatching {
                    val manager = AppWidgetManager.getInstance(context)
                    manager.updateAppWidget(appWidgetId, ShazamWidgetReceiver.buildShazamWidget(context, appWidgetId))
                }
            }
        }
    }
}


