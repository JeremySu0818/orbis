package com.jeremysu0818.orbis.domain.color

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure color mathematics used to build Material 3 compliant tonal palettes
 * without any runtime dependency on Android graphics:
 *
 *  - M3 "tone" (HCT-style lightness, approximated with CIE L*) is mapped to
 *    OKLab L so tone numbers behave like the Material color system.
 *  - OKLCH -> linear sRGB conversion with chroma-reduction gamut mapping.
 *  - WCAG 2.1 relative luminance / contrast ratio for accessibility checks.
 */
object ColorMath {

    // ---------- tone -> OKLab L ----------

    /**
     * Maps an M3 tone (0..100, HCT-like lightness ≈ CIE L*) to OKLab L.
     * CIE Y from L*: Y = L* / 903.2962962 for L* <= 8, else ((L*+16)/116)^3.
     * OKLab L = cbrt(Y).
     */
    fun toneToOkLabL(tone: Double): Double {
        val t = tone.coerceIn(0.0, 100.0)
        val y = if (t <= 8.0) t / 903.2962962 else ((t + 16.0) / 116.0).pow(3.0)
        return Math.cbrt(y)
    }

    // ---------- OKLCH -> sRGB ----------

    private fun cbrt(x: Double): Double =
        if (x >= 0) Math.cbrt(x) else -Math.cbrt(-x)

    /** Converts OKLCH (L 0..1, C >= 0, H degrees) to an sRGB-packed ARGB int. */
    fun oklchToArgb(l: Double, c: Double, hDegrees: Double): Int {
        val h = Math.toRadians(hDegrees)
        val a = c * cos(h)
        val b = c * sin(h)
        return oklabToArgb(l, a, b)
    }

    fun oklabToArgb(l: Double, a: Double, b: Double): Int {
        val l_ = l + 0.3963377774 * a + 0.2158037573 * b
        val m_ = l - 0.1055613458 * a - 0.0638541728 * b
        val s_ = l - 0.0894841775 * a - 1.2914855480 * b
        val lr = l_ * l_ * l_
        val mg = m_ * m_ * m_
        val sb = s_ * s_ * s_
        val (r, g, bl) = lmsToLinearSrgb(lr, mg, sb)
        return packSrgb(linearToSrgbGamma(r), linearToSrgbGamma(g), linearToSrgbGamma(bl))
    }

    /**
     * Converts OKLCH to sRGB with gamut mapping: chroma is reduced (binary
     * search) until the color fits inside the sRGB cube, preserving lightness
     * and hue.
     */
    fun oklchToArgbGamutMapped(l: Double, chroma: Double, hDegrees: Double): Int {
        if (chroma <= 0.0) return oklchToArgb(l, 0.0, hDegrees)
        var lo = 0.0
        var hi = 1.0
        var best = oklchToArgb(l, 0.0, hDegrees)
        var scale = 1.0
        if (isLinearInGamut(l, chroma, hDegrees)) {
            return oklchToArgb(l, chroma, hDegrees)
        }
        repeat(18) {
            scale = (lo + hi) / 2.0
            if (isLinearInGamut(l, chroma * scale, hDegrees)) {
                lo = scale
                best = oklchToArgb(l, chroma * scale, hDegrees)
            } else {
                hi = scale
            }
        }
        return best
    }

    private fun isLinearInGamut(l: Double, c: Double, hDegrees: Double): Boolean {
        val h = Math.toRadians(hDegrees)
        val a = c * cos(h)
        val b = c * sin(h)
        val l_ = l + 0.3963377774 * a + 0.2158037573 * b
        val m_ = l - 0.1055613458 * a - 0.0638541728 * b
        val s_ = l - 0.0894841775 * a - 1.2914855480 * b
        val lr = l_ * l_ * l_
        val mg = m_ * m_ * m_
        val sb = s_ * s_ * s_
        val (r, g, bl) = lmsToLinearSrgb(lr, mg, sb)
        val eps = 0.0005
        return r >= -eps && r <= 1.0 + eps &&
            g >= -eps && g <= 1.0 + eps &&
            bl >= -eps && bl <= 1.0 + eps
    }

