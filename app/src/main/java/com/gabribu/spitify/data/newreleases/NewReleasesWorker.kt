package com.gabribu.spitify.data.newreleases

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gabribu.spitify.R
import com.gabribu.spitify.data.download.TrackDownloadManager
import com.gabribu.spitify.data.music.InnerTubeMusicApi
import com.gabribu.spitify.data.music.YouTubePlaylistSummary
import com.gabribu.spitify.data.repository.HomeArtistItem
import com.gabribu.spitify.data.repository.LocalStatsRepository
import com.gabribu.spitify.ui.navigation.Screen
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/**
 * Matches regional new releases against the user's listened artists while ignoring already-notified items.
 */
internal fun matchNewArtistReleases(
    listenedArtists: List<HomeArtistItem>,
    candidates: List<YouTubePlaylistSummary>,
    seenIds: Set<String>,
): List<YouTubePlaylistSummary> {
    val normalizedArtists = listenedArtists
        .map { it.name.trim().lowercase() }
        .filter { it.length >= 2 }
        .distinct()
    if (normalizedArtists.isEmpty() || candidates.isEmpty()) return emptyList()

    return candidates.filter { release ->
        if (release.id.isBlank() || release.id in seenIds) return@filter false
        val author = release.author.orEmpty().lowercase()
        val title = release.title.lowercase()
        normalizedArtists.any { artist ->
            (author.isNotEmpty() && (author.contains(artist) || artist.contains(author))) ||
                title.contains(artist)
        }
    }
}

/**
 * Periodic WorkManager job that notifies the user when favorite listened artists drop new releases.
 */
class NewReleasesWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Deps {
        fun localStatsRepository(): LocalStatsRepository
        fun innerTubeMusicApi(): InnerTubeMusicApi
    }

    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
        val topArtists = runCatching {
            deps.localStatsRepository().load().topArtists.take(25)
        }.getOrDefault(emptyList())
        if (topArtists.isEmpty()) return Result.success()

        val innerTube = deps.innerTubeMusicApi()
        val candidates = buildList {
            addAll(runCatching { innerTube.fetchNewReleases() }.getOrDefault(emptyList()))
            addAll(runCatching { innerTube.fetchNewReleasesAlbumsGrid().first }.getOrDefault(emptyList()))
        }.distinctBy { it.id }

        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seenIds = prefs.getStringSet(KEY_SEEN_IDS, emptySet()).orEmpty()
        val freshMatches = matchNewArtistReleases(topArtists, candidates, seenIds)
        if (freshMatches.isEmpty()) return Result.success()

        val updatedSeen = (seenIds + freshMatches.map { it.id }).toList().takeLast(150).toSet()
        prefs.edit().putStringSet(KEY_SEEN_IDS, updatedSeen).apply()

        postReleaseNotification(freshMatches)
        return Result.success()
    }

    private fun postReleaseNotification(matches: List<YouTubePlaylistSummary>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(applicationContext)
        val first = matches.first()
        val title = if (matches.size == 1) {
            "Nuova uscita: ${first.title}"
        } else {
            "${matches.size} nuove uscite dai tuoi artisti"
        }
        val body = if (matches.size == 1) {
            first.author?.takeIf { it.isNotBlank() } ?: "Scopri il nuovo brano in Nuove uscite"
        } else {
            matches.take(3).joinToString(" • ") { it.title }
        }

        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(TrackDownloadManager.EXTRA_NAVIGATE_TO, Screen.NewReleases.route)
            }
        val contentIntent = launchIntent?.let {
            val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            PendingIntent.getActivity(applicationContext, NOTIFICATION_ID, it, pendingFlags)
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_logo)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "spitify_new_releases_check"
        private const val PREFS_NAME = "spitify_new_releases_worker"
        private const val KEY_SEEN_IDS = "seen_release_ids"
        internal const val CHANNEL_ID = "spitify_new_releases"
        private const val NOTIFICATION_ID = 5942

        fun schedule(context: Context) {
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<NewReleasesWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nuove uscite artisti",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avvisi quando gli artisti che ascolti pubblicano nuovi brani o album"
            }
            manager.createNotificationChannel(channel)
        }
    }
}
