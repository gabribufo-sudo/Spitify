package com.lastwave.app.ui.theme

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
 * dynamic theming architecture, tuned to a deep Crimson/Ruby red palette with
 * Material 3 Expressive and Liquid Glass support.
 */
object Md3SchemeBuilder {

    private val mdc = MaterialDynamicColors()

    // Deep Crimson/Ruby dark surfaces (standard dark mode)
    private val DarkBackground = Color(0xFF1A0306)
    private val DarkSurface = Color(0xFF1A0306)
    private val DarkSurfaceDim = Color(0xFF1A0306)
    private val DarkSurfaceContainerLowest = Color(0xFF0D0203)
    private val DarkSurfaceContainerLow = Color(0xFF2A0408)
    private val DarkSurfaceContainer = Color(0xFF3D060C)
    private val DarkSurfaceContainerHigh = Color(0xFF4A0810)
    private val DarkSurfaceContainerHighest = Color(0xFF5C0A14)
    private val DarkSurfaceVariant = Color(0xFF4A0810)
    private val DarkSurfaceBright = Color(0xFF6B0C16)

    // AMOLED tokens (deep true black with red tint)
    private val AmoledBlack = Color(0xFF000000)
    private val AmoledSurfaceContainerLow = Color(0xFF0A0102)
    private val AmoledSurfaceContainer = Color(0xFF140204)
    private val AmoledSurfaceContainerHigh = Color(0xFF1E0306)
    private val AmoledSurfaceContainerHighest = Color(0xFF280408)
    private val AmoledSurfaceVariant = Color(0xFF1E0306)
    private val AmoledSurfaceBright = Color(0xFF33050A)

    // Crimson/Ruby primary palette - Spitify Red Crimson (#E53935)
    private val CrimsonPrimary = Color(0xFFE53935)
    private val CrimsonOnPrimary = Color(0xFF1A0002)
    private val CrimsonPrimaryContainer = Color(0xFF5C0A14)
    private val CrimsonOnPrimaryContainer = Color(0xFFFFDADF)

    // Secondary red tones
    private val RubySecondary = Color(0xFFFF5A56)
    private val RubyOnSecondary = Color(0xFF1A0003)
    private val RubySecondaryContainer = Color(0xFF4A0810)
    private val RubyOnSecondaryContainer = Color(0xFFFFC8D0)

    // Tertiary coral accent
    private val CoralTertiary = Color(0xFFFF8A80)
    private val CoralOnTertiary = Color(0xFF2D0005)
    private val CoralTertiaryContainer = Color(0xFF3D060C)
    private val CoralOnTertiaryContainer = Color(0xFFFFE8EC)

