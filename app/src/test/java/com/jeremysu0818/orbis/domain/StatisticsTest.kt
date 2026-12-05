package com.jeremysu0818.orbis.domain

import com.jeremysu0818.orbis.domain.model.CategorySlice
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class StatisticsTest {

    private fun txn(day: String, type: TxnType, amount: Long, category: Long = 1L) =
        TransactionEntry(
            ledgerId = 1L,
            categoryId = category,
            type = type,
            amountMinor = amount,
            occurredOn = LocalDate.parse(day).toEpochDay(),
        )

    @Test
    fun summarizeSplitsIncomeAndExpense() {
        val s = Statistics.summarize(
            listOf(
                txn("2026-01-05", TxnType.INCOME, 50_000L),
                txn("2026-01-06", TxnType.EXPENSE, 12_500L),
                txn("2026-01-07", TxnType.EXPENSE, 7_500L),
            ),
        )
        assertEquals(50_000L, s.incomeMinor)
        assertEquals(20_000L, s.expenseMinor)
        assertEquals(30_000L, s.netMinor)
    }

    @Test
    fun summarizeInWindowFiltersDates() {
        val s = Statistics.summarizeInWindow(
            listOf(
                txn("2026-01-31", TxnType.EXPENSE, 100L),
                txn("2026-02-01", TxnType.EXPENSE, 200L),
            ),
            fromEpochDay = LocalDate.parse("2026-02-01").toEpochDay(),
            throughEpochDay = LocalDate.parse("2026-02-28").toEpochDay(),
        )
        assertEquals(200L, s.expenseMinor)
        assertEquals(0L, s.incomeMinor)
    }

    @Test
    fun breakdownSortsDescendingAndComputesFractions() {
        val slices = Statistics.breakdown(
            listOf(
                txn("2026-01-01", TxnType.EXPENSE, 300L, category = 1L),
                txn("2026-01-02", TxnType.EXPENSE, 100L, category = 2L),
                txn("2026-01-03", TxnType.EXPENSE, 100L, category = 1L),
                txn("2026-01-04", TxnType.INCOME, 999L, category = 3L), // ignored
            ),
            TxnType.EXPENSE,
            categoryName = { "cat$it" },
            iconKey = { "icon" },
            colorKey = { "c$it" },
        )
        assertEquals(2, slices.size)
        assertEquals(1L, slices[0].categoryId)
        assertEquals(400L, slices[0].amountMinor)
        assertEquals(0.8f, slices[0].fraction, 0.0001f)
        assertEquals(2L, slices[1].categoryId)
        assertEquals(0.2f, slices[1].fraction, 0.0001f)
    }

    @Test
    fun dailyTotalsZeroFillsWholeMonth() {
        val days = Statistics.dailyTotals(
            listOf(
                txn("2026-02-01", TxnType.EXPENSE, 500L),
                txn("2026-02-15", TxnType.INCOME, 1_000L),
                txn("2026-03-01", TxnType.EXPENSE, 700L), // outside month
            ),
            YearMonth.of(2026, 2),
        )
        assertEquals(28, days.size) // Feb 2026
        assertEquals(500L, days[0].expenseMinor)
        assertEquals(0L, days[0].incomeMinor)
        assertEquals(1_000L, days[14].incomeMinor)
        assertEquals(0L, days[14].expenseMinor)
        assertEquals(0L, days.sumOf { it.expenseMinor } - 500L)
    }

    @Test
    fun dailyTotalsLeapFebruary() {
        val days = Statistics.dailyTotals(emptyList(), YearMonth.of(2028, 2))
        assertEquals(29, days.size)
    }

    @Test
    fun monthlyTotalsAggregatesAcrossMonths() {
        val months = Statistics.monthlyTotals(
            listOf(
                txn("2026-01-10", TxnType.EXPENSE, 100L),
                txn("2026-01-20", TxnType.EXPENSE, 50L),
                txn("2026-02-01", TxnType.INCOME, 900L),
                txn("2025-11-30", TxnType.EXPENSE, 1L), // outside window
            ),
            endMonth = YearMonth.of(2026, 2),
            months = 3,
        )
        assertEquals(3, months.size)
        assertEquals(YearMonth.of(2025, 12).year, months[0].year)
        assertEquals(0L, months[0].expenseMinor)
        assertEquals(150L, months[1].expenseMinor)
        assertEquals(900L, months[2].incomeMinor)
    }

    @Test
    fun breakdownEmptyReturnsEmpty() {
        val slices = Statistics.breakdown(
            emptyList(), TxnType.EXPENSE,
            categoryName = { "" }, iconKey = { "" }, colorKey = { "" },
        )
        assertTrue(slices.isEmpty())
    }
}
