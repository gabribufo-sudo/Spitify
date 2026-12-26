package com.gabribu.spitify.ui.stats

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Shader
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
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
 * Matte obsidian backdrop with pulsing concentric neon thermal ellipses and single-pass film grain.
 * Completely omits any screen-border edge lines.
 */
@Composable
internal fun WrappedThermalGrainBackdrop(
    phaseProvider: () -> Float,
    beatProvider: () -> Float,
    topColors: List<Color>,
    bottomColors: List<Color>,
    intensifyWaves: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val grainPaint = rememberFilmGrainPaint()
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val phaseRad = phaseProvider()
        val beatPulse = beatProvider()
        drawRect(Color(0xFF090A0F))

        val amp = (if (intensifyWaves) 1f else 0.48f) * (0.94f + 0.12f * beatPulse)
        val driftX = sin(phaseRad.toDouble()).toFloat() * w * 0.045f

        // Top concentric thermal rings (sharp glowing wave crests + soft bloom)
        val topRings = if (intensifyWaves) 4 else 2
        for (ring in topRings downTo 0) {
            val radiusX = w * (0.52f + ring * 0.19f) * amp
            val radiusY = h * (0.125f + ring * 0.068f) * amp
            val c = topColors[ring % topColors.size]
            val cy = h * 0.03f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c.copy(alpha = 0.48f / (ring * 0.42f + 1f)),
                        c.copy(alpha = 0.16f / (ring * 0.42f + 1f)),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.5f + driftX, cy),
                    radius = max(radiusX, 1f),
                ),
                topLeft = Offset(w * 0.5f + driftX - radiusX, cy - radiusY),
                size = Size(radiusX * 2f, radiusY * 2f),
            )
            if (intensifyWaves) {
                drawOval(
                    color = c.copy(alpha = (0.19f - ring * 0.032f).coerceAtLeast(0.04f)),
                    topLeft = Offset(w * 0.5f + driftX - radiusX * 0.88f, cy - radiusY * 0.88f),
                    size = Size(radiusX * 1.76f, radiusY * 1.76f),
                    style = Stroke(width = (14f - ring * 1.8f).dp.toPx().coerceAtLeast(3f)),
                )
            }
        }

        // Bottom concentric thermal rings
        val botRings = if (intensifyWaves) 4 else 2
        for (ring in botRings downTo 0) {
            val radiusX = w * (0.54f + ring * 0.19f) * amp
            val radiusY = h * (0.13f + ring * 0.066f) * amp
            val c = bottomColors[ring % bottomColors.size]
            val cy = h * 0.97f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c.copy(alpha = 0.46f / (ring * 0.42f + 1f)),
                        c.copy(alpha = 0.14f / (ring * 0.42f + 1f)),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.5f - driftX, cy),
                    radius = max(radiusX, 1f),
                ),
                topLeft = Offset(w * 0.5f - driftX - radiusX, cy - radiusY),
                size = Size(radiusX * 2f, radiusY * 2f),
            )
            if (intensifyWaves) {
                drawOval(
                    color = c.copy(alpha = (0.18f - ring * 0.03f).coerceAtLeast(0.04f)),
                    topLeft = Offset(w * 0.5f - driftX - radiusX * 0.88f, cy - radiusY * 0.88f),
                    size = Size(radiusX * 1.76f, radiusY * 1.76f),
                    style = Stroke(width = (13f - ring * 1.7f).dp.toPx().coerceAtLeast(3f)),
                )
            }
        }

        // Single GPU draw call for analog film grain
        drawContext.canvas.nativeCanvas.drawPaint(grainPaint)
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
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = w * 0.088f
        val brush = if (thermalGradient) {
            Brush.linearGradient(
                listOf(WrappedCyan, WrappedGreen, WrappedLime, WrappedYellow, WrappedPink),
                start = Offset.Zero,
                end = Offset(w, h),
            )
        } else {
            Brush.linearGradient(listOf(tint, tint))
        }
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
    val size: Int,
)

/**
 * High-FPS 3D Rotating Thermal Earth Globe.
 * Precomputes the landmass lattice ONCE inside remember {} and draws zero-allocation flat circles
 * plus meridian wireframe arcs via a single reused Path for buttery 120fps rotation.
 */
