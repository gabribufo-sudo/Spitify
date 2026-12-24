package com.gabribu.spitify

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.gabribu.spitify.data.local.AccentMode
import com.gabribu.spitify.data.local.ThemePreferences
import com.gabribu.spitify.playback.analysis.DspMath
import com.gabribu.spitify.playback.remote.ipv4AddressFromLittleEndianInt
import com.gabribu.spitify.playback.remote.readRemoteHttpRequest
import com.gabribu.spitify.playback.shouldExtendRadioQueue
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FullQualityGateTest {

    @Test
    fun radioTracksWaitUntilTheAlbumOrPlaylistQueueIsExhausted() {
        assertThat(shouldExtendRadioQueue(3, forceIfAtEnd = false)).isFalse()
        assertThat(shouldExtendRadioQueue(1, forceIfAtEnd = false)).isFalse()
        assertThat(shouldExtendRadioQueue(0, forceIfAtEnd = false)).isTrue()
        assertThat(shouldExtendRadioQueue(3, forceIfAtEnd = true)).isTrue()
    }

    @Test
    fun manualAccentSelectionReplacesDynamicModeImmediately() = runTest {
        val preferences = ThemePreferences(MemoryPreferences())
        preferences.setMode(AccentMode.DYNAMIC)

        preferences.setManualAccent("#2196C6", "#60C6FF")

        val saved = preferences.prefs.first()
        assertThat(saved.accentMode).isEqualTo(AccentMode.MANUAL)
        assertThat(saved.accentColor).isEqualTo("#2196C6")
        assertThat(saved.accentLight).isEqualTo("#60C6FF")
        assertThat(saved.spitifyTheme).isFalse()
    }

    @Test
    fun equalizerBandBoostKeepsARealSignalAudible() {
        val frequency = 1_000.0
        val input = FloatArray(48_000) { index ->
            kotlin.math.sin(2.0 * Math.PI * frequency * index / 48_000.0).toFloat()
        }
        val output = DspMath.eqBand(48_000.0, frequency, 6.0).processMono(input)

        assertThat(output.any { it != 0f }).isTrue()
        assertThat(output.maxOf { kotlin.math.abs(it) })
            .isGreaterThan(input.maxOf { kotlin.math.abs(it) })
    }

    @Test
    fun remoteReaderAssemblesHeadersAndBodyAcrossFragmentedReads() {
        val body = "device_name=Windows"
        val request = "POST /api/pair HTTP/1.1\r\nContent-Length: ${body.length}\r\n\r\n$body"

        assertThat(readRemoteHttpRequest(FragmentedInputStream(request.toByteArray(), maxChunk = 3)))
            .isEqualTo(request)
    }

    @Test
    fun remoteReaderRejectsTruncatedAndOversizedRequests() {
        val truncated = "POST /api/pair HTTP/1.1\r\nContent-Length: 8\r\n\r\nabc"
        assertThat(runCatching { readRemoteHttpRequest(ByteArrayInputStream(truncated.toByteArray())) }.exceptionOrNull())
            .isInstanceOf(EOFException::class.java)

        val oversized = "POST /api/pair HTTP/1.1\r\nContent-Length: 17000\r\n\r\n"
        assertThat(runCatching { readRemoteHttpRequest(ByteArrayInputStream(oversized.toByteArray())) }.exceptionOrNull())
            .isInstanceOf(IOException::class.java)
    }

    @Test
    fun lanDiscoveryInterpretsWifiAddressInAndroidByteOrder() {
        assertThat(ipv4AddressFromLittleEndianInt(0x0101A8C0).hostAddress)
            .isEqualTo("192.168.1.1")
    }

    @Test
    fun sourceStringsContainNoOldBrandOrBrokenSocialLinks() {
        val projectRoot = sequenceOf(File("."), File(".."), File("../.."))
            .firstOrNull { it.resolve("app/src/main").isDirectory }
            ?: error("Could not locate project root")
        val sourceRoots = listOf(
            projectRoot.resolve("app/src/main"),
            projectRoot.resolve("audio/decent-usb-audio-driver/src/main"),
            projectRoot.resolve("core/src/main"),
            projectRoot.resolve("wear/src/main"),
            projectRoot.resolve("desktop/src"),
            projectRoot.resolve("website"),
        ).filter(File::isDirectory)
        val violations = sourceRoots.flatMap { root ->
            root.walkTopDown()
                .filter { file ->
                    file.isFile && file.extension.lowercase() in setOf(
                        "kt", "xml", "html", "js", "ts", "svelte",
                    )
                }
                .flatMap { file ->
                    file.readLines(Charsets.UTF_8).mapIndexedNotNull { index, line ->
                        val normalized = line.lowercase()
                        val userFacing = file.extension.lowercase() in setOf(
                            "kt", "xml", "html", "js", "ts", "svelte",
                        )
                        val stale = normalized.contains("gabribu_14") ||
                            (userFacing && normalized.contains("lastwave")) ||
                            (normalized.contains("t.me/") && !normalized.contains("t.me/spitify_official")) ||
                            (normalized.contains("discord.gg/") && !normalized.contains("discord.gg/spitify")) ||
                            normalized.contains("discord.com/")
                        if (stale) "${file.relativeTo(root).invariantSeparatorsPath}:${index + 1}" else null
                    }
                }
                .toList()
        }

        assertThat(violations).isEmpty()
    }

    private class MemoryPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    private class FragmentedInputStream(
        private val source: ByteArray,
        private val maxChunk: Int,
    ) : InputStream() {
        private var position = 0

        override fun read(): Int =
            if (position == source.size) -1 else source[position++].toInt() and 0xFF

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (position == source.size) return -1
            val count = minOf(length, maxChunk, source.size - position)
            source.copyInto(buffer, offset, position, position + count)
            position += count
            return count
        }
    }
}
