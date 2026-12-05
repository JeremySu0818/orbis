package com.jeremysu0818.orbis.domain.color

/**
 * Brand color system for Orbis, built strictly on Material 3 color roles.
 *
 * All colors are generated from six tonal palettes (primary, secondary,
 * tertiary, error, neutral, neutral-variant) using M3 tone numbers mapped
 * through [ColorMath] (OKLCH with gamut mapping). Role assignments follow the
 * Material color system:
 *  - light: primary tone 40 on surface tone 98, containers tone 90 with
 *    on-container tone 10
 *  - dark: primary tone 80 on surface tone 11, containers tone 30 with
 *    on-container tone 90
 *
 * Every text-bearing role pair is contrast-verified in unit tests
 * (WCAG >= 4.5 for body text, >= 3.0 for large/UI elements).
 */
data class SchemeColors(
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val inversePrimary: Int,
    val secondary: Int,
    val onSecondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val tertiary: Int,
    val onTertiary: Int,
    val tertiaryContainer: Int,
    val onTertiaryContainer: Int,
    val background: Int,
    val onBackground: Int,
    val surface: Int,
    val onSurface: Int,
    val surfaceVariant: Int,
    val onSurfaceVariant: Int,
    val surfaceTint: Int,
    val inverseSurface: Int,
    val inverseOnSurface: Int,
    val error: Int,
    val onError: Int,
    val errorContainer: Int,
    val onErrorContainer: Int,
    val outline: Int,
    val outlineVariant: Int,
    val scrim: Int,
    val surfaceBright: Int,
    val surfaceDim: Int,
    val surfaceContainer: Int,
    val surfaceContainerHigh: Int,
    val surfaceContainerHighest: Int,
    val surfaceContainerLow: Int,
    val surfaceContainerLowest: Int,
    val primaryFixed: Int,
    val primaryFixedDim: Int,
    val onPrimaryFixed: Int,
    val onPrimaryFixedVariant: Int,
    val secondaryFixed: Int,
    val secondaryFixedDim: Int,
    val onSecondaryFixed: Int,
    val onSecondaryFixedVariant: Int,
    val tertiaryFixed: Int,
    val tertiaryFixedDim: Int,
    val onTertiaryFixed: Int,
    val onTertiaryFixedVariant: Int,
)

object BrandScheme {

    // Brand seed: deep teal (hue 195).
    private val PRIMARY = TonalPalette(hue = 195.0, chroma = 0.095)
    private val SECONDARY = TonalPalette(hue = 195.0, chroma = 0.038)
    private val TERTIARY = TonalPalette(hue = 265.0, chroma = 0.058)
    private val ERROR = TonalPalette(hue = 27.0, chroma = 0.16)
    private val NEUTRAL = TonalPalette(hue = 195.0, chroma = 0.008)
    private val NEUTRAL_VARIANT = TonalPalette(hue = 190.0, chroma = 0.018)

    private val SCRIM = 0xFF000000.toInt()

    fun light(): SchemeColors = SchemeColors(
        primary = PRIMARY.color(40),
        onPrimary = PRIMARY.color(100),
        primaryContainer = PRIMARY.color(90),
        onPrimaryContainer = PRIMARY.color(10),
        inversePrimary = PRIMARY.color(80),
        secondary = SECONDARY.color(40),
        onSecondary = SECONDARY.color(100),
        secondaryContainer = SECONDARY.color(90),
        onSecondaryContainer = SECONDARY.color(10),
        tertiary = TERTIARY.color(40),
        onTertiary = TERTIARY.color(100),
        tertiaryContainer = TERTIARY.color(90),
        onTertiaryContainer = TERTIARY.color(10),
        background = NEUTRAL.color(98),
        onBackground = NEUTRAL.color(13),
        surface = NEUTRAL.color(98),
        onSurface = NEUTRAL.color(13),
        surfaceVariant = NEUTRAL_VARIANT.color(90),
        onSurfaceVariant = NEUTRAL_VARIANT.color(30),
        surfaceTint = PRIMARY.color(40),
        inverseSurface = NEUTRAL.color(20),
        inverseOnSurface = NEUTRAL.color(95),
        error = ERROR.color(40),
        onError = ERROR.color(100),
        errorContainer = ERROR.color(90),
        onErrorContainer = ERROR.color(15),
        outline = NEUTRAL_VARIANT.color(50),
        outlineVariant = NEUTRAL_VARIANT.color(80),
        scrim = SCRIM,
        surfaceBright = NEUTRAL.color(99),
        surfaceDim = NEUTRAL.color(87),
        surfaceContainer = NEUTRAL.color(94),
        surfaceContainerHigh = NEUTRAL.color(92),
        surfaceContainerHighest = NEUTRAL.color(90),
        surfaceContainerLow = NEUTRAL.color(96),
        surfaceContainerLowest = NEUTRAL.color(100),
        // Fixed tones are theme-independent in the Material color system.
        primaryFixed = PRIMARY.color(90),
        primaryFixedDim = PRIMARY.color(80),
        onPrimaryFixed = PRIMARY.color(10),
        onPrimaryFixedVariant = PRIMARY.color(30),
        secondaryFixed = SECONDARY.color(90),
        secondaryFixedDim = SECONDARY.color(80),
        onSecondaryFixed = SECONDARY.color(10),
        onSecondaryFixedVariant = SECONDARY.color(30),
        tertiaryFixed = TERTIARY.color(90),
        tertiaryFixedDim = TERTIARY.color(80),
        onTertiaryFixed = TERTIARY.color(10),
        onTertiaryFixedVariant = TERTIARY.color(30),
    )

