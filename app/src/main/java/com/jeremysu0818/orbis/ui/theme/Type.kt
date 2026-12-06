package com.jeremysu0818.orbis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.jeremysu0818.orbis.R

/**
 * Orbis type system.
 *
 * Two bundled variable faces (both OFL, licenses shipped in `res/raw`):
 *  - **Fraunces** (warm editorial serif) carries the page-level voice:
 *    Display, Headline and Title Large plus their emphasized counterparts,
 *    so app-bar titles and the home hero month read like an almanac header.
 *  - **Google Sans Flex** carries every plain-text style (Title Medium/Small,
 *    Body, Label) at default axes, plus all money numerals.
 *
 * Every style uses tabular figures so amount columns align; the hero and
 * amount-input voices additionally narrow the width axis for a tall,
 * ledger-like numeral.
 */

private const val FRAUNCES_SOFT = 50f
private const val FRAUNCES_WONK = 0f

/** Fixed-axis voice of a bundled variable font: weight + optical size + axes. */
internal fun TextStyle.voice(
    fontRes: Int,
    weight: Int,
    vararg axes: FontVariation.Setting,
): TextStyle = copy(
    fontFamily = FontFamily(
        Font(
            resId = fontRes,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.opticalSizing(fontSize),
                *axes,
            ),
        ),
    ),
    fontWeight = FontWeight(weight),
)

/** Tabular figures for anything that can carry data. */
private fun TextStyle.tnum(): TextStyle = copy(fontFeatureSettings = "tnum")

private val frauncesAxes = arrayOf(
    FontVariation.Setting("SOFT", FRAUNCES_SOFT),
    FontVariation.Setting("WONK", FRAUNCES_WONK),
)

private val base = Typography()

val OrbisTypography: Typography = base.copy(
    // Editorial serif voice: page titles and the hero month.
    displayLarge = base.displayLarge.voice(R.font.fraunces, 600, *frauncesAxes).tnum(),
    displayMedium = base.displayMedium.voice(R.font.fraunces, 600, *frauncesAxes).tnum(),
    displaySmall = base.displaySmall.voice(R.font.fraunces, 600, *frauncesAxes).tnum(),
    headlineLarge = base.headlineLarge.voice(R.font.fraunces, 600, *frauncesAxes).tnum(),
    headlineMedium = base.headlineMedium.voice(R.font.fraunces, 600, *frauncesAxes).tnum(),
    headlineSmall = base.headlineSmall.voice(R.font.fraunces, 600, *frauncesAxes).tnum(),
    titleLarge = base.titleLarge.voice(R.font.fraunces, 600, *frauncesAxes).tnum(),
    displayLargeEmphasized = base.displayLargeEmphasized.voice(R.font.fraunces, 700, *frauncesAxes).tnum(),
    displayMediumEmphasized = base.displayMediumEmphasized.voice(R.font.fraunces, 700, *frauncesAxes).tnum(),
    displaySmallEmphasized = base.displaySmallEmphasized.voice(R.font.fraunces, 700, *frauncesAxes).tnum(),
    headlineLargeEmphasized = base.headlineLargeEmphasized.voice(R.font.fraunces, 700, *frauncesAxes).tnum(),
    headlineMediumEmphasized = base.headlineMediumEmphasized.voice(R.font.fraunces, 700, *frauncesAxes).tnum(),
    headlineSmallEmphasized = base.headlineSmallEmphasized.voice(R.font.fraunces, 700, *frauncesAxes).tnum(),
    titleLargeEmphasized = base.titleLargeEmphasized.voice(R.font.fraunces, 700, *frauncesAxes).tnum(),
    // Plain-text voice: Google Sans Flex, default axes.
    titleMedium = base.titleMedium.voice(R.font.google_sans_flex, 500).tnum(),
    titleMediumEmphasized = base.titleMediumEmphasized.voice(R.font.google_sans_flex, 600).tnum(),
    titleSmall = base.titleSmall.voice(R.font.google_sans_flex, 500).tnum(),
    titleSmallEmphasized = base.titleSmallEmphasized.voice(R.font.google_sans_flex, 600).tnum(),
    bodyLarge = base.bodyLarge.voice(R.font.google_sans_flex, 400).tnum(),
    bodyLargeEmphasized = base.bodyLargeEmphasized.voice(R.font.google_sans_flex, 500).tnum(),
    bodyMedium = base.bodyMedium.voice(R.font.google_sans_flex, 400).tnum(),
    bodyMediumEmphasized = base.bodyMediumEmphasized.voice(R.font.google_sans_flex, 500).tnum(),
    bodySmall = base.bodySmall.voice(R.font.google_sans_flex, 400).tnum(),
    labelLarge = base.labelLarge.voice(R.font.google_sans_flex, 500).tnum(),
    labelLargeEmphasized = base.labelLargeEmphasized.voice(R.font.google_sans_flex, 600).tnum(),
    labelMedium = base.labelMedium.voice(R.font.google_sans_flex, 500).tnum(),
    labelMediumEmphasized = base.labelMediumEmphasized.voice(R.font.google_sans_flex, 600).tnum(),
    labelSmall = base.labelSmall.voice(R.font.google_sans_flex, 500).tnum(),
    labelSmallEmphasized = base.labelSmallEmphasized.voice(R.font.google_sans_flex, 600).tnum(),
)

/**
 * The hero money numeral: tall, narrow, heavy. Used once per screen (home
 * balance); everything else steps down to [moneyStyle].
 */
@Composable
fun heroMoneyStyle(): TextStyle = MaterialTheme.typography.displayMedium
    .voice(R.font.google_sans_flex, 700, FontVariation.width(85f))

/** Money readouts at card/row scale (metrics, amounts, totals). */
@Composable
fun moneyStyle(style: TextStyle = MaterialTheme.typography.titleMedium): TextStyle =
    style.voice(R.font.google_sans_flex, 600)

/** The borderless amount input inside the add/edit sheet. */
@Composable
fun amountInputStyle(): TextStyle = MaterialTheme.typography.displaySmall
    .voice(R.font.google_sans_flex, 700, FontVariation.width(90f))