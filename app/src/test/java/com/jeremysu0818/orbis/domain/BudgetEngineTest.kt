package com.jeremysu0818.orbis.domain

import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.PeriodType
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BudgetEngineTest {

    private val categories = mapOf(
        10L to Category(id = 10L, ledgerId = 1L, name = "Food", iconKey = "food", colorKey = "teal", type = TxnType.EXPENSE),
        11L to Category(id = 11L, ledgerId = 1L, name = "Transport", iconKey = "bus", colorKey = "blue", type = TxnType.EXPENSE),
    )

    private fun txn(day: String, amount: Long, category: Long = 10L, type: TxnType = TxnType.EXPENSE) =
        TransactionEntry(
            ledgerId = 1L, categoryId = category, type = type, amountMinor = amount,
            occurredOn = LocalDate.parse(day).toEpochDay(),
        )

    @Test
    fun monthlyWindowCoversWholeMonth() {
        val w = BudgetEngine.windowFor(PeriodType.MONTHLY, LocalDate.parse("2026-02-14"))
        assertEquals(LocalDate.parse("2026-02-01").toEpochDay(), w[0])
        assertEquals(LocalDate.parse("2026-02-28").toEpochDay(), w[1])
    }

    @Test
    fun weeklyWindowStartsMonday() {
        // 2026-02-14 is a Saturday; ISO week starts Monday 2026-02-09.
        val w = BudgetEngine.windowFor(PeriodType.WEEKLY, LocalDate.parse("2026-02-14"))
        assertEquals(LocalDate.parse("2026-02-09").toEpochDay(), w[0])
        assertEquals(LocalDate.parse("2026-02-15").toEpochDay(), w[1])
    }

    @Test
    fun spentCountsOnlyMatchingCategoryExpenses() {
        val budget = Budget(id = 1L, ledgerId = 1L, categoryId = 10L, periodType = PeriodType.MONTHLY, amountMinor = 10_000L)
        val spent = BudgetEngine.spentMinor(
            budget,
            listOf(
                txn("2026-02-01", 3_000L, category = 10L),
                txn("2026-02-02", 2_000L, category = 11L), // other category
                txn("2026-02-03", 500L, category = 10L, type = TxnType.INCOME), // not expense
                txn("2026-03-01", 9_000L, category = 10L), // outside window
            ),
            BudgetEngine.windowFor(PeriodType.MONTHLY, LocalDate.parse("2026-02-15")),
        )
        assertEquals(3_000L, spent)
    }

    @Test
    fun totalBudgetCountsAllExpenses() {
        val budget = Budget(id = 1L, ledgerId = 1L, categoryId = null, periodType = PeriodType.MONTHLY, amountMinor = 10_000L)
        val progress = BudgetEngine.progressFor(
            budget,
            listOf(
                txn("2026-02-01", 3_000L, category = 10L),
                txn("2026-02-02", 2_000L, category = 11L),
                txn("2026-02-03", 500L, category = 10L, type = TxnType.INCOME),
            ),
            LocalDate.parse("2026-02-15"),
            categories,
        )
        assertEquals(5_000L, progress.spentMinor)
        assertEquals(5_000L, progress.remainingMinor)
        assertEquals(0.5f, progress.progressFraction, 0.0001f)
        assertFalse(progress.isOverBudget)
        assertNull(progress.category)
    }

    @Test
    fun overBudgetFlagsAndClampsProgress() {
        val budget = Budget(id = 1L, ledgerId = 1L, categoryId = 10L, periodType = PeriodType.MONTHLY, amountMinor = 5_000L)
        val progress = BudgetEngine.progressFor(
            budget,
            listOf(txn("2026-02-01", 8_000L)),
            LocalDate.parse("2026-02-15"),
            categories,
        )
        assertTrue(progress.isOverBudget)
        assertEquals(-3_000L, progress.remainingMinor)
        assertEquals(1f, progress.progressFraction, 0.0001f)
        assertEquals("Food", progress.category?.name)
    }

    @Test
    fun progressAllMapsEveryBudget() {
        val budgets = listOf(
            Budget(id = 1L, ledgerId = 1L, categoryId = 10L, periodType = PeriodType.MONTHLY, amountMinor = 5_000L),
            Budget(id = 2L, ledgerId = 1L, categoryId = null, periodType = PeriodType.MONTHLY, amountMinor = 20_000L),
        )
        val results = BudgetEngine.progressAll(
            budgets,
            listOf(txn("2026-02-01", 1_000L)),
            LocalDate.parse("2026-02-15"),
            categories,
        )
        assertEquals(2, results.size)
        assertEquals(1_000L, results[0].spentMinor)
        assertEquals(1_000L, results[1].spentMinor)
    }
}
