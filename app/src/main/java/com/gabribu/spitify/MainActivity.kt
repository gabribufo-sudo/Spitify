package com.gabribu.spitify

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.ui.common.ArtworkViewModel
import com.gabribu.spitify.ui.common.LocalArtworkViewModel
import com.gabribu.spitify.ui.common.LocalArtworkCellular
import com.gabribu.spitify.util.AppLocaleManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.gabribu.spitify.data.repository.LastFmAuthCallbackCoordinator
import com.gabribu.spitify.ui.navigation.SpitifyNavHost
import com.gabribu.spitify.ui.navigation.Screen
import com.gabribu.spitify.ui.player.PlayerHost
import com.gabribu.spitify.ui.theme.SpitifyTheme
import com.gabribu.spitify.ui.theme.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

// Last.fm redirects its Custom Tab to this Activity after approval.
@AndroidEntryPoint
open class MainShellActivity : androidx.fragment.app.FragmentActivity() {

    @Inject
    lateinit var lastFmAuthCallback: LastFmAuthCallbackCoordinator

    @Inject
    lateinit var linkPlaybackResolver: dagger.Lazy<com.gabribu.spitify.playback.LinkPlaybackResolver>

    @Inject
    lateinit var appRouteNavigator: dagger.Lazy<com.gabribu.spitify.ui.navigation.AppRouteNavigator>

    @Inject
    lateinit var settingsPreferences: com.gabribu.spitify.data.local.SettingsPreferences

    @Inject
    lateinit var appLocaleManager: AppLocaleManager

    @Inject
    lateinit var trackDownloadManager: dagger.Lazy<com.gabribu.spitify.data.download.TrackDownloadManager>

    @Inject
    lateinit var musicPlayer: dagger.Lazy<com.gabribu.spitify.playback.MusicPlayer>

    @Inject
    lateinit var friendsRepository: dagger.Lazy<com.gabribu.spitify.data.friends.FriendsRepository>

