package com.gabribu.spitify.playback

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.gabribu.core.analysis.InternalTrackAnalyzer
import com.gabribu.spitify.data.local.db.DownloadedTrackDao
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class StemExportSettings(
    val drumsGain: Float,
    val vocalsGain: Float,
    val bassGain: Float,
    val otherGain: Float,
    val bitDepth: Int = 16,
    val subfolder: String = "SpitifyStudio",
    val suffix: String = "CustomMix",
)

internal sealed interface BackingExportResult {
    data class Success(val displayPath: String, val uriString: String) : BackingExportResult
    data class Error(val message: String) : BackingExportResult
}

/**
 * Renders an offline WAV backing track from a downloaded/local audio file using
 * the same 4-band Butterworth crossover (Bass 20-200Hz, Vocals 200-2000Hz,
 * Drums 2000-8000Hz, Other >8000Hz) as the native C++ StemMixer.
 */
internal object BackingTrackExporter {

    private class Biquad {
        var b0 = 1.0
        var b1 = 0.0
        var b2 = 0.0
        var a1 = 0.0
        var a2 = 0.0
        private val z1 = DoubleArray(2)
        private val z2 = DoubleArray(2)

        fun tick(input: Float, ch: Int): Float {
            val v = input.toDouble()
            val out = b0 * v + z1[ch]
            z1[ch] = b1 * v - a1 * out + z2[ch]
            z2[ch] = b2 * v - a2 * out
            return out.toFloat()
        }

        companion object {
            private const val Q = 0.7071067811865476

            fun highPass(sr: Double, fc: Double): Biquad = Biquad().apply {
                val safeFc = fc.coerceIn(1.0, sr * 0.45)
                val omega = 2.0 * PI * safeFc / sr
                val cosine = cos(omega)
                val alpha = sin(omega) / (2.0 * Q)
                val a0 = 1.0 + alpha
                b0 = ((1.0 + cosine) * 0.5) / a0
                b1 = -(1.0 + cosine) / a0
                b2 = b0
                a1 = (-2.0 * cosine) / a0
                a2 = (1.0 - alpha) / a0
            }

            fun lowPass(sr: Double, fc: Double): Biquad = Biquad().apply {
                val safeFc = fc.coerceIn(1.0, sr * 0.45)
                val omega = 2.0 * PI * safeFc / sr
                val cosine = cos(omega)
                val alpha = sin(omega) / (2.0 * Q)
                val a0 = 1.0 + alpha
                b0 = ((1.0 - cosine) * 0.5) / a0
                b1 = (1.0 - cosine) / a0
                b2 = b0
                a1 = (-2.0 * cosine) / a0
                a2 = (1.0 - alpha) / a0
            }
        }
    }

