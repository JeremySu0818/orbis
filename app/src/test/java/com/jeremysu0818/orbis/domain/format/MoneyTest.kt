package com.jeremysu0818.orbis.domain.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class MoneyTest {

    @Test
    fun exponentPerCurrency() {
        assertEquals(0, Money.exponentFor("JPY"))
        assertEquals(0, Money.exponentFor("KRW"))
        assertEquals(2, Money.exponentFor("TWD"))
        assertEquals(2, Money.exponentFor("USD"))
        assertEquals(2, Money.exponentFor("EUR"))
        assertEquals(2, Money.exponentFor("ZZZ")) // unknown fallback
    }

    @Test
    fun formatUsd() {
        val out = Money.format(123_456L, "USD", Locale.US)
        assertEquals("$1,234.56", out)
    }

    @Test
    fun formatTwdZhTw() {
        val out = Money.format(123_456L, "TWD", Locale.TAIWAN)
        // zh-TW renders with grouping; the exact symbol ("$" or "NT$") comes
        // from platform CLDR data, so only the numeric part is asserted.
        assertTrue("got: $out", out.contains("1,234.56"))
        assertTrue("got: $out", out.startsWith("$") || out.startsWith("NT"))
    }

    @Test
    fun formatJpyJaNoDecimals() {
        val out = Money.format(123_456L, "JPY", Locale.JAPAN)
        assertTrue("got: $out", out.contains("123,456"))
        assertTrue("got: $out", !out.contains("."))
    }

    @Test
    fun formatKrwKoNoDecimals() {
        val out = Money.format(1_000_000L, "KRW", Locale.KOREA)
        assertTrue("got: $out", out.contains("1,000,000"))
        assertTrue("got: $out", out.contains("₩"))
    }

    @Test
    fun formatNegative() {
        val out = Money.format(-50_000L, "USD", Locale.US)
        assertTrue("got: $out", out.contains("500.00"))
        assertTrue("got: $out", out.startsWith("-") || out.startsWith("(") || out.contains("-"))
    }

    @Test
    fun formatWithoutSymbol() {
        val out = Money.format(123_456L, "USD", Locale.US, showSymbol = false)
        assertEquals("1,234.56", out)
    }

    @Test
    fun parsePlainNumbers() {
        assertEquals(123_456L, Money.parse("1234.56", "USD", Locale.US))
        assertEquals(123_400L, Money.parse("1234", "USD", Locale.US))
        assertEquals(123_456L, Money.parse("1,234.56", "USD", Locale.US))
        assertEquals(100L, Money.parse("1", "USD", Locale.US))
        assertEquals(100L, Money.parse("1.00", "USD", Locale.US))
    }

    @Test
    fun parseEuropeanDecimalComma() {
        assertEquals(123_456L, Money.parse("1.234,56", "EUR", Locale.GERMANY))
        assertEquals(1250L, Money.parse("12,50", "USD", Locale.US)) // heuristic decimal comma
    }

    @Test
    fun parseWithSymbolsAndSpaces() {
        assertEquals(120_000L, Money.parse("NT$1,200", "TWD", Locale.TAIWAN))
        assertEquals(120_000L, Money.parse("NT$ 1,200", "TWD", Locale.TAIWAN))
        assertEquals(1_200L, Money.parse("￥1200", "JPY", Locale.JAPAN)) // JPY exponent 0
        assertEquals(1_000L, Money.parse("₩1,000", "KRW", Locale.KOREA))
        assertEquals(123_456L, Money.parse("$1,234.56", "USD", Locale.US))
    }

    @Test
    fun parseJpyRoundsToWholeUnits() {
        assertEquals(1200L, Money.parse("1200", "JPY", Locale.JAPAN))
        assertEquals(1200L, Money.parse("1,200.4", "JPY", Locale.JAPAN))
        assertEquals(1201L, Money.parse("1,200.5", "JPY", Locale.JAPAN))
    }

    @Test
    fun parseNegativeReturnsSigned() {
        assertEquals(-50_000L, Money.parse("-500", "USD", Locale.US))
    }

    @Test
    fun parseRejectsGarbage() {
        assertNull(Money.parse("", "USD", Locale.US))
        assertNull(Money.parse("abc", "USD", Locale.US))
        assertNull(Money.parse("---", "USD", Locale.US))
        assertNull(Money.parse("1.2.3", "USD", Locale.US))
    }

    @Test
    fun parseRejectsAbsurdMagnitude() {
        assertNull(Money.parse("99999999999999999", "USD", Locale.US))
    }

    @Test
    fun roundTripFormatParse() {
        for (locale in listOf(Locale.US, Locale.TAIWAN, Locale.JAPAN, Locale.KOREA)) {
            for ((code, minor) in listOf("USD" to 9_876_543L, "TWD" to 1L, "JPY" to 12_345L, "KRW" to 1_000_000L)) {
                val text = Money.format(minor, code, locale)
                val parsed = Money.parse(text, code, locale)
                assertEquals("locale=$locale code=$code text=$text", minor, parsed)
            }
        }
    }
}
