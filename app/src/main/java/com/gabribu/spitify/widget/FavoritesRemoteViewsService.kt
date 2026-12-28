package com.gabribu.spitify.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.gabribu.spitify.R
import com.gabribu.spitify.data.local.db.AppDatabase
import com.gabribu.spitify.data.local.db.SavedPlaylistEntity
import org.json.JSONArray

class FavoritesRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return FavoritesRemoteViewsFactory(applicationContext)
    }
}

class FavoritesRemoteViewsFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var tracks = mutableListOf<WidgetTrackItem>()

    data class WidgetTrackItem(
        val videoId: String,
        val title: String,
        val artist: String,
        val artworkUrl: String?,
    )

    override fun onCreate() {}

    override fun onDataSetChanged() {
        runCatching {
            kotlinx.coroutines.runBlocking {
                val db = AppDatabase.getInstance(context)
                val likedPlaylist = db.savedPlaylistDao().getNewestByMode("liked")
                if (likedPlaylist != null && likedPlaylist.tracksJson.isNotBlank()) {
                    val array = JSONArray(likedPlaylist.tracksJson)
                    val list = mutableListOf<WidgetTrackItem>()
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val title = obj.optString("name").ifBlank { obj.optString("title") }
                        val artist = obj.optString("artist")
                        val vid = obj.optString("videoId").ifBlank { obj.optString("url") }
                        val art = obj.optString("image").ifBlank { obj.optString("artworkUrl") }
                        if (title.isNotBlank()) {
                            list.add(WidgetTrackItem(vid, title, artist, art))
                        }
                    }
                    tracks = list
                }
            }
        }
    }

    override fun onDestroy() {
        tracks.clear()
    }

    override fun getCount(): Int = tracks.size

    override fun getViewAt(position: Int): RemoteViews {
        if (position < 0 || position >= tracks.size) {
            return RemoteViews(context.packageName, R.layout.widget_favorite_item)
        }
        val item = tracks[position]
        val views = RemoteViews(context.packageName, R.layout.widget_favorite_item)
        views.setTextViewText(R.id.item_title, item.title)
        views.setTextViewText(R.id.item_artist, item.artist)

        val fillInIntent = Intent().apply {
            putExtra("videoId", item.videoId)
        }
        views.setOnClickFillInIntent(R.id.item_root, fillInIntent)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
