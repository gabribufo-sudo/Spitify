package com.gabribu.spitify.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gabribu.spitify.ui.settings.InlineEqualizerCard
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome

/**
 * Clean standalone Liquid Glass Equalizer card placed directly below playback controls.
 */
@Composable
internal fun PlayerEqualizerSection(
    onOpenFullEqualizer: () -> Unit = {},
    onOpenAutoEq: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val glassEnabled = LocalLiquidGlass.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassChrome(RoundedCornerShape(24.dp), glassEnabled, LiquidGlassPreset.Card),
    ) {
        InlineEqualizerCard(
            onOpenFullEqualizer = onOpenFullEqualizer,
            onOpenAutoEq = onOpenAutoEq,
        )
    }
}
