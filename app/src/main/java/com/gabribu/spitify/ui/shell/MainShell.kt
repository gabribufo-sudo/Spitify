package com.gabribu.spitify.ui.shell

import android.os.Build
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.navigationBarsPadding
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Send
import com.gabribu.spitify.R
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import android.view.HapticFeedbackConstants
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalView
import android.graphics.Bitmap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.core.graphics.scale
import com.gabribu.spitify.ui.theme.drawInteractiveGlass
import com.gabribu.spitify.ui.theme.liquidGlass
import com.gabribu.spitify.ui.theme.rememberGlassInteraction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.IntBuffer
import kotlin.time.Duration.Companion.seconds
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gabribu.spitify.ui.common.AmbientAnimationsGate
import com.gabribu.spitify.ui.common.ExpressiveMotion
import com.gabribu.spitify.ui.common.PredictiveBackScreen
import com.gabribu.spitify.ui.common.adaptiveContentWidth
import com.gabribu.spitify.ui.feed.FeedScreen
import com.gabribu.spitify.ui.home.HomeScreen
import com.gabribu.spitify.ui.player.LocalChromeCollapse
import com.gabribu.spitify.ui.player.collapsedNavPill
import com.gabribu.spitify.ui.player.collapsingNavBar
import com.gabribu.spitify.ui.player.LocalMiniPlayerScrollClearance
import com.gabribu.spitify.ui.playlist.PlaylistScreen
import androidx.compose.foundation.shape.CornerBasedShape
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.sign
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.LocalMd3NavBar
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor
import com.gabribu.spitify.ui.theme.LayerBackdrop
import com.gabribu.spitify.ui.theme.SquircleShape
import com.gabribu.spitify.ui.theme.rememberLayerBackdrop
import com.gabribu.spitify.ui.theme.isLiquidGlassBackdropSupported
import com.gabribu.spitify.ui.theme.liquidGlassSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import com.gabribu.spitify.ui.navigation.MainTab
import io.github.fletchmckee.liquid.liquefiable
import io.github.fletchmckee.liquid.rememberLiquidState
import javax.inject.Inject

@HiltViewModel
class MainShellViewModel @Inject constructor(
    val ytAuthManager: com.gabribu.spitify.data.ytmusic.YtMusicAuthManager,
    val settingsPreferences: com.gabribu.spitify.data.local.SettingsPreferences,
) : ViewModel() {
    val ytConnection = ytAuthManager.connection
    val settings = settingsPreferences.settings

    fun setSuppressYouTubeLoginPrompt(suppress: Boolean) {
        viewModelScope.launch {
            settingsPreferences.setSuppressYouTubeLoginPrompt(suppress)
        }
    }

    fun setDismissedJoinSupportPrompt(dismissed: Boolean = true) {
        viewModelScope.launch {
            settingsPreferences.setDismissedJoinSupportPrompt(dismissed)
        }
    }
}

/** Shared with any screen hosted inside [MainShell] so their scrolling
 *  lists know how much bottom content padding to reserve — the nav
 *  overlays content (it's not a Scaffold bottomBar reserving space), so
 *  each screen leaves this much room for its last item to clear it. */
object FloatingNavDefaults {
    val ContentBottomPadding = 112.dp

    /**
     * Full bottom clearance for edge-to-edge scrolling content: the floating
     * dock's visual height + margins ([ContentBottomPadding]) PLUS the live
     * navigation-bar (gesture area) inset. Screens that let their list draw
     * beneath the transparent gesture area must use this instead of the raw
     * constant, otherwise the last row hides behind the dock/gesture bar.
     */
    @Composable
    fun contentBottomPadding(): Dp {
        val hideNav = com.gabribu.spitify.ui.theme.LocalHideNavTabs.current
        val basePadding = when {
            hideNav -> 16.dp
            LocalMd3NavBar.current -> ContentBottomPadding
            !LocalLiquidGlass.current -> 94.dp
            else -> 80.dp
        }
        return basePadding +
            LocalMiniPlayerScrollClearance.current +
            WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    }
}

