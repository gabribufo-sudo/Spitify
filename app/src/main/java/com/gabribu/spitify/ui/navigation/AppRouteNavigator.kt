package com.gabribu.spitify.ui.navigation

import androidx.annotation.StringRes
import com.gabribu.spitify.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Single source of truth for the 4 bottom-navigation tabs, indices, and route keys. */
enum class MainTab(
    val index: Int,
    val routeKey: String,
    @StringRes val labelRes: Int,
) {
    FEED(0, "home", R.string.nav_feed),
    STATS(1, "stats", R.string.nav_stats),
    PLAYLISTS(2, "library", R.string.nav_playlists),
    METRONOME(3, "metronome", R.string.nav_metronome);

    companion object {
        fun fromRouteKey(key: String?): MainTab? = when (key?.lowercase()) {
            "home", "feed" -> FEED
            "stats", "statistics" -> STATS
            "library", "playlists", "favorites" -> PLAYLISTS
            "metronome" -> METRONOME
            else -> null
        }
    }
}

/**
 * Singleton navigation coordinator allowing external components (notifications,
 * system intents, shortcuts) to trigger navigation to app destinations.
 */
@Singleton
class AppRouteNavigator @Inject constructor() {
    private val _pendingRoute = MutableStateFlow<String?>(null)
    val pendingRoute: StateFlow<String?> = _pendingRoute.asStateFlow()

    private val _pendingMainTab = MutableStateFlow<MainTab?>(null)
    val pendingMainTab: StateFlow<MainTab?> = _pendingMainTab.asStateFlow()

    private val _pendingLibraryFavorites = MutableStateFlow(false)
    val pendingLibraryFavorites: StateFlow<Boolean> = _pendingLibraryFavorites.asStateFlow()

    fun navigateTo(route: String) {
        if (route.isNotBlank()) {
            _pendingRoute.value = route
        }
    }

    fun consumeRoute(): String? {
        val route = _pendingRoute.value
        _pendingRoute.value = null
        return route
    }

    fun selectMainTab(tab: MainTab, openFavorites: Boolean = false) {
        _pendingMainTab.value = tab
        if (openFavorites) {
            _pendingLibraryFavorites.value = true
        }
    }

    fun consumeMainTab(): MainTab? {
        val tab = _pendingMainTab.value
        _pendingMainTab.value = null
        return tab
    }

    fun consumeLibraryFavorites(): Boolean {
        val value = _pendingLibraryFavorites.value
        _pendingLibraryFavorites.value = false
        return value
    }
}

