package com.gabribu.spitify.ui.stats

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.isLiquidGlassBackdropSupported
import com.gabribu.spitify.ui.theme.liquidGlass
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.highlight.Highlight
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single GPU-tiled film-grain Paint backed by a BitmapShader so drawing grain
 * over the entire 1440x3120 screen costs 1 draw call at 120fps instead of hundreds.
 */
@Composable
internal fun rememberFilmGrainPaint(): AndroidPaint = remember {
    val size = 128
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(size * size)
    val rng = Random(2026L)
    for (i in pixels.indices) {
        val alpha = 10 + rng.nextInt(16)
        val lum = 195 + rng.nextInt(60)
        pixels[i] = AndroidColor.argb(alpha, lum, lum, lum)
    }
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    AndroidPaint().apply {
        shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        isFilterBitmap = false
    }
}

/**
 * Real translucent Liquid Glass surface modifier for Wrapped cards, pills, and HUD controls.
 * Uses true API 31+ LayerBackdrop refraction when available (bypassing LiquidGlassPreset.Card's
 * no-op), plus a crisp specular gradient rim fallback for API 24-30.
 */
@Composable
internal fun Modifier.wrappedLiquidGlass(
    shape: Shape,
    backdrop: Backdrop? = null,
    tintAlpha: Float = 0.56f,
    borderAlpha: Float = 0.42f,
    interactive: Boolean = false,
): Modifier {
    val enabled = LocalLiquidGlass.current
    val base = this
        .clip(shape)
        .let { mod ->
            if (enabled && backdrop != null && isLiquidGlassBackdropSupported()) {
                mod.liquidGlass(
                    backdrop = backdrop,
                    shape = shape,
                    interactive = interactive,
                    highlight = Highlight.Default,
                    forceDark = true,
                )
            } else {
                mod
            }
        }
        .background(
            Brush.linearGradient(
                listOf(
                    Color(0xFF1A1E2E).copy(alpha = tintAlpha + 0.14f),
                    Color(0xFF0E1018).copy(alpha = tintAlpha),
                    Color(0xFF151926).copy(alpha = tintAlpha + 0.08f),
                ),
            ),
            shape,
        )
        .border(
            width = 1.2.dp,
            brush = Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = borderAlpha),
                    WrappedCyan.copy(alpha = borderAlpha * 0.65f),
                    WrappedPink.copy(alpha = borderAlpha * 0.55f),
                    Color.White.copy(alpha = borderAlpha * 0.3f),
                ),
            ),
            shape = shape,
        )
    return base
}

/**
 * Full-screen ultra-soft multi-layer neon thermal halos (zero concentric rings or hard circles)
 * whose palette, orbital drift paths, and scale morph dynamically per slide and pulse with the beat.
 * Pre-allocates all Android Paint/Shader/Matrix objects for allocation-free 120fps rendering.
 */
