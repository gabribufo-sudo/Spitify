package com.gabribu.vivify.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.gabribu.vivify.data.podcast.PodcastProgressDao
import com.gabribu.vivify.data.podcast.PodcastProgressEntity

@Database(
    entities = [
        ArtworkCacheEntity::class,
        RecommendationExclusionEntity::class,
        SavedPlaylistEntity::class,
        DownloadedTrackEntity::class,
        SongPlayStatsEntity::class,
        ListeningHistoryEntity::class,
        RelatedGraphEdgeEntity::class,
        PodcastProgressEntity::class,
        com.gabribu.vivify.data.friends.VivifyFriendEntity::class,
    ],
    version = 17,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun artworkCacheDao(): ArtworkCacheDao
    abstract fun recommendationExclusionDao(): RecommendationExclusionDao
    abstract fun savedPlaylistDao(): SavedPlaylistDao
    abstract fun downloadedTrackDao(): DownloadedTrackDao
    abstract fun songPlayStatsDao(): SongPlayStatsDao
    abstract fun listeningHistoryDao(): ListeningHistoryDao
    abstract fun relatedGraphDao(): RelatedGraphDao
    abstract fun podcastProgressDao(): PodcastProgressDao
    abstract fun VivifyFriendDao(): com.gabribu.vivify.data.friends.VivifyFriendDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: android.content.Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "Vivify.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}