    suspend fun exportTrack(
        context: Context,
        track: PlayableTrack,
        downloadedTrackDao: DownloadedTrackDao,
        settings: StemExportSettings,
        onProgress: (Float) -> Unit,
    ): BackingExportResult = withContext(Dispatchers.IO) {
        val localSource = resolveLocalAudioSource(track, downloadedTrackDao)
            ?: return@withContext BackingExportResult.Error(
                "Brano non disponibile offline. Scarica prima il brano o riproduci un file locale per esportare la base WAV."
            )

        val safeTitle = "${track.artist} - ${track.title} (${settings.suffix})"
            .replace(Regex("[^a-zA-Z0-9._() -]"), "_")
            .take(80)
            .trim()
            .ifBlank { "Spitify_Backing" }
        val fileName = "$safeTitle.wav"
        val bitDepth = if (settings.bitDepth == 24) 24 else 16
        val subfolder = settings.subfolder.ifBlank { "SpitifyStudio" }

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var tempFile: File? = null

        try {
            when (localSource) {
                is LocalSource.FileSource -> extractor.setDataSource(localSource.file.absolutePath)
                is LocalSource.UriSource -> extractor.setDataSource(context, localSource.uri, null)
            }
            val trackIdx = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@withContext BackingExportResult.Error("Nessuna traccia audio trovata nel file sorgente.")

            extractor.selectTrack(trackIdx)
            val inputFormat = extractor.getTrackFormat(trackIdx)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: return@withContext BackingExportResult.Error("Formato audio non supportato.")
            val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                (track.durationMs ?: 180_000L) * 1000L
            }

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            var channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            var bassLp = Biquad.lowPass(sampleRate.toDouble(), 200.0)
            var bassHp = Biquad.highPass(sampleRate.toDouble(), 20.0)
            var vocalLp = Biquad.lowPass(sampleRate.toDouble(), 2000.0)
            var vocalHp = Biquad.highPass(sampleRate.toDouble(), 200.0)
            var drumLp = Biquad.lowPass(sampleRate.toDouble(), 8000.0)
            var drumHp = Biquad.highPass(sampleRate.toDouble(), 2000.0)
            var otherHp = Biquad.highPass(sampleRate.toDouble(), 8000.0)

            tempFile = File.createTempFile("spitify_export_", ".wav", context.cacheDir)
            var totalDataBytes = 0L
            BufferedOutputStream(FileOutputStream(tempFile), 65536).use { out ->
                // Placeholder 44-byte RIFF WAV header
                out.write(ByteArray(44))

                val info = MediaCodec.BufferInfo()
                var inputDone = false
                var outputDone = false
                val byteScratch = ByteArray(16384)

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)!!
                            val read = extractor.readSampleData(buf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = codec.outputFormat
                            sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            channelCount = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            bassLp = Biquad.lowPass(sampleRate.toDouble(), 200.0)
                            bassHp = Biquad.highPass(sampleRate.toDouble(), 20.0)
                            vocalLp = Biquad.lowPass(sampleRate.toDouble(), 2000.0)
                            vocalHp = Biquad.highPass(sampleRate.toDouble(), 200.0)
                            drumLp = Biquad.lowPass(sampleRate.toDouble(), 8000.0)
                            drumHp = Biquad.highPass(sampleRate.toDouble(), 2000.0)
                            otherHp = Biquad.highPass(sampleRate.toDouble(), 8000.0)
                        }
                        outIdx >= 0 -> {
                            val buf = codec.getOutputBuffer(outIdx)!!
                            if (info.size > 0) {
                                buf.position(info.offset)
                                buf.limit(info.offset + info.size)
                                val frameBytes = 2 * channelCount
                                val frames = info.size / frameBytes
                                val outBytesPerSample = bitDepth / 8
                                var writeCursor = 0

                                for (f in 0 until frames) {
                                    for (ch in 0 until channelCount) {
                                        val lo = buf.get().toInt() and 0xFF
                                        val hi = buf.get().toInt()
                                        val sample16 = ((hi shl 8) or lo).toShort()
                                        val x = sample16 / 32768f

                                        val bass = bassHp.tick(bassLp.tick(x, ch), ch)
                                        val vocal = vocalLp.tick(vocalHp.tick(x, ch), ch)
                                        val drum = drumLp.tick(drumHp.tick(x, ch), ch)
                                        val other = otherHp.tick(x, ch)

                                        val mixed = bass * settings.bassGain +
                                            vocal * settings.vocalsGain +
                                            drum * settings.drumsGain +
                                            other * settings.otherGain
                                        val safe = tanh(mixed.toDouble()).toFloat().coerceIn(-0.9999f, 0.9999f)

                                        if (bitDepth == 24) {
                                            val q = (safe * 8388607f).toInt()
                                            byteScratch[writeCursor++] = (q and 0xFF).toByte()
                                            byteScratch[writeCursor++] = ((q ushr 8) and 0xFF).toByte()
                                            byteScratch[writeCursor++] = ((q ushr 16) and 0xFF).toByte()
                                        } else {
                                            val q = (safe * 32767f).toInt()
                                            byteScratch[writeCursor++] = (q and 0xFF).toByte()
                                            byteScratch[writeCursor++] = ((q ushr 8) and 0xFF).toByte()
                                        }

                                        if (writeCursor + outBytesPerSample > byteScratch.size) {
                                            out.write(byteScratch, 0, writeCursor)
                                            totalDataBytes += writeCursor
                                            writeCursor = 0
                                        }
                                    }
                                }
                                if (writeCursor > 0) {
                                    out.write(byteScratch, 0, writeCursor)
                                    totalDataBytes += writeCursor
                                }
                                onProgress((info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 0.98f))
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            }

            // Patch RIFF WAVE header
            writeWavHeader(tempFile, sampleRate, channelCount, bitDepth, totalDataBytes)
            val saved = saveToMusicDirectory(context, tempFile, fileName, subfolder)
            onProgress(1f)
            return@withContext saved
        } catch (t: Throwable) {
            return@withContext BackingExportResult.Error(
                t.message ?: "Errore durante l'esportazione della base WAV."
            )
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { tempFile?.delete() }
        }
    }