@Composable
internal fun ThermalGlobe3DCanvas(
    rotationProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val cloud = remember {
        val cols = 38
        val rows = 20
        val tmpCos = ArrayList<Float>(cols * rows)
        val tmpSin = ArrayList<Float>(cols * rows)
        val tmpLon = ArrayList<Float>(cols * rows)
        val tmpCol = ArrayList<Int>(cols * rows)
        val tmpStr = ArrayList<Float>(cols * rows)

        for (latIdx in 0 until rows) {
            val lat = ((latIdx + 0.5f) / rows - 0.5f) * PI.toFloat() * 0.90f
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
            }
        }
        GlobePointCloud(
            cosLat = tmpCos.toFloatArray(),
            sinLat = tmpSin.toFloatArray(),
            lon = tmpLon.toFloatArray(),
            colorIndex = tmpCol.toIntArray(),
            strength = tmpStr.toFloatArray(),
            size = tmpCos.size,
        )
    }
    val clipSphere = remember { Path() }
    val arcPath = remember { Path() }
    val palette = remember { arrayOf(WrappedOrange, WrappedYellow, WrappedLime, WrappedCyan, WrappedViolet) }

    Canvas(modifier = modifier) {
        val r = min(size.width, size.height) * 0.45f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val rotationRad = rotationProvider()

        // Outer neon atmospheric halo
        drawCircle(
            brush = Brush.radialGradient(
                listOf(WrappedCyan.copy(alpha = 0.32f), WrappedViolet.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.36f,
            ),
            radius = r * 1.36f,
            center = Offset(cx, cy),
        )

        clipSphere.rewind()
        clipSphere.addOval(Rect(cx - r, cy - r, cx + r, cy + r))

        clipPath(clipSphere) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF1A2F68), Color(0xFF0B1430), Color(0xFF040711)),
                    center = Offset(cx - r * 0.24f, cy - r * 0.24f),
                    radius = r * 1.18f,
                ),
                radius = r,
                center = Offset(cx, cy),
            )

            // Soft rotating longitude/latitude wireframe grid (reused path)
            arcPath.rewind()
            for (latDeg in -2..2) {
                val py = cy + r * (latDeg * 0.28f)
                val halfW = sqrt(max(0f, r * r - (py - cy) * (py - cy)))
                arcPath.moveTo(cx - halfW, py)
                arcPath.lineTo(cx + halfW, py)
            }
            drawPath(arcPath, color = WrappedCyan.copy(alpha = 0.10f), style = Stroke(width = 1.dp.toPx()))

            // Precomputed thermal continent dots (soft double-pass bloom, zero Brush allocations per dot!)
            for (i in 0 until cloud.size) {
                val cLat = cloud.cosLat[i]
                val sLat = cloud.sinLat[i]
                val lonRel = cloud.lon[i] + rotationRad
                val z = cLat * cos(lonRel)
                if (z <= 0.02f) continue

                val sx = cx + r * cLat * sin(lonRel)
                val sy = cy - r * sLat
                val str = cloud.strength[i]
                val baseR = r * (0.09f + str * 0.085f) * sqrt(z)
                val col = palette[cloud.colorIndex[i]]
                // Outer thermal diffusion pass
                drawCircle(
                    color = col.copy(alpha = (0.24f * z).coerceIn(0.06f, 0.28f)),
                    radius = baseR * 1.55f,
                    center = Offset(sx, sy),
                )
                // Inner bright thermal core pass
                drawCircle(
                    color = col.copy(alpha = (0.68f * z).coerceIn(0.16f, 0.78f)),
                    radius = baseR * 0.85f,
                    center = Offset(sx, sy),
                )
            }

            // Spherical glass rim lighting + night shadow crescent
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.52f),
                    ),
                    center = Offset(cx - r * 0.34f, cy - r * 0.34f),
                    radius = r * 1.15f,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
        }

        // Crisp neon atmospheric border ring
        drawCircle(
            brush = Brush.linearGradient(listOf(WrappedCyan.copy(alpha = 0.72f), WrappedPink.copy(alpha = 0.42f), WrappedLime.copy(alpha = 0.55f))),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 1.8.dp.toPx()),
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
                drawPath(
                    heartPath,
                    brush = Brush.linearGradient(
                        listOf(WrappedCyan, WrappedLime, WrappedYellow, WrappedPink, WrappedViolet),
                        start = Offset(cx - s + shift, cy - s),
                        end = Offset(cx + s + shift * 0.5f, cy + s),
                    ),
                )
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
    Canvas(modifier = modifier) {
        val phaseRad = phaseProvider()
        val w = size.width
        val h = size.height
        val r = min(w, h) * 0.22f
        val sway = sin(phaseRad * 1.2f) * r * 0.12f
        val leftCenter = Offset(w * 0.34f + sway, h * 0.67f)
        val rightCenter = Offset(w * 0.66f + sway * 0.7f, h * 0.64f)
        val stemTop = Offset(w * 0.53f, h * 0.15f)

        stemPath.rewind()
        stemPath.moveTo(leftCenter.x, leftCenter.y - r * 0.7f)
        stemPath.quadraticTo(w * 0.42f, h * 0.32f, stemTop.x, stemTop.y)
        stemPath.moveTo(rightCenter.x, rightCenter.y - r * 0.7f)
        stemPath.quadraticTo(w * 0.58f, h * 0.34f, stemTop.x, stemTop.y)
        drawPath(
            path = stemPath,
            brush = Brush.linearGradient(listOf(WrappedCyan, Color.White, WrappedPink)),
            style = Stroke(width = 4.6.dp.toPx(), cap = StrokeCap.Round),
        )
        // Small glossy metallic leaf at top of stem
        stemPath.rewind()
        stemPath.moveTo(stemTop.x, stemTop.y)
        stemPath.quadraticTo(stemTop.x + r * 0.75f, stemTop.y - r * 0.32f, stemTop.x + r * 0.95f, stemTop.y + r * 0.22f)
        stemPath.quadraticTo(stemTop.x + r * 0.28f, stemTop.y + r * 0.28f, stemTop.x, stemTop.y)
        drawPath(stemPath, brush = Brush.linearGradient(listOf(WrappedLime, WrappedCyan, WrappedGreen)))

        val sweepShift = sin(phaseRad) * r * 0.38f
        listOf(leftCenter, rightCenter).forEachIndexed { idx, c ->
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (idx == 0) {
                        listOf(Color.White, WrappedPink, WrappedOrange, WrappedLime, Color(0xFF1A1025))
                    } else {
                        listOf(Color.White, WrappedCyan, WrappedLime, WrappedPink, Color(0xFF102025))
                    },
                    center = Offset(c.x - r * 0.28f + sweepShift, c.y - r * 0.28f),
                    radius = r * 1.45f,
                ),
                radius = r,
                center = c,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.78f),
                radius = r * 0.16f,
                center = Offset(c.x - r * 0.35f, c.y - r * 0.34f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = r * 0.08f,
                center = Offset(c.x + r * 0.32f, c.y + r * 0.32f),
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
    Canvas(modifier = modifier) {
        val phase = phaseProvider()
        val s = min(size.width, size.height) * 0.62f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val tilt = sin(phase * 1.1f) * 14f - 18f
        rotate(degrees = tilt, pivot = Offset(cx, cy)) {
            val cr = CornerRadius(s * 0.22f, s * 0.22f)
            // Extruded shadow face
            drawRoundRect(
                color = Color(0xFF182235),
                topLeft = Offset(cx - s * 0.44f, cy - s * 0.42f),
                size = Size(s, s),
                cornerRadius = cr,
            )
            // Front holographic die face
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(WrappedCyan, WrappedViolet, WrappedPink, WrappedOrange),
                ),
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
            // 5 glossy dark-chrome pips
            val pipR = s * 0.085f
            val off = s * 0.24f
            val center = Offset(cx - s * 0.02f, cy - s * 0.02f)
            listOf(
                center,
                Offset(center.x - off, center.y - off),
                Offset(center.x + off, center.y - off),
                Offset(center.x - off, center.y + off),
                Offset(center.x + off, center.y + off),
            ).forEach { pip ->
                drawCircle(Color(0xFF0A0C12), radius = pipR, center = pip)
                drawCircle(Color.White.copy(alpha = 0.55f), radius = pipR * 0.35f, center = Offset(pip.x - pipR * 0.28f, pip.y - pipR * 0.28f))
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
                brush = Brush.linearGradient(listOf(WrappedCyan, Color.White, WrappedViolet)),
                style = Stroke(width = s * 0.09f, cap = StrokeCap.Round),
            )
            val cr = CornerRadius(s * 0.12f, s * 0.12f)
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFF60A5FA), WrappedViolet, WrappedPink, WrappedCyan)),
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
    Canvas(modifier = modifier) {
        val phaseRad = phaseProvider()
        val s = min(size.width, size.height) * 0.64f
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val tilt = (sin(phaseRad + colorSeed) * 20f)
        rotate(degrees = 24f + tilt, pivot = Offset(cx, cy)) {
            drawRoundRect(
                brush = Brush.linearGradient(
                    if (colorSeed % 2 == 0) listOf(WrappedCyan, WrappedViolet, WrappedPink)
                    else listOf(WrappedLime, WrappedCyan, WrappedYellow),
                ),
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

/** Animated concert spotlight beams & floor bokeh pulsing with music beat (reused Paths). */
@Composable
internal fun StageSpotlightCanvas(
    phaseProvider: () -> Float,
    beatProvider: () -> Float = { 0.5f },
    modifier: Modifier = Modifier,
) {
    val beam1 = remember { Path() }
    val beam2 = remember { Path() }
    val beam3 = remember { Path() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val phaseRad = phaseProvider()
        val pulse = 0.78f + 0.32f * beatProvider()
        val w = size.width
        val h = size.height
        val sway1 = sin(phaseRad * 1.1).toFloat() * w * 0.16f
        val sway2 = cos(phaseRad * 0.85).toFloat() * w * 0.18f
        val sway3 = sin(phaseRad * 0.65 + 1.1).toFloat() * w * 0.12f

        beam1.rewind()
        beam1.moveTo(w * 0.20f, -24f)
        beam1.lineTo(w * 0.02f + sway1, h)
        beam1.lineTo(w * 0.52f + sway1, h)
        beam1.close()
        drawPath(
            beam1,
            brush = Brush.verticalGradient(
                listOf(WrappedCyan.copy(alpha = 0.32f * pulse), WrappedViolet.copy(alpha = 0.15f), Color.Transparent),
            ),
        )

        beam2.rewind()
        beam2.moveTo(w * 0.80f, -24f)
        beam2.lineTo(w * 0.46f + sway2, h)
        beam2.lineTo(w * 0.98f + sway2, h)
        beam2.close()
        drawPath(
            beam2,
            brush = Brush.verticalGradient(
                listOf(WrappedPink.copy(alpha = 0.30f * pulse), WrappedYellow.copy(alpha = 0.14f), Color.Transparent),
            ),
        )

        beam3.rewind()
        beam3.moveTo(w * 0.50f, -24f)
        beam3.lineTo(w * 0.28f + sway3, h)
        beam3.lineTo(w * 0.72f + sway3, h)
        beam3.close()
        drawPath(
            beam3,
            brush = Brush.verticalGradient(
                listOf(WrappedLime.copy(alpha = 0.18f * pulse), Color.Transparent),
            ),
        )

        // Soft radial truss spotlight blooms along top edge (never harsh solid circles)
        val flareR = 46.dp.toPx()
        val f1 = Offset(w * 0.20f, -8.dp.toPx())
        val f2 = Offset(w * 0.80f, -8.dp.toPx())
        val f3 = Offset(w * 0.50f, -12.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(listOf(WrappedCyan.copy(alpha = 0.48f * pulse), Color.Transparent), f1, flareR),
            radius = flareR,
            center = f1,
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(WrappedPink.copy(alpha = 0.46f * pulse), Color.Transparent), f2, flareR),
            radius = flareR,
            center = f2,
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(WrappedLime.copy(alpha = 0.34f * pulse), Color.Transparent), f3, flareR * 0.85f),
            radius = flareR * 0.85f,
            center = f3,
        )
    }
}

/** Precomputed 42-ray radiating warp-speed neon streaks for Slide 10 (Macchina del tempo + Spitify 2026). */
@Composable
internal fun WarpSpeedBeamsCanvas(
    warpProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val rayCount = 42
    val angles = remember { FloatArray(rayCount) { i -> (i.toFloat() / rayCount) * (2f * PI.toFloat()) } }
    val cosA = remember { FloatArray(rayCount) { i -> cos(angles[i]) } }
    val sinA = remember { FloatArray(rayCount) { i -> sin(angles[i]) } }
    val palette = remember { arrayOf(WrappedLime, WrappedCyan, WrappedViolet, WrappedPink, WrappedYellow) }
    Canvas(modifier = modifier.fillMaxSize()) {
        val warpProgress = warpProvider()
        val cx = size.width * 0.5f
        val cy = size.height * 0.48f
        val maxR = sqrt(cx * cx + cy * cy) * 1.12f
        for (i in 0 until rayCount) {
            val phase = (warpProgress + (i * 0.137f)) % 1f
            val startR = maxR * (0.06f + phase * 0.64f)
            val endR = min(maxR, startR + maxR * 0.28f)
            val x1 = cx + cosA[i] * startR
            val y1 = cy + sinA[i] * startR
            val x2 = cx + cosA[i] * endR
            val y2 = cy + sinA[i] * endR
            drawLine(
                brush = Brush.linearGradient(
                    listOf(Color.Transparent, palette[i % palette.size].copy(alpha = 0.88f * (1f - phase * 0.35f)), Color.White.copy(alpha = 0.65f * (1f - phase * 0.4f))),
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                ),
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = (2.2f + phase * 4.8f).dp.toPx(),
                cap = StrokeCap.Round,
            )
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
