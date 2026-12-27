package com.gabribu.spitify.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.gabribu.spitify.data.podcast.PodcastProgressDao
import com.gabribu.spitify.data.podcast.PodcastProgressEntity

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
        com.gabribu.spitify.data.friends.SpitifyFriendEntity::class,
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
    abstract fun spitifyFriendDao(): com.gabribu.spitify.data.friends.SpitifyFriendDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: android.content.Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "Spitify.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}