private val DockShape: CornerBasedShape = RoundedCornerShape(50)
private val PillShape: Shape = CircleShape

private fun <T> navSpring() = spring<T>(dampingRatio = 0.82f, stiffness = 420f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainShell(
    onOpenSettings: () -> Unit,
    onOpenWrapped: () -> Unit = {},
    onOpenSearch: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenGenres: () -> Unit,
    onOpenListeningStats: () -> Unit = {},
    onOpenFriends: () -> Unit,
    onOpenFriendProfile: (username: String, displayName: String?, avatarUrl: String?) -> Unit = { _, _, _ -> },
    onOpenFeedPlaylist: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit = {},
    onOpenGenerator: () -> Unit = {},
    onOpenNewReleases: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenPodcasts: () -> Unit = {},
    onOpenPodcastShow: (String) -> Unit = {},
    onOpenYouTubeLogin: () -> Unit = {},
    onReturnToHome: () -> Boolean = { false },
    pendingTabTarget: MainTab? = null,
    onConsumePendingTab: () -> Unit = {},
    pendingLibraryFavorites: Boolean = false,
    onConsumePendingLibraryFavorites: () -> Unit = {},
    /** True once Home is the only screen showing; false while a page covers it or slides over it. */
    isCurrent: () -> Boolean = { true },
    mainShellViewModel: MainShellViewModel = hiltViewModel(),
) {
    val tabs = MainTab.entries
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val feedTapEvents = remember { kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Drive the dock selection from an explicit tab index instead of
    // pagerState.currentPage. currentPage flips mid-scroll (halfway through
    // animateScrollToPage), which re-triggers the pill width animation + the
    // generator FAB enter/exit while the pager is still moving — the two
    // competing size animations clip the dock (rectangular, limited) and let
    // the FAB draw over the pill. Updating immediately on tap and syncing from
    // settledPage on swipe keeps one clean transition.
    var selectedTabIndex by remember { mutableIntStateOf(pagerState.currentPage) }
    var liquidNavigationJob by remember { mutableStateOf<Job?>(null) }
    var liquidNavigationRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(pendingTabTarget) {
        val targetTab = pendingTabTarget ?: return@LaunchedEffect
        val targetIdx = targetTab.index.coerceIn(0, tabs.lastIndex)
        val request = ++liquidNavigationRequest
        liquidNavigationJob?.cancel()
        selectedTabIndex = targetIdx
        liquidNavigationJob = scope.launch {
            try {
                pagerState.scrollToPage(targetIdx)
            } finally {
                if (request == liquidNavigationRequest) {
                    selectedTabIndex = pagerState.settledPage
                }
            }
        }
        onConsumePendingTab()
    }
    LaunchedEffect(pagerState.currentPage, pagerState.settledPage, pagerState.isScrollInProgress, liquidNavigationJob) {
        if (liquidNavigationJob?.isActive != true) {
            val targetPage = if (!pagerState.isScrollInProgress) pagerState.settledPage else pagerState.currentPage
            if (selectedTabIndex != targetPage) {
                selectedTabIndex = targetPage
            }
        }
    }
    val musicPlayer = com.gabribu.spitify.ui.player.LocalMusicPlayer.current
    var showAccountMenu by remember { mutableStateOf(false) }
    var showJamSheet by remember { mutableStateOf(false) }
    val ytConnection by mainShellViewModel.ytConnection.collectAsStateWithLifecycle()
    val settings by mainShellViewModel.settings.collectAsStateWithLifecycle(initialValue = null)
    var promptDismissedThisSession by rememberSaveable { mutableStateOf(false) }
    var joinSupportDismissedThisSession by rememberSaveable { mutableStateOf(false) }

    val profileImageViewModel: com.gabribu.spitify.ui.home.ProfileImageViewModel = hiltViewModel()
    val customProfileImage by profileImageViewModel.image.collectAsStateWithLifecycle()
    val profileImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            profileImageViewModel.savePickedImage(context, uri) {
                android.widget.Toast.makeText(context, "Unable to read this image", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    val currentSettings = settings
    val shouldShowJoinSupport = currentSettings != null &&
        !currentSettings.hasDismissedJoinSupportPrompt &&
        !joinSupportDismissedThisSession

    if (shouldShowJoinSupport) {
        JoinSupportDialog(
            onDismiss = {
                mainShellViewModel.setDismissedJoinSupportPrompt(true)
                joinSupportDismissedThisSession = true
            },
        )
    }

    val shouldShowLoginPrompt = currentSettings != null &&
        !shouldShowJoinSupport &&
        !ytConnection.isConnected &&
        currentSettings.enabledHttpAddons.isEmpty() &&
        !currentSettings.suppressYouTubeLoginPrompt &&
        !promptDismissedThisSession

    if (shouldShowLoginPrompt) {
        var dontShowAgain by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                if (dontShowAgain) mainShellViewModel.setSuppressYouTubeLoginPrompt(true)
                promptDismissedThisSession = true
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = if (LocalLiquidGlass.current) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            title = {
                Text(
                    text = "Get better recommendations",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = "Log in to YouTube Music, or create a free account, to get personalized songs and queues.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { dontShowAgain = !dontShowAgain }
                            .padding(vertical = 4.dp),
                    ) {
                        Checkbox(
                            checked = dontShowAgain,
                            onCheckedChange = { dontShowAgain = it },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Don't show again",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (dontShowAgain) mainShellViewModel.setSuppressYouTubeLoginPrompt(true)
                        promptDismissedThisSession = true
                        onOpenYouTubeLogin()
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Take me to YT Music login")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (dontShowAgain) mainShellViewModel.setSuppressYouTubeLoginPrompt(true)
                        promptDismissedThisSession = true
                    },
                ) {
                    Text("OK, thanks")
                }
            },
        )
    }

    val backgroundColor = MaterialTheme.colorScheme.background
    val hideNavTabs = com.gabribu.spitify.ui.theme.LocalHideNavTabs.current
    val useLiquidNavigation = isLiquidGlassBackdropSupported() && !hideNavTabs
    val navigationLiquidState = if (useLiquidNavigation) rememberLiquidState() else null
    // Only one renderer records the pager for navigation. The bar is hosted by
    // PlayerHost as a sibling, never below its own liquefiable source.
    val navigationBackdrop = if (!useLiquidNavigation) {
        rememberLayerBackdrop {
            drawRect(backgroundColor)
            drawContent()
        }
    } else null
    val navGlass = isLiquidGlassBackdropSupported()
    val chromeCollapse = LocalChromeCollapse.current
    // Each tab keeps its own scroll offset: a compact bar carried onto a tab
    // resting at its top would have nothing to scroll back up to expand it.
    LaunchedEffect(chromeCollapse, pagerState.settledPage) { chromeCollapse?.expand() }

    Box(Modifier.fillMaxSize()) {
        val feedIndex = tabs.indexOf(MainTab.FEED)
        HorizontalPager(
            state = pagerState,
            // Composing every tab at launch stalls startup and overbuilds the render tree.
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
                .then(if (chromeCollapse != null) Modifier.nestedScroll(chromeCollapse.connection) else Modifier)
                .then(
                if (navigationLiquidState != null) {
                    // Kept attached while KeptShell is offscreen to avoid tearing down and
                    // recomposing the entire pager whenever Settings or a sub-route pushes/pops.
                    Modifier.liquefiable(navigationLiquidState).background(backgroundColor)
                } else {
                    Modifier.liquidGlassSource(if (navGlass) navigationBackdrop else null)
                },
            ),
        ) { page ->
            // derivedStateOf: reading currentPage directly recomposed every
            // page's whole tab each time it flipped halfway through a swipe.
            val isCurrent by remember(page) { derivedStateOf { page == pagerState.currentPage } }
            val pageShown by remember(page) {
                derivedStateOf { page == pagerState.currentPage || pagerState.isScrollInProgress }
            }
            AmbientAnimationsGate(visible = { pageShown && isCurrent() }) {
                PredictiveBackScreen(
                    enabled = isCurrent && tabs[page] != MainTab.FEED,
                    onBack = { scope.launch { pagerState.animateScrollToPage(feedIndex) } },
                ) {
                    when (tabs[page]) {
                        MainTab.FEED -> FeedScreen(
                            onOpenSettings = { showAccountMenu = true },
                            onOpenSearch = onOpenSearch,
                            onOpenDiscover = onOpenDiscover,
                            onOpenGenres = onOpenGenres,
                            onOpenPlaylist = onOpenPlaylist,
                            onOpenFeedPlaylist = onOpenFeedPlaylist,
                            onOpenGenerator = onOpenGenerator,
                            onOpenFriends = onOpenFriends,
                            onOpenFriendProfile = onOpenFriendProfile,
                            onOpenNewReleases = onOpenNewReleases,
                            onOpenDownloads = onOpenDownloads,
                            onOpenPodcasts = onOpenPodcasts,
                            onOpenPodcastShow = onOpenPodcastShow,
                            onOpenYouTubeLogin = onOpenYouTubeLogin,
                            feedTapEvents = feedTapEvents,
                        )
                        MainTab.STATS -> HomeScreen(
                            onOpenSettings = { showAccountMenu = true },
                            onOpenSearch = onOpenSearch,
                            onOpenDiscover = onOpenDiscover,
                            onOpenGenres = onOpenGenres,
                            onOpenListeningStats = onOpenListeningStats,
                            onOpenFriends = onOpenFriends,
                            onOpenDownloads = onOpenDownloads,
                            avatarUrl = ytConnection.photoUrl.takeIf { ytConnection.isConnected },
                        )
                        MainTab.PLAYLISTS -> PlaylistScreen(
                            onOpenPlaylist = onOpenPlaylist,
                            onOpenFeedPlaylist = onOpenFeedPlaylist,
                            onOpenGenerator = onOpenGenerator,
                            pendingFavorites = pendingLibraryFavorites,
                            onConsumePendingFavorites = onConsumePendingLibraryFavorites,
                        )
                        MainTab.METRONOME -> com.gabribu.spitify.ui.metronome.MetronomeScreen()
                    }
                }
            }
        }

        val bottomNavSlot = com.gabribu.spitify.ui.player.LocalBottomNavSlot.current
        val md3NavBar = LocalMd3NavBar.current
        val clearance = com.gabribu.spitify.ui.player.LocalMiniPlayerScrollClearance.current
        val isMiniPlayerActive = clearance > 0.dp
        val systemBottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()

        val currentSelectedIndex by androidx.compose.runtime.rememberUpdatedState(selectedTabIndex)
        val navHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        // A scrub commits once on release. It must never use Feed's re-tap
        // refresh action, or enqueue a page animation at every crossed tab.
        fun selectLiquidTab(index: Int, refreshIfSelected: Boolean) {
            navHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
            val isFeed = tabs[index] == MainTab.FEED
            val returnedFromDetail = isFeed && onReturnToHome()
            val alreadySettled = selectedTabIndex == index &&
                pagerState.settledPage == index && !pagerState.isScrollInProgress
            if (refreshIfSelected && isFeed && alreadySettled && !returnedFromDetail) {
                feedTapEvents.tryEmit(Unit)
                return
            }
            val request = ++liquidNavigationRequest
            liquidNavigationJob?.cancel()
            selectedTabIndex = index
            liquidNavigationJob = scope.launch {
                try {
                    pagerState.scrollToPage(index)
                } finally {
                    // A previous canceled request must not reset a newer target.
                    // Also reconcile when a content swipe interrupts this request.
                    if (request == liquidNavigationRequest) {
                        selectedTabIndex = pagerState.settledPage
                    }
                }
            }
        }
        val currentOnSelect by androidx.compose.runtime.rememberUpdatedState { index: Int ->
            selectLiquidTab(index, refreshIfSelected = true)
        }
        val currentOnOpenGenerator by androidx.compose.runtime.rememberUpdatedState(onOpenGenerator)
        val currentOnLiquidSelect by androidx.compose.runtime.rememberUpdatedState { index: Int ->
            selectLiquidTab(index, refreshIfSelected = true)
        }
        val currentOnScrubSelect by androidx.compose.runtime.rememberUpdatedState { index: Int ->
            selectLiquidTab(index, refreshIfSelected = false)
        }

        val tabLabels = tabs.map { androidx.compose.ui.res.stringResource(it.labelRes) }
        val liquidItems = remember(tabs, tabLabels) {
            tabs.mapIndexed { idx, tab ->
                LiquidNavigationItem(
                    label = tabLabels[idx],
                    icon = tab.icon(),
                )
            }
        }
        val currentIsCurrent by androidx.compose.runtime.rememberUpdatedState(isCurrent)
        androidx.compose.runtime.DisposableEffect(navigationBackdrop, navigationLiquidState, tabs, hideNavTabs, liquidItems) {
            if (!hideNavTabs) {
                bottomNavSlot.value = { material3NavigationEnabled ->
                    // Placement follows the current destination so the dock returns
                    // immediately when a detail screen starts closing.
                    Box(
                        Modifier.fillMaxSize().layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                if (currentIsCurrent()) placeable.place(0, 0)
                            }
                        },
                    ) {
                        val collapse = LocalChromeCollapse.current
                        val collapseProgress = collapse?.progress ?: { 0f }
                        val barModifier = Modifier.align(Alignment.BottomCenter).collapsingNavBar(collapseProgress)
                        val pillModifier = Modifier.align(Alignment.BottomStart).collapsedNavPill(collapseProgress)
                        val expand = { collapse?.expand(); Unit }
            val safeSelected = currentSelectedIndex.coerceIn(0, tabs.lastIndex)
            val safeLiquidSelected = currentSelectedIndex.coerceIn(0, liquidItems.lastIndex)
            if (navigationLiquidState != null) {
                LiquidNavigationBar(
                    liquidState = navigationLiquidState,
                    items = liquidItems,
                    selectedIndex = safeLiquidSelected,
                    onSelect = currentOnLiquidSelect,
                    onScrubSelect = currentOnScrubSelect,
                    modifier = barModifier,
                    style = if (material3NavigationEnabled) {
                        LiquidNavigationStyle.Material3
                    } else {
                        LiquidNavigationStyle.Tabs
                    },
                )
                LiquidNavigationPill(navigationLiquidState, liquidItems[safeLiquidSelected], expand, pillModifier)
            } else {
                FloatingNavBar(
                    backdrop = navigationBackdrop,
                    tabs = tabs,
                    selectedIndex = safeSelected,
                    onSelect = currentOnSelect,
                    onOpenGenerator = currentOnOpenGenerator,
                    modifier = barModifier,
                )
                FloatingNavPill(navigationBackdrop, tabs[safeSelected], expand, pillModifier)
            }
                    }
                }
            } else {
                bottomNavSlot.value = { _ -> }
            }
            onDispose { bottomNavSlot.value = { _ -> } }
        }
    }

    if (showAccountMenu) {
        var drawerVisible by remember { mutableStateOf(false) }
        val dismissDrawer: (afterClose: (() -> Unit)?) -> Unit = { afterClose ->
            drawerVisible = false
            scope.launch {
                delay(210L)
                showAccountMenu = false
                afterClose?.invoke()
            }
        }
        LaunchedEffect(Unit) { drawerVisible = true }

        val castAvailable = remember(musicPlayer) { musicPlayer.initializeCast() }
        var routeButton by remember { mutableStateOf<androidx.mediarouter.app.MediaRouteButton?>(null) }

        Dialog(
            onDismissRequest = { dismissDrawer(null) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = drawerVisible,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(190)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.56f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { dismissDrawer(null) },
                            ),
                    )
                }

                AnimatedVisibility(
                    visible = drawerVisible,
                    enter = slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 420f)) { it },
                    exit = slideOutHorizontally(tween(200)) { it },
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .widthIn(max = 360.dp)
                            .fillMaxHeight(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                com.gabribu.spitify.ui.home.ProfileAvatar(
                                    avatarUrl = ytConnection.photoUrl.takeIf { ytConnection.isConnected },
                                    modifier = Modifier.size(56.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = ytConnection.accountName.takeIf { ytConnection.isConnected && it.isNotBlank() }
                                            ?: "Profilo Spitify",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = if (ytConnection.isConnected) "YouTube Music connesso" else "Libreria locale",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                IconButton(onClick = { dismissDrawer(null) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Chiudi")
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { profileImagePicker.launch(arrayOf("image/*")) }) {
                                    Text("Cambia foto")
                                }
                                if (customProfileImage != null) {
                                    TextButton(onClick = { profileImageViewModel.resetImage(context) }) {
                                        Text("Ripristina")
                                    }
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            // 1. Il tuo Spitify Wrapped — directly ABOVE Impostazioni (Spotify style)
                            Surface(
                                onClick = { dismissDrawer { onOpenWrapped() } },
                                shape = RoundedCornerShape(22.dp),
                                color = Color.Transparent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        brush = Brush.linearGradient(
                                            listOf(
                                                Color(0xFF1DB954).copy(alpha = 0.24f),
                                                Color(0xFFFF2E93).copy(alpha = 0.24f),
                                                Color(0xFF7C3AED).copy(alpha = 0.26f),
                                            ),
                                        ),
                                        shape = RoundedCornerShape(22.dp),
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFF1DB954), Color(0xFFFF2E93), Color(0xFFFFD23F)),
                                                ),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(21.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "Il tuo Spitify Wrapped",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                        )
                                        Text(
                                            "Storie 2026, Mood for you e Top brani",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFFFF2E93),
                                    ) {
                                        Text(
                                            "2026",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Black,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(com.gabribu.spitify.ui.common.GroupGap)) {
                                // 2. Impostazioni
                                Surface(
                                    onClick = { dismissDrawer { onOpenSettings() } },
                                    shape = com.gabribu.spitify.ui.common.groupShape(com.gabribu.spitify.ui.common.GroupPosition.TOP),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Settings,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Impostazioni", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                            Text("Preferenze app e opzioni audio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }

                                // 3. Jam
                                Surface(
                                    onClick = { dismissDrawer { showJamSheet = true } },
                                    shape = com.gabribu.spitify.ui.common.groupShape(com.gabribu.spitify.ui.common.GroupPosition.MIDDLE),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Group,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Party d'Ascolto (Jam)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                            Text("Ascolta insieme in tempo reale", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }

                                // 4. Listening stats
                                Surface(
                                    onClick = { dismissDrawer { onOpenListeningStats() } },
                                    shape = com.gabribu.spitify.ui.common.groupShape(com.gabribu.spitify.ui.common.GroupPosition.MIDDLE),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Leaderboard,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Statistiche d'ascolto", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                            Text("Artisti, brani e riepiloghi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }

                                // 5. Cast
                                Surface(
                                    onClick = {
                                        dismissDrawer {
                                            if (castAvailable) routeButton?.performClick()
                                            else android.widget.Toast.makeText(context, context.getString(R.string.cast_unavailable), android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = com.gabribu.spitify.ui.common.groupShape(com.gabribu.spitify.ui.common.GroupPosition.BOTTOM),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.secondaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (castAvailable) {
                                                androidx.compose.ui.viewinterop.AndroidView(
                                                    modifier = Modifier.size(24.dp),
                                                    factory = { viewContext ->
                                                        androidx.mediarouter.app.MediaRouteButton(viewContext).apply {
                                                            background = null
                                                            com.google.android.gms.cast.framework.CastButtonFactory.setUpMediaRouteButton(viewContext, this)
                                                            routeButton = this
                                                        }
                                                    },
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Rounded.Cast,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(14.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text("Trasmetti (Cast)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                            Text("Invia a TV o altoparlanti", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJamSheet) {
        com.gabribu.spitify.ui.jam.SpitifyJamSheet(
            onDismiss = { showJamSheet = false },
        )
    }
}


@Composable
private fun FloatingNavBar(
    backdrop: LayerBackdrop?,
    tabs: List<MainTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onOpenGenerator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liquidGlass = LocalLiquidGlass.current
    val md3NavBar = LocalMd3NavBar.current
    val glassNavBounds = remember { mutableStateMapOf<Int, Rect>() }
    val dockInteraction = remember { MutableInteractionSource() }

    if (!md3NavBar && !liquidGlass) {
        NavigationBar(
            modifier = modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = selectedIndex == index
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(index) },
                    icon = { Icon(tab.icon(selected), contentDescription = null) },
                    label = {
                        Text(
                            text = androidx.compose.ui.res.stringResource(tab.labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        return
    }

    Box(
        modifier = modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = 10.dp, vertical = 12.dp),
        // No animateContentSize here: the dock pills already animate their own
        // width and the FAB animates its enter/exit size. Animating this outer
        // wrapper at the same time squeezes the Row mid-transition, clipping
        // the dock to a narrow rectangle and pushing the FAB over the pill.
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = DockShape,
                border = androidx.compose.foundation.BorderStroke(
                    0.8.dp,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f),
                        ),
                    ),
                ),
                color = liquidGlassContainerColor(
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    enabled = liquidGlass,
                    backdrop = backdrop,
                ),
                tonalElevation = if (liquidGlass) 0.dp else 6.dp,
                shadowElevation = if (liquidGlass) 0.dp else 12.dp,
                modifier = Modifier.liquidGlassChrome(DockShape, liquidGlass, LiquidGlassPreset.BottomNavigation, backdrop, interactionSource = dockInteraction),
            ) {
                androidx.compose.foundation.layout.BoxWithConstraints {
                    val showLabel = maxWidth >= 300.dp
                    Row(
                        modifier = Modifier
                            .pointerInput(tabs) {
                                val bridge = 8.dp.toPx()
                                val hitIndex: (Offset) -> Int? = { pos ->
                                    glassNavBounds.entries
                                        .firstOrNull { it.value.inflate(bridge).contains(pos) }
                                        ?.key
                                }
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    var dragged = false
                                    var lastHit = hitIndex(down.position)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            if (dragged) {
                                                change.consume()
                                                lastHit?.let(onSelect)
                                            }
                                            break
                                        }
                                        val dx = kotlin.math.abs(change.position.x - down.position.x)
                                        val dy = kotlin.math.abs(change.position.y - down.position.y)
                                        if (!dragged && dx > viewConfiguration.touchSlop && dx > dy) {
                                            dragged = true
                                        }
                                        if (dragged) {
                                            change.consume()
                                            hitIndex(change.position)?.let { hit ->
                                                if (hit != lastHit) {
                                                    lastHit = hit
                                                    onSelect(hit)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        tabs.forEachIndexed { index, tab ->
                            val onClick = { onSelect(index) }
                            FloatingNavItem(
                                label = androidx.compose.ui.res.stringResource(tab.labelRes),
                                icon = tab.icon(),
                                selected = selectedIndex == index,
                                showLabel = showLabel,
                                onClick = onClick,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    glassNavBounds[index] = coords.boundsInParent()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The collapsed dock: one glass circle holding only the active tab's icon. */
@Composable
private fun FloatingNavPill(
    backdrop: LayerBackdrop?,
    tab: MainTab,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val liquidGlass = LocalLiquidGlass.current
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = liquidGlassContainerColor(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            enabled = liquidGlass,
            backdrop = backdrop,
        ),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = if (liquidGlass) 0.dp else 6.dp,
        shadowElevation = if (liquidGlass) 0.dp else 12.dp,
        modifier = modifier.liquidGlassChrome(CircleShape, liquidGlass, LiquidGlassPreset.BottomNavigation, backdrop),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = tab.icon(),
                contentDescription = androidx.compose.ui.res.stringResource(tab.labelRes),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun FloatingNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    showLabel: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(
            alpha = if (LocalLiquidGlass.current) 0.28f else 1f,
        ) else Color.Transparent,
        animationSpec = navSpring(),
        label = "navItemBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = navSpring(),
        label = "navItemContent",
    )
    val horizontalPadding by animateDpAsState(
        targetValue = if (selected && showLabel) 14.dp else 10.dp,
        animationSpec = navSpring(),
        label = "navItemPadding",
    )

    Surface(
        onClick = onClick,
        shape = PillShape,
        color = backgroundColor,
        modifier = modifier.height(48.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(horizontal = horizontalPadding)
                .height(48.dp),
        ) {
            val iconSize = if (selected && showLabel) 24.dp else 25.dp
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(iconSize),
            )
            AnimatedVisibility(
                visible = selected && showLabel,
                enter = fadeIn(animationSpec = navSpring()) + expandHorizontally(
                    animationSpec = navSpring(),
                    expandFrom = Alignment.Start,
                    clip = false,
                ),
                exit = fadeOut(animationSpec = tween(90)) + shrinkHorizontally(
                    animationSpec = navSpring(),
                    shrinkTowards = Alignment.Start,
                    clip = false,
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                        modifier = Modifier.wrapContentWidth(),
                    )
                }
            }
        }
    }
}

private fun MainTab.icon(selected: Boolean = true): ImageVector = when (this) {
    MainTab.FEED -> if (selected) Icons.Rounded.Home else Icons.Rounded.Home
    MainTab.METRONOME -> if (selected) {
        com.gabribu.spitify.ui.common.MetronomeIcons.MetronomeFilled
    } else {
        com.gabribu.spitify.ui.common.MetronomeIcons.MetronomeOutlined
    }
    MainTab.STATS -> if (selected) Icons.Rounded.Leaderboard else Icons.Rounded.Leaderboard
    MainTab.PLAYLISTS -> if (selected) Icons.AutoMirrored.Rounded.QueueMusic else Icons.AutoMirrored.Rounded.QueueMusic
}

@Composable
private fun JoinSupportDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Unisciti alla Community",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Sviluppato da Gabribu",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Chiudi",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Ricevi assistenza, scopri le nuove versioni e rimani aggiornato sulla community ufficiale Spitify.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(2.dp))

                // Official Spitify website
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            openOfficialUrl(context, "https://spitify-website.vercel.app/")
                            onDismiss()
                        },
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.70f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = "Sito Web",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sito Web",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "spitify-website.vercel.app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                // Telegram
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            openOfficialUrl(context, "https://t.me/spitify_official")
                            onDismiss()
                        },
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.70f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Telegram",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Telegram",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Unisciti al canale ufficiale Telegram",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                // Discord
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            openOfficialUrl(context, "https://discord.gg/spitify")
                            onDismiss()
                        },
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.70f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = com.gabribu.spitify.ui.settings.SettingsServiceGlyphs.Discord,
                                    contentDescription = "Discord",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Discord",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Entra nel server ufficiale Discord",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "Chiudi",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

private fun openOfficialUrl(context: android.content.Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, R.string.toast_no_browser_plain, android.widget.Toast.LENGTH_SHORT).show()
    }
}



