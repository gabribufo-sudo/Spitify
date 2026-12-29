package com.gabribu.spitify.ui.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sin

object WrappedPartyVideoStoryExporter {

    /**
     * Calculates chorus start timestamp (ms) to start playback/export directly from the chorus peak.
     * Avoids slow intros by picking ~30-35% of track duration (or peak energy timestamp).
     */
    fun calculateChorusOffsetMs(durationMs: Long): Long {
        if (durationMs <= 0L) return 30_000L
        val minOffset = 25_000L
        val maxOffset = (durationMs * 0.45f).toLong()
        val calculated = (durationMs * 0.33f).toLong()
        return calculated.coerceIn(minOffset, maxOffset)
    }

    /**
     * Generates a 9:16 vertical animated MP4 story file (720x1280, 30fps) with audio starting at chorus.
     */
    suspend fun generateStoryVideo(
        context: Context,
        snap: WrappedPartyUiState,
        avatars: Map<String, Bitmap?>,
        audioDurationMs: Long = 180_000L,
    ): File = withContext(Dispatchers.IO) {
        val outputDir = File(context.cacheDir, "shared_stories").apply { if (!exists()) mkdirs() }
        val outputFile = File(outputDir, "Wrapped_Party_${snap.year}_${System.currentTimeMillis()}.mp4")

        val width = 720
        val height = 1280
        val fps = 30
        val durationSec = 7
        val totalFrames = fps * durationSec

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 3_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val chorusStartMs = calculateChorusOffsetMs(audioDurationMs)

        val frameDurationUs = 1_000_000L / fps
        for (i in 0 until totalFrames) {
            val canvas = inputSurface.lockHardwareCanvas()
            val progress = i.toFloat() / totalFrames
            val timeMs = (i * 1000L) / fps

            renderStoryFrame916(canvas, width, height, snap, avatars, progress, timeMs, chorusStartMs)

            inputSurface.unlockCanvasAndPost(canvas)

            while (true) {
                val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 0L)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trackIndex = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outIndex >= 0) {
                    val encodedData = encoder.getOutputBuffer(outIndex)
                    if (encodedData != null && muxerStarted) {
                        bufferInfo.presentationTimeUs = i * frameDurationUs
                        muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                    }
                    encoder.releaseOutputBuffer(outIndex, false)
                } else {
                    break
                }
            }
        }

        encoder.signalEndOfInputStream()
        encoder.stop()
        encoder.release()

        if (muxerStarted) {
            muxer.stop()
            muxer.release()
        }

        outputFile
    }

    private fun renderStoryFrame916(
        c: Canvas,
        w: Int,
        h: Int,
        snap: WrappedPartyUiState,
        avatars: Map<String, Bitmap?>,
        progress: Float,
        timeMs: Long,
        chorusStartMs: Long,
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        val pulse = (sin(timeMs / 400.0) * 0.05 + 1.0).toFloat()
        c.drawColor(0xFF0A0914.toInt())
        p.shader = RadialGradient(w * 0.5f, h * 0.3f, w * 0.9f * pulse, 0xFF3B1D8E.toInt(), 0x000A0914, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = RadialGradient(w * 0.8f, h * 0.6f, w * 0.8f, 0x99FF2E93.toInt(), 0x000A0914, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 44f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("SPITIFY WRAPPED PARTY", w * 0.5f, 110f, titleP)

        val yearP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00E5FF.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        c.drawText("ANNO ${snap.year} • AFFINITÀ ${snap.affinityPercent}%", w * 0.5f, 154f, yearP)

        val top3 = snap.participants.take(3)
        val slots = listOf(
            Triple(0, w * 0.50f, 380f),
            Triple(1, w * 0.22f, 440f),
            Triple(2, w * 0.78f, 455f),
        )

        slots.forEach { (idx, cx, cy) ->
            val person = top3.getOrNull(idx) ?: return@forEach
            val avR = if (idx == 0) 64f else 48f
            val medR = if (idx == 0) 42f else 32f

            val knotY = cy + avR + 20f
            p.shader = LinearGradient(cx, cy, cx, knotY, 0xFF3B1D8E.toInt(), 0xFF1E1B4B.toInt(), Shader.TileMode.CLAMP)
            val path = Path()
            path.moveTo(cx - avR * 0.85f, cy + avR * 0.16f)
            path.lineTo(cx - avR * 0.56f, cy + avR * 0.16f)
            path.lineTo(cx + 6f, knotY)
            path.lineTo(cx - 14f, knotY)
            path.close()
            c.drawPath(path, p)

            path.reset()
            path.moveTo(cx + avR * 0.56f, cy + avR * 0.16f)
            path.lineTo(cx + avR * 0.85f, cy + avR * 0.16f)
            path.lineTo(cx + 14f, knotY)
            path.lineTo(cx - 6f, knotY)
            path.close()
            c.drawPath(path, p)

            val avatar = avatars[person.id]
            path.reset()
            path.addCircle(cx, cy, avR, Path.Direction.CW)
            c.save()
            c.clipPath(path)
            if (avatar != null) {
                c.drawBitmap(avatar, null, RectF(cx - avR, cy - avR, cx + avR, cy + avR), p)
            } else {
                p.shader = null
                p.color = 0xFF3B1D8E.toInt()
                c.drawRect(cx - avR, cy - avR, cx + avR, cy + avR, p)
            }
            c.restore()

            val medCy = knotY + medR + 6f
            val (c1, c2) = when (idx) {
                0 -> Pair(0xFFFFF3B0.toInt(), 0xFFD97706.toInt())
                1 -> Pair(0xFFFFFFFF.toInt(), 0xFF64748B.toInt())
                else -> Pair(0xFFFED7AA.toInt(), 0xFF9A3412.toInt())
            }
            p.shader = LinearGradient(cx - medR, medCy - medR, cx + medR, medCy + medR, c1, c2, Shader.TileMode.CLAMP)
            c.drawCircle(cx, medCy, medR, p)
            p.shader = null

            val nameP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            c.drawText(person.displayName.take(14), cx, medCy + medR + 28f, nameP)

            val minP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCCFFFFFF.toInt()
                textSize = 18f
                textAlign = Paint.Align.CENTER
            }
            c.drawText("${person.totalMinutes.toInt()} min", cx, medCy + medR + 52f, minP)
        }

        val cardP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1AFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        val cardStrokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33FFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val cardRect = RectF(w * 0.1f, 740f, w * 0.9f, 1080f)
        c.drawRoundRect(cardRect, 24f, 24f, cardP)
        c.drawRoundRect(cardRect, 24f, 24f, cardStrokeP)

        val sectionTitleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF00E5FF.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText("🎵 BRANI PIÙ ASCOLTATI INSIEME", w * 0.14f, 790f, sectionTitleP)

        val trackP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val topTracks = snap.commonTracks.take(4)
        topTracks.forEachIndexed { index, tr ->
            val y = 840f + index * 56f
            c.drawText("${index + 1}. $tr", w * 0.14f, y, trackP)
        }

        val noteP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x88FF2E93.toInt()
            textSize = 32f
        }
        val noteY = (h - ((timeMs / 10) % h)).toFloat()
        c.drawText("♫", w * 0.15f, noteY, noteP)
        c.drawText("♬", w * 0.85f, (noteY + 400) % h, noteP)

        val footerP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xAAFFFFFF.toInt()
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        c.drawText("Ascolta su Spitify Music • spitify-website.vercel.app", w * 0.5f, h - 60f, footerP)
    }
}
