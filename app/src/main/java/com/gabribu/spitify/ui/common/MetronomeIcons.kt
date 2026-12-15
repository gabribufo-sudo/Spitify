package com.gabribu.spitify.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Metronome icons - uses built-in icons for compatibility.
 * The custom pyramidal metronome icon can be added later when Compose API stabilizes.
 */
object MetronomeIcons {
    /** Main metronome icon - uses GraphicEq as a visually similar built-in alternative. */
    val Metronome: ImageVector = Icons.Rounded.GraphicEq

    /** Filled variant for active/selected states. */
    val MetronomeFilled: ImageVector = Icons.Rounded.GraphicEq

    /** Compact variant for small spaces (toolbar, chips). */
    val MetronomeCompact: ImageVector = Icons.Rounded.GraphicEq

    /**
     * Animated pendulum variant for active metronome state.
     * Returns the built-in icon for now.
     */
    @Suppress("UNUSED_PARAMETER")
    fun MetronomeAnimated(pendulumAngleDegrees: Float = 0f): ImageVector = Icons.Rounded.GraphicEq
}
