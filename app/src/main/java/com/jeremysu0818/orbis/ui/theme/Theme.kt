package com.jeremysu0818.orbis.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color as AwtColor
import androidx.compose.ui.platform.LocalContext
import com.jeremysu0818.orbis.domain.color.BrandScheme
import com.jeremysu0818.orbis.domain.color.CategoryPalette
import com.jeremysu0818.orbis.domain.color.SchemeColors

/** True when the active theme is dark (set by [OrbisTheme]). */
val LocalDarkTheme = staticCompositionLocalOf { false }

/**
 * Maps the brand [SchemeColors] (all 48 Material color roles) onto the
 * platform [ColorScheme] so every M3 component picks up the brand palette.
 */
fun SchemeColors.toColorScheme(): ColorScheme = ColorScheme(
    primary = primary.toComposeColor(),
    onPrimary = onPrimary.toComposeColor(),
    primaryContainer = primaryContainer.toComposeColor(),
    onPrimaryContainer = onPrimaryContainer.toComposeColor(),
    inversePrimary = inversePrimary.toComposeColor(),
    secondary = secondary.toComposeColor(),
    onSecondary = onSecondary.toComposeColor(),
    secondaryContainer = secondaryContainer.toComposeColor(),
    onSecondaryContainer = onSecondaryContainer.toComposeColor(),
    tertiary = tertiary.toComposeColor(),
    onTertiary = onTertiary.toComposeColor(),
    tertiaryContainer = tertiaryContainer.toComposeColor(),
    onTertiaryContainer = onTertiaryContainer.toComposeColor(),
    error = error.toComposeColor(),
    onError = onError.toComposeColor(),
    errorContainer = errorContainer.toComposeColor(),
    onErrorContainer = onErrorContainer.toComposeColor(),
    background = background.toComposeColor(),
    onBackground = onBackground.toComposeColor(),
    surface = surface.toComposeColor(),
    onSurface = onSurface.toComposeColor(),
    surfaceVariant = surfaceVariant.toComposeColor(),
    onSurfaceVariant = onSurfaceVariant.toComposeColor(),
    surfaceTint = surfaceTint.toComposeColor(),
    inverseSurface = inverseSurface.toComposeColor(),
    inverseOnSurface = inverseOnSurface.toComposeColor(),
    outline = outline.toComposeColor(),
    outlineVariant = outlineVariant.toComposeColor(),
    scrim = scrim.toComposeColor(),
    surfaceBright = surfaceBright.toComposeColor(),
    surfaceDim = surfaceDim.toComposeColor(),
    surfaceContainer = surfaceContainer.toComposeColor(),
    surfaceContainerHigh = surfaceContainerHigh.toComposeColor(),
    surfaceContainerHighest = surfaceContainerHighest.toComposeColor(),
    surfaceContainerLow = surfaceContainerLow.toComposeColor(),
    surfaceContainerLowest = surfaceContainerLowest.toComposeColor(),
    primaryFixed = primaryFixed.toComposeColor(),
    primaryFixedDim = primaryFixedDim.toComposeColor(),
    onPrimaryFixed = onPrimaryFixed.toComposeColor(),
    onPrimaryFixedVariant = onPrimaryFixedVariant.toComposeColor(),
    secondaryFixed = secondaryFixed.toComposeColor(),
    secondaryFixedDim = secondaryFixedDim.toComposeColor(),
    onSecondaryFixed = onSecondaryFixed.toComposeColor(),
    onSecondaryFixedVariant = onSecondaryFixedVariant.toComposeColor(),
    tertiaryFixed = tertiaryFixed.toComposeColor(),
    tertiaryFixedDim = tertiaryFixedDim.toComposeColor(),
    onTertiaryFixed = onTertiaryFixed.toComposeColor(),
    onTertiaryFixedVariant = onTertiaryFixedVariant.toComposeColor(),
)

private fun Int.toComposeColor(): androidx.compose.ui.graphics.Color =
    AwtColor(this)

/**
 * Orbis theme: Material 3 Expressive with the brand color system,
 * optional platform dynamic color (Android 12+) and light/dark support.
 */
@Composable
fun OrbisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> BrandScheme.dark().toColorScheme()
        else -> BrandScheme.light().toColorScheme()
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            typography = OrbisTypography,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}

// ---------------------------------------------------------------------------
// Category accent colors (data-visualization palette on M3 tones)
// ---------------------------------------------------------------------------

/** Container color behind a category icon (tone 90 light / 30 dark). */
@Composable
fun categoryContainerColor(colorKey: String): androidx.compose.ui.graphics.Color {
    val dark = LocalDarkTheme.current
    return BrandScheme.CategoryAccents
        .container(CategoryPalette.indexForKey(colorKey), dark)
        .toComposeColor()
}

/** Icon/text color on top of [categoryContainerColor] (tone 20 light / 90 dark). */
@Composable
fun categoryContentColor(colorKey: String): androidx.compose.ui.graphics.Color {
    val dark = LocalDarkTheme.current
    return BrandScheme.CategoryAccents
        .content(CategoryPalette.indexForKey(colorKey), dark)
        .toComposeColor()
}

/** Chart segment color for a category (tone 45 light / 65 dark). */
@Composable
fun categoryChartColor(colorKey: String): androidx.compose.ui.graphics.Color {
    val dark = LocalDarkTheme.current
    return BrandScheme.CategoryAccents
        .chart(CategoryPalette.indexForKey(colorKey), dark)
        .toComposeColor()
}

/** All 10 categorical chart hues at chart tone, for color pickers. */
@Composable
fun categoryPaletteSwatches(): List<androidx.compose.ui.graphics.Color> {
    val dark = LocalDarkTheme.current
    val tone = if (dark) 65 else 45
    return (0 until CategoryPalette.HUES.size).map { i ->
        CategoryPalette.accent(i, tone).toComposeColor()
    }
}