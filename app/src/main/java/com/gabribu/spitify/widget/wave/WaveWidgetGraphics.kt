package com.gabribu.spitify.widget.wave

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import java.util.LinkedHashMap

internal object WaveWidgetGraphics {
    private val cache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 16
    }
    private fun cached(key: String, create: () -> Bitmap): Bitmap = synchronized(cache) {
        cache[key]?.takeIf { !it.isRecycled } ?: create().also { cache[key] = it }
    }
    private fun key(art: Bitmap?) = art?.let { "${System.identityHashCode(it)}:${it.generationId}" } ?: "empty"
    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.color = color }

    fun strip(
        art: Bitmap?, color: Int, widthDp: Float, heightDp: Float, sideDp: Float,
        leftCornersOnly: Boolean = false,
    ): Bitmap {
        val scale = minOf(3f, 1024f / widthDp.coerceAtLeast(1f), 384f / heightDp.coerceAtLeast(1f))
        val width = (widthDp * scale).toInt().coerceIn(1, 1024)
        val height = (heightDp * scale).toInt().coerceIn(1, 384)
        val side = minOf(height.toFloat(), sideDp * scale)
        return cached("strip:${key(art)}:$color:$width:$height:$side:$leftCornersOnly") {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
                val radius = height * 0.14f
                val clip = Path().apply {
                    addRoundRect(bounds, if (leftCornersOnly)
                        floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
                    else FloatArray(8) { radius }, Path.Direction.CW)
                }
                canvas.clipPath(clip)
                canvas.drawColor(color)
                if (art != null && !art.isRecycled) {
                    // Crop directly into the flush left square; the outer clip rounds only its left corners.
                    val target = RectF(0f, 0f, side, height.toFloat())
                    canvas.drawBitmap(art, centerCrop(art, target.width() / target.height()),
                        target, paint(Color.WHITE))
                } else if (side > 0f) {
                    canvas.drawRect(0f, 0f, side, height.toFloat(), paint(WaveColorMath.mix(color, Color.WHITE, 0.12f)))
                    val line = paint(Color.WHITE).apply { strokeWidth = side / 12; strokeCap = Paint.Cap.ROUND }
                    for (index in 0..3) {
                        val x = side * (0.27f + index * 0.15f)
                        val extent = side * floatArrayOf(0.16f, 0.29f, 0.23f, 0.17f)[index]
                        canvas.drawLine(x, height / 2f - extent, x, height / 2f + extent, line)
                    }
                }
            }
        }
    }

    fun stripArtwork(art: Bitmap?, color: Int): Bitmap =
        strip(art, color, 384f, 384f, 384f, leftCornersOnly = true)

    /**
     * Strip background painted from the cover itself: the art is shrunk to a few pixels and
     * stretched across the widget (a soft blur of its colours), then veiled with the cover's
     * own dark tone. The veil is made only as strong as needed so that white text and icons
     * keep at least 4.5:1 contrast over the brightest blurred pixel. Falls back to the solid
     * strip when there is no cover.
     */
    fun stripGradientSurface(art: Bitmap?, tone: Int, widthDp: Float, heightDp: Float): Bitmap {
        if (art == null || art.isRecycled) return strip(null, tone, widthDp, heightDp, 0f)
        val scale = minOf(3f, 1024f / widthDp.coerceAtLeast(1f), 384f / heightDp.coerceAtLeast(1f))
        val width = (widthDp * scale).toInt().coerceIn(1, 1024)
        val height = (heightDp * scale).toInt().coerceIn(1, 384)
        return cached("stripGradient:${key(art)}:$tone:$width:$height") {
            // Two-step downscale gives a smooth blur once bilinear-stretched back up.
            val mid = Bitmap.createScaledBitmap(art, 48, 48, true)
            val tiny = Bitmap.createScaledBitmap(mid, 8, 4, true)
            val veil = veilStrength(tiny, tone)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
                val radius = height * 0.14f
                canvas.clipPath(Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) })
                canvas.drawBitmap(tiny, null, bounds, paint(Color.WHITE))
                // Lighter cover tone on the left, a touch deeper on the right: a gentle gradient
                // that only ever darkens, so contrast is never lower than the computed minimum.
                val deep = WaveColorMath.mix(tone, Color.BLACK, 0.28f)
                canvas.drawRect(bounds, paint(Color.WHITE).apply {
                    shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
                        withAlpha(tone, veil), withAlpha(deep, (veil + 0.08f).coerceAtMost(1f)),
                        Shader.TileMode.CLAMP)
                })
                // 3D Ultra-Liquid Glass top specular dome & double crystal edge rim
                canvas.drawRect(RectF(0f, 0f, width.toFloat(), height * 0.44f), paint(Color.WHITE).apply {
                    shader = LinearGradient(0f, 0f, 0f, height * 0.44f,
                        0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                })
                val rim = RectF(1.5f, 1.5f, width - 1.5f, height - 1.5f)
                canvas.drawRoundRect(rim, radius, radius, paint(Color.WHITE).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.4f
                    shader = LinearGradient(0f, 0f, 0f, height.toFloat(),
                        intArrayOf(0x88FFFFFF.toInt(), 0x22FFFFFF, 0x48FFFFFF),
                        null, Shader.TileMode.CLAMP)
                })
                if (tiny !== art) tiny.recycle()
                if (mid !== art) mid.recycle()
            }
        }
    }

    /** Square cover for the strip: rounded on the left, a clean hard cut on the right edge. */
    fun stripArtworkFaded(art: Bitmap?, tone: Int): Bitmap {
        if (art == null || art.isRecycled) return stripArtwork(null, tone)
        return cached("stripArtCut:${key(art)}:$tone") {
            val size = 384
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())
                val radius = size * 0.14f
                canvas.clipPath(Path().apply {
                    addRoundRect(bounds, floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius),
                        Path.Direction.CW)
                })
                canvas.drawBitmap(art, centerCrop(art, 1f), bounds, paint(Color.WHITE))
            }
        }
    }

    private fun veilStrength(blurred: Bitmap, tone: Int): Float {
        val white = Color.WHITE
        var alpha = 0.55f
        while (alpha < 1f) {
            var ok = true
            for (y in 0 until blurred.height) for (x in 0 until blurred.width) {
                val under = WaveColorMath.mix(blurred.getPixel(x, y), tone, alpha)
                if (WaveColorMath.contrastRatio(white, under) < 4.5) { ok = false; break }
            }
            if (ok) return alpha
            alpha += 0.05f
        }
        return 1f
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or (color and 0x00FFFFFF)

    fun rounded(art: Bitmap): Bitmap = masked(art, circular = false)
    fun circle(art: Bitmap): Bitmap = masked(art, circular = true)

    private fun centerCrop(art: Bitmap, aspect: Float): Rect {
        val width = minOf(art.width, (art.height * aspect).toInt().coerceAtLeast(1))
        val height = minOf(art.height, (art.width / aspect).toInt().coerceAtLeast(1))
        val left = (art.width - width) / 2
        val top = (art.height - height) / 2
        return Rect(left, top, left + width, top + height)
    }

    private fun masked(art: Bitmap, circular: Boolean): Bitmap = cached("mask:${key(art)}:$circular") {
        val size = minOf(art.width, art.height)
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { output ->
            val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())
            val clip = Path().apply {
                if (circular) addOval(bounds, Path.Direction.CW)
                else addRoundRect(bounds, size * 0.08f, size * 0.08f, Path.Direction.CW)
            }
            val canvas = Canvas(output)
            canvas.clipPath(clip)
            canvas.drawBitmap(art, centerCrop(art, 1f), bounds, paint(Color.WHITE))
        }
    }

    fun circular(art: Bitmap?, accent: Int, progress: Float): Bitmap {
        // Native Spitify 3D Ultra-Liquid Glass crystal sphere with smooth luminous progress arc.
        val bucket = (progress.coerceIn(0f, 1f) * 120).toInt()
        return cached("circular3d:${key(art)}:$accent:$bucket") {
            val size = 384
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { output ->
                val canvas = Canvas(output)
                val center = size / 2f

                // Outer translucent crystal body with 3D radial lighting
                canvas.drawCircle(center, center, 190f, paint(0xFF101526.toInt()).apply {
                    shader = android.graphics.RadialGradient(
                        center * 0.68f, center * 0.50f, 250f,
                        intArrayOf(0xFF334366.toInt(), 0xFF161C30.toInt(), 0xFF0A0D18.toInt()),
                        floatArrayOf(0f, 0.52f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                })

                // Outer 3D specular double rim
                canvas.drawCircle(center, center, 189f, paint(Color.WHITE).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3.2f
                    shader = LinearGradient(40f, 16f, 344f, 368f,
                        intArrayOf(0xC8FFFFFF.toInt(), 0x387CE8FF, 0x7AFFFFFF),
                        null, Shader.TileMode.CLAMP)
                })

                // Crisp circular artwork inside crystal sphere
                val artRadius = 158f
                val clip = Path().apply { addCircle(center, center, artRadius, Path.Direction.CW) }
                canvas.save()
                canvas.clipPath(clip)
                val artRect = RectF(center - artRadius, center - artRadius, center + artRadius, center + artRadius)
                if (art != null && !art.isRecycled) {
                    canvas.drawBitmap(art, centerCrop(art, 1f), artRect, paint(Color.WHITE))
                } else {
                    canvas.drawRect(artRect, paint(Color.WHITE).apply {
                        shader = LinearGradient(artRect.left, artRect.top, artRect.right, artRect.bottom,
                            intArrayOf(0xFF254570.toInt(), 0xFF3B1D8E.toInt(), 0xFF101324.toInt()),
                            null, Shader.TileMode.CLAMP)
                    })
                    // Engraved 5-bar Spitify emblem when idle
                    val emb = paint(0xD8FFFFFF.toInt()).apply { strokeWidth = 10f; strokeCap = Paint.Cap.ROUND }
                    val hs = floatArrayOf(22f, 48f, 76f, 48f, 22f)
                    val xs = floatArrayOf(-56f, -28f, 0f, 28f, 56f)
                    for (i in hs.indices) {
                        canvas.drawLine(center + xs[i], center - hs[i] * 0.5f, center + xs[i], center + hs[i] * 0.5f, emb)
                    }
                }

                // Bottom contrast gradient for title/artist readability
                canvas.drawRect(artRect, paint(Color.WHITE).apply {
                    shader = LinearGradient(0f, center + 10f, 0f, artRect.bottom,
                        intArrayOf(0x00000000, 0xD8080A14.toInt()), null, Shader.TileMode.CLAMP)
                })

                // Top 3D curved glass dome specular crescent
                val gloss = Path().apply {
                    moveTo(center - 122f, center - 74f)
                    quadTo(center, center - 164f, center + 122f, center - 74f)
                    quadTo(center, center - 118f, center - 122f, center - 74f)
                    close()
                }
                canvas.drawPath(gloss, paint(Color.WHITE).apply {
                    shader = LinearGradient(0f, center - 152f, 0f, center - 68f,
                        0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                })
                canvas.restore()

                // Inner fine specular ring around artwork
                canvas.drawCircle(center, center, artRadius, paint(0x52FFFFFF).apply {
                    style = Paint.Style.STROKE; strokeWidth = 2f
                })

                // Smooth translucent Liquid Glass progress track & glowing played arc
                val ringR = 174f
                val ringBounds = RectF(center - ringR, center - ringR, center + ringR, center + ringR)
                canvas.drawCircle(center, center, ringR, paint(0x2EFFFFFF).apply {
                    style = Paint.Style.STROKE; strokeWidth = 6f
                })
                val sweep = (bucket / 120f) * 360f
                if (sweep > 0.5f) {
                    canvas.drawArc(ringBounds, -90f, sweep, false, paint(Color.WHITE).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 6.5f
                        strokeCap = Paint.Cap.ROUND
                        shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(),
                            intArrayOf(0xFF00E5FF.toInt(), WaveColorMath.mix(accent, 0xFF9F7AEA.toInt(), 0.55f), 0xFFFF2E93.toInt()),
                            null, Shader.TileMode.CLAMP)
                    })
                }
            }
        }
    }

    fun playButton(): Bitmap = cached("play3d") {
        Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888).also {
            val c = Canvas(it)
            c.drawCircle(36f, 36f, 35f, paint(Color.WHITE).apply {
                shader = android.graphics.RadialGradient(
                    24f, 20f, 52f,
                    intArrayOf(0xFF7CE8FF.toInt(), 0xFF5F46E8.toInt(), 0xFF251A6B.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            })
            c.drawCircle(36f, 36f, 34f, paint(0xB8FFFFFF.toInt()).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.4f
            })
        }
    }

    fun progress(fraction: Float): Bitmap {
        val bucket = (fraction.coerceIn(0f, 1f) * 280).toInt()
        return cached("progress:$bucket") {
            Bitmap.createBitmap(288, 16, Bitmap.Config.ARGB_8888).also {
                val canvas = Canvas(it)
                canvas.drawLine(5f, 8f, 283f, 8f, paint(0x70FFFFFF).apply { strokeWidth = 4f; strokeCap = Paint.Cap.ROUND })
                val x = 5f + 278f * bucket / 280f
                canvas.drawLine(5f, 8f, x, 8f, paint(0xFFF6F4FF.toInt()).apply { strokeWidth = 4f; strokeCap = Paint.Cap.ROUND })
                canvas.drawCircle(x, 8f, 5.5f, paint(0xFFF6F4FF.toInt()))
            }
        }
    }
}

