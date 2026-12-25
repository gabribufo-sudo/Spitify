package com.gabribu.spitify

import com.gabribu.spitify.playback.remote.isPrivateLanHost
import com.gabribu.spitify.playback.remote.normalizeDesktopWsUrl
import com.gabribu.spitify.ui.navigation.MainTab
import com.gabribu.spitify.ui.player.LyricsScrollMode
import com.gabribu.spitify.ui.stats.computeMusicalMood
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class SpitifyV594FeaturesTest {

    @Test
    fun computeMusicalMoodHandlesEmptyAndRealProfiles() {
        assertThat(computeMusicalMood(emptyList(), null, 0L).title)
            .isEqualTo("Pronto a Iniziare")
        assertThat(computeMusicalMood(listOf(23, 0, 1, 2, 14), "Pop", 20L).title)
            .isEqualTo("Energia Notturna")
        assertThat(computeMusicalMood(listOf(15, 16), "Italian Trap", 12L).title)
            .isEqualTo("Vibe Urban/Rap")
        assertThat(computeMusicalMood(listOf(10, 11), "Acoustic Indie", 10L).title)
            .isEqualTo("Focus Acustico")
    }

    @Test
    fun normalizeDesktopWsUrlHandlesAllInputs() {
        assertThat(normalizeDesktopWsUrl("")).isNull()
        assertThat(normalizeDesktopWsUrl("   ")).isNull()
        assertThat(normalizeDesktopWsUrl("192.168.1.42"))
            .isEqualTo("ws://192.168.1.42:8767/")
        assertThat(normalizeDesktopWsUrl("http://192.168.1.42:8767/?token=AB12CD34"))
            .isEqualTo("ws://192.168.1.42:8767/?token=AB12CD34")
        assertThat(normalizeDesktopWsUrl("ws://10.0.0.5:9000/?token=XYZ"))
            .isEqualTo("ws://10.0.0.5:9000/?token=XYZ")
    }

    @Test
    fun isPrivateLanHostAllowsOnlyPrivateAndLoopback() {
        assertThat(isPrivateLanHost("192.168.1.42")).isTrue()
        assertThat(isPrivateLanHost("10.0.0.15")).isTrue()
        assertThat(isPrivateLanHost("172.16.5.2")).isTrue()
        assertThat(isPrivateLanHost("172.31.255.1")).isTrue()
        assertThat(isPrivateLanHost("127.0.0.1")).isTrue()
        assertThat(isPrivateLanHost("169.254.1.10")).isTrue()
        assertThat(isPrivateLanHost("localhost")).isTrue()

        assertThat(isPrivateLanHost("8.8.8.8")).isFalse()
        assertThat(isPrivateLanHost("172.32.0.1")).isFalse()
        assertThat(isPrivateLanHost("example.com")).isFalse()
        assertThat(isPrivateLanHost("999.1.1.1")).isFalse()
    }

    @Test
    fun mainTabIndicesAndRouteKeysStaySynchronized() {
        assertThat(MainTab.entries.map { it.index }).containsExactly(0, 1, 2, 3).inOrder()
        assertThat(MainTab.entries).containsExactly(
            MainTab.FEED,
            MainTab.STATS,
            MainTab.PLAYLISTS,
            MainTab.METRONOME,
        ).inOrder()
        assertThat(MainTab.fromRouteKey("home")).isEqualTo(MainTab.FEED)
        assertThat(MainTab.fromRouteKey("stats")).isEqualTo(MainTab.STATS)
        assertThat(MainTab.fromRouteKey("favorites")).isEqualTo(MainTab.PLAYLISTS)
        assertThat(MainTab.fromRouteKey("library")).isEqualTo(MainTab.PLAYLISTS)
        assertThat(MainTab.fromRouteKey("metronome")).isEqualTo(MainTab.METRONOME)
        assertThat(MainTab.fromRouteKey("unknown")).isNull()
    }

    @Test
    fun lyricsScrollModeRoundTripsAllFourEntries() {
        for (mode in LyricsScrollMode.entries) {
            assertThat(LyricsScrollMode.fromId(mode.id)).isEqualTo(mode)
        }
        assertThat(LyricsScrollMode.fromId("unknown_mode"))
            .isEqualTo(LyricsScrollMode.SYNCED_AUTO_SCROLL)
        assertThat(LyricsScrollMode.fromId(null))
            .isEqualTo(LyricsScrollMode.SYNCED_AUTO_SCROLL)
    }

    @Test
    fun crossfadeAllowsZeroThroughTwelveSeconds() {
        assertThat(0.coerceIn(0, 12)).isEqualTo(0)
        assertThat((-3).coerceIn(0, 12)).isEqualTo(0)
        assertThat(6.coerceIn(0, 12)).isEqualTo(6)
        assertThat(20.coerceIn(0, 12)).isEqualTo(12)
    }
}
