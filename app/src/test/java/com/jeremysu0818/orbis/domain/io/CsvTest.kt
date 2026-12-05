package com.jeremysu0818.orbis.domain.io

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvTest {

    @Test
    fun quoteEscapesSpecialCharacters() {
        assertEquals("plain", Csv.quote("plain"))
        assertEquals("\"has,comma\"", Csv.quote("has,comma"))
        assertEquals("\"has\"\"quote\"", Csv.quote("has\"quote"))
        assertEquals("\"line1\nline2\"", Csv.quote("line1\nline2"))
        assertEquals("\" padded\"", Csv.quote(" padded"))
    }

    @Test
    fun buildRowJoinsAndQuotes() {
        val row = Csv.buildRow("2026-01-01", "expense", "Food, drink", "12.50", "note \"x\"", "Home")
        assertEquals("2026-01-01,expense,\"Food, drink\",12.50,\"note \"\"x\"\"\",Home", row)
    }

    @Test
    fun parseRoundTrip() {
        val text = Csv.HEADER + "\n" +
            Csv.buildRow("2026-01-01", "expense", "Food", "12.50", "lunch", "Main") + "\n" +
            Csv.buildRow("2026-01-02", "income", "Salary", "50000", "payday, monthly", "Main") + "\n"
        val result = Csv.parse(text)
        assertTrue(result.errors.isEmpty())
        assertEquals(2, result.rows.size)
        assertEquals("2026-01-01", result.rows[0].date)
        assertEquals("expense", result.rows[0].type)
        assertEquals("Food", result.rows[0].category)
        assertEquals("12.50", result.rows[0].amount)
        assertEquals("lunch", result.rows[0].note)
        assertEquals("Main", result.rows[0].ledger)
        assertEquals("payday, monthly", result.rows[1].note)
    }

    @Test
    fun parseHandlesQuotedNewlinesAndCrlf() {
        val text = "date,type,category,amount,note,ledger\r\n" +
            "2026-01-01,expense,Food,10,\"multi\nline note\",Home\r\n"
        val result = Csv.parse(text)
        assertEquals(1, result.rows.size)
        assertEquals("multi\nline note", result.rows[0].note)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun parseStripsBom() {
        val text = "\uFEFFdate,type,category,amount,note,ledger\n2026-01-01,expense,Food,10,n,Home\n"
        val result = Csv.parse(text)
        assertEquals(1, result.rows.size)
        assertEquals("2026-01-01", result.rows[0].date)
    }

    @Test
    fun parseWithoutHeaderUsesColumnOrder() {
        val text = "2026-01-01,expense,Food,10.00,note,Home\n"
        val result = Csv.parse(text)
        assertEquals(1, result.rows.size)
        assertEquals("Food", result.rows[0].category)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun parseReportsRowErrors() {
        val text = Csv.HEADER + "\n" +
            "not-a-date,expense,Food,10,n,Home\n" +          // row 2 bad date (parse-time validation is at import layer; here only structural)
            "2026-01-02,bogus,Food,10,n,Home\n" +            // bad type
            "2026-01-03,expense,,10,n,Home\n" +              // missing category
            "2026-01-04,expense,Food,,n,Home\n" +            // missing amount
            "2026-01-05,expense\n"                           // too few columns
        val result = Csv.parse(text)
        val codes = result.errors.map { it.code }
        assertTrue(Csv.ErrorCode.BAD_TYPE in codes)
        assertTrue(Csv.ErrorCode.MISSING_CATEGORY in codes)
        assertTrue(Csv.ErrorCode.BAD_AMOUNT in codes)
        assertTrue(Csv.ErrorCode.TOO_FEW_COLUMNS in codes)
        // Row 2 "not-a-date" passes structural parse (date validation happens in import layer)
        assertEquals(1, result.rows.size)
    }

    @Test
    fun parseEmptyText() {
        val result = Csv.parse("")
        assertTrue(result.rows.isEmpty())
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun parseSkipsBlankLines() {
        val text = Csv.HEADER + "\n\n2026-01-01,expense,Food,10,n,Home\n\n"
        val result = Csv.parse(text)
        assertEquals(1, result.rows.size)
    }

    @Test
    fun parseHeaderColumnReordering() {
        val text = "amount,ledger,type,note,category,date\n" +
            "10.00,Home,expense,lunch,Food,2026-01-01\n"
        val result = Csv.parse(text)
        assertEquals(1, result.rows.size)
        val row = result.rows[0]
        assertEquals("2026-01-01", row.date)
        assertEquals("expense", row.type)
        assertEquals("Food", row.category)
        assertEquals("10.00", row.amount)
        assertEquals("Home", row.ledger)
    }

    @Test
    fun parseHeaderWithoutLedgerColumn() {
        val text = "date,type,category,amount,note\n2026-01-01,expense,Food,10,n\n"
        val result = Csv.parse(text)
        assertEquals(1, result.rows.size)
        assertNull(result.rows[0].ledger)
    }
}
