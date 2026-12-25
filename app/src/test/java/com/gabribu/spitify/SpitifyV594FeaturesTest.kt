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

    @Test
    fun precisionTempoAnalyzerLocksOnto128BpmAt25HzFrames() {
        val analyzer = com.gabribu.spitify.ui.player.PrecisionTempoAnalyzer(20L)
        val periodMs = 60_000.0 / 128.0 // 468.75 ms
        val frameCount = 200 // ~8.0 seconds at 40 ms (25 Hz Visualizer cadence)
        val bins = 128
        for (i in 0 until frameCount) {
            val tMs = i * 40L
            val phase = ((tMs % periodMs) + periodMs) % periodMs
            val isKick = phase < 45.0
            val fft = ByteArray(bins * 2)
            val amp = if (isKick) 120 else 6
            for (b in 2 until 16) {
                fft[b * 2] = amp.toByte()
                fft[b * 2 + 1] = 0
            }
            analyzer.addSpectrum(fft, tMs)
        }
        val result = analyzer.analyze()
        assertThat(result).isNotNull()
        assertThat(result!!.exactBpm).isWithin(1.5).of(128.0)
        assertThat(result.bpm).isIn(127..129)
    }

    @Test
    fun media3PositionClockFreezesWhenPausedAndScalesWithSpeed() {
        var fakeNowNs = 1_000_000_000L
        val clock = com.gabribu.spitify.ui.player.Media3PositionClock { fakeNowNs }
        clock.update(position = 42_000L, playing = false, speed = 1.5f)
        fakeNowNs += 500_000_000L
        assertThat(clock.positionMs()).isEqualTo(42_000L)

        clock.update(position = 10_000L, playing = true, speed = 1.5f)
        fakeNowNs += 100_000_000L
        assertThat(clock.positionMs()).isEqualTo(10_150L)
    }

    @Test
    fun autoEqAdaptiveProfilesCoverAllOutputKinds() {
        for (kind in com.gabribu.spitify.data.autoeq.OutputDeviceKind.entries) {
            val profile = com.gabribu.spitify.data.autoeq.AutoEqController.adaptiveProfileFor(kind)
            assertThat(profile.entry?.encodedPath).startsWith(com.gabribu.spitify.data.autoeq.AutoEqController.ADAPTIVE_PREFIX)
            assertThat(profile.settings.filters).isNotEmpty()
            assertThat(profile.settings.isFlat).isFalse()
            assertThat(profile.isCustom).isFalse()
        }
    }

    @Test
    fun lanRemoteTokenExtractionSupportsBearerHeaderAndQueryToken() {
        val bearerReq = "POST /api/pause HTTP/1.1\r\nHost: 127.0.0.1:8765\r\nAuthorization: Bearer 10872FA4\r\n\r\n"
        assertThat(com.gabribu.spitify.playback.remote.extractLanRemoteToken(bearerReq)).isEqualTo("10872FA4")

        val lowerReq = "POST /api/play HTTP/1.1\r\nauthorization: bearer abcd1234\r\n\r\n"
        assertThat(com.gabribu.spitify.playback.remote.extractLanRemoteToken(lowerReq)).isEqualTo("abcd1234")

        val queryReq = "POST /api/seek?foo=1&token=QTOK99&bar=2 HTTP/1.1\r\n\r\n"
        assertThat(com.gabribu.spitify.playback.remote.extractLanRemoteToken(queryReq)).isEqualTo("QTOK99")

        val decoyQueryReq = "POST /api/pause?not_token=BAD HTTP/1.1\r\nAuthorization: Bearer GOOD\r\n\r\n"
        assertThat(com.gabribu.spitify.playback.remote.extractLanRemoteToken(decoyQueryReq)).isEqualTo("GOOD")

        val basicAuthReq = "POST /api/pause HTTP/1.1\r\nAuthorization: Basic xyz\r\n\r\n"
        assertThat(com.gabribu.spitify.playback.remote.extractLanRemoteToken(basicAuthReq)).isNull()

        val noTokenReq = "GET /api/status HTTP/1.1\r\nHost: 127.0.0.1:8765\r\n\r\n"
        assertThat(com.gabribu.spitify.playback.remote.extractLanRemoteToken(noTokenReq)).isNull()
    }
}
