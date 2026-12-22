package com.gabribu.spitify.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos

/**
 * Custom vector icons for the Precision Metronome.
 * Pyramidal metronome with pendulum — the classic mechanical metronome silhouette.
 */
object MetronomeIcons {

    val MetronomeFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "MetronomeFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.7f, 3f)
                curveTo(8.8f, 2.4f, 9.3f, 2f, 10f, 2f)
                lineTo(14f, 2f)
                curveTo(14.7f, 2f, 15.2f, 2.4f, 15.3f, 3f)
                lineTo(19f, 19f)
                curveTo(19.2f, 19.9f, 18.6f, 20.5f, 17.8f, 20.5f)
                lineTo(6.2f, 20.5f)
                curveTo(5.4f, 20.5f, 4.8f, 19.9f, 5f, 19f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                lineTo(15.3f, 11f)
            }
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(13.8f, 11f)
                curveTo(13.8f, 10.2f, 14.5f, 9.5f, 15.3f, 9.5f)
                curveTo(16.1f, 9.5f, 16.8f, 10.2f, 16.8f, 11f)
                curveTo(16.8f, 11.8f, 16.1f, 12.5f, 15.3f, 12.5f)
                curveTo(14.5f, 12.5f, 13.8f, 11.8f, 13.8f, 11f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(8.4f, 14f)
                lineTo(10f, 14f)
                moveTo(8f, 16f)
                lineTo(10.5f, 16f)
            }
        }.build()
    }

    val MetronomeOutlined: ImageVector by lazy {
        ImageVector.Builder(
            name = "MetronomeOutlined",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.7f, 3f)
                curveTo(8.8f, 2.4f, 9.3f, 2f, 10f, 2f)
                lineTo(14f, 2f)
                curveTo(14.7f, 2f, 15.2f, 2.4f, 15.3f, 3f)
                lineTo(19f, 19f)
                curveTo(19.2f, 19.9f, 18.6f, 20.5f, 17.8f, 20.5f)
                lineTo(6.2f, 20.5f)
                curveTo(5.4f, 20.5f, 4.8f, 19.9f, 5f, 19f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                lineTo(15.3f, 11f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
            ) {
                moveTo(8f, 14f)
                lineTo(10f, 14f)
                moveTo(7.5f, 16.5f)
                lineTo(10.5f, 16.5f)
            }
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(13.8f, 11f)
                curveTo(13.8f, 10.2f, 14.5f, 9.5f, 15.3f, 9.5f)
                curveTo(16.1f, 9.5f, 16.8f, 10.2f, 16.8f, 11f)
                curveTo(16.8f, 11.8f, 16.1f, 12.5f, 15.3f, 12.5f)
                curveTo(14.5f, 12.5f, 13.8f, 11.8f, 13.8f, 11f)
                close()
            }
        }.build()
    }

    val Metronome: ImageVector get() = MetronomeFilled

    /** Compact variant for small spaces (toolbar, chips). */
    val MetronomeCompact: ImageVector by lazy {
        ImageVector.Builder(
            name = "PyramidalMetronomeCompact",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Simplified pyramid
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(5f, 20f)
                lineTo(19f, 20f)
                lineTo(16f, 8f)
                lineTo(8f, 8f)
                close()
            }
            // Pendulum
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 8f)
                lineTo(12f, 15f)
            }
            // Bob
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(10.5f, 15f)
                curveTo(10.5f, 15.7f, 11.1f, 16.3f, 11.8f, 16.3f)
                curveTo(12.5f, 16.3f, 13.1f, 15.7f, 13.1f, 15f)
                curveTo(13.1f, 14.3f, 12.5f, 13.7f, 11.8f, 13.7f)
                curveTo(11.1f, 13.7f, 10.5f, 14.3f, 10.5f, 15f)
                close()
            }
        }.build()
    }

    /**
     * Animated pendulum variant for active metronome state.
     * The pendulum angle is driven by the beat (passed from PrecisionMetronomeSheet).
     */
    @Composable
    fun MetronomeAnimated(pendulumAngleDegrees: Float = 0f): ImageVector {
        val angleRad = pendulumAngleDegrees * (Math.PI / 180.0)
        val bobRadius = 2.5f
        val rodLength = 7f
        val bobX = 12f + rodLength * kotlin.math.sin(angleRad.toFloat())
        val bobY = 8f + rodLength * kotlin.math.cos(angleRad.toFloat())

        return ImageVector.Builder(
            name = "PyramidalMetronomeAnimated",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Pyramid body (trapezoid)
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(6f, 19f)
                lineTo(18f, 19f)
                lineTo(16f, 7f)
                lineTo(8f, 7f)
                close()
            }
            // Front panel accent
            path(
                fill = SolidColor(Color.Black),
            ) {
                moveTo(8.5f, 17f)
                lineTo(15.5f, 17f)
                lineTo(14f, 9f)
                lineTo(10f, 9f)
                close()
            }
            // Pendulum rod (rotated)
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 7f)
                lineTo(bobX, bobY - bobRadius)
            }
            // Pendulum weight (bob) at rotated position
            path(
                fill = SolidColor(Color.Black),
            ) {
                val bx = bobX
                val by = bobY
                moveTo(bx - bobRadius, by)
                curveTo(bx - bobRadius, by + bobRadius * 0.3f, bx - bobRadius * 0.3f, by + bobRadius, bx, by + bobRadius)
                curveTo(bx + bobRadius * 0.3f, by + bobRadius, bx + bobRadius, by + bobRadius * 0.3f, bx + bobRadius, by)
                curveTo(bx + bobRadius, by - bobRadius * 0.3f, bx + bobRadius * 0.3f, by - bobRadius, bx, by - bobRadius)
                curveTo(bx - bobRadius * 0.3f, by - bobRadius, bx - bobRadius, by - bobRadius * 0.3f, bx - bobRadius, by)
                close()
            }
        }.build()
    }
}
