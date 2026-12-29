package com.gabribu.spitify.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.gabribu.spitify.MainShellActivity
import com.gabribu.spitify.R

/**
 * Liquid Glass 2x2 Quick Access widget with direct shortcuts to Favorites
 * (Playlists/Liked songs) and the standalone Metronome tab.
 */
class QuickAccessWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (appWidgetId in ids) {
            runCatching { manager.updateAppWidget(appWidgetId, buildViews(context)) }
        }
    }

    companion object {
        const val EXTRA_NAV_TARGET = "widget_navigation"
        const val TARGET_FAVORITES = "favorites"
        const val TARGET_METRONOME = "metronome"

        private const val REQ_FAVORITES = 201
        private const val REQ_METRONOME = 202

        private fun navPending(context: Context, requestCode: Int, target: String): PendingIntent {
            val intent = Intent(context, MainShellActivity::class.java).apply {
                putExtra(EXTRA_NAV_TARGET, target)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        internal fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_access)
            views.setOnClickPendingIntent(R.id.widget_root, WidgetActions.openAppPending(context))
            views.setOnClickPendingIntent(
                R.id.widget_quick_favorites,
                navPending(context, REQ_FAVORITES, TARGET_FAVORITES),
            )
            views.setOnClickPendingIntent(
                R.id.widget_quick_metronome,
                navPending(context, REQ_METRONOME, TARGET_METRONOME),
            )
            return views
        }
    }
}
