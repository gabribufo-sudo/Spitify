package com.gabribu.spitify.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "WidgetUpdater"
private const val ART_FILE_NAME = "widget_now_playing_art.png"

/**
 * Single-widget publisher: plain SharedPreferences + AppWidgetManager.
 *
 * Same public API as before (publish / clear / setPlaying / sync /
 * refreshTheme) so MusicPlaybackService,
 * MusicPlayer and SpitifyApplication keep compiling unchanged — but the
 * inside is dependency-free: no Glance, no Hilt, no theme repo.
 *
 * The equalizer/progress live ticker was removed (audit #9): re-pushing
 * every 600ms burned CPU/battery for a cosmetic progress bar. Pushes now
 * happen only on discrete playback/metadata events.
 */
object WidgetUpdater {

    @Volatile
    var animationFrame: Int = 0
        private set

    @Volatile
    var memoryArtBitmap: Bitmap? = null
        internal set

    private val tickerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var progressTickerJob: Job? = null

    /**
     * Lightweight progress updater: runs every 4s ONLY while playing and at least
     * one Extended 4x2 widget (ObsidianGlassWidgetReceiver) is placed on Home.
     */
    fun startWaveAnimation(context: Context) {
        val appContext = context.applicationContext
        if (progressTickerJob?.isActive == true) return
        progressTickerJob = tickerScope.launch {
            while (isActive) {
                delay(4_000L)
                val manager = AppWidgetManager.getInstance(appContext)
                val obsidianIds = runCatching {
                    manager.getAppWidgetIds(ComponentName(appContext, ObsidianGlassWidgetReceiver::class.java))
                }.getOrDefault(IntArray(0))
                if (obsidianIds.isEmpty()) break
                val snapshot = WidgetSnapshot.read(appContext)
                if (!snapshot.isPlaying || !snapshot.hasSession) break
                val fraction = readLiveFraction(appContext, snapshot.progress)
                for (appWidgetId in obsidianIds) {
                    runCatching {
                        val views = ObsidianWidgetViews.build(
                            appContext,
                            appWidgetId,
                            eqFrame = animationFrame,
                            progressOverride = fraction,
                            memoryArt = memoryArtBitmap,
                        )
                        manager.updateAppWidget(appWidgetId, views)
                    }
                }
                animationFrame++
            }
            progressTickerJob = null
        }
    }

    fun stopWaveAnimation() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    // Snapshot write + widget push stay atomic: the playback service and
    // the scrobble listener publish from different threads, and an
    // interleaved write/push pair could otherwise leave stale content on
    // screen with no later event to repair it. The ticker re-push stays
    // outside the mutex (display-only overrides, no disk writes).
    private val publishMutex = Mutex()

    suspend fun publish(
        context: Context,
        title: String,
        artist: String,
        album: String?,
        sourceApp: String,
        sourcePackage: String,
        art: Bitmap?,
        isPlaying: Boolean,
    ) = publishMutex.withLock {
        memoryArtBitmap = art
        val currentSnapshot = WidgetSnapshot.read(context)
        val sameTrack = currentSnapshot.title == title && currentSnapshot.artist == artist
        val keptArtPath = if (sameTrack) currentSnapshot.artPath else null
        // Snapshot the position now: the controller is fresh at publish time.
        val fraction = readLiveFraction(context, 0f)
        val snapshot = WidgetSnapshot(
            title = title,
            artist = artist,
            album = album.orEmpty(),
            sourceApp = sourceApp,
            sourcePackage = sourcePackage,
            artPath = keptArtPath,
            isPlaying = isPlaying,
            hasSession = true,
            progress = fraction,
            currentLyricLine = if (sameTrack) currentSnapshot.currentLyricLine else "",
            nextLyricLine = if (sameTrack) currentSnapshot.nextLyricLine else "",
        )
        // Push first (art travels in memory) so the widget updates at once;
        // the disk cache for process-death recovery is written afterwards.
        WidgetSnapshot.write(context, snapshot)
        pushAll(context)
        if (art != null) {
            writeArt(context, art)?.let { path ->
                if (path != keptArtPath) WidgetSnapshot.write(context, snapshot.copy(artPath = path))
            }
        }
        if (isPlaying) startWaveAnimation(context) else stopWaveAnimation()
    }

    suspend fun clear(context: Context) = publishMutex.withLock {
        memoryArtBitmap = null
        stopWaveAnimation()
        val current = WidgetSnapshot.read(context)
        WidgetSnapshot.write(
            context,
            current.copy(
                artPath = null,
                isPlaying = false,
                hasSession = false,
                progress = 0f,
                currentLyricLine = "",
                nextLyricLine = "",
            ),
        )
        pushAll(context)
    }

    suspend fun publishLyrics(
        context: Context,
        currentLine: String,
        nextLine: String,
    ) = Unit

    /**
     * Immediately reflects widget-originated playback actions while the
     * media-session callback catches up. Always writes and pushes so a
     * stale persisted flag can never leave the play/pause glyph out of
     * sync with the real session.
     */
    suspend fun setPlaying(context: Context, isPlaying: Boolean) = publishMutex.withLock {
        val current = WidgetSnapshot.read(context)
        if (!current.hasSession) return@withLock
        WidgetSnapshot.write(
            context,
            current.copy(isPlaying = isPlaying, progress = readLiveFraction(context, current.progress)),
        )
        pushAll(context)
        if (isPlaying) startWaveAnimation(context) else stopWaveAnimation()
    }