    private sealed interface LocalSource {
        data class FileSource(val file: File) : LocalSource
        data class UriSource(val uri: Uri) : LocalSource
    }

    private suspend fun resolveLocalAudioSource(
        track: PlayableTrack,
        dao: DownloadedTrackDao,
    ): LocalSource? {
        val downloadKey = InternalTrackAnalyzer.makeDownloadKey(track.artist, track.title)
        val downloaded = dao.findByTrackKey(downloadKey)
            ?: dao.findByTitleAndArtist(track.title, track.artist)
        val path = downloaded?.filePath?.takeIf { it.isNotBlank() }
        if (path != null) {
            val f = File(path)
            if (f.exists() && f.canRead()) return LocalSource.FileSource(f)
        }
        val playback = track.playbackUrl?.takeIf { it.isNotBlank() } ?: return null
        return when {
            playback.startsWith("file://") -> {
                val f = File(Uri.parse(playback).path.orEmpty())
                if (f.exists() && f.canRead()) LocalSource.FileSource(f) else null
            }
            playback.startsWith("/") -> {
                val f = File(playback)
                if (f.exists() && f.canRead()) LocalSource.FileSource(f) else null
            }
            playback.startsWith("content://") -> LocalSource.UriSource(Uri.parse(playback))
            else -> null
        }
    }

    private fun writeWavHeader(
        file: File,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        dataBytes: Long,
    ) {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val chunkSize = (36L + dataBytes).coerceAtMost(0xFFFFFFFFL)
        val header = ByteArray(44)
        // "RIFF"
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        putIntLE(header, 4, chunkSize.toInt())
        // "WAVE"
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        // "fmt "
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        putIntLE(header, 16, 16) // PCM fmt chunk size
        putShortLE(header, 20, 1) // AudioFormat = 1 (PCM)
        putShortLE(header, 22, channels)
        putIntLE(header, 24, sampleRate)
        putIntLE(header, 28, byteRate)
        putShortLE(header, 32, blockAlign)
        putShortLE(header, 34, bitsPerSample)
        // "data"
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        putIntLE(header, 40, dataBytes.coerceAtMost(0x7FFFFFFFL).toInt())

        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    private fun putIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun putShortLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun saveToMusicDirectory(
        context: Context,
        sourceWav: File,
        fileName: String,
        subfolder: String,
    ): BackingExportResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val relPath = "${Environment.DIRECTORY_MUSIC}/$subfolder"
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, relPath)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: return BackingExportResult.Error("Impossibile creare il file in Music/$subfolder")
            resolver.openOutputStream(uri)?.use { out ->
                sourceWav.inputStream().use { it.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return BackingExportResult.Success("$relPath/$fileName", uri.toString())
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                subfolder,
            ).apply { mkdirs() }
            val dest = File(dir, fileName)
            sourceWav.inputStream().use { input ->
                FileOutputStream(dest).use { out: OutputStream -> input.copyTo(out) }
            }
            return BackingExportResult.Success("Music/$subfolder/$fileName", Uri.fromFile(dest).toString())
        }
    }
}
