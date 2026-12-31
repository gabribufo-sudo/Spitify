package com.gabribu.vivify.ui.settings

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.google.common.truth.Truth.assertThat
import com.gabribu.vivify.data.download.TrackDownloadManager
import com.gabribu.vivify.data.local.EqualizerSettings
import com.gabribu.vivify.data.local.MiscSettings
import com.gabribu.vivify.data.local.ScrobblerSettings
import com.gabribu.vivify.data.local.SessionData
import com.gabribu.vivify.data.local.SessionPreferences
import com.gabribu.vivify.data.local.db.RecommendationExclusionEntity
import com.gabribu.vivify.data.model.AuthState
import com.gabribu.vivify.data.repository.ThemeUiState
import com.gabribu.vivify.playback.LoudnessSettings
import com.gabribu.vivify.playback.MusicPlayer
import com.gabribu.vivify.playback.MusicPlayerState
import com.gabribu.vivify.playback.PlayableTrack
import com.gabribu.vivify.data.ytmusic.YtConnection
import com.gabribu.vivify.data.ytmusic.YtSyncState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * Clear-all-data must stop the live player and finish download deletion before
 * session preferences are wiped. Signing out first used to cancel this work.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE, application = Application::class)
class SettingsClearAllDataTest {

    private val mainDispatcher = UnconfinedTestDispatcher(1)
    private val session = MutableStateFlow(SessionData(apiKey = "secret-key", apiSecret = "secret-secret"))
    private val playerState = MutableStateFlow(MusicPlayerState())

    private val authRepository = mockk<com.gabribu.vivify.data.repository.AuthRepository>(relaxed = true)
    private val authCallback = mockk<com.gabribu.vivify.data.repository.LastFmAuthCallbackCoordinator>(relaxed = true)
    private val homeRepository = mockk<com.gabribu.vivify.data.repository.HomeRepository>(relaxed = true)
    private val sessionPreferences = mockk<SessionPreferences>(relaxed = true)
    private val themeRepository = mockk<com.gabribu.vivify.data.repository.ThemeRepository>(relaxed = true)
    private val settingsPreferences = mockk<com.gabribu.vivify.data.local.SettingsPreferences>(relaxed = true)
    private val audioEngine = mockk<dagger.Lazy<com.gabribu.vivify.playback.NativeAudioEngine>>(relaxed = true)
    private val generateRepository = mockk<com.gabribu.vivify.data.generate.GenerateRepository>(relaxed = true)
    private val discoverRepository = mockk<com.gabribu.vivify.data.discover.DiscoverRepository>(relaxed = true)
    private val backupRepository = mockk<com.gabribu.vivify.data.backup.BackupRepository>(relaxed = true)
    private val playlistRepository = mockk<com.gabribu.vivify.data.playlist.PlaylistRepository>(relaxed = true)
    private val musicPlayer = mockk<MusicPlayer>(relaxed = true)
    private val downloadManager = mockk<TrackDownloadManager>(relaxed = true)
    private val fileExportHelper = mockk<com.gabribu.vivify.util.FileExportHelper>(relaxed = true)
    private val scrobblerPreferences = mockk<com.gabribu.vivify.data.local.ScrobblerPreferences>(relaxed = true)
    private val extraScrobblerPreferences = mockk<com.gabribu.vivify.data.scrobbler.ExtraScrobblerPreferences>(relaxed = true)
    private val listenBrainzHistoryImport = mockk<com.gabribu.vivify.data.scrobbler.ListenBrainzHistoryImport>(relaxed = true)
    private val listenBrainzClient = mockk<com.gabribu.vivify.data.scrobbler.ListenBrainzClient>(relaxed = true)
    private val libreFmClient = mockk<com.gabribu.vivify.data.scrobbler.LibreFmClient>(relaxed = true)
    private val discordPresencePreferences = mockk<com.gabribu.vivify.presence.DiscordPresencePreferences>(relaxed = true)
    private val equalizerPreferences = mockk<com.gabribu.vivify.data.local.EqualizerPreferences>(relaxed = true)
    private val loudnessPrefs = mockk<com.gabribu.vivify.playback.LoudnessPrefs>(relaxed = true)
    private val ytAuthManager = mockk<com.gabribu.vivify.data.ytmusic.YtMusicAuthManager>(relaxed = true)
    private val ytMusicSyncManager = mockk<com.gabribu.vivify.data.ytmusic.YtMusicSyncManager>(relaxed = true)
    private val ytMusicPreferences = mockk<com.gabribu.vivify.data.ytmusic.YtMusicPreferences>(relaxed = true)
    private val ytMusicLibraryManager = mockk<com.gabribu.vivify.data.ytmusic.YtMusicLibraryManager>(relaxed = true)
    private val downloadedTrackDao = mockk<com.gabribu.vivify.data.local.db.DownloadedTrackDao>(relaxed = true)
    private val podcastProgressStore = mockk<com.gabribu.vivify.data.podcast.PodcastProgressStore>(relaxed = true)
    private val appLocaleManager = mockk<com.gabribu.vivify.util.AppLocaleManager>(relaxed = true)
    private val playlistImportManager = mockk<com.gabribu.vivify.data.playlist.PlaylistImportManager>(relaxed = true)
    private val innerTube = mockk<com.gabribu.vivify.data.music.InnerTubeMusicApi>(relaxed = true)
    private val spotifyPreferences = mockk<com.gabribu.vivify.data.spotify.SpotifyPreferences>(relaxed = true)
    private val autoMixPreferences = mockk<com.gabribu.vivify.playback.automix.api.AutoMixPreferences>(relaxed = true)

