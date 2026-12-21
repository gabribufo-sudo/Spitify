package com.gabribu.spitify.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.TonalPalette
import com.google.android.material.color.utilities.Variant
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Builds Material Design 3 color schemes using the SchemeNeutral (reduced-chroma)
 * dynamic theming architecture, tuned to a deep Dark Muted Grayish-Red palette with
 * Material 3 Expressive and Liquid Glass support.
 */
object Md3SchemeBuilder {

    private val mdc = MaterialDynamicColors()

    // Dark Muted Grayish-Red dark surfaces (standard dark mode)
    private val DarkBackground = Color(0xFF141111)
    private val DarkSurface = Color(0xFF141111)
    private val DarkSurfaceDim = Color(0xFF141111)
    private val DarkSurfaceContainerLowest = Color(0xFF0E0B0C)
    private val DarkSurfaceContainerLow = Color(0xFF1E1819)
    private val DarkSurfaceContainer = Color(0xFF2A2021)
    private val DarkSurfaceContainerHigh = Color(0xFF342829)
    private val DarkSurfaceContainerHighest = Color(0xFF3E3031)
    private val DarkSurfaceVariant = Color(0xFF342829)
    private val DarkSurfaceBright = Color(0xFF4A3C3D)

    // AMOLED tokens (deep true black with muted red tint)
    private val AmoledBlack = Color(0xFF000000)
    private val AmoledSurfaceContainerLow = Color(0xFF0A090A)
    private val AmoledSurfaceContainer = Color(0xFF121011)
    private val AmoledSurfaceContainerHigh = Color(0xFF1A1819)
    private val AmoledSurfaceContainerHighest = Color(0xFF222021)
    private val AmoledSurfaceVariant = Color(0xFF1A1819)
    private val AmoledSurfaceBright = Color(0xFF2A2829)

    // Dark Muted Grayish-Red primary palette - Spitify Dark Muted Grayish-Red (#9E4747)
    private val MutedRedPrimary = Color(0xFF9E4747)
    private val MutedRedOnPrimary = Color(0xFFF5ECEC)
    private val MutedRedPrimaryContainer = Color(0xFF4A2526)
    private val MutedRedOnPrimaryContainer = Color(0xFFF2D6D6)

    // Secondary muted red tones
    private val MutedRedSecondary = Color(0xFF8A5A5B)
    private val MutedRedOnSecondary = Color(0xFFF5ECEC)
    private val MutedRedSecondaryContainer = Color(0xFF3A2425)
    private val MutedRedOnSecondaryContainer = Color(0xFFF2D6D6)

    // Tertiary muted accent
    private val MutedRedTertiary = Color(0xFF8A5A5B)
    private val MutedRedOnTertiary = Color(0xFFF5ECEC)
    private val MutedRedTertiaryContainer = Color(0xFF3A2425)
    private val MutedRedOnTertiaryContainer = Color(0xFFF2D6D6)

    private fun parseColor(hex: String, fallback: Int = 0xFF9E4747.toInt()): Int {
        val clean = hex.trim()
        val formatted = if (clean.startsWith("#")) clean else "#$clean"
        return runCatching { android.graphics.Color.parseColor(formatted) }.getOrDefault(fallback)
    }