    /** Refreshes a freshly placed widget from persisted state. */
    suspend fun sync(context: Context) {
        pushAll(context)
    }

    /** Re-pushes the widget (theme change is handled by day/night resources). */
    suspend fun refreshTheme(context: Context) {
        pushAll(context)
    }

    /**
     * Pushes the single widget to every placed id. Optional overrides let a
     * caller render a specific frame/progress without touching disk. Returns
     * false when nothing is placed.
     */
    private fun pushAll(context: Context, eqFrame: Int? = null, progressOverride: Float? = null): Boolean =
        runCatching {
            val manager = AppWidgetManager.getInstance(context)
            
            // 1. NowPlaying (4x1)
            val nowPlayingIds = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidgetReceiver::class.java))
            for (appWidgetId in nowPlayingIds) {
                val views = WidgetViews.build(context, appWidgetId, eqFrame, memoryArtBitmap)
                runCatching { manager.updateAppWidget(appWidgetId, views) }
            }
            
            // 2. ObsidianGlass (4x2)
            val obsidianIds = manager.getAppWidgetIds(ComponentName(context, ObsidianGlassWidgetReceiver::class.java))
            for (appWidgetId in obsidianIds) {
                val views = ObsidianWidgetViews.build(context, appWidgetId, eqFrame, progressOverride, memoryArtBitmap)
                runCatching { manager.updateAppWidget(appWidgetId, views) }
            }
            
            // 3. QuickAccess (2x2)
            val quickIds = manager.getAppWidgetIds(ComponentName(context, QuickAccessWidgetReceiver::class.java))
            for (appWidgetId in quickIds) {
                runCatching { manager.updateAppWidget(appWidgetId, QuickAccessWidgetReceiver.buildViews(context)) }
            }
            
            // 4. WrappedParty (2x2)
            val wrappedIds = manager.getAppWidgetIds(ComponentName(context, WrappedPartyWidgetReceiver::class.java))
            for (appWidgetId in wrappedIds) {
                runCatching { manager.updateAppWidget(appWidgetId, WrappedPartyWidgetReceiver.buildViews(context)) }
            }

            // 5. FavoritesScroll (4x2)
            val favIds = manager.getAppWidgetIds(ComponentName(context, FavoritesScrollWidgetReceiver::class.java))
            for (appWidgetId in favIds) {
                runCatching { manager.updateAppWidget(appWidgetId, FavoritesScrollWidgetReceiver.buildViews(context, appWidgetId)) }
            }

            // 6. Vinyl3d (2x2)
            val vinylIds = manager.getAppWidgetIds(ComponentName(context, Vinyl3dWidgetReceiver::class.java))
            for (appWidgetId in vinylIds) {
                runCatching { manager.updateAppWidget(appWidgetId, Vinyl3dWidgetReceiver.buildViews(context)) }
            }

            // 7. LibraryRecents (4x2)
            val libIds = manager.getAppWidgetIds(ComponentName(context, LibraryRecentsWidgetReceiver::class.java))
            for (appWidgetId in libIds) {
                runCatching { manager.updateAppWidget(appWidgetId, LibraryRecentsWidgetReceiver.buildViews(context)) }
            }

            // 8. Shazam (2x2)
            val shazamIds = manager.getAppWidgetIds(ComponentName(context, ShazamWidgetReceiver::class.java))
            for (appWidgetId in shazamIds) {
                runCatching { manager.updateAppWidget(appWidgetId, ShazamWidgetReceiver.buildShazamWidget(context, appWidgetId)) }
            }

            true
        }.onFailure { Log.w(TAG, "widget push failed", it) }.getOrDefault(false)

    /** Live position 0..1 off the MediaController, extrapolated while playing. */
    private fun readLiveFraction(context: Context, fallback: Float): Float = runCatching {
        val controller = WidgetActions.resolveController(context) ?: return fallback
        val state = controller.playbackState ?: return fallback
        val duration = controller.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        if (duration <= 0L) return fallback
        val position = if (state.state == PlaybackState.STATE_PLAYING) {
            state.position + (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime)
        } else {
            state.position
        }
        (position.toFloat() / duration).coerceIn(0f, 1f)
    }.getOrDefault(fallback)

    @Synchronized
    private fun writeArt(context: Context, bitmap: Bitmap): String? = runCatching {
        val file = File(context.filesDir, ART_FILE_NAME)
        val pending = File(context.filesDir, "$ART_FILE_NAME.pending")
        val largest = maxOf(bitmap.width, bitmap.height)
        val cached = if (largest <= 384 && bitmap.config != Bitmap.Config.HARDWARE) bitmap else {
            val scale = 384f / largest
            val soft = if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else bitmap
            Bitmap.createScaledBitmap(
                soft,
                (soft.width * scale).toInt().coerceAtLeast(1),
                (soft.height * scale).toInt().coerceAtLeast(1),
                true,
            ).also { if (soft !== bitmap) soft.recycle() }
        }
        FileOutputStream(pending).use { out -> cached.compress(Bitmap.CompressFormat.JPEG, 92, out) }
        if (cached !== bitmap) cached.recycle()
        if (!pending.renameTo(file)) {
            pending.copyTo(file, overwrite = true)
            pending.delete()
        }
        file.absolutePath
    }.onFailure { Log.w(TAG, "failed to cache widget art", it) }.getOrNull()
}