    private fun lmsToLinearSrgb(l: Double, m: Double, s: Double): Triple<Double, Double, Double> {
        val r = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
        val g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
        val b = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
        return Triple(r, g, b)
    }

    private fun linearToSrgbGamma(c: Double): Double {
        val v = if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1.0 / 2.4) - 0.055
        return v.coerceIn(0.0, 1.0)
    }

    private fun srgbGammaToLinear(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    fun packSrgb(r: Double, g: Double, b: Double): Int {
        fun to255(v: Double) = (v.coerceIn(0.0, 1.0) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        val ri = to255(r)
        val gi = to255(g)
        val bi = to255(b)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    fun unpackR(argb: Int): Int = (argb shr 16) and 0xFF
    fun unpackG(argb: Int): Int = (argb shr 8) and 0xFF
    fun unpackB(argb: Int): Int = argb and 0xFF

    // ---------- WCAG contrast ----------

    /** WCAG 2.1 relative luminance of an sRGB-packed ARGB color. */
    fun relativeLuminance(argb: Int): Double {
        val r = srgbGammaToLinear(unpackR(argb) / 255.0)
        val g = srgbGammaToLinear(unpackG(argb) / 255.0)
        val b = srgbGammaToLinear(unpackB(argb) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /** WCAG 2.1 contrast ratio between two colors (1..21). */
    fun contrastRatio(c1: Int, c2: Int): Double {
        val l1 = relativeLuminance(c1)
        val l2 = relativeLuminance(c2)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}

/**
 * A Material-style tonal palette: constant hue with a chroma profile that is
 * reduced near black and white (like HCT palettes), rendered through
 * [ColorMath.oklchToArgbGamutMapped].
 */
class TonalPalette(
    val hue: Double,
    val chroma: Double,
) {
    /** tone: 0..100 M3-style tone. */
    fun color(tone: Int): Int {
        val t = tone.coerceIn(0, 100)
        val c = chromaAt(t.toDouble())
        val l = ColorMath.toneToOkLabL(t.toDouble())
        return ColorMath.oklchToArgbGamutMapped(l, c, hue)
    }

    private fun chromaAt(t: Double): Double {
        val edge = when {
            t <= 12.0 -> 0.30 + 0.70 * (t / 12.0)
            t >= 92.0 -> 0.30 + 0.70 * ((100.0 - t) / 8.0)
            else -> 1.0
        }
        return chroma * edge
    }
}

/** Categorical palette for charts and category accents, built on M3 tones. */
object CategoryPalette {

    /** Ten perceptually distinct hues used across the app. */
    val HUES = doubleArrayOf(
        197.0, // teal (brand primary)
        152.0, // green
        262.0, // violet
        25.0,  // orange
        330.0, // pink
        225.0, // blue
        85.0,  // olive
        292.0, // purple
        48.0,  // amber
        2.0,   // red
    )

    /**
     * Accent color for a categorical key at the given M3 tone.
     * [colorIndex] selects the hue deterministically.
     */
    fun accent(colorIndex: Int, tone: Int, chroma: Double = 0.11): Int {
        val hue = HUES[((colorIndex % HUES.size) + HUES.size) % HUES.size]
        return TonalPalette(hue, chroma).color(tone)
    }

    /** Stable index for a color key string (FNV-1a). */
    fun indexForKey(key: String): Int {
        // Canonical keys are the palette indices written by the category
        // color picker ("0".."N-1"). Resolve them directly so the swatch the
        // user picked in the editor is exactly the color the category,
        // legend and chart later render. Non-numeric keys (legacy imports,
        // hand-edited backups) keep the stable FNV-1a hash.
        val direct = key.toIntOrNull()
        if (direct != null && direct in HUES.indices) return direct
        var h = 0x811C9DC5.toInt()
        for (ch in key) {
            h = h xor ch.code
            h = h * 0x01000193
        }
        return abs(h)
    }
}
