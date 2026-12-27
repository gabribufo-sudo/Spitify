package com.gabribu.spitify.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.gabribu.spitify.ui.common.ExpressiveMotion
import com.gabribu.spitify.ui.common.MetronomeIcons
import com.gabribu.spitify.ui.settings.InlineEqualizerCard
import com.gabribu.spitify.ui.theme.LiquidGlassPreset
import com.gabribu.spitify.ui.theme.LiquidGlassSurface
import com.gabribu.spitify.ui.theme.LocalIsDarkTheme
import com.gabribu.spitify.ui.theme.LocalLiquidGlass
import com.gabribu.spitify.ui.theme.liquidGlassChrome
import com.gabribu.spitify.ui.theme.liquidGlassContainerColor

private val LOCKED_CHECK_GREEN = Color(0xFF22C55E)

internal enum class SmartSyncButtonPhase {
    IDLE,
    ANALYZING,
    LOCKED_CHECK,
    ACTIVE,
}

/**
 * Top-bar Smart Sync metronome button inside FullPlayer.
 * Phases: IDLE -> ANALYZING -> LOCKED_CHECK -> ACTIVE (hardware PCM cyclic loop pulsing on beat).
 */
@Composable
internal fun SmartSyncMetronomeButton(
    phase: SmartSyncButtonPhase,
    beatPulse: Boolean,
    bpm: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isThemeLight = !LocalIsDarkTheme.current
    val pulseScale by animateFloatAsState(
        targetValue = if (phase == SmartSyncButtonPhase.ACTIVE && beatPulse) 1.14f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 750f),
        label = "smartMetroPulse",
    )
    val containerColor = when (phase) {
        SmartSyncButtonPhase.IDLE -> liquidGlassContainerColor(
            if (isThemeLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.14f),
        )
        SmartSyncButtonPhase.ANALYZING -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        SmartSyncButtonPhase.LOCKED_CHECK -> LOCKED_CHECK_GREEN.copy(alpha = 0.28f)
        SmartSyncButtonPhase.ACTIVE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
    }
    val tint = when (phase) {
        SmartSyncButtonPhase.IDLE -> if (isThemeLight) Color(0xFF222226) else Color.White.copy(alpha = 0.94f)
        SmartSyncButtonPhase.ANALYZING -> Color.White
        SmartSyncButtonPhase.LOCKED_CHECK -> LOCKED_CHECK_GREEN
        SmartSyncButtonPhase.ACTIVE -> MaterialTheme.colorScheme.primary
    }

    LiquidGlassSurface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = tint,
        glassModifier = Modifier.liquidGlassChrome(
            CircleShape,
            LocalLiquidGlass.current,
            LiquidGlassPreset.FloatingControls,
        ),
        modifier = modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (phase == SmartSyncButtonPhase.ANALYZING) {
                val spin = rememberInfiniteTransition(label = "smartSyncSpin")
                val angle by spin.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
                    label = "smartSyncSpinAngle",
                )
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = Color.White.copy(alpha = 0.92f),
                    trackColor = Color.White.copy(alpha = 0.22f),
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer { rotationZ = angle },
                )
            }
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(tween(150)) + scaleIn(ExpressiveMotion.spatialSpring(), initialScale = 0.7f))
                        .togetherWith(fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.7f))
                },
                label = "smartSyncGlyph",
            ) { state ->
                when (state) {
                    SmartSyncButtonPhase.IDLE -> Icon(
                        imageVector = MetronomeIcons.Metronome,
                        contentDescription = "Metronomo Smart Sync",
                        modifier = Modifier.size(20.dp),
                    )
                    SmartSyncButtonPhase.ANALYZING -> Icon(
                        imageVector = MetronomeIcons.Metronome,
                        contentDescription = "Rilevamento BPM in corso",
                        modifier = Modifier.size(16.dp),
                    )
                    SmartSyncButtonPhase.LOCKED_CHECK -> Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Tempo rilevato: $bpm BPM",
                        tint = LOCKED_CHECK_GREEN,
                        modifier = Modifier.size(22.dp),
                    )
                    SmartSyncButtonPhase.ACTIVE -> Icon(
                        imageVector = MetronomeIcons.Metronome,
                        contentDescription = "Metronomo attivo ($bpm BPM)",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/**
 * Clean standalone Liquid Glass Equalizer card placed directly below playback controls
 * (replaces the removed instrument volume mixer & sheet music completely).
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
