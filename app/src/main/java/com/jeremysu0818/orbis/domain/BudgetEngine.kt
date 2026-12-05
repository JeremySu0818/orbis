package com.jeremysu0818.orbis.domain

import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.BudgetProgress
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.PeriodType
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Pure budget computation. */
object BudgetEngine {

    /** Inclusive [start, end] epoch-day window for a budget period. */
    fun windowFor(periodType: PeriodType, reference: LocalDate): LongArray {
        return when (periodType) {
            PeriodType.MONTHLY -> longArrayOf(
                reference.withDayOfMonth(1).toEpochDay(),
                reference.with(TemporalAdjusters.lastDayOfMonth()).toEpochDay(),
            )
            PeriodType.WEEKLY -> {
                val monday = reference.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                longArrayOf(monday.toEpochDay(), monday.plusDays(6).toEpochDay())
            }
        }
    }

    fun spentMinor(
        budget: Budget,
        txns: Iterable<TransactionEntry>,
        window: LongArray,
    ): Long {
        var total = 0L
        for (t in txns) {
            if (t.type != TxnType.EXPENSE) continue
            if (t.occurredOn < window[0] || t.occurredOn > window[1]) continue
            if (budget.categoryId != null && t.categoryId != budget.categoryId) continue
            total += t.amountMinor
        }
        return total
    }

    fun progressFor(
        budget: Budget,
        txns: Iterable<TransactionEntry>,
        reference: LocalDate,
        categoriesById: Map<Long, Category>,
    ): BudgetProgress {
        val window = windowFor(budget.periodType, reference)
        val spent = spentMinor(budget, txns, window)
        val remaining = budget.amountMinor - spent
        val fraction = if (budget.amountMinor <= 0) {
            if (spent > 0) 1f else 0f
        } else {
            (spent.toFloat() / budget.amountMinor.toFloat()).coerceIn(0f, 1f)
        }
        return BudgetProgress(
            budget = budget,
            category = budget.categoryId?.let { categoriesById[it] },
            spentMinor = spent,
            remainingMinor = remaining,
            progressFraction = fraction,
            isOverBudget = spent > budget.amountMinor,
        )
    }

    fun progressAll(
        budgets: List<Budget>,
        txns: Iterable<TransactionEntry>,
        reference: LocalDate,
        categoriesById: Map<Long, Category>,
    ): List<BudgetProgress> = budgets.map { progressFor(it, txns, reference, categoriesById) }
}
