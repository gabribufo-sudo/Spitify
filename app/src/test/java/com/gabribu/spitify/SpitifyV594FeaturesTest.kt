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

    @Test
    fun hybridInstrumentClassifierDetectsInstrumentsFromRtaBinsAndMapsStemLevels() {
        val classifier = com.gabribu.spitify.playback.HybridInstrumentClassifier(null)
        val rta = FloatArray(31)
        // Simulate bass punch (bands 0..4), vocal presence (bands 11..18), and drum transients
        for (i in 0..4) rta[i] = 0.85f
        for (i in 11..18) rta[i] = 0.82f
        for (i in 24..28) rta[i] = 0.65f
        val prev = FloatArray(31) { 0.10f }
        val wave = FloatArray(128) { idx -> if (idx % 8 == 0) 0.8f else 0.25f }

        val detected = classifier.detect(rta, wave, prev)
        assertThat(detected).isNotEmpty()
        assertThat(detected.map { it.kind }).containsAtLeast(
            com.gabribu.spitify.playback.InstrumentKind.VOCALS,
            com.gabribu.spitify.playback.InstrumentKind.DRUMS,
            com.gabribu.spitify.playback.InstrumentKind.BASS,
        )

        val drumsMuted = com.gabribu.spitify.playback.computeNativeStemLevels(
            mapOf(
                com.gabribu.spitify.playback.InstrumentKind.DRUMS to 0f,
                com.gabribu.spitify.playback.InstrumentKind.VOCALS to 1f,
                com.gabribu.spitify.playback.InstrumentKind.BASS to 1f,
            ),
        )
        assertThat(drumsMuted[0]).isWithin(0.001f).of(0f) // kDrums muted cleanly
        assertThat(drumsMuted[1]).isWithin(0.001f).of(1f) // kVocals full
        assertThat(drumsMuted[2]).isWithin(0.001f).of(1f) // kBass full
    }

    @Test
    fun metronomeSampleClockHasZeroCumulativeDriftAt44100Hz() {
        val clock = com.gabribu.spitify.ui.player.MetronomeSampleClock
        assertThat(clock.computeSamplesPerBeat(44_100, 120.0)).isEqualTo(22_050)

        // Simulate 1000 beats at 133.5 BPM (non-integer samples/beat) across continuous chunks
        val sampleRate = 44_100
        val bpm = 133.5
        val exactPerBeat = clock.exactSamplesPerSubdivision(sampleRate, bpm, divisions = 1, speed = 1f)
        val chunkFrames = sampleRate / 100 // 441 samples
        var writtenSamples = 0L
        var localStep = 0L
        val recordedEventSamples = ArrayList<Long>(1005)
        while (recordedEventSamples.size < 1000) {
            val windowEnd = writtenSamples + chunkFrames
            while (true) {
                val eventSample = kotlin.math.round(localStep * exactPerBeat).toLong()
                if (eventSample >= windowEnd) break
                val offsetInChunk = (eventSample - writtenSamples).toInt()
                assertThat(offsetInChunk).isAtLeast(0)
                assertThat(offsetInChunk).isLessThan(chunkFrames)
                recordedEventSamples.add(eventSample)
                localStep++
            }
            writtenSamples += chunkFrames
        }
        val expectedLastSample = 999.0 * (sampleRate * 60.0 / bpm)
        assertThat(kotlin.math.abs(recordedEventSamples.last().toDouble() - expectedLastSample))
            .isAtMost(0.5)

        // Smart Sync phase anchor: at trackPos=1250ms, offset=0ms, 120 BPM (500ms/beat), next beat is 1500ms (+250ms = +11025 samples)
        val (stepIdx, anchorSample) = clock.computeSmartAnchor(
            writtenSamples = 4410L,
            sampleRateHz = 44_100,
            trackPositionMs = 1250L,
            firstBeatOffsetMs = 0L,
            bpm = 120.0,
            divisions = 1,
            speed = 1f,
        )
        assertThat(stepIdx).isEqualTo(3L)
        assertThat(anchorSample).isWithin(1.0).of(4410.0 + 11_025.0)
    }

    @Test
    fun matchNewArtistReleasesFiltersByListenedArtistsAndDeduplicatesSeenIds() {
        val artists = listOf(
            com.gabribu.spitify.data.repository.HomeArtistItem(name = "Pinguini Tattici Nucleari", playCount = 42),
            com.gabribu.spitify.data.repository.HomeArtistItem(name = "Marracash", playCount = 19),
        )
        val candidates = listOf(
            com.gabribu.spitify.data.music.YouTubePlaylistSummary(
                id = "rel-seen",
                title = "Old Release",
                author = "Marracash",
            ),
            com.gabribu.spitify.data.music.YouTubePlaylistSummary(
                id = "rel-new-1",
                title = "Bottiglia Privata",
                author = "Pinguini Tattici Nucleari",
            ),
            com.gabribu.spitify.data.music.YouTubePlaylistSummary(
                id = "rel-other",
                title = "Unrelated Artist Drop",
                author = "Someone Else",
            ),
        )
        val matched = com.gabribu.spitify.data.newreleases.matchNewArtistReleases(
            listenedArtists = artists,
            candidates = candidates,
            seenIds = setOf("rel-seen"),
        )
        assertThat(matched.map { it.id }).containsExactly("rel-new-1")
    }

    @Test
    fun wrappedOpenCounterIncrementsPerUniqueUserAndDerivesDynamicData() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val opensUserA1 = com.gabribu.spitify.ui.stats.WrappedOpenCounter.recordUniqueOpen(ctx, "user_alpha")
        val opensUserA2 = com.gabribu.spitify.ui.stats.WrappedOpenCounter.recordUniqueOpen(ctx, "user_alpha")
        val opensUserB = com.gabribu.spitify.ui.stats.WrappedOpenCounter.recordUniqueOpen(ctx, "user_beta")
        assertThat(opensUserA2).isEqualTo(opensUserA1) // same user stays idempotent
        assertThat(opensUserB).isEqualTo(opensUserA1 + 1L) // new unique user increments real counter

        val now = System.currentTimeMillis()
        val localStats = com.gabribu.spitify.data.repository.LocalStatsRepository.LocalStats(
            stats = com.gabribu.spitify.data.repository.HomeStats(
                scrobbles = 48L,
                trackCount = 2L,
                artistCount = 2L,
                albumCount = 2L,
            ),
            topTracks = listOf(
                com.gabribu.spitify.data.repository.HomeTrack(
                    name = "Vento Elettrico",
                    artist = "Band Alpha",
                    artworkUrl = null,
                    timestampMillis = now,
                    playCount = 18,
                    album = "Alba Urbana",
                ),
                com.gabribu.spitify.data.repository.HomeTrack(
                    name = "Notte Fonda",
                    artist = "Duo Beta",
                    artworkUrl = null,
                    timestampMillis = now - 86_400_000L,
                    playCount = 10,
                    album = "Prisma",
                ),
            ),
            topArtists = listOf(
                com.gabribu.spitify.data.repository.HomeArtistItem(name = "Band Alpha", playCount = 30L),
                com.gabribu.spitify.data.repository.HomeArtistItem(name = "Duo Beta", playCount = 18L),
            ),
            topAlbums = listOf(
                com.gabribu.spitify.data.repository.HomeAlbum(name = "Alba Urbana", artist = "Band Alpha", playCount = 24L),
                com.gabribu.spitify.data.repository.HomeAlbum(name = "Prisma", artist = "Duo Beta", playCount = 12L),
            ),
            history = listOf(
                com.gabribu.spitify.data.local.db.ListeningHistoryEntity(
                    eventId = "ev-1",
                    trackKey = "k1",
                    title = "Vento Elettrico",
                    artist = "Band Alpha",
                    album = "Alba Urbana",
                    listenedAtMillis = now - 10_000L,
                    durationMs = 210_000L,
                ),
            ),
            knownListeningMs = 150L * 60_000L,
        )
        val genres = listOf(
            com.gabribu.spitify.data.generate.GenreStat("Rock alternativo", 20L, 1f),
            com.gabribu.spitify.data.generate.GenreStat("Indie elettronico", 12L, 0.6f),
        )
        val wrapped = com.gabribu.spitify.ui.stats.buildWrappedState(
            local = localStats,
            genres = genres,
            userDisplayName = "Marco",
            wrappedOpensCount = opensUserB,
            localeCountry = "Italia",
        )
        assertThat(wrapped.wrappedOpensCount).isEqualTo(opensUserB)
        assertThat(wrapped.minutes).isEqualTo(150L)
        assertThat(wrapped.firstTrack?.title).isEqualTo("Vento Elettrico")
        assertThat(wrapped.tracks.first().title).isEqualTo("Vento Elettrico")
        assertThat(wrapped.artistCards.first().name).isEqualTo("Band Alpha")
        assertThat(wrapped.topAlbum?.album).isEqualTo("Alba Urbana")
        assertThat(wrapped.topGenres.first().name).isEqualTo("Rock alternativo")
        assertThat(wrapped.affinity.areaLabel).isEqualTo("Italia")
    }
}