    private fun parseColor(hex: String, fallback: Int = 0xFFE53935.toInt()): Int {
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

    private fun DynamicScheme.toComposeColorScheme(useLegacyColors: Boolean = false): ColorScheme {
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
                primary = CrimsonPrimary,
                onPrimary = CrimsonOnPrimary,
                primaryContainer = CrimsonPrimaryContainer,
                onPrimaryContainer = CrimsonOnPrimaryContainer,
                inversePrimary = CrimsonPrimaryContainer,
                secondary = RubySecondary,
                onSecondary = RubyOnSecondary,
                secondaryContainer = RubySecondaryContainer,
                onSecondaryContainer = RubyOnSecondaryContainer,
                tertiary = CoralTertiary,
                onTertiary = CoralOnTertiary,
                tertiaryContainer = CoralTertiaryContainer,
                onTertiaryContainer = CoralOnTertiaryContainer,
                background = bg,
                onBackground = Color.White,
                surface = surf,
                onSurface = Color.White,
                surfaceVariant = surfVariant,
                onSurfaceVariant = Color(0xFFFFB3BD),
                surfaceTint = CrimsonPrimary,
                inverseSurface = Color.White,
                inverseOnSurface = DarkBackground,
                error = Color(0xFFFFB4AB),
                onError = Color(0xFF690005),
                errorContainer = Color(0xFF93000A),
                onErrorContainer = Color(0xFFFFDAD6),
                outline = Color(0xFF8B2A35),
                outlineVariant = Color(0xFF5C1A20),
                scrim = Color.Black,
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
                primary = Color(0xFFC62828),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFDADF),
                onPrimaryContainer = Color(0xFF3D060C),
                inversePrimary = CrimsonPrimary,
                secondary = Color(0xFFB71C1C),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFFE0E4),
                onSecondaryContainer = Color(0xFF2D0005),
                tertiary = Color(0xFFD4405A),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFFE8EC),
                onTertiaryContainer = Color(0xFF2D0005),
                background = Color(0xFFFFF0F1),
                onBackground = Color(0xFF1A0306),
                surface = Color(0xFFFFF0F1),
                onSurface = Color(0xFF1A0306),
                surfaceVariant = Color(0xFFFFDDE0),
                onSurfaceVariant = Color(0xFF5C1A20),
                surfaceTint = Color(0xFFC62828),
                inverseSurface = Color(0xFF1A0306),
                inverseOnSurface = Color(0xFFFFF0F1),
                error = Color(0xFFBA1A1A),
                onError = Color.White,
                errorContainer = Color(0xFFFFDAD6),
                onErrorContainer = Color(0xFF410002),
                outline = Color(0xFF8B2A35),
                outlineVariant = Color(0xFFC8A0A4),
                scrim = Color.Black,
                surfaceBright = Color(0xFFFFF8F8),
                surfaceContainer = Color(0xFFFFE8EA),
                surfaceContainerHigh = Color(0xFFFFDDE0),
                surfaceContainerHighest = Color(0xFFFFD2D6),
                surfaceContainerLow = Color(0xFFFFF4F5),
                surfaceContainerLowest = Color.White,
                surfaceDim = Color(0xFFFFE0E4),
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
        primary = CrimsonPrimary,
        onPrimary = CrimsonOnPrimary,
        primaryContainer = CrimsonPrimaryContainer,
        onPrimaryContainer = CrimsonOnPrimaryContainer,
        secondary = RubySecondary,
        onSecondary = RubyOnSecondary,
        secondaryContainer = RubySecondaryContainer,
        onSecondaryContainer = RubyOnSecondaryContainer,
        tertiary = CoralTertiary,
        onTertiary = CoralOnTertiary,
        tertiaryContainer = CoralTertiaryContainer,
        onTertiaryContainer = CoralOnTertiaryContainer,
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
        primary = CrimsonPrimary,
        onPrimary = CrimsonOnPrimary,
        primaryContainer = CrimsonPrimaryContainer,
        onPrimaryContainer = CrimsonOnPrimaryContainer,
        secondary = RubySecondary,
        onSecondary = RubyOnSecondary,
        secondaryContainer = RubySecondaryContainer,
        onSecondaryContainer = RubyOnSecondaryContainer,
        tertiary = CoralTertiary,
        onTertiary = CoralOnTertiary,
        tertiaryContainer = CoralTertiaryContainer,
        onTertiaryContainer = CoralOnTertiaryContainer,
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
     * Spitify Signature Dark Scheme built around a Crimson/Ruby red palette (#E53935).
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
            primary = CrimsonPrimary,
            onPrimary = CrimsonOnPrimary,
            primaryContainer = CrimsonPrimaryContainer,
            onPrimaryContainer = CrimsonOnPrimaryContainer,

            secondary = RubySecondary,
            onSecondary = RubyOnSecondary,
            secondaryContainer = RubySecondaryContainer,
            onSecondaryContainer = RubyOnSecondaryContainer,

            tertiary = CoralTertiary,
            onTertiary = CoralOnTertiary,
            tertiaryContainer = CoralTertiaryContainer,
            onTertiaryContainer = CoralOnTertiaryContainer,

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
            surfaceContainerLow = surfaceLowCol,
            surfaceContainerLowest = surfaceLowestCol,
            surfaceVariant = if (amoled) AmoledSurfaceVariant else DarkSurfaceVariant,
            onSurfaceVariant = Color(0xFFFFB3BD),

            outline = Color(0xFF8B2A35),
            outlineVariant = Color(0xFF5C1A20),

            inverseSurface = Color.White,
            inverseOnSurface = DarkBackground,
            inversePrimary = CrimsonPrimaryContainer,
            scrim = Color.Black,
        )
    }

    /**
     * Spitify Signature Light Scheme built around a Crimson/Ruby red palette (#E53935).
     */
    fun buildSpitifyLightScheme(@Suppress("UNUSED_PARAMETER") liquidGlass: Boolean = false): ColorScheme {
        return lightColorScheme(
            primary = Color(0xFFC62828),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDADF),
            onPrimaryContainer = Color(0xFF3D060C),

            secondary = Color(0xFFB71C1C),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFFFE0E4),
            onSecondaryContainer = Color(0xFF2D0005),

            tertiary = Color(0xFFD4405A),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFFFE8EC),
            onTertiaryContainer = Color(0xFF2D0005),

            error = Color(0xFFBA1A1A),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            onError = Color.White,

            background = Color(0xFFFFF0F1),
            onBackground = Color(0xFF1A0306),
            surface = Color(0xFFFFF0F1),
            onSurface = Color(0xFF1A0306),
            surfaceContainer = Color(0xFFE8E0E1),
            surfaceContainerHigh = Color(0xFFDCD0D2),
            surfaceContainerHighest = Color(0xFFD0C4C6),
            surfaceContainerLow = Color(0xFFF0E8E9),
            surfaceContainerLowest = Color.White,
            surfaceVariant = Color(0xFFE8DCE0),
            onSurfaceVariant = Color(0xFF5C1A20),

            outline = Color(0xFF8B2A35),
            outlineVariant = Color(0xFFB8A0A4),

            inverseSurface = Color(0xFF1A0306),
            inverseOnSurface = Color(0xFFFFF0F1),
            inversePrimary = CrimsonPrimary,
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