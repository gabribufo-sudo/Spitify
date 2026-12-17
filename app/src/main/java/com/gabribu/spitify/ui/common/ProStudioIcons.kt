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