    private val audioPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { trackDownloadManager.get().restoreDownloadsAfterReinstall() }
            }
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        checkAndRequestAudioPermission()
    }

    override fun attachBaseContext(newBase: Context) {
        // FragmentActivity gets no AppCompat locale backport, so pin the
        // selected locale here on every creation (all API levels).
        super.attachBaseContext(AppLocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupTrail.mark("activity.onCreate.start")
        // Must be called before super.onCreate() and before setContent().
        val splashScreen = runCatching { installSplashScreen() }
            .onFailure { android.util.Log.e(STARTUP_TAG, "Splash compatibility layer unavailable", it) }
            .getOrNull()
        super.onCreate(savedInstanceState)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Adopt choices made via system Settings -> App languages so the
            // in-app picker shows the truth. The framework recreates us itself.
            lifecycleScope.launch {
                runCatching { appLocaleManager.syncFromSystemIfNeeded() }
            }
        } else {
            // No framework per-app locales here: recreate once per language
            // change so attachBaseContext re-wraps with the new locale.
            // drop(1) skips the initial emission — recreation never loops.
            lifecycleScope.launch {
                runCatching {
                    settingsPreferences.settings
                        .map { it.appLanguageTag }
                        .distinctUntilChanged()
                        .drop(1)
                        .collect { recreate() }
                }
            }
        }
        // Launch intents (play-from-search, shared/opened links, deep nav) must
        // only be consumed on the first creation. On rotation or config-change
        // recreation (savedInstanceState != null) re-running them would re-fire
        // playback or re-navigate; subsequent intents arrive via onNewIntent.
        if (savedInstanceState == null) {
            runCatching { lastFmAuthCallback.capture(intent) }
                .onFailure { android.util.Log.e(STARTUP_TAG, "Auth callback ignored during startup", it) }
            handlePlaybackIntent(intent)
            handleNavigationIntent(intent)
        }
        runCatching {
            splashScreen?.setOnExitAnimationListener { provider ->
                runCatching {
                    provider.view.animate()
                        .alpha(0f)
                        .scaleX(1.025f)
                        .scaleY(1.025f)
                        .setDuration(260L)
                        .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f))
                        .withEndAction { runCatching { provider.remove() } }
                        .start()
                }.onFailure {
                    android.util.Log.w(STARTUP_TAG, "Splash exit animation skipped", it)
                    runCatching { provider.remove() }
                }
            }
        }.onFailure { android.util.Log.w(STARTUP_TAG, "Splash exit listener unavailable", it) }
        runCatching {
            enableEdgeToEdge(
                statusBarStyle = androidx.activity.SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
                navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    display
                } else {
                    @Suppress("DEPRECATION")
                    windowManager.defaultDisplay
                }
                val modes = currentDisplay?.supportedModes
                val maxRefreshMode = modes?.maxByOrNull { it.refreshRate }
                if (maxRefreshMode != null && maxRefreshMode.refreshRate > 60f) {
                    val params = window.attributes
                    params.preferredDisplayModeId = maxRefreshMode.modeId
                    window.attributes = params
                }
            }
        }
        if (savedInstanceState == null) {
            val needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

            if (needsNotificationPermission) {
                runCatching { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    .onFailure {
                        android.util.Log.w(STARTUP_TAG, "Notification permission request skipped", it)
                        checkAndRequestAudioPermission()
                    }
            } else {
                checkAndRequestAudioPermission()
            }
        }

        setContent {
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val themeState by themeViewModel.uiState.collectAsStateWithLifecycle()

            SpitifyTheme(themeState = themeState) {
                val currentConfig = androidx.compose.ui.platform.LocalViewConfiguration.current
                val customViewConfig = androidx.compose.runtime.remember(currentConfig) {
                    object : androidx.compose.ui.platform.ViewConfiguration by currentConfig {
                        override val touchSlop: Float
                            get() = currentConfig.touchSlop * 1.5f
                        override val minimumTouchTargetSize: androidx.compose.ui.unit.DpSize
                            get() = androidx.compose.ui.unit.DpSize(48.dp, 48.dp)
                    }
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalViewConfiguration provides customViewConfig
                ) {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = backStackEntry?.destination?.route
                    val hasBottomNavigation = currentRoute == Screen.MainShell.route && !themeState.hideNavTabs
                    val isJamScreen = currentRoute == Screen.Jam.route || currentRoute?.startsWith("jam") == true

                    val isWebLoginScreen = currentRoute == Screen.SpotifyLogin.route ||
                        currentRoute == Screen.SpotifyTokenImport.route ||
                        currentRoute == Screen.YouTubeLogin.route

                    val hideFullscreenChrome = isJamScreen ||
                        currentRoute?.startsWith(Screen.SpitifyWrapped.route) == true ||
                        currentRoute?.startsWith("wrapped_party") == true

                    val artworkVm: ArtworkViewModel = hiltViewModel()
                    val artworkCellular by artworkVm.isCellular.collectAsStateWithLifecycle()

                    CompositionLocalProvider(
                        LocalArtworkViewModel provides artworkVm,
                        LocalArtworkCellular provides artworkCellular,
                    ) {
                        PlayerHost(
                            hasBottomNavigation = hasBottomNavigation,
                            material3NavigationEnabled = themeState.md3NavBar,
                            hideMiniPlayer = hideFullscreenChrome,
                            webContentScreen = isWebLoginScreen,
                        ) {
                            SpitifyNavHost(navController)
                        }
                    }
                }
            }
        }
        StartupTrail.mark("activity.content.set")
        // First drawn frame: if the process dies between content.set and
        // here, the killer lives in first composition (theme/backdrop/mini
        // player init). Past this point the UI is alive.
        runCatching {
            window.decorView.viewTreeObserver.addOnPreDrawListener(
                object : android.view.ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        runCatching {
                            window.decorView.viewTreeObserver.removeOnPreDrawListener(this)
                        }
                        StartupTrail.mark("activity.firstFrame")
                        return true
                    }
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighestSupportedRefreshRate()
    }

    /**
     * Buffered log records are written on a 200ms cadence, so anything logged
     * just before the app leaves the foreground would otherwise sit unwritten
     * until the next launch.
     */
    override fun onStop() {
        super.onStop()
        com.gabribu.spitify.diagnostics.AppLog.flush()
    }

    /**
     * Marks the session as ended on purpose, so the next launch does not report
     * a phantom "ended without a clean-shutdown marker".
     *
     * `isFinishing` excludes configuration changes, which destroy and recreate
     * this activity while the session is plainly still alive.
     */
    override fun onDestroy() {
        if (isFinishing) {
            com.gabribu.spitify.diagnostics.Diagnostics.markCleanShutdown(this)
        }
        super.onDestroy()
    }

    /**
     * Ask the window scheduler for the panel's fastest supported rate. This is
     * a preference, not a forced mode: Android can still lower it for battery,
     * thermals or a user's display setting, and 60 Hz panels remain at 60 Hz.
     */
    @Suppress("DEPRECATION")
    private fun requestHighestSupportedRefreshRate() {
        runCatching {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display ?: windowManager.defaultDisplay
            } else {
                windowManager.defaultDisplay
            }
            val currentMode = display.mode
            val matchingModes = display.supportedModes.filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            val highestMode = matchingModes.maxByOrNull { it.refreshRate } ?: currentMode
            val attributes = window.attributes
            var changed = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && attributes.preferredDisplayModeId != highestMode.modeId) {
                attributes.preferredDisplayModeId = highestMode.modeId
                changed = true
            }
            if (attributes.preferredRefreshRate != highestMode.refreshRate) {
                attributes.preferredRefreshRate = highestMode.refreshRate
                changed = true
            }
            if (changed) {
                window.attributes = attributes
            }
        }
    }

    private fun handlePlaybackIntent(intent: Intent?) {
        if (intent?.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            val playbackIntent = Intent(this, com.gabribu.spitify.playback.MusicPlaybackService::class.java)
                .setAction(intent.action)
            intent.extras?.let { playbackIntent.putExtras(it) }
            androidx.core.content.ContextCompat.startForegroundService(this, playbackIntent)
            return
        }
        val uri = intent?.data ?: intent?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        val scheme = uri?.scheme.orEmpty().lowercase()
        val host = uri?.host.orEmpty().lowercase()
        val isSupportedMusicLink = intent?.action == Intent.ACTION_VIEW &&
            (scheme == "http" || scheme == "https") &&
            (host == "youtube.com" || host == "www.youtube.com" ||
                host == "m.youtube.com" || host == "music.youtube.com" || host == "youtu.be" ||
                host == "open.spotify.com" || host == "spotify.link")
        val isLocalAudioIntent = intent?.action == Intent.ACTION_VIEW &&
            (scheme == "content" || scheme == "file") &&
            uri != null
        val hasPlaybackTarget = isSupportedMusicLink || isLocalAudioIntent || intent?.action == Intent.ACTION_SEND
        if (hasPlaybackTarget) {
            runCatching { linkPlaybackResolver.get().handleIntent(intent) }
        }
    }

    private fun handleNavigationIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.getStringExtra("widget_navigation")) {
            "search" -> {
                runCatching { appRouteNavigator.get().navigateTo(Screen.Search.createRoute()) }
                return
            }
            com.gabribu.spitify.widget.QuickAccessWidgetReceiver.TARGET_METRONOME -> {
                runCatching {
                    appRouteNavigator.get().navigateTo(Screen.MainShell.route)
                    appRouteNavigator.get().selectMainTab(com.gabribu.spitify.ui.navigation.MainTab.METRONOME)
                }
                return
            }
            com.gabribu.spitify.widget.QuickAccessWidgetReceiver.TARGET_FAVORITES -> {
                runCatching {
                    appRouteNavigator.get().navigateTo(Screen.MainShell.route)
                    appRouteNavigator.get().selectMainTab(
                        com.gabribu.spitify.ui.navigation.MainTab.PLAYLISTS,
                        openFavorites = true,
                    )
                }
                return
            }
            com.gabribu.spitify.widget.WrappedPartyWidgetReceiver.TARGET_WRAPPED -> {
                runCatching { appRouteNavigator.get().navigateTo(Screen.SpitifyWrapped.route) }
                return
            }
            com.gabribu.spitify.widget.WrappedPartyWidgetReceiver.TARGET_WRAPPED_PARTY -> {
                runCatching { appRouteNavigator.get().navigateTo(Screen.WrappedParty.createRoute()) }
                return
            }
        }
        val uri = intent.data
        val actionParam = uri?.getQueryParameter("action").orEmpty()
        val isFriendDeepLink = (uri?.scheme.equals("spitify", ignoreCase = true) && uri?.host == "friend") ||
            ((uri?.scheme.equals("https", ignoreCase = true) || uri?.scheme.equals("http", ignoreCase = true)) &&
                ((uri?.host.equals("vivify-download.vercel.app", ignoreCase = true) || uri?.host.equals("spitify-website.vercel.app", ignoreCase = true)) && (actionParam.equals("friend", ignoreCase = true) || uri?.path?.contains("friend") == true) ||
                 uri?.getQueryParameter("spitify_friend") == "1" ||
                 uri?.getQueryParameter("u") != null ||
                 uri?.getQueryParameter("id") != null))
        if (isFriendDeepLink && uri != null) {
            val friendUri = uri
            lifecycleScope.launch(Dispatchers.IO) {
                val added = runCatching { friendsRepository.get().addFromUri(friendUri) }.getOrNull()
                if (added != null) {
                    launch(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            this@MainShellActivity,
                            getString(R.string.friends_added_toast, added.displayName),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            return
        }

        val isJamDeepLink = (uri?.scheme.equals("spitify", ignoreCase = true) && (uri?.host == "jam" || uri?.host == "sync")) ||
            ((uri?.scheme.equals("https", ignoreCase = true) || uri?.scheme.equals("http", ignoreCase = true)) &&
                ((uri?.host.equals("vivify-download.vercel.app", ignoreCase = true) || uri?.host.equals("spitify-website.vercel.app", ignoreCase = true)) && (actionParam.equals("jam", ignoreCase = true) || uri?.path?.contains("jam") == true) ||
                 uri?.host == "jam.clashgram.org" || uri?.host == "jam.clashprojects.qd.je"))
        if (isJamDeepLink) {
            val code = uri?.getQueryParameter("code")
            runCatching { appRouteNavigator.get().navigateTo(Screen.Jam.createRoute(code)) }
            return
        }

        val isWrappedPartyDeepLink = (uri?.scheme.equals("spitify", ignoreCase = true) && uri?.host == "wrapped-party") ||
            ((uri?.scheme.equals("https", ignoreCase = true) || uri?.scheme.equals("http", ignoreCase = true)) &&
                (uri?.host.equals("vivify-download.vercel.app", ignoreCase = true) || uri?.host.equals("spitify-website.vercel.app", ignoreCase = true)) && (actionParam.equals("wrapped", ignoreCase = true) || uri?.path?.contains("wrapped-party") == true))
        if (isWrappedPartyDeepLink) {
            val rawData = uri?.getQueryParameter("data") ?: uri?.getQueryParameter("ids") ?: uri?.getQueryParameter("id")
            val ids = rawData?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
            runCatching { appRouteNavigator.get().navigateTo(Screen.WrappedParty.createRoute(ids)) }
            return
        }
        val navigateTarget = intent.getStringExtra(com.gabribu.spitify.data.download.TrackDownloadManager.EXTRA_NAVIGATE_TO)
        val isDownloadsTarget = intent.action == com.gabribu.spitify.data.download.TrackDownloadManager.ACTION_VIEW_DOWNLOADS ||
            navigateTarget == Screen.Downloads.route
        if (isDownloadsTarget) {
            runCatching { appRouteNavigator.get().navigateTo(Screen.Downloads.route) }
            return
        }
        if (navigateTarget == Screen.NewReleases.route) {
            runCatching { appRouteNavigator.get().navigateTo(Screen.NewReleases.route) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        runCatching { lastFmAuthCallback.capture(intent) }
        handlePlaybackIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun checkAndRequestAudioPermission() {
        if (hasPromptedAudioThisSession) return
        hasPromptedAudioThisSession = true

        if (com.gabribu.spitify.data.download.TrackDownloadManager.isDownloadsScanned(this)) return

        val requiredPermission = com.gabribu.spitify.data.download.TrackDownloadManager.getRequiredAudioPermission()
        if (checkSelfPermission(requiredPermission) == PackageManager.PERMISSION_GRANTED) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { trackDownloadManager.get().restoreDownloadsAfterReinstall() }
            }
            return
        }

        runCatching {
            audioPermissionLauncher.launch(requiredPermission)
        }.onFailure {
            android.util.Log.w(STARTUP_TAG, "Audio permission request skipped", it)
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) {
            val player = runCatching { musicPlayer.get() }.getOrNull()
            if (player != null && player.state.value.isCasting) {
                when (event.keyCode) {
                    android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                        val current = player.state.value.appVolume
                        player.setAppVolume((current + 0.05f).coerceIn(0f, 1f))
                        return true
                    }
                    android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        val current = player.state.value.appVolume
                        player.setAppVolume((current - 0.05f).coerceIn(0f, 1f))
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private companion object {
        const val STARTUP_TAG = "SpitifyStartup"
        @Volatile
        var hasPromptedAudioThisSession = false
    }
}

/** Legacy alias class retained for backwards compatibility with any explicit intents. */
@AndroidEntryPoint
class MainActivity : MainShellActivity()