    fun dark(): SchemeColors = SchemeColors(
        primary = PRIMARY.color(80),
        onPrimary = PRIMARY.color(20),
        primaryContainer = PRIMARY.color(30),
        onPrimaryContainer = PRIMARY.color(90),
        inversePrimary = PRIMARY.color(40),
        secondary = SECONDARY.color(80),
        onSecondary = SECONDARY.color(20),
        secondaryContainer = SECONDARY.color(30),
        onSecondaryContainer = SECONDARY.color(90),
        tertiary = TERTIARY.color(80),
        onTertiary = TERTIARY.color(20),
        tertiaryContainer = TERTIARY.color(30),
        onTertiaryContainer = TERTIARY.color(90),
        background = NEUTRAL.color(11),
        onBackground = NEUTRAL.color(90),
        surface = NEUTRAL.color(11),
        onSurface = NEUTRAL.color(90),
        surfaceVariant = NEUTRAL_VARIANT.color(30),
        onSurfaceVariant = NEUTRAL_VARIANT.color(80),
        surfaceTint = PRIMARY.color(80),
        inverseSurface = NEUTRAL.color(90),
        inverseOnSurface = NEUTRAL.color(15),
        error = ERROR.color(80),
        onError = ERROR.color(20),
        errorContainer = ERROR.color(30),
        onErrorContainer = ERROR.color(90),
        outline = NEUTRAL_VARIANT.color(60),
        outlineVariant = NEUTRAL_VARIANT.color(30),
        scrim = SCRIM,
        surfaceBright = NEUTRAL.color(16),
        surfaceDim = NEUTRAL.color(6),
        surfaceContainer = NEUTRAL.color(17),
        surfaceContainerHigh = NEUTRAL.color(22),
        surfaceContainerHighest = NEUTRAL.color(27),
        surfaceContainerLow = NEUTRAL.color(13),
        surfaceContainerLowest = NEUTRAL.color(4),
        primaryFixed = PRIMARY.color(90),
        primaryFixedDim = PRIMARY.color(80),
        onPrimaryFixed = PRIMARY.color(10),
        onPrimaryFixedVariant = PRIMARY.color(30),
        secondaryFixed = SECONDARY.color(90),
        secondaryFixedDim = SECONDARY.color(80),
        onSecondaryFixed = SECONDARY.color(10),
        onSecondaryFixedVariant = SECONDARY.color(30),
        tertiaryFixed = TERTIARY.color(90),
        tertiaryFixedDim = TERTIARY.color(80),
        onTertiaryFixed = TERTIARY.color(10),
        onTertiaryFixedVariant = TERTIARY.color(30),
    )

    /**
     * Category accent colors (data-visualization accents derived from M3
     * tones so they stay harmonious with the brand palette).
     */
    object CategoryAccents {
        /** Chip/container background behind a category icon. */
        fun container(colorIndex: Int, dark: Boolean): Int =
            CategoryPalette.accent(colorIndex, if (dark) 30 else 90)

        /** Icon/text color on top of [container]. */
        fun content(colorIndex: Int, dark: Boolean): Int =
            CategoryPalette.accent(colorIndex, if (dark) 90 else 20)

        /** Chart segment color (verified >= 3:1 against both surfaces). */
        fun chart(colorIndex: Int, dark: Boolean): Int =
            CategoryPalette.accent(colorIndex, if (dark) 65 else 45)
    }
}
