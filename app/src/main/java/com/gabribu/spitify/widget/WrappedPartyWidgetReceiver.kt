package com.gabribu.spitify.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.gabribu.spitify.MainShellActivity
import com.gabribu.spitify.R
import java.util.Calendar

/**
 * 3D Ultra-Liquid Glass 2x2 Home Screen widget with instant shortcuts to
 * Spitify Wrapped and Wrapped Party with friends.
 */
class WrappedPartyWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (appWidgetId in ids) {
            runCatching { manager.updateAppWidget(appWidgetId, buildViews(context)) }
        }
    }

    companion object {
        const val TARGET_WRAPPED = "wrapped"
        const val TARGET_WRAPPED_PARTY = "wrapped_party"

        private const val REQ_WRAPPED = 211
        private const val REQ_WRAPPED_PARTY = 212

        private fun navPending(context: Context, requestCode: Int, target: String): PendingIntent {
            val intent = Intent(context, MainShellActivity::class.java).apply {
                putExtra(QuickAccessWidgetReceiver.EXTRA_NAV_TARGET, target)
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
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val views = RemoteViews(context.packageName, R.layout.widget_wrapped_party)
            views.setTextViewText(R.id.widget_wrapped_heading, "SPITIFY WRAPPED $year")
            views.setOnClickPendingIntent(
                R.id.widget_wrapped_root,
                navPending(context, REQ_WRAPPED, TARGET_WRAPPED),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_open_wrapped,
                navPending(context, REQ_WRAPPED, TARGET_WRAPPED),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_open_party,
                navPending(context, REQ_WRAPPED_PARTY, TARGET_WRAPPED_PARTY),
            )
            return views
        }
    }
}
