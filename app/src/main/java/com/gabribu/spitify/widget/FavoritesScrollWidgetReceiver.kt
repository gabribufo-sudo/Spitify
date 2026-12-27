package com.gabribu.spitify.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.gabribu.spitify.MainShellActivity
import com.gabribu.spitify.R

class FavoritesScrollWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (appWidgetId in ids) {
            runCatching { manager.updateAppWidget(appWidgetId, buildViews(context, appWidgetId)) }
        }
    }

    companion object {
        fun buildViews(context: Context, appWidgetId: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_favorites_scroll)

            val serviceIntent = Intent(context, FavoritesRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.widget_favorites_list, serviceIntent)

            val clickIntent = Intent(context, MainShellActivity::class.java).apply {
                putExtra(QuickAccessWidgetReceiver.EXTRA_NAV_TARGET, "favorites")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            views.setPendingIntentTemplate(R.id.widget_favorites_list, pendingIntent)

            return views
        }
    }
}
