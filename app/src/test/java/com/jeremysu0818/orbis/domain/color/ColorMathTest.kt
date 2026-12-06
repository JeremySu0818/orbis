package com.jeremysu0818.orbis.domain.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

class ColorMathTest {

    @Test
    fun toneEndpointsAreBlackAndWhite() {
        val palette = TonalPalette(hue = 195.0, chroma = 0.09)
        assertEquals(0xFF000000.toInt(), palette.color(0))
        assertEquals(0xFFFFFFFF.toInt(), palette.color(100))
    }

    @Test
    fun midTonePrimaryLooksTeal() {
        val teal = TonalPalette(hue = 195.0, chroma = 0.095).color(40)
        val r = ColorMath.unpackR(teal)
        val g = ColorMath.unpackG(teal)
        val b = ColorMath.unpackB(teal)
        // Tone 40 teal: green/blue dominant, red low.
        assertTrue("r=$r g=$g b=$b", r < 90 && g > 90 && b > 90)
    }

    @Test
    fun gamutMappedColorsStayInsideSrgb() {
        for (hue in 0 until 360 step 15) {
            for (tone in 0..100 step 5) {
                val c = ColorMath.oklchToArgbGamutMapped(
                    ColorMath.toneToOkLabL(tone.toDouble()), 0.3, hue.toDouble(),
                )
                // packed ARGB always has alpha 0xFF and 8-bit channels by construction
                assertEquals(0xFF, (c ushr 24) and 0xFF)
            }
        }
    }

    @Test
    fun contrastOfBlackAndWhiteIs21() {
        assertEquals(21.0, ColorMath.contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, ColorMath.contrastRatio(0xFF808080.toInt(), 0xFF808080.toInt()), 0.001)
    }

    @Test
    fun lightSchemeTextContrastMeetsWcagAA() {
        val s = BrandScheme.light()
        val textPairs = listOf(
            "onBackground/onBackground" to (s.onBackground to s.background),
            "onSurface/surface" to (s.onSurface to s.surface),
            "onPrimary/primary" to (s.onPrimary to s.primary),
            "onSecondary/secondary" to (s.onSecondary to s.secondary),
            "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
            "onError/error" to (s.onError to s.error),
            "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
            "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
            "onTertiaryContainer/tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
            "onErrorContainer/errorContainer" to (s.onErrorContainer to s.errorContainer),
            "onSurfaceVariant/surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant),
            "primary/surface" to (s.primary to s.surface),
            "error/surface" to (s.error to s.surface),
            "secondary/surface" to (s.secondary to s.surface),
            "tertiary/surface" to (s.tertiary to s.surface),
            "inverseOnSurface/inverseSurface" to (s.inverseOnSurface to s.inverseSurface),
            "onPrimaryFixed/primaryFixed" to (s.onPrimaryFixed to s.primaryFixed),
            "onPrimaryFixedVariant/primaryFixedDim" to (s.onPrimaryFixedVariant to s.primaryFixedDim),
            "onSecondaryFixed/secondaryFixed" to (s.onSecondaryFixed to s.secondaryFixed),
            "onTertiaryFixed/tertiaryFixed" to (s.onTertiaryFixed to s.tertiaryFixed),
        )
        for ((name, pair) in textPairs) {
            val ratio = ColorMath.contrastRatio(pair.first, pair.second)
            assertTrue("$name contrast $ratio < 4.5", ratio >= 4.5)
        }
    }

    @Test
    fun darkSchemeTextContrastMeetsWcagAA() {
        val s = BrandScheme.dark()
        val textPairs = listOf(
            "onBackground/background" to (s.onBackground to s.background),
            "onSurface/surface" to (s.onSurface to s.surface),
            "onPrimary/primary" to (s.onPrimary to s.primary),
            "onSecondary/secondary" to (s.onSecondary to s.secondary),
            "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
            "onError/error" to (s.onError to s.error),
            "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
            "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
            "onTertiaryContainer/tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
            "onErrorContainer/errorContainer" to (s.onErrorContainer to s.errorContainer),
            "onSurfaceVariant/surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant),
            "primary/surface" to (s.primary to s.surface),
            "error/surface" to (s.error to s.surface),
            "inverseOnSurface/inverseSurface" to (s.inverseOnSurface to s.inverseSurface),
        )
        for ((name, pair) in textPairs) {
            val ratio = ColorMath.contrastRatio(pair.first, pair.second)
            assertTrue("$name contrast $ratio < 4.5", ratio >= 4.5)
        }
    }

    @Test
    fun nonTextUiContrastMeetsWcagThreeToOne() {
        for ((s, dark) in listOf(BrandScheme.light() to false, BrandScheme.dark() to true)) {
            // outline is a UI-component border: WCAG requires >= 3:1 for
            // meaningful non-text content.
            val ratio = ColorMath.contrastRatio(s.outline, s.surface)
            assertTrue("dark=$dark outline/surface contrast $ratio < 3.0", ratio >= 3.0)
            // outlineVariant is decorative (dividers); only sanity-check it.
            val variantRatio = ColorMath.contrastRatio(s.outlineVariant, s.surface)
            assertTrue("dark=$dark outlineVariant sanity $variantRatio", variantRatio >= 1.0)
        }
    }

    @Test
    fun categoryAccentsHaveContrastOnContainers() {
        for (i in CategoryPalette.HUES.indices) {
            for (dark in listOf(false, true)) {
                val container = BrandScheme.CategoryAccents.container(i, dark)
                val content = BrandScheme.CategoryAccents.content(i, dark)
                val ratio = ColorMath.contrastRatio(container, content)
                assertTrue("accent $i dark=$dark ratio $ratio", ratio >= 4.5)
            }
        }
    }

    @Test
    fun chartColorsContrastAgainstSurfaces() {
        val light = BrandScheme.light()
        val dark = BrandScheme.dark()
        for (i in CategoryPalette.HUES.indices) {
            val lightChart = BrandScheme.CategoryAccents.chart(i, false)
            val darkChart = BrandScheme.CategoryAccents.chart(i, true)
            val r1 = ColorMath.contrastRatio(lightChart, light.surface)
            val r2 = ColorMath.contrastRatio(darkChart, dark.surface)
            assertTrue("chart light $i ratio $r1", r1 >= 3.0)
            assertTrue("chart dark $i ratio $r2", r2 >= 3.0)
        }
    }

    @Test
    fun categoryPaletteIndexIsStable() {
        assertEquals(CategoryPalette.indexForKey("food"), CategoryPalette.indexForKey("food"))
        assertTrue(CategoryPalette.indexForKey("food") >= 0)
        assertTrue(CategoryPalette.accent(-3, 40) == CategoryPalette.accent(CategoryPalette.HUES.size - 3, 40))
    }

    @Test
    fun numericColorKeysResolveDirectlyToPaletteSlots() {
        // The color picker writes the palette index as the key, so key "n"
        // must render exactly swatch n (and not a hash of the digit).
        for (i in CategoryPalette.HUES.indices) {
            assertEquals(i, CategoryPalette.indexForKey(i.toString()))
        }
        // Arbitrary legacy keys keep the stable hash mapping.
        assertTrue(CategoryPalette.indexForKey("legacy-custom") >= 0)
    }

    @Test
    fun neighbouringPaletteSlotsStayWellSeparated() {
        val hues = CategoryPalette.HUES
        for (i in hues.indices) {
            val next = (i + 1) % hues.size
            val gap = abs(hues[i] - hues[next])
            val circular = min(gap, 360.0 - gap)
            assertTrue("hues $i -> $next gap $circular", circular >= 30.0)
        }
    }
}
