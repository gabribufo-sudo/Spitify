package com.gabribu.spitify.ui.common

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Shared, restrained Material 3 Expressive motion language for the app. */
object ExpressiveMotion {
    const val Quick = 140
    const val Standard = 190
    const val Emphasized = 220

    // Spatial springs: snappy, responsive motion without slow trailing bounce
    fun <T> spatialFast() = spring<T>(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessMedium,
    )

    fun <T> spatialDefault() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium, // Snappy ~175ms without sluggish bounce
    )

    fun <T> spatialSlow() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 900f,
    )

    // Legacy alias
    fun <T> spatialSpring() = spatialDefault<T>()

    // Effects specs: fast smooth curves (150-220ms) with zero overshoot
    fun <T> effectsFast() = tween<T>(
        durationMillis = 150,
        easing = FastOutSlowInEasing,
    )

    fun <T> effectsDefault() = tween<T>(
        durationMillis = 190,
        easing = FastOutSlowInEasing,
    )

    fun <T> effectsSlow() = tween<T>(
        durationMillis = 220,
        easing = FastOutSlowInEasing,
    )

    // Legacy alias
    fun <T> smoothSpring() = effectsDefault<T>()

    // Pages slide over each other, no fade or scale: an animated alpha on a
    // full-screen page made HWUI copy it offscreen on every frame of the push.
    // No bounce, or the overshoot uncovers the page underneath at the edge.
    fun forwardEnter(): EnterTransition = slideInHorizontally(effectsDefault()) { it }

    fun forwardExit(): ExitTransition = slideOutHorizontally(effectsDefault()) { -it / 4 }

    fun backEnter(): EnterTransition = slideInHorizontally(effectsDefault()) { -it / 4 }

    fun backExit(): ExitTransition = slideOutHorizontally(effectsDefault()) { it }
}

/**
 * Tactile spring press feedback modifier conforming to Material 3 Expressive.
 * Subtly squishes the component when held and springs back dynamically on release.
 */
@Composable
fun Modifier.expressivePressScale(
    interactionSource: MutableInteractionSource,
    targetScale: Float = 0.96f,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) targetScale else 1f,
        animationSpec = ExpressiveMotion.spatialFast(),
        label = "expressivePressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Clickable surface with expressive spring-based bounce feedback.
 */
@Composable
fun Modifier.expressiveBounceClickable(
    enabled: Boolean = true,
    targetScale: Float = 0.96f,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .expressivePressScale(interactionSource, targetScale)
        .clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            enabled = enabled,
            onClick = onClick,
        )
}