    /** Extracts just the hue (0-360) from a hex color. */
    fun hueOf(hex: String): Int {
        val clean = hex.removePrefix("#")
        if (clean.length < 6) return 0
        val rgb = clean.take(6).toIntOrNull(16) ?: return 0
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        if (max == min) return 0
        val d = max - min
        val h = when (max) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } / 6f
        return (h * 360f).roundToInt().let { ((it % 360) + 360) % 360 }
    }

    /** HSL saturation (0-1) of a hex colour; 0 for anything unparseable. */
    private fun saturationOf(hex: String): Float {
        val rgb = hex.removePrefix("#").take(6).toIntOrNull(16) ?: return 0f
        val r = ((rgb ushr 16) and 0xFF) / 255f
        val g = ((rgb ushr 8) and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val span = 1f - abs(max + min - 1f)
        return if (span <= 0f) 0f else (max - min) / span
    }

    /** True for grey/black/white seeds: their hue is meaningless ([hueOf] gives 0, red). */
    fun isAchromatic(hex: String): Boolean = saturationOf(hex) < 0.1f

    @Suppress("RestrictedApi")
    private fun DynamicScheme.toComposeColorScheme(useLegacyColors: Boolean = false): ColorScheme {
        val primary = Color(mdc.primary().getArgb(this))
        val onPrimary = Color(mdc.onPrimary().getArgb(this))
        val primaryContainer = Color(mdc.primaryContainer().getArgb(this))
        val onPrimaryContainer = Color(mdc.onPrimaryContainer().getArgb(this))
        val secondary = Color(mdc.secondary().getArgb(this))
        val onSecondary = Color(mdc.onSecondary().getArgb(this))
        val secondaryContainer = Color(mdc.secondaryContainer().getArgb(this))
        val onSecondaryContainer = Color(mdc.onSecondaryContainer().getArgb(this))
        val tertiary = Color(mdc.tertiary().getArgb(this))
        val onTertiary = Color(mdc.onTertiary().getArgb(this))
        val tertiaryContainer = Color(mdc.tertiaryContainer().getArgb(this))
        val onTertiaryContainer = Color(mdc.onTertiaryContainer().getArgb(this))
        val error = Color(mdc.error().getArgb(this))
        val onError = Color(mdc.onError().getArgb(this))
        val errorContainer = Color(mdc.errorContainer().getArgb(this))
        val onErrorContainer = Color(mdc.onErrorContainer().getArgb(this))
        val outline = Color(mdc.outline().getArgb(this))
        val outlineVariant = Color(mdc.outlineVariant().getArgb(this))
        val scrim = Color(mdc.scrim().getArgb(this))
        val inverseSurface = Color(mdc.inverseSurface().getArgb(this))
        val inverseOnSurface = Color(mdc.inverseOnSurface().getArgb(this))
        val inversePrimary = Color(mdc.inversePrimary().getArgb(this))
        val surfaceTint = primary

        return if (this.isDark) {
            val bg = if (useLegacyColors) Color(mdc.background().getArgb(this)) else DarkBackground
            val surf = if (useLegacyColors) Color(mdc.surface().getArgb(this)) else DarkSurface
            val surfDim = if (useLegacyColors) Color(mdc.surfaceDim().getArgb(this)) else DarkSurfaceDim
            val surfBright = if (useLegacyColors) Color(mdc.surfaceBright().getArgb(this)) else DarkSurfaceBright
            val surfContainerLowest = if (useLegacyColors) Color(mdc.surfaceContainerLowest().getArgb(this)) else DarkSurfaceContainerLowest
            val surfContainerLow = if (useLegacyColors) Color(mdc.surfaceContainerLow().getArgb(this)) else DarkSurfaceContainerLow
            val surfContainer = if (useLegacyColors) Color(mdc.surfaceContainer().getArgb(this)) else DarkSurfaceContainer
            val surfContainerHigh = if (useLegacyColors) Color(mdc.surfaceContainerHigh().getArgb(this)) else DarkSurfaceContainerHigh
            val surfContainerHighest = if (useLegacyColors) Color(mdc.surfaceContainerHighest().getArgb(this)) else DarkSurfaceContainerHighest
            val surfVariant = if (useLegacyColors) Color(mdc.surfaceVariant().getArgb(this)) else DarkSurfaceVariant
            ColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                inversePrimary = inversePrimary,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                background = bg,
                onBackground = Color(mdc.onBackground().getArgb(this)),
                surface = surf,
                onSurface = Color(mdc.onSurface().getArgb(this)),
                surfaceVariant = surfVariant,
                onSurfaceVariant = Color(mdc.onSurfaceVariant().getArgb(this)),
                surfaceTint = surfaceTint,
                inverseSurface = inverseSurface,
                inverseOnSurface = inverseOnSurface,
                error = error,
                onError = onError,
                errorContainer = errorContainer,
                onErrorContainer = onErrorContainer,
                outline = outline,
                outlineVariant = outlineVariant,
                scrim = scrim,
                surfaceBright = surfBright,
                surfaceContainer = surfContainer,
                surfaceContainerHigh = surfContainerHigh,
                surfaceContainerHighest = surfContainerHighest,
                surfaceContainerLow = surfContainerLow,
                surfaceContainerLowest = surfContainerLowest,
                surfaceDim = surfDim,
            )
        } else {
            ColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                inversePrimary = inversePrimary,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                tertiaryContainer = tertiaryContainer,
                onTertiaryContainer = onTertiaryContainer,
                background = Color(mdc.background().getArgb(this)),
                onBackground = Color(mdc.onBackground().getArgb(this)),
                surface = Color(mdc.surface().getArgb(this)),
                onSurface = Color(mdc.onSurface().getArgb(this)),
                surfaceVariant = Color(mdc.surfaceVariant().getArgb(this)),
                onSurfaceVariant = Color(mdc.onSurfaceVariant().getArgb(this)),
                surfaceTint = surfaceTint,
                inverseSurface = inverseSurface,
                inverseOnSurface = inverseOnSurface,
                error = error,
                onError = onError,
                errorContainer = errorContainer,
                onErrorContainer = onErrorContainer,
                outline = outline,
                outlineVariant = outlineVariant,
                scrim = scrim,
                surfaceBright = Color(mdc.surfaceBright().getArgb(this)),
                surfaceContainer = Color(mdc.surfaceContainer().getArgb(this)),
                surfaceContainerHigh = Color(mdc.surfaceContainerHigh().getArgb(this)),
                surfaceContainerHighest = Color(mdc.surfaceContainerHighest().getArgb(this)),
                surfaceContainerLow = Color(mdc.surfaceContainerLow().getArgb(this)),
                surfaceContainerLowest = Color(mdc.surfaceContainerLowest().getArgb(this)),
                surfaceDim = Color(mdc.surfaceDim().getArgb(this)),
            )
        }
    }

    private fun generateDynamicScheme(
        seedHex: String,
        isDark: Boolean,
    ): DynamicScheme {
        val argb = parseColor(seedHex)
        if (isAchromatic(seedHex)) {
            val greyHct = Hct.fromInt(argb)
            return DynamicScheme(
                greyHct, Variant.NEUTRAL, isDark, 0.0,
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
                TonalPalette.fromHueAndChroma(greyHct.hue, 0.0),
            )
        }
        val hct = Hct.fromInt(argb)
        val baseScheme = SchemeTonalSpot(hct, isDark, 0.0)
        val priChroma = hct.chroma.coerceIn(16.0, 48.0)
        val priPalette = TonalPalette.fromHueAndChroma(hct.hue, priChroma)

        return DynamicScheme(
            baseScheme.sourceColorHct,
            baseScheme.variant,
            baseScheme.isDark,
            baseScheme.contrastLevel,
            priPalette,
            baseScheme.secondaryPalette,
            baseScheme.tertiaryPalette,
            baseScheme.neutralPalette,
            baseScheme.neutralVariantPalette,
        )
    }

    fun applyDarkSurfaces(scheme: ColorScheme): ColorScheme = scheme.copy(
        background = DarkBackground,
        surface = DarkSurface,
        surfaceDim = DarkSurfaceDim,
        surfaceContainerLowest = DarkSurfaceContainerLowest,
        surfaceContainerLow = DarkSurfaceContainerLow,
        surfaceContainer = DarkSurfaceContainer,
        surfaceContainerHigh = DarkSurfaceContainerHigh,
        surfaceContainerHighest = DarkSurfaceContainerHighest,
        surfaceVariant = DarkSurfaceVariant,
        surfaceBright = DarkSurfaceBright,
        primary = MutedRedPrimary,
        onPrimary = MutedRedOnPrimary,
        primaryContainer = MutedRedPrimaryContainer,
        onPrimaryContainer = MutedRedOnPrimaryContainer,
        secondary = MutedRedSecondary,
        onSecondary = MutedRedOnSecondary,
        secondaryContainer = MutedRedSecondaryContainer,
        onSecondaryContainer = MutedRedOnSecondaryContainer,
        tertiary = MutedRedTertiary,
        onTertiary = MutedRedOnTertiary,
        tertiaryContainer = MutedRedTertiaryContainer,
        onTertiaryContainer = MutedRedOnTertiaryContainer,
    )

    fun applyAmoledTheme(scheme: ColorScheme): ColorScheme = scheme.copy(
        background = AmoledBlack,
        surface = AmoledBlack,
        surfaceDim = AmoledBlack,
        surfaceContainerLowest = AmoledBlack,
        surfaceContainerLow = lerp(scheme.surfaceContainerLow, AmoledBlack, 0.72f),
        surfaceContainer = lerp(scheme.surfaceContainer, AmoledBlack, 0.56f),
        surfaceContainerHigh = lerp(scheme.surfaceContainerHigh, AmoledBlack, 0.40f),
        surfaceContainerHighest = lerp(scheme.surfaceContainerHighest, AmoledBlack, 0.25f),
        surfaceVariant = lerp(scheme.surfaceVariant, AmoledBlack, 0.50f),
        surfaceBright = lerp(scheme.surfaceBright, AmoledBlack, 0.40f),
        primary = MutedRedPrimary,
        onPrimary = MutedRedOnPrimary,
        primaryContainer = MutedRedPrimaryContainer,
        onPrimaryContainer = MutedRedOnPrimaryContainer,
        secondary = MutedRedSecondary,
        onSecondary = MutedRedOnSecondary,
        secondaryContainer = MutedRedSecondaryContainer,
        onSecondaryContainer = MutedRedOnSecondaryContainer,
        tertiary = MutedRedTertiary,
        onTertiary = MutedRedOnTertiary,
        tertiaryContainer = MutedRedTertiaryContainer,
        onTertiaryContainer = MutedRedOnTertiaryContainer,
    )

    /**
     * (dark, light) schemes for now-playing artwork using a single major dominant color.
     */
    fun buildArtworkSchemes(
        seed: String,
        @Suppress("UNUSED_PARAMETER") second: String? = null,
        amoled: Boolean,
        useLegacyColors: Boolean = false,
    ): Pair<ColorScheme, ColorScheme> {
        val darkScheme = generateDynamicScheme(seed, isDark = true).toComposeColorScheme(useLegacyColors).let {
            if (amoled) applyAmoledTheme(it) else it
        }
        val lightScheme = generateDynamicScheme(seed, isDark = false).toComposeColorScheme(useLegacyColors)
        return darkScheme to lightScheme
    }

    /** Full dynamic dark scheme, seeded from [hex]. */
    @Suppress("UNUSED_PARAMETER")
    fun buildScheme(hex: String, amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme =
        buildDarkScheme(hex, amoled, liquidGlass, useLegacyColors)

    /** Dark scheme, seeded from [hex]. */
    @Suppress("UNUSED_PARAMETER")
    fun buildDarkScheme(hex: String, amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme {
        val darkScheme = generateDynamicScheme(hex, isDark = true).toComposeColorScheme(useLegacyColors)
        return if (amoled) applyAmoledTheme(darkScheme) else darkScheme
    }

    /** Full dynamic light scheme, seeded from [hex]. */
    @Suppress("UNUSED_PARAMETER")
    fun buildLightScheme(hex: String, liquidGlass: Boolean = false): ColorScheme =
        generateDynamicScheme(hex, isDark = false).toComposeColorScheme()

    /** Pure grayscale dark scheme. */
    @Suppress("UNUSED_PARAMETER")
    fun buildMonochromeScheme(amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme =
        buildMonochromeDarkScheme(amoled, liquidGlass, useLegacyColors)

    /** Pure grayscale dark scheme. */
    @Suppress("UNUSED_PARAMETER")
    fun buildMonochromeDarkScheme(amoled: Boolean, liquidGlass: Boolean = false, useLegacyColors: Boolean = false): ColorScheme =
        buildDarkScheme("#777777", amoled, liquidGlass, useLegacyColors)

    /** Pure grayscale light scheme. */
    @Suppress("UNUSED_PARAMETER")
    fun buildMonochromeLightScheme(liquidGlass: Boolean = false): ColorScheme =
        buildLightScheme("#777777", liquidGlass)

    /**
     * Spitify Signature Dark Scheme built around a Dark Muted Grayish-Red palette (#9E4747).
     */
    fun buildSpitifyDarkScheme(
        amoled: Boolean,
        @Suppress("UNUSED_PARAMETER") liquidGlass: Boolean = false,
        useLegacyColors: Boolean = false,
    ): ColorScheme {
        val backgroundCol = if (amoled) AmoledBlack else DarkBackground
        val surfaceCol = if (amoled) AmoledBlack else DarkSurface
        val surfaceLowCol = if (amoled) AmoledSurfaceContainerLow else DarkSurfaceContainerLow
        val surfaceLowestCol = if (amoled) AmoledBlack else DarkSurfaceContainerLowest

        return darkColorScheme(
            primary = MutedRedPrimary,
            onPrimary = MutedRedOnPrimary,
            primaryContainer = MutedRedPrimaryContainer,
            onPrimaryContainer = MutedRedOnPrimaryContainer,

            secondary = MutedRedSecondary,
            onSecondary = MutedRedOnSecondary,
            secondaryContainer = MutedRedSecondaryContainer,
            onSecondaryContainer = MutedRedOnSecondaryContainer,

            tertiary = MutedRedTertiary,
            onTertiary = MutedRedOnTertiary,
            tertiaryContainer = MutedRedTertiaryContainer,
            onTertiaryContainer = MutedRedOnTertiaryContainer,

            error = Color(0xFFFFB4AB),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            onError = Color(0xFF690005),

            background = backgroundCol,
            onBackground = Color.White,
            surface = surfaceCol,
            onSurface = Color.White,
            surfaceContainer = if (amoled) AmoledSurfaceContainer else DarkSurfaceContainer,
            surfaceContainerHigh = if (amoled) AmoledSurfaceContainerHigh else DarkSurfaceContainerHigh,
            surfaceContainerHighest = if (amoled) AmoledSurfaceContainerHighest else DarkSurfaceContainerHighest,
            surfaceContainerLow = if (amoled) AmoledSurfaceContainerLow else DarkSurfaceContainerLow,
            surfaceContainerLowest = if (amoled) AmoledBlack else DarkSurfaceContainerLowest,
            surfaceVariant = if (amoled) AmoledSurfaceVariant else DarkSurfaceVariant,
            onSurfaceVariant = Color(0xFFD6C0C0),

            outline = Color(0xFF7A4A4A),
            outlineVariant = Color(0xFF5A3A3A),

            inverseSurface = Color.White,
            inverseOnSurface = DarkBackground,
            inversePrimary = MutedRedPrimaryContainer,
            scrim = Color.Black,
        )
    }

    /**
     * Spitify Signature Light Scheme built around a Dark Muted Grayish-Red palette (#9E4747).
     */
    fun buildSpitifyLightScheme(@Suppress("UNUSED_PARAMETER") liquidGlass: Boolean = false): ColorScheme {
        return lightColorScheme(
            primary = Color(0xFF8E3A3A),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFF2D6D6),
            onPrimaryContainer = Color(0xFF4A2526),

            secondary = Color(0xFF7A4E4E),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFF2D6D6),
            onSecondaryContainer = Color(0xFF3A2425),

            tertiary = Color(0xFF8E3A3A),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFF2D6D6),
            onTertiaryContainer = Color(0xFF3A2425),

            error = Color(0xFFBA1A1A),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            onError = Color.White,

            background = Color(0xFFF5ECEC),
            onBackground = Color(0xFF141111),
            surface = Color(0xFFF5ECEC),
            onSurface = Color(0xFF141111),
            surfaceContainer = Color(0xFFE8D0D0),
            surfaceContainerHigh = Color(0xFFD8C0C0),
            surfaceContainerHighest = Color(0xFFC8B0B0),
            surfaceContainerLow = Color(0xFFF0E8E8),
            surfaceContainerLowest = Color.White,
            surfaceVariant = Color(0xFFE8D0D0),
            onSurfaceVariant = Color(0xFF5A3A3A),

            outline = Color(0xFF7A4A4A),
            outlineVariant = Color(0xFFB8A0A0),

            inverseSurface = Color(0xFF141111),
            inverseOnSurface = Color(0xFFF5ECEC),
            inversePrimary = MutedRedPrimary,
            scrim = Color.Black,
        )
    }

    internal fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }
}

/** Kept for readability at call sites that only care about hue distance. */
internal fun hueDelta(a: Int, b: Int): Int = abs(a - b).let { minOf(it, 360 - it) }