@Composable
internal fun WrappedThermalGrainBackdrop(
    phaseProvider: () -> Float,
    beatProvider: () -> Float,
    topColors: List<Color>,
    bottomColors: List<Color>,
    intensifyWaves: Boolean = true,
    slideSeed: Int = 0,
    modifier: Modifier = Modifier,
) {
    val grainPaint = rememberFilmGrainPaint()
    val blobCount = 6
    val palette = remember(topColors, bottomColors) {
        val merged = (topColors + bottomColors).ifEmpty { listOf(WrappedCyan, WrappedViolet, WrappedPink) }
        Array(blobCount) { i -> merged[i % merged.size] }
    }
    val blobShaders = remember(palette) {
        Array(blobCount) { i ->
            val c = palette[i]
            RadialGradient(
                0f,
                0f,
                1f,
                intArrayOf(
                    c.copy(alpha = 0.56f).toArgb(),
                    c.copy(alpha = 0.28f).toArgb(),
                    c.copy(alpha = 0.08f).toArgb(),
                    AndroidColor.TRANSPARENT,
                ),
                floatArrayOf(0f, 0.36f, 0.72f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
    }
    // Distinct normalized orbital base coordinates per slide so every slide feels visually fresh
    val baseOffsetsX = remember(slideSeed) {
        floatArrayOf(
            0.16f + ((slideSeed * 19) % 37) / 100f,
            0.78f - ((slideSeed * 13) % 35) / 100f,
            0.28f + ((slideSeed * 23) % 41) / 100f,
            0.84f - ((slideSeed * 17) % 39) / 100f,
            0.50f + (((slideSeed * 29) % 40) - 20) / 100f,
            0.20f + ((slideSeed * 31) % 52) / 100f,
        )
    }
    val baseOffsetsY = remember(slideSeed) {
        floatArrayOf(
            0.14f + ((slideSeed * 11) % 28) / 100f,
            0.22f + ((slideSeed * 17) % 30) / 100f,
            0.52f + (((slideSeed * 19) % 30) - 15) / 100f,
            0.78f - ((slideSeed * 13) % 26) / 100f,
            0.86f - ((slideSeed * 23) % 24) / 100f,
            0.40f + (((slideSeed * 29) % 36) - 18) / 100f,
        )
    }
    val blobPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val shaderMatrix = remember { Matrix() }
    val wavePath = remember { Path() }
    val topWaveBrush = remember(topColors) {
        val c0 = topColors.getOrElse(0) { WrappedCyan }
        val c1 = topColors.getOrElse(1) { WrappedPink }
        val c2 = topColors.getOrElse(2) { c0 }
        Brush.horizontalGradient(
            listOf(c0.copy(alpha = 0.42f), c1.copy(alpha = 0.36f), c2.copy(alpha = 0.42f)),
        )
    }
    val bottomWaveBrush = remember(bottomColors) {
        val c0 = bottomColors.getOrElse(0) { WrappedPink }
        val c1 = bottomColors.getOrElse(1) { WrappedYellow }
        val c2 = bottomColors.getOrElse(2) { c0 }
        Brush.horizontalGradient(
            listOf(c0.copy(alpha = 0.44f), c1.copy(alpha = 0.34f), c2.copy(alpha = 0.44f)),
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val phase = phaseProvider()
        val beat = beatProvider()
        val baseDim = max(w, h)
        val energy = (if (intensifyWaves) 1f else 0.62f) * (0.90f + 0.24f * beat)
        val native = drawContext.canvas.nativeCanvas

        drawRect(Color(0xFF07080D))

        for (i in 0 until blobCount) {
            val speed = 0.65f + (i % 3) * 0.28f
            val dir = if (i % 2 == 0) 1f else -1f
            val angle = phase * speed * dir + i * 1.18f + slideSeed * 0.7f
            val orbitX = w * (0.12f + (i % 3) * 0.04f)
            val orbitY = h * (0.09f + ((i + 1) % 3) * 0.035f)
            val cx = w * baseOffsetsX[i] + cos(angle.toDouble()).toFloat() * orbitX
            val cy = h * baseOffsetsY[i] + sin((angle * 0.85f).toDouble()).toFloat() * orbitY
            val rx = max(baseDim * (0.44f + (i % 3) * 0.14f) * energy, 1f)
            val ry = max(baseDim * (0.38f + ((i + 1) % 3) * 0.13f) * energy, 1f)

            shaderMatrix.reset()
            shaderMatrix.postScale(rx, ry)
            shaderMatrix.postTranslate(cx, cy)
            blobShaders[i].setLocalMatrix(shaderMatrix)
            blobPaint.shader = blobShaders[i]
            blobPaint.alpha = (if (intensifyWaves) 232 else 160).coerceIn(0, 255)
            native.drawRect(0f, 0f, w, h, blobPaint)
        }

        // Soft top & bottom neon thermal wave ribbons vibrating fluidly to the beat
        val waveAlpha = if (intensifyWaves) (0.55f + 0.35f * beat) else (0.32f + 0.20f * beat)
        val steps = 20
        val dx = w / steps
        for (layer in 0 until 2) {
            val amp = h * (0.022f + layer * 0.012f) * (0.65f + beat * 0.75f)
            val freq = 2.0f + layer * 0.85f
            val spd = (if (layer == 0) 1.35f else -1.05f) * phase + slideSeed * 0.9f
            val baseTop = h * (0.095f + layer * 0.045f + beat * 0.018f)
            wavePath.rewind()
            wavePath.moveTo(0f, 0f)
            wavePath.lineTo(0f, baseTop)
            for (s in 0..steps) {
                val x = s * dx
                val norm = s.toFloat() / steps
                val y = baseTop + sin((norm * PI * freq + spd)).toFloat() * amp +
                    cos((norm * PI * (freq * 0.65f) - spd * 0.8f)).toFloat() * (amp * 0.45f)
                wavePath.lineTo(x, y)
            }
            wavePath.lineTo(w, 0f)
            wavePath.close()
            drawPath(wavePath, brush = topWaveBrush, alpha = waveAlpha * (if (layer == 0) 0.58f else 0.32f))

            val baseBottom = h * (0.905f - layer * 0.045f - beat * 0.018f)
            wavePath.rewind()
            wavePath.moveTo(0f, h)
            wavePath.lineTo(0f, baseBottom)
            for (s in 0..steps) {
                val x = s * dx
                val norm = s.toFloat() / steps
                val y = baseBottom - sin((norm * PI * freq - spd * 1.1f)).toFloat() * amp -
                    cos((norm * PI * (freq * 0.7f) + spd * 0.7f)).toFloat() * (amp * 0.45f)
                wavePath.lineTo(x, y)
            }
            wavePath.lineTo(w, h)
            wavePath.close()
            drawPath(wavePath, brush = bottomWaveBrush, alpha = waveAlpha * (if (layer == 0) 0.58f else 0.32f))
        }

        // Single GPU draw call for analog film grain
        native.drawPaint(grainPaint)
    }
}

/** Precomputed 3D depth-sorted ambient dust / sparkle particles (zero allocations per frame). */
@Composable
internal fun FloatingParticles3DCanvas(
    phaseProvider: () -> Float,
    tint: Color = WrappedCyan,
    count: Int = 28,
    modifier: Modifier = Modifier,
) {
    val seedData = remember(count) {
        val rng = Random(7726L)
        FloatArray(count * 5) { idx ->
            when (idx % 5) {
                0 -> rng.nextFloat() // base x (0..1)
                1 -> rng.nextFloat() // base y (0..1)
                2 -> 0.4f + rng.nextFloat() * 0.9f // depth speed
                3 -> 1.4f + rng.nextFloat() * 2.8f // radius dp
                else -> rng.nextFloat() * (2f * PI.toFloat()) // phase offset
            }
        }
    }
    val palette = remember(tint) { arrayOf(Color.White, tint, WrappedLime, WrappedPink) }
    Canvas(modifier = modifier.fillMaxSize()) {
        val phase = phaseProvider()
        val w = size.width
        val h = size.height
        for (i in 0 until count) {
            val base = i * 5
            val bx = seedData[base]
            val by = seedData[base + 1]
            val spd = seedData[base + 2]
            val rDp = seedData[base + 3]
            val off = seedData[base + 4]
            val px = ((bx + sin(phase * spd + off) * 0.035f) * w)
            val py = (((by - (phase / (2f * PI.toFloat())) * spd * 0.16f) % 1f + 1f) % 1f) * h
            val twinkle = (0.35f + 0.65f * ((sin(phase * 2.4f + off) + 1f) * 0.5f))
            drawCircle(
                color = palette[i % palette.size].copy(alpha = twinkle * 0.42f),
                radius = rDp.dp.toPx() * (0.7f + 0.4f * twinkle),
                center = Offset(px, py),
            )
        }
    }
}

/**
 * Official 5-bar symmetric Spitify soundwave emblem matching ic_launcher_foreground.xml
 * rendered in solid or vibrant neon thermal gradient.
 */
@Composable
internal fun SpitifyEmblem(
    size: Dp,
    thermalGradient: Boolean = false,
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
) {
    val heights = remember { floatArrayOf(0.24f, 0.54f, 0.84f, 0.54f, 0.24f) }
    val xs = remember { floatArrayOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f) }
    val thermalColors = remember { listOf(WrappedCyan, WrappedViolet, WrappedRose, WrappedYellow, WrappedPink) }
    val solidColors = remember(tint) { listOf(tint, tint) }
    val brushCache = remember(thermalGradient, tint) {
        object {
            var lastW = -1f
            var lastH = -1f
            var brush: Brush = Brush.linearGradient(if (thermalGradient) thermalColors else solidColors)
        }
    }
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = w * 0.088f
        if (brushCache.lastW != w || brushCache.lastH != h) {
            brushCache.lastW = w
            brushCache.lastH = h
            brushCache.brush = Brush.linearGradient(
                if (thermalGradient) thermalColors else solidColors,
                start = Offset.Zero,
                end = Offset(w, h),
            )
        }
        val brush = brushCache.brush
        for (i in heights.indices) {
            val x = w * xs[i]
            val halfH = (h * heights[i]) * 0.5f
            val cy = h * 0.5f
            drawLine(
                brush = brush,
                start = Offset(x, cy - halfH),
                end = Offset(x, cy + halfH),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Animated 3-bar live equalizer indicator beside track title in top Spitify pill. */
@Composable
internal fun SpitifyLiveEqBars(
    playing: Boolean,
    phaseProvider: () -> Float,
    color: Color = Color.White,
) {
    Canvas(modifier = Modifier.width(12.dp).height(13.dp)) {
        val phase = phaseProvider()
        val barW = 2.4.dp.toPx()
        val gap = (size.width - barW * 3f) / 2f
        for (i in 0 until 3) {
            val factor = if (playing) {
                0.30f + 0.70f * ((sin(phase * 3.8 + i * 1.45) + 1.0) * 0.5).toFloat()
            } else {
                0.28f
            }
            val h = size.height * factor
            val x = i * (barW + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
            )
        }
    }
}

private class GlobePointCloud(
    val cosLat: FloatArray,
    val sinLat: FloatArray,
    val lon: FloatArray,
    val colorIndex: IntArray,
    val strength: FloatArray,
    val isCity: BooleanArray,
    val size: Int,
)

/**
 * High-FPS 3D Rotating Thermal Earth Globe (HD 60FPS + Interactive Touch Inertia + City Lights).
 */
@Composable
internal fun ThermalGlobe3DCanvas(
    rotationProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    var touchPitch by remember { mutableFloatStateOf(0f) }
    var touchYaw by remember { mutableFloatStateOf(0f) }
    var velPitch by remember { mutableFloatStateOf(0f) }
    var velYaw by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    touchYaw += velYaw * dt
                    touchPitch = (touchPitch + velPitch * dt).coerceIn(-0.6f, 0.6f)
                    velYaw *= 0.92f
                    velPitch *= 0.92f
                }
                lastNs = ns
            }
        }
    }

    val cloud = remember {
        val cols = 54
        val rows = 28
        val tmpCos = ArrayList<Float>(cols * rows)
        val tmpSin = ArrayList<Float>(cols * rows)
        val tmpLon = ArrayList<Float>(cols * rows)
        val tmpCol = ArrayList<Int>(cols * rows)
        val tmpStr = ArrayList<Float>(cols * rows)
        val tmpCity = ArrayList<Boolean>(cols * rows)

        for (latIdx in 0 until rows) {
            val lat = ((latIdx + 0.5f) / rows - 0.5f) * PI.toFloat() * 0.92f
            val cLat = cos(lat)
            val sLat = sin(lat)
            for (lonIdx in 0 until cols) {
                val lonW = (lonIdx.toFloat() / cols) * (2f * PI.toFloat())
                val landField =
                    sin(lonW * 2.0 + 0.45) * cos(lat * 2.05 - 0.25) +
                        0.58 * sin(lonW * 3.0 - 1.15) * sin(lat * 3.3 + 0.4) +
                        0.34 * cos(lonW * 5.0 + lat * 4.1)
                if (landField <= 0.10) continue
                tmpCos.add(cLat)
                tmpSin.add(sLat)
                tmpLon.add(lonW)
                tmpCol.add(
                    when {
                        landField > 0.92 -> 0 // orange-hot core
                        landField > 0.62 -> 1 // warm yellow
                        landField > 0.36 -> 2 // lime
                        landField > 0.20 -> 3 // cyan
                        else -> 4 // violet rim
                    },
                )
                tmpStr.add(((landField - 0.10) / 1.35).toFloat().coerceIn(0.2f, 1f))
                val isCityHub = (landField > 0.75) && ((lonIdx + latIdx * 3) % 7 == 0)
                tmpCity.add(isCityHub)
            }
        }
        GlobePointCloud(
            cosLat = tmpCos.toFloatArray(),
            sinLat = tmpSin.toFloatArray(),
            lon = tmpLon.toFloatArray(),
            colorIndex = tmpCol.toIntArray(),
            strength = tmpStr.toFloatArray(),
            isCity = tmpCity.toBooleanArray(),
            size = tmpCos.size,
        )
    }
    val clipSphere = remember { Path() }
    val arcPath = remember { Path() }
    val palette = remember { arrayOf(WrappedOrange, WrappedYellow, WrappedLime, WrappedCyan, WrappedViolet) }
    val cityColor = remember { Color(0xFFFFD166) }
    val haloColors = remember { listOf(WrappedCyan.copy(alpha = 0.36f), WrappedViolet.copy(alpha = 0.18f), Color.Transparent) }
    val oceanColors = remember { listOf(Color(0xFF1E3A8A), Color(0xFF0F172A), Color(0xFF030712)) }
    val rimColors = remember { listOf(Color.White.copy(alpha = 0.26f), Color.Transparent, Color.Black.copy(alpha = 0.58f)) }
    val borderColors = remember { listOf(WrappedCyan.copy(alpha = 0.85f), WrappedPink.copy(alpha = 0.55f), WrappedLime.copy(alpha = 0.65f)) }
    val brushCache = remember {
        object {
            var lastW = -1f
            var lastH = -1f
            lateinit var halo: Brush
            lateinit var ocean: Brush
            lateinit var rim: Brush
            lateinit var border: Brush
        }
    }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    touchYaw += dragAmount.x * 0.006f
                    velYaw = dragAmount.x * 0.6f
                    touchPitch = (touchPitch - dragAmount.y * 0.006f).coerceIn(-0.6f, 0.6f)
                    velPitch = -dragAmount.y * 0.6f
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val r = min(w, h) * 0.45f
        val cx = w * 0.5f
        val cy = h * 0.5f
        val rotationRad = rotationProvider() + touchYaw

        if (brushCache.lastW != w || brushCache.lastH != h) {
            brushCache.lastW = w
            brushCache.lastH = h
            brushCache.halo = Brush.radialGradient(haloColors, center = Offset(cx, cy), radius = max(r * 1.38f, 1f))
            brushCache.ocean = Brush.radialGradient(oceanColors, center = Offset(cx - r * 0.24f, cy - r * 0.24f), radius = max(r * 1.18f, 1f))
            brushCache.rim = Brush.radialGradient(rimColors, center = Offset(cx - r * 0.34f, cy - r * 0.34f), radius = max(r * 1.15f, 1f))
            brushCache.border = Brush.linearGradient(borderColors)
        }

        // Outer neon atmospheric halo
        drawCircle(
            brush = brushCache.halo,
            radius = r * 1.38f,
            center = Offset(cx, cy),
        )

        clipSphere.rewind()
        clipSphere.addOval(Rect(cx - r, cy - r, cx + r, cy + r))

        clipPath(clipSphere) {
            drawCircle(
                brush = brushCache.ocean,
                radius = r,
                center = Offset(cx, cy),
            )

            // Soft rotating longitude/latitude wireframe grid
            arcPath.rewind()
            for (latDeg in -3..3) {
                val py = cy + r * (latDeg * 0.22f + touchPitch * 0.3f)
                if (py in (cy - r)..(cy + r)) {
                    val halfW = sqrt(max(0f, r * r - (py - cy) * (py - cy)))
                    arcPath.moveTo(cx - halfW, py)
                    arcPath.lineTo(cx + halfW, py)
                }
            }
            drawPath(arcPath, color = WrappedCyan.copy(alpha = 0.12f), style = Stroke(width = 1.dp.toPx()))

            // Precomputed thermal continent dots + Night city lights
            for (i in 0 until cloud.size) {
                val cLat = cloud.cosLat[i]
                val sLat = cloud.sinLat[i]
                val lonRel = cloud.lon[i] + rotationRad
                val z = cLat * cos(lonRel)

                val sx = cx + r * cLat * sin(lonRel)
                val sy = cy - r * (sLat * cos(touchPitch) - cLat * sin(lonRel) * sin(touchPitch))

                // Night City Lights (on dark hemisphere)
                if (z in -0.45f..0.25f && cloud.isCity[i]) {
                    val nightAlpha = ((0.25f - z) * 1.2f).coerceIn(0.15f, 0.85f)
                    drawCircle(
                        color = cityColor.copy(alpha = nightAlpha),
                        radius = r * 0.022f,
                        center = Offset(sx, sy),
                    )
                    continue
                }

                if (z <= 0.02f) continue

                val str = cloud.strength[i]
                val baseR = r * (0.085f + str * 0.08f) * sqrt(z)
                val col = palette[cloud.colorIndex[i]]
                // Outer thermal diffusion pass
                drawCircle(
                    color = col.copy(alpha = (0.26f * z).coerceIn(0.06f, 0.32f)),
                    radius = baseR * 1.55f,
                    center = Offset(sx, sy),
                )
                // Inner bright thermal core pass
                drawCircle(
                    color = col.copy(alpha = (0.72f * z).coerceIn(0.18f, 0.84f)),
                    radius = baseR * 0.85f,
                    center = Offset(sx, sy),
                )
            }

            // Spherical glass rim lighting
            drawCircle(
                brush = brushCache.rim,
                radius = r,
                center = Offset(cx, cy),
            )
        }

        // Crisp neon atmospheric border ring
        drawCircle(
            brush = brushCache.border,
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

/** 3D Metallic Iridescent Heart with perspective Y-spin squeeze and layered extruded bevels. */
@Composable
internal fun ChromeHeart3DCanvas(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val heartPath = remember { Path() }
    val heartPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                -1f,
                -1f,
                1f,
                1f,
                intArrayOf(
                    WrappedCyan.toArgb(),
                    WrappedLime.toArgb(),
                    WrappedYellow.toArgb(),
                    WrappedPink.toArgb(),
                    WrappedViolet.toArgb(),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
        }
    }
    val heartMatrix = remember { Matrix() }
    Canvas(modifier = modifier) {
        val phaseRad = phaseProvider()
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.52f
        val spin = 0.78f + 0.22f * abs(cos(phaseRad * 0.85f))
        val s = min(w, h) * 0.38f

        val layers = 7
        for (layer in 0 until layers) {
            val depthOffset = (layers - 1 - layer) * (s * 0.044f)
            val sx = s * spin
            heartPath.rewind()
            heartPath.moveTo(cx, cy + s * 0.82f + depthOffset)
            heartPath.cubicTo(
                cx - sx * 1.28f, cy + s * 0.12f + depthOffset,
                cx - sx * 1.12f, cy - s * 0.88f + depthOffset,
                cx, cy - s * 0.26f + depthOffset,
            )
            heartPath.cubicTo(
                cx + sx * 1.12f, cy - s * 0.88f + depthOffset,
                cx + sx * 1.28f, cy + s * 0.12f + depthOffset,
                cx, cy + s * 0.82f + depthOffset,
            )
            heartPath.close()

            if (layer == layers - 1) {
                val shift = sin(phaseRad) * s * 0.8f
                heartMatrix.reset()
                heartMatrix.postScale(max(s, 1f), max(s, 1f))
                heartMatrix.postTranslate(cx + shift * 0.75f, cy)
                heartPaint.shader.setLocalMatrix(heartMatrix)
                drawContext.canvas.nativeCanvas.drawPath(heartPath.asAndroidPath(), heartPaint)
                drawPath(
                    heartPath,
                    color = Color.White.copy(alpha = 0.72f),
                    style = Stroke(width = 1.8.dp.toPx()),
                )
            } else {
                drawPath(
                    heartPath,
                    color = if (layer % 2 == 0) Color(0xFF1E293B) else Color(0xFF334155),
                )
            }
        }
    }
}

/** 3D Metallic Iridescent Cherries with curved chrome stems and sweeping specular glint. */
@Composable
internal fun MetallicCherries3DCanvas(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val stemPath = remember { Path() }
    val stemBrush = remember { Brush.linearGradient(listOf(WrappedCyan, Color.White, WrappedPink)) }
    val leafBrush = remember { Brush.linearGradient(listOf(WrappedYellow, WrappedCyan, WrappedPink)) }
    val leftShader = remember {
        RadialGradient(
            0f,
            0f,
            1f,
            intArrayOf(
                AndroidColor.WHITE,
                WrappedPink.toArgb(),
                WrappedOrange.toArgb(),
                WrappedLime.toArgb(),
                0xFF1A1025.toInt(),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
    }
    val rightShader = remember {
        RadialGradient(
            0f,
            0f,
            1f,
            intArrayOf(
                AndroidColor.WHITE,
                WrappedCyan.toArgb(),
                WrappedLime.toArgb(),
                WrappedPink.toArgb(),
                0xFF102025.toInt(),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
    }
    val cherryPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val shaderMatrix = remember { Matrix() }

    Canvas(modifier = modifier) {
        val phaseRad = phaseProvider()
        val w = size.width
        val h = size.height
        val r = min(w, h) * 0.22f
        val sway = sin(phaseRad * 1.2f) * r * 0.12f
        val lx = w * 0.34f + sway
        val ly = h * 0.67f
        val rx = w * 0.66f + sway * 0.7f
        val ry = h * 0.64f
        val stemTopX = w * 0.53f
        val stemTopY = h * 0.15f

        stemPath.rewind()
        stemPath.moveTo(lx, ly - r * 0.7f)
        stemPath.quadraticTo(w * 0.42f, h * 0.32f, stemTopX, stemTopY)
        stemPath.moveTo(rx, ry - r * 0.7f)
        stemPath.quadraticTo(w * 0.58f, h * 0.34f, stemTopX, stemTopY)
        drawPath(
            path = stemPath,
            brush = stemBrush,
            style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round),
        )
        // Small glossy metallic leaf at top of stem
        stemPath.rewind()
        stemPath.moveTo(stemTopX, stemTopY)
        stemPath.quadraticTo(stemTopX + r * 0.75f, stemTopY - r * 0.32f, stemTopX + r * 0.95f, stemTopY + r * 0.22f)
        stemPath.quadraticTo(stemTopX + r * 0.28f, stemTopY + r * 0.28f, stemTopX, stemTopY)
        drawPath(stemPath, brush = leafBrush)

        val sweepShift = sin(phaseRad) * r * 0.38f
        val gradR = max(r * 1.45f, 1f)
        val native = drawContext.canvas.nativeCanvas
        for (idx in 0..1) {
            val cx = if (idx == 0) lx else rx
            val cy = if (idx == 0) ly else ry
            val shader = if (idx == 0) leftShader else rightShader
            shaderMatrix.reset()
            shaderMatrix.postScale(gradR, gradR)
            shaderMatrix.postTranslate(cx - r * 0.28f + sweepShift, cy - r * 0.28f)
            shader.setLocalMatrix(shaderMatrix)
            cherryPaint.shader = shader
            native.drawCircle(cx, cy, r, cherryPaint)
            drawCircle(
                color = Color.White.copy(alpha = 0.78f),
                radius = r * 0.16f,
                center = Offset(cx - r * 0.35f, cy - r * 0.34f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = r * 0.08f,
                center = Offset(cx + r * 0.32f, cy + r * 0.32f),
            )
        }
    }
}

/** 3D Iridescent Die (inspired by Wrapped Status Musicale reference). */
@Composable
internal fun IridescentDice3DCanvas(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val dieBrush = remember { Brush.linearGradient(listOf(WrappedCyan, WrappedViolet, WrappedPink, WrappedOrange)) }
    val pipOffsetsX = remember { floatArrayOf(0f, -1f, 1f, -1f, 1f) }
    val pipOffsetsY = remember { floatArrayOf(0f, -1f, -1f, 1f, 1f) }
    Canvas(modifier = modifier) {
        val phase = phaseProvider()
        val s = min(size.width, size.height) * 0.62f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val tilt = sin(phase * 1.1f) * 14f - 18f
        rotate(degrees = tilt, pivot = Offset(cx, cy)) {
            val cr = CornerRadius(s * 0.22f, s * 0.22f)
            drawRoundRect(
                color = Color(0xFF182235),
                topLeft = Offset(cx - s * 0.44f, cy - s * 0.42f),
                size = Size(s, s),
                cornerRadius = cr,
            )
            drawRoundRect(
                brush = dieBrush,
                topLeft = Offset(cx - s * 0.52f, cy - s * 0.52f),
                size = Size(s, s),
                cornerRadius = cr,
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.65f),
                topLeft = Offset(cx - s * 0.52f, cy - s * 0.52f),
                size = Size(s, s),
                cornerRadius = cr,
                style = Stroke(width = 1.6.dp.toPx()),
            )
            val pipR = s * 0.085f
            val off = s * 0.24f
            val centerX = cx - s * 0.02f
            val centerY = cy - s * 0.02f
            for (i in pipOffsetsX.indices) {
                val px = centerX + pipOffsetsX[i] * off
                val py = centerY + pipOffsetsY[i] * off
                drawCircle(Color(0xFF0A0C12), radius = pipR, center = Offset(px, py))
                drawCircle(
                    Color.White.copy(alpha = 0.55f),
                    radius = pipR * 0.35f,
                    center = Offset(px - pipR * 0.28f, py - pipR * 0.28f),
                )
            }
        }
    }
}

/** 3D Metallic Chrome Padlock (inspired by Wrapped Status Musicale reference). */
@Composable
internal fun IridescentPadlock3DCanvas(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val shacklePath = remember { Path() }
    val shackleBrush = remember { Brush.linearGradient(listOf(WrappedCyan, Color.White, WrappedViolet)) }
    val bodyBrush = remember { Brush.linearGradient(listOf(Color(0xFF60A5FA), WrappedViolet, WrappedPink, WrappedCyan)) }
    Canvas(modifier = modifier) {
        val phase = phaseProvider()
        val s = min(size.width, size.height)
        val cx = size.width * 0.5f
        val bodyW = s * 0.56f
        val bodyH = s * 0.44f
        val bodyTop = s * 0.44f
        rotate(degrees = sin(phase * 0.9f) * 12f + 10f, pivot = Offset(cx, s * 0.55f)) {
            shacklePath.rewind()
            shacklePath.addArc(
                oval = Rect(cx - bodyW * 0.30f, s * 0.16f, cx + bodyW * 0.30f, s * 0.62f),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
            )
            drawPath(
                shacklePath,
                brush = shackleBrush,
                style = Stroke(width = s * 0.09f, cap = StrokeCap.Round),
            )
            val cr = CornerRadius(s * 0.12f, s * 0.12f)
            drawRoundRect(
                brush = bodyBrush,
                topLeft = Offset(cx - bodyW * 0.5f, bodyTop),
                size = Size(bodyW, bodyH),
                cornerRadius = cr,
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.6f),
                topLeft = Offset(cx - bodyW * 0.5f, bodyTop),
                size = Size(bodyW, bodyH),
                cornerRadius = cr,
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCircle(Color(0xFF0A0C12), radius = s * 0.065f, center = Offset(cx, bodyTop + bodyH * 0.42f))
            drawRoundRect(
                color = Color(0xFF0A0C12),
                topLeft = Offset(cx - s * 0.025f, bodyTop + bodyH * 0.44f),
                size = Size(s * 0.05f, bodyH * 0.30f),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }
    }
}

@Composable
internal fun FloatingIridescentCubeCanvas(
    phaseProvider: () -> Float,
    colorSeed: Int = 0,
    modifier: Modifier = Modifier,
) {
    val cubeBrush = remember(colorSeed) {
        Brush.linearGradient(
            if (colorSeed % 2 == 0) listOf(WrappedCyan, WrappedViolet, WrappedPink)
            else listOf(WrappedLime, WrappedCyan, WrappedYellow),
        )
    }
    Canvas(modifier = modifier) {
        val phaseRad = phaseProvider()
        val s = min(size.width, size.height) * 0.64f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val tilt = (sin(phaseRad + colorSeed) * 20f)
        rotate(degrees = 24f + tilt, pivot = Offset(cx, cy)) {
            drawRoundRect(
                brush = cubeBrush,
                topLeft = Offset(cx - s * 0.5f, cy - s * 0.5f),
                size = Size(s, s),
                cornerRadius = CornerRadius(s * 0.24f, s * 0.24f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.6f),
                topLeft = Offset(cx - s * 0.5f, cy - s * 0.5f),
                size = Size(s, s),
                cornerRadius = CornerRadius(s * 0.24f, s * 0.24f),
                style = Stroke(width = 1.4.dp.toPx()),
            )
        }
    }
}

/** Metallic foil burst confetti when ripping open the holographic artist card pack. */
@Composable
internal fun FoilTearBurstCanvas(
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val shards = remember {
        val rng = Random(20269L)
        FloatArray(36 * 4) { idx ->
            when (idx % 4) {
                0 -> rng.nextFloat() * 2f * PI.toFloat() // angle
                1 -> 0.4f + rng.nextFloat() * 0.85f // distance scale
                2 -> 4f + rng.nextFloat() * 8f // size dp
                else -> rng.nextFloat() * 360f // spin
            }
        }
    }
    val palette = remember { arrayOf(Color.White, WrappedCyan, WrappedPink, WrappedLime, WrappedYellow) }
    Canvas(modifier = modifier.fillMaxSize()) {
        val p = progressProvider().coerceIn(0f, 1f)
        if (p <= 0f || p >= 1f) return@Canvas
        val cx = size.width * 0.5f
        val cy = size.height * 0.46f
        val maxR = min(size.width, size.height) * 0.62f
        val alpha = (1f - p).coerceIn(0f, 1f)
        for (i in 0 until 36) {
            val base = i * 4
            val ang = shards[base]
            val dist = shards[base + 1] * maxR * p
            val sz = shards[base + 2].dp.toPx()
            val px = cx + cos(ang) * dist
            val py = cy + sin(ang) * dist + p * p * 110.dp.toPx()
            rotate(degrees = shards[base + 3] + p * 280f, pivot = Offset(px, py)) {
                drawRect(
                    color = palette[i % palette.size].copy(alpha = alpha),
                    topLeft = Offset(px - sz * 0.5f, py - sz * 0.28f),
                    size = Size(sz, sz * 0.56f),
                )
            }
        }
    }
}

/** Animated concert spotlight beams & floor bokeh pulsing with music beat (reused Paths & Shaders). */
@Composable
internal fun StageSpotlightCanvas(
    phaseProvider: () -> Float,
    beatProvider: () -> Float = { 0.5f },
    modifier: Modifier = Modifier,
) {
    val beam1 = remember { Path() }
    val beam2 = remember { Path() }
    val beam3 = remember { Path() }
    val beamPaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val flarePaint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val cache = remember {
        object {
            var lastW = -1f
            var lastH = -1f
            var flareR = 1f
            lateinit var b1Shader: LinearGradient
            lateinit var b2Shader: LinearGradient
            lateinit var b3Shader: LinearGradient
            lateinit var f1Shader: RadialGradient
            lateinit var f2Shader: RadialGradient
            lateinit var f3Shader: RadialGradient
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val phaseRad = phaseProvider()
        val pulse = (0.78f + 0.32f * beatProvider()).coerceIn(0.4f, 1.2f)
        val w = size.width
        val h = size.height
        val flareR = 46.dp.toPx()

        if (cache.lastW != w || cache.lastH != h) {
            cache.lastW = w
            cache.lastH = h
            cache.flareR = flareR
            cache.b1Shader = LinearGradient(
                0f, 0f, 0f, max(h, 1f),
                intArrayOf(WrappedCyan.copy(alpha = 0.32f).toArgb(), WrappedViolet.copy(alpha = 0.15f).toArgb(), AndroidColor.TRANSPARENT),
                null, Shader.TileMode.CLAMP,
            )
            cache.b2Shader = LinearGradient(
                0f, 0f, 0f, max(h, 1f),
                intArrayOf(WrappedPink.copy(alpha = 0.30f).toArgb(), WrappedYellow.copy(alpha = 0.14f).toArgb(), AndroidColor.TRANSPARENT),
                null, Shader.TileMode.CLAMP,
            )
            cache.b3Shader = LinearGradient(
                0f, 0f, 0f, max(h, 1f),
                intArrayOf(WrappedLime.copy(alpha = 0.18f).toArgb(), AndroidColor.TRANSPARENT),
                null, Shader.TileMode.CLAMP,
            )
            val fy = -8.dp.toPx()
            val f3y = -12.dp.toPx()
            cache.f1Shader = RadialGradient(w * 0.20f, fy, max(flareR, 1f), intArrayOf(WrappedCyan.copy(alpha = 0.48f).toArgb(), AndroidColor.TRANSPARENT), null, Shader.TileMode.CLAMP)
            cache.f2Shader = RadialGradient(w * 0.80f, fy, max(flareR, 1f), intArrayOf(WrappedPink.copy(alpha = 0.46f).toArgb(), AndroidColor.TRANSPARENT), null, Shader.TileMode.CLAMP)
            cache.f3Shader = RadialGradient(w * 0.50f, f3y, max(flareR * 0.85f, 1f), intArrayOf(WrappedLime.copy(alpha = 0.34f).toArgb(), AndroidColor.TRANSPARENT), null, Shader.TileMode.CLAMP)
        }

        val sway1 = sin(phaseRad * 1.1).toFloat() * w * 0.16f
        val sway2 = cos(phaseRad * 0.85).toFloat() * w * 0.18f
        val sway3 = sin(phaseRad * 0.65 + 1.1).toFloat() * w * 0.12f
        val alphaInt = (255f * (pulse / 1.1f)).toInt().coerceIn(80, 255)
        val native = drawContext.canvas.nativeCanvas

        beam1.rewind()
        beam1.moveTo(w * 0.20f, -24f)
        beam1.lineTo(w * 0.02f + sway1, h)
        beam1.lineTo(w * 0.52f + sway1, h)
        beam1.close()
        beamPaint.shader = cache.b1Shader
        beamPaint.alpha = alphaInt
        native.drawPath(beam1.asAndroidPath(), beamPaint)

        beam2.rewind()
        beam2.moveTo(w * 0.80f, -24f)
        beam2.lineTo(w * 0.46f + sway2, h)
        beam2.lineTo(w * 0.98f + sway2, h)
        beam2.close()
        beamPaint.shader = cache.b2Shader
        native.drawPath(beam2.asAndroidPath(), beamPaint)

        beam3.rewind()
        beam3.moveTo(w * 0.50f, -24f)
        beam3.lineTo(w * 0.28f + sway3, h)
        beam3.lineTo(w * 0.72f + sway3, h)
        beam3.close()
        beamPaint.shader = cache.b3Shader
        native.drawPath(beam3.asAndroidPath(), beamPaint)

        // Soft radial truss spotlight blooms along top edge
        flarePaint.alpha = alphaInt
        flarePaint.shader = cache.f1Shader
        native.drawCircle(w * 0.20f, -8.dp.toPx(), flareR, flarePaint)
        flarePaint.shader = cache.f2Shader
        native.drawCircle(w * 0.80f, -8.dp.toPx(), flareR, flarePaint)
        flarePaint.shader = cache.f3Shader
        native.drawCircle(w * 0.50f, -12.dp.toPx(), flareR * 0.85f, flarePaint)
    }
}

/** Precomputed 42-ray radiating warp-speed neon streaks for Slide 10 (zero per-frame allocations). */
@Composable
internal fun WarpSpeedBeamsCanvas(
    warpProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val rayCount = 42
    val angles = remember { FloatArray(rayCount) { i -> (i.toFloat() / rayCount) * (2f * PI.toFloat()) } }
    val cosA = remember { FloatArray(rayCount) { i -> cos(angles[i]) } }
    val sinA = remember { FloatArray(rayCount) { i -> sin(angles[i]) } }
    val paletteArgb = remember {
        intArrayOf(
            WrappedLime.toArgb(),
            WrappedCyan.toArgb(),
            WrappedViolet.toArgb(),
            WrappedPink.toArgb(),
            WrappedYellow.toArgb(),
        )
    }
    val rayPaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            strokeCap = AndroidPaint.Cap.ROUND
            style = AndroidPaint.Style.STROKE
        }
    }
    val corePaint = remember {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            strokeCap = AndroidPaint.Cap.ROUND
            style = AndroidPaint.Style.STROKE
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val warpProgress = warpProvider()
        val cx = size.width * 0.5f
        val cy = size.height * 0.48f
        val maxR = sqrt(cx * cx + cy * cy) * 1.12f
        val native = drawContext.canvas.nativeCanvas
        val densityPx = density
        for (i in 0 until rayCount) {
            val phase = (warpProgress + (i * 0.137f)) % 1f
            val startR = maxR * (0.06f + phase * 0.64f)
            val midR = min(maxR, startR + maxR * 0.16f)
            val endR = min(maxR, startR + maxR * 0.28f)
            val ca = cosA[i]
            val sa = sinA[i]
            val strokePx = (2.2f + phase * 4.8f) * densityPx
            rayPaint.color = paletteArgb[i % paletteArgb.size]
            rayPaint.strokeWidth = strokePx
            rayPaint.alpha = (224f * (1f - phase * 0.35f)).toInt().coerceIn(30, 255)
            native.drawLine(cx + ca * startR, cy + sa * startR, cx + ca * endR, cy + sa * endR, rayPaint)
            corePaint.strokeWidth = strokePx * 0.45f
            corePaint.alpha = (165f * (1f - phase * 0.4f)).toInt().coerceIn(20, 200)
            native.drawLine(cx + ca * midR, cy + sa * midR, cx + ca * endR, cy + sa * endR, corePaint)
        }
    }
}

/** Compact helper stroke for holographic foil / Liquid Glass border sheen. */
internal fun iridescentBorder(alpha: Float = 0.72f): BorderStroke = BorderStroke(
    1.4.dp,
    Brush.linearGradient(
        listOf(
            WrappedCyan.copy(alpha = alpha),
            WrappedPink.copy(alpha = alpha),
            WrappedYellow.copy(alpha = alpha),
            WrappedLime.copy(alpha = alpha),
        ),
    ),
)
