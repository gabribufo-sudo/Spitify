package com.gabribu.spitify.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom vector icons for the Pro Studio & Musicians Suite.
 * Combines a precision tuning fork (diapason) with a harmonic audio wave.
 */
object ProStudioIcons {

    val TuneFilled: ImageVector by lazy {
        ImageVector.Builder(
            name = "ProStudioTuneFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5f, 4f)
                lineTo(5f, 20f)
                moveTo(12f, 4f)
                lineTo(12f, 20f)
                moveTo(19f, 4f)
                lineTo(19f, 20f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(2f, 8f)
                curveTo(2f, 6.3f, 3.3f, 5f, 5f, 5f)
                curveTo(6.7f, 5f, 8f, 6.3f, 8f, 8f)
                curveTo(8f, 9.7f, 6.7f, 11f, 5f, 11f)
                curveTo(3.3f, 11f, 2f, 9.7f, 2f, 8f)
                close()
                moveTo(9f, 15f)
                curveTo(9f, 13.3f, 10.3f, 12f, 12f, 12f)
                curveTo(13.7f, 12f, 15f, 13.3f, 15f, 15f)
                curveTo(15f, 16.7f, 13.7f, 18f, 12f, 18f)
                curveTo(10.3f, 18f, 9f, 16.7f, 9f, 15f)
                close()
                moveTo(16f, 9f)
                curveTo(16f, 7.3f, 17.3f, 6f, 19f, 6f)
                curveTo(20.7f, 6f, 22f, 7.3f, 22f, 9f)
                curveTo(22f, 10.7f, 20.7f, 12f, 19f, 12f)
                curveTo(17.3f, 12f, 16f, 10.7f, 16f, 9f)
                close()
            }
        }.build()
    }

    val TuneOutlined: ImageVector by lazy {
        ImageVector.Builder(
            name = "ProStudioTuneOutlined",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5f, 4f)
                lineTo(5f, 5f)
                moveTo(5f, 11f)
                lineTo(5f, 20f)
                moveTo(12f, 4f)
                lineTo(12f, 12f)
                moveTo(12f, 18f)
                lineTo(12f, 20f)
                moveTo(19f, 4f)
                lineTo(19f, 6f)
                moveTo(19f, 12f)
                lineTo(19f, 20f)
            }
            path(
                fill = SolidColor(Color.Transparent),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(5f, 5f)
                curveTo(6.7f, 5f, 8f, 6.3f, 8f, 8f)
                curveTo(8f, 9.7f, 6.7f, 11f, 5f, 11f)
                curveTo(3.3f, 11f, 2f, 9.7f, 2f, 8f)
                curveTo(2f, 6.3f, 3.3f, 5f, 5f, 5f)
                close()
                moveTo(12f, 12f)
                curveTo(13.7f, 12f, 15f, 13.3f, 15f, 15f)
                curveTo(15f, 16.7f, 13.7f, 18f, 12f, 18f)
                curveTo(10.3f, 18f, 9f, 16.7f, 9f, 15f)
                curveTo(9f, 13.3f, 10.3f, 12f, 12f, 12f)
                close()
                moveTo(19f, 6f)
                curveTo(20.7f, 6f, 22f, 7.3f, 22f, 9f)
                curveTo(22f, 10.7f, 20.7f, 12f, 19f, 12f)
                curveTo(17.3f, 12f, 16f, 10.7f, 16f, 9f)
                curveTo(16f, 7.3f, 17.3f, 6f, 19f, 6f)
                close()
            }
        }.build()
    }

    val TuningForkWave: ImageVector by lazy {
        ImageVector.Builder(
            name = "ProStudioTuningForkWave",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            // Left and right prongs of the tuning fork curving into the U-yoke
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.5f, 3.5f)
                lineTo(8.5f, 10.5f)
                curveTo(8.5f, 12.7f, 10.1f, 14.3f, 12.0f, 14.3f)
                curveTo(13.9f, 14.3f, 15.5f, 12.7f, 15.5f, 10.5f)
                lineTo(15.5f, 3.5f)
            }
            // Stem and precision base node
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12.0f, 14.3f)
                lineTo(12.0f, 20.5f)
                moveTo(9.8f, 20.5f)
                lineTo(14.2f, 20.5f)
            }
            // Left & right precision resonance waves
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4.8f, 5.5f)
                curveTo(3.6f, 7.2f, 3.6f, 9.8f, 4.8f, 11.5f)
                moveTo(19.2f, 5.5f)
                curveTo(20.4f, 7.2f, 20.4f, 9.8f, 19.2f, 11.5f)
            }
        }.build()
    }
}
