package com.jeremysu0818.orbis.domain.format

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Currency handling: minor-unit storage, locale-aware formatting and robust
 * parsing of user/CSV input. Pure JVM code (java.text/java.math).
 */
object Money {

    const val MAX_MINOR = 10_000_000_000L * 1000 // 10^13 minor units guard

    fun exponentFor(currencyCode: String): Int = try {
        val digits = Currency.getInstance(currencyCode).defaultFractionDigits
        if (digits in 0..4) digits else 2
    } catch (e: IllegalArgumentException) {
        2
    }

    fun toBigDecimal(minor: Long, exponent: Int): BigDecimal =
        BigDecimal(minor).movePointLeft(exponent)

    fun format(
        minor: Long,
        currencyCode: String,
        locale: Locale,
        showSymbol: Boolean = true,
    ): String {
        val exponent = exponentFor(currencyCode)
        val nf: NumberFormat = if (showSymbol) {
            NumberFormat.getCurrencyInstance(locale).apply {
                currency = Currency.getInstance(currencyCode)
                maximumFractionDigits = exponent
                minimumFractionDigits = exponent
            }
        } else {
            NumberFormat.getNumberInstance(locale).apply {
                maximumFractionDigits = exponent
                minimumFractionDigits = exponent
            }
        }
        return nf.format(toBigDecimal(minor, exponent))
    }

    /**
     * Parses a user-typed or CSV amount into minor units.
     *
     * Deterministic, locale-aware separator normalization:
     *  - currency symbols, letters and space-like characters are stripped;
     *  - when both ',' and '.' appear, the last one is the decimal separator;
     *  - a single separator that differs from the locale decimal separator is
     *    treated as decimal when followed by 1-2 digits (e.g. "12,50"), and
     *    as grouping otherwise (e.g. "1,234");
     *  - negative values are returned as-is; callers decide validity.
     *
     * Returns null when the input cannot be interpreted.
     */
    fun parse(input: String, currencyCode: String, locale: Locale): Long? {
        val exponent = exponentFor(currencyCode)
        val cleaned = sanitize(input)
        if (cleaned.isEmpty()) return null
        val normalized = normalize(cleaned, locale) ?: return null
        val value = try {
            BigDecimal(normalized)
        } catch (e: NumberFormatException) {
            return null
        }
        return toMinor(value, exponent)
    }

    private fun sanitize(input: String): String {
        val sb = StringBuilder()
        var seenDigit = false
        for (ch in input) {
            when {
                ch.isDigit() -> {
                    sb.append(ch)
                    seenDigit = true
                }
                ch == '-' && !seenDigit -> sb.append('-')
                ch == '+' && !seenDigit -> { /* leading plus is a no-op */ }
                ch == ',' || ch == '.' -> sb.append(ch)
                ch.isWhitespace() || ch == '\u00A0' || ch == '\u2009' || ch == '\u202F' -> { }
                else -> { /* currency symbols and other letters are dropped */ }
            }
        }
        return sb.toString().trimEnd(',', '.').trim()
    }

    private fun normalize(cleaned: String, locale: Locale): String? {
        val symbols = DecimalFormatSymbols.getInstance(locale)
        val localeDec = symbols.decimalSeparator.toString()
        val body = cleaned.removePrefix("+").removePrefix("-")
        val sign = if (cleaned.startsWith("-")) "-" else ""
        val hasDot = body.contains('.')
        val hasComma = body.contains(',')

        val decimalChar: Char?
        val groupingChar: Char?
        when {
            hasDot && hasComma -> {
                // The separator appearing last is the decimal separator.
                if (body.lastIndexOf('.') > body.lastIndexOf(',')) {
                    decimalChar = '.'
                    groupingChar = ','
                } else {
                    decimalChar = ','
                    groupingChar = '.'
                }
            }
            hasDot -> {
                val count = body.count { it == '.' }
                if (localeDec == ".") {
                    if (count > 1) return null // e.g. "1.2.3" is ambiguous/invalid
                    decimalChar = '.'
                    groupingChar = null
                } else {
                    decimalChar = null // dot is a grouping separator here
                    groupingChar = '.'
                }
            }
            hasComma -> {
                val count = body.count { it == ',' }
                val digitsAfter = body.length - body.lastIndexOf(',') - 1
                if (localeDec == ",") {
                    if (count > 1) return null
                    decimalChar = ','
                    groupingChar = null
                } else {
                    // Comma is not the locale decimal separator: a single comma
                    // followed by 1-2 digits is almost certainly a decimal comma.
                    if (count == 1 && digitsAfter in 1..2) {
                        decimalChar = ','
                        groupingChar = null
                    } else {
                        decimalChar = null
                        groupingChar = ','
                    }
                }
            }
            else -> {
                decimalChar = null
                groupingChar = null
            }
        }

        val sb = StringBuilder()
        for (ch in body) {
            when (ch) {
                groupingChar -> { /* drop grouping separators */ }
                decimalChar -> sb.append('.')
                else -> sb.append(ch)
            }
        }
        // Drop any remaining separator that was neither (cannot happen) and
        // rebuild with sign.
        val normalized = sign + sb
        if (normalized.isBlank() || normalized == "-" || normalized == "+") return null
        return normalized
    }

    private fun toMinor(value: BigDecimal, exponent: Int): Long? {
        if (value.abs() > BigDecimal(MAX_MINOR)) return null
        val minor = value.movePointRight(exponent).setScale(0, RoundingMode.HALF_UP)
        return if (minor.abs() > BigDecimal(MAX_MINOR)) null else minor.toLong()
    }
}