    private lateinit var viewModel: SettingsViewModel
    private val order = mutableListOf<String>()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        every { authRepository.authState } returns MutableStateFlow(AuthState.SignedOut)
        every { authCallback.pendingToken } returns MutableStateFlow<String?>(null)
        every { sessionPreferences.session } returns session
        every { themeRepository.uiState } returns MutableStateFlow(mockk<ThemeUiState>(relaxed = true))
        every { settingsPreferences.settings } returns MutableStateFlow(MiscSettings())
        every { playlistRepository.playlists } returns MutableStateFlow(emptyList())
        every { scrobblerPreferences.settings } returns MutableStateFlow(ScrobblerSettings())
        every { extraScrobblerPreferences.account(any()) } returns MutableStateFlow(com.gabribu.vivify.data.scrobbler.ScrobblerAccount())
        every { discordPresencePreferences.enabled } returns MutableStateFlow(true)
        every { discordPresencePreferences.showWhenPaused } returns MutableStateFlow(false)
        every { equalizerPreferences.settings } returns MutableStateFlow(EqualizerSettings())
        every { loudnessPrefs.settings } returns MutableStateFlow(LoudnessSettings())
        every { ytAuthManager.connection } returns MutableStateFlow(YtConnection.DISCONNECTED)
        every { ytMusicSyncManager.state } returns MutableStateFlow(YtSyncState.Idle)
        every { ytMusicPreferences.syncEnabled } returns MutableStateFlow(false)
        every { ytMusicPreferences.historySyncEnabled } returns MutableStateFlow(true)
        every { ytMusicPreferences.lastSyncAt } returns MutableStateFlow(0L)
        every { ytMusicPreferences.syncedPlaylistIds } returns MutableStateFlow<Set<Long>?>(null)
        every { ytMusicPreferences.hiddenLibraryPlaylistIds } returns MutableStateFlow(emptySet())
        every { ytMusicLibraryManager.accountPlaylists } returns MutableStateFlow(emptyList())
        every { downloadedTrackDao.count() } returns MutableStateFlow(0)
        every { downloadedTrackDao.totalBytes() } returns MutableStateFlow<Long?>(0L)
        every { generateRepository.observeRecommendationExclusions() } returns
            MutableStateFlow(emptyList<RecommendationExclusionEntity>())
        every { musicPlayer.state } returns playerState
        every { musicPlayer.stopAndClear(clearSession = true) } answers { order += "player" }
        coEvery { downloadManager.clearAllDownloads() } coAnswers { order += "downloads" }
        coEvery { discoverRepository.clearRecommendationExclusions() } coAnswers { order += "exclusions" }
        coEvery { podcastProgressStore.clear() } coAnswers { order += "podcast-progress" }
        coEvery { playlistRepository.clearAll() } coAnswers { order += "playlists" }
        coEvery { listenBrainzHistoryImport.clear() } coAnswers { order += "listening-history" }
        coEvery { sessionPreferences.clearAll() } coAnswers { order += "session" }
        viewModel = SettingsViewModel(
            authRepository = authRepository,
            authCallback = authCallback,
            homeRepository = homeRepository,
            sessionPreferences = sessionPreferences,
            themeRepository = themeRepository,
            settingsPreferences = settingsPreferences,
            audioEngine = audioEngine,
            generateRepository = generateRepository,
            discoverRepository = discoverRepository,
            backupRepository = backupRepository,
            playlistRepository = playlistRepository,
            musicPlayer = musicPlayer,
            downloadManager = downloadManager,
            fileExportHelper = fileExportHelper,
            scrobblerPreferences = scrobblerPreferences,
            extraScrobblerPreferences = extraScrobblerPreferences,
            listenBrainzHistoryImport = listenBrainzHistoryImport,
            listenBrainzClient = listenBrainzClient,
            libreFmClient = libreFmClient,
            discordPresencePreferences = discordPresencePreferences,
            equalizerPreferences = equalizerPreferences,
            autoEqController = mockk(relaxed = true),
            loudnessPrefs = loudnessPrefs,
            ytAuthManager = ytAuthManager,
            ytMusicSyncManager = ytMusicSyncManager,
            ytMusicPreferences = ytMusicPreferences,
            ytMusicLibraryManager = ytMusicLibraryManager,
            downloadedTrackDao = downloadedTrackDao,
            podcastProgressStore = podcastProgressStore,
            appLocaleManager = appLocaleManager,
            playlistImportManager = playlistImportManager,
            innerTube = innerTube,
            spotifyPreferences = spotifyPreferences,
            autoMixPreferences = autoMixPreferences,
            lanRemoteServerProvider = mockk(relaxed = true),
            desktopRemoteClient = mockk(relaxed = true),
            context = RuntimeEnvironment.getApplication(),
        )
    }

    @After
    fun tearDown() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun clearAllData_waitsForPendingScrobblerAuthenticationBeforeWipingCredentials() {
        val authentication = CompletableDeferred<Unit>()
        coEvery { listenBrainzClient.connect("token", "") } coAnswers {
            authentication.await()
            null
        }
        var completed = 0

        viewModel.connectListenBrainz("token", "")
        viewModel.confirmClearAllData { completed++ }

        coVerify(exactly = 0) { extraScrobblerPreferences.clear(any()) }
        coVerify(exactly = 0) { sessionPreferences.clearAll() }
        assertThat(completed).isEqualTo(0)

        authentication.complete(Unit)

        com.gabribu.vivify.data.scrobbler.ExtraService.entries.forEach { service ->
            coVerify(exactly = 1) { extraScrobblerPreferences.clear(service) }
        }
        coVerify(exactly = 1) { sessionPreferences.clearAll() }
        assertThat(completed).isEqualTo(1)
    }

    @Test
    fun confirmClearAllData_fromPlayingPausedAndEmpty_stopsBeforeCleanupAndClearsSessionLast() {
        val states = listOf(
            "playing" to MusicPlayerState(
                isPlaying = true,
                current = PlayableTrack("Song", "Artist"),
                queue = listOf(PlayableTrack("Song", "Artist")),
            ),
            "paused" to MusicPlayerState(
                isPlaying = false,
                current = PlayableTrack("Song", "Artist"),
                queue = listOf(PlayableTrack("Song", "Artist")),
            ),
            "empty" to MusicPlayerState(),
        )
        states.forEach { (label, state) ->
            order.clear()
            playerState.value = state
            var completed = 0
            viewModel.confirmClearAllData { completed++ }
            assertThat(order).containsExactly(
                "player",
                "downloads",
                "exclusions",
                "podcast-progress",
                "playlists",
                "listening-history",
                "session",
            ).inOrder()
            assertThat(completed).isEqualTo(1)
            assertThat(playerState.value).isEqualTo(state)
            assertThat(label).isNotEmpty()
        }
        verify(exactly = 3) { musicPlayer.stopAndClear(clearSession = true) }
        verify(exactly = 0) { musicPlayer.stopAndClear(clearSession = false) }
        coVerify(exactly = 3) { downloadManager.clearAllDownloads() }
        coVerify(exactly = 3) { sessionPreferences.clearAll() }
        com.gabribu.vivify.data.scrobbler.ExtraService.entries.forEach { service ->
            coVerify(exactly = 3) { extraScrobblerPreferences.clear(service) }
        }
        assertThat(viewModel.uiState.value.showClearAllConfirm).isFalse()
    }

    @Test
    fun confirmClearAllData_waitsForDownloadCleanupBeforeClearingSessionOrCompleting() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        order.clear()
        coEvery { downloadManager.clearAllDownloads() } coAnswers {
            order += "downloads-start"
            started.complete(Unit)
            gate.await()
            order += "downloads-end"
        }
        var completed = 0
        viewModel.confirmClearAllData { completed++ }

        assertThat(started.isCompleted).isTrue()
        assertThat(order).containsExactly("player", "downloads-start").inOrder()
        assertThat(completed).isEqualTo(0)
        assertThat(session.value.apiKey).isEqualTo("secret-key")
        coVerify(exactly = 0) { sessionPreferences.clearAll() }
        coVerify(exactly = 0) { playlistRepository.clearAll() }
        coVerify(exactly = 0) { discoverRepository.clearRecommendationExclusions() }

        gate.complete(Unit)

        assertThat(order).containsExactly(
            "player",
            "downloads-start",
            "downloads-end",
            "exclusions",
            "podcast-progress",
            "playlists",
            "listening-history",
            "session",
        ).inOrder()
        assertThat(completed).isEqualTo(1)
        coVerify(exactly = 1) { sessionPreferences.clearAll() }
        assertThat(viewModel.uiState.value.showClearAllConfirm).isFalse()
    }

    @Test
    fun dismissClearAllConfirm_doesNotMutatePlaybackDownloadsCredentialsOrPlaylists() {
        viewModel.requestClearAllData()
        assertThat(viewModel.uiState.value.showClearAllConfirm).isTrue()
        viewModel.dismissClearAllConfirm()
        assertThat(viewModel.uiState.value.showClearAllConfirm).isFalse()
        assertThat(order).isEmpty()
        assertThat(session.value.apiKey).isEqualTo("secret-key")
        assertThat(session.value.apiSecret).isEqualTo("secret-secret")
        verify(exactly = 0) { musicPlayer.stopAndClear(any()) }
        coVerify(exactly = 0) { downloadManager.clearAllDownloads() }
        coVerify(exactly = 0) { sessionPreferences.clearAll() }
        coVerify(exactly = 0) { playlistRepository.clearAll() }
        coVerify(exactly = 0) { discoverRepository.clearRecommendationExclusions() }
    }

    @Test
    fun confirmClearAllData_whenDownloadDeleteFails_keepsCredentialsAndSurfacesTheExistingToast() {
        coEvery { downloadManager.clearAllDownloads() } throws IOException("permission denied")
        viewModel.requestClearAllData()
        var completed = 0
        viewModel.confirmClearAllData { completed++ }

        assertThat(completed).isEqualTo(0)
        assertThat(order).containsExactly("player").inOrder()
        assertThat(session.value.apiKey).isEqualTo("secret-key")
        assertThat(session.value.apiSecret).isEqualTo("secret-secret")
        coVerify(exactly = 0) { sessionPreferences.clearAll() }
        coVerify(exactly = 0) { playlistRepository.clearAll() }
        coVerify(exactly = 0) { discoverRepository.clearRecommendationExclusions() }
        assertThat(viewModel.uiState.value.toastMessage).isEqualTo("Couldn't clear saved data. Please try again.")
        assertThat(viewModel.uiState.value.showClearAllConfirm).isTrue()
        verify(exactly = 1) { musicPlayer.stopAndClear(clearSession = true) }

        order.clear()
        coEvery { downloadManager.clearAllDownloads() } coAnswers { order += "downloads" }
        viewModel.confirmClearAllData { completed++ }
        assertThat(completed).isEqualTo(1)
        assertThat(order).containsExactly(
            "player",
            "downloads",
            "exclusions",
            "podcast-progress",
            "playlists",
            "listening-history",
            "session",
        ).inOrder()
        assertThat(completed).isEqualTo(1)
        coVerify(exactly = 1) { sessionPreferences.clearAll() }
        assertThat(viewModel.uiState.value.showClearAllConfirm).isFalse()
    }

    @Test
    fun logOutAndClearSession_leavePlaybackAndDownloadsUntouched() {
        var loggedOut = 0
        var completed = 0
        coEvery { sessionPreferences.logOutApiCredentials() } coAnswers { loggedOut++ }
        viewModel.logOut { completed++ }
        assertThat(loggedOut).isEqualTo(1)
        assertThat(completed).isEqualTo(1)

        var cleared = 0
        coEvery { sessionPreferences.clearAll() } coAnswers { cleared++ }
        viewModel.clearSession { completed++ }
        assertThat(cleared).isEqualTo(1)
        assertThat(completed).isEqualTo(2)
        verify(exactly = 0) { musicPlayer.stopAndClear(any()) }
        coVerify(exactly = 0) { downloadManager.clearAllDownloads() }
        coVerify(exactly = 0) { playlistRepository.clearAll() }
        coVerify(exactly = 0) { discoverRepository.clearRecommendationExclusions() }
    }
}



