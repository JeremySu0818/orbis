package com.jeremysu0818.orbis.domain

import com.jeremysu0818.orbis.domain.model.CategorySlice
import com.jeremysu0818.orbis.domain.model.DayTotal
import com.jeremysu0818.orbis.domain.model.MonthTotal
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType
import java.time.LocalDate
import java.time.YearMonth

/** Pure aggregation helpers used by statistics and home screens. */
object Statistics {

    data class Summary(
        val incomeMinor: Long,
        val expenseMinor: Long,
    ) {
        val netMinor: Long get() = incomeMinor - expenseMinor
        val isEmpty: Boolean get() = incomeMinor == 0L && expenseMinor == 0L
    }

    fun summarize(txns: Iterable<TransactionEntry>): Summary {
        var income = 0L
        var expense = 0L
        for (t in txns) {
            if (t.type == TxnType.INCOME) income += t.amountMinor else expense += t.amountMinor
        }
        return Summary(income, expense)
    }

    fun summarizeInWindow(
        txns: Iterable<TransactionEntry>,
        fromEpochDay: Long,
        throughEpochDay: Long,
    ): Summary = summarize(txns.filter { it.occurredOn in fromEpochDay..throughEpochDay })

    /**
     * Groups transactions of [type] by category, sorted by amount descending.
     * [categoryName] resolves display names; unknown ids fall back to the
     * provided fallback name.
     */
    fun breakdown(
        txns: Iterable<TransactionEntry>,
        type: TxnType,
        categoryName: (Long) -> String,
        iconKey: (Long) -> String,
        colorKey: (Long) -> String,
    ): List<CategorySlice> {
        val byCategory = HashMap<Long, Long>()
        for (t in txns) {
            if (t.type != type) continue
            byCategory.merge(t.categoryId, t.amountMinor, Long::plus)
        }
        val total = byCategory.values.sum()
        if (total == 0L) return emptyList()
        return byCategory.entries
            .sortedByDescending { it.value }
            .map { (id, amount) ->
                CategorySlice(
                    categoryId = id,
                    categoryName = categoryName(id),
                    iconKey = iconKey(id),
                    colorKey = colorKey(id),
                    amountMinor = amount,
                    fraction = amount.toFloat() / total.toFloat(),
                )
            }
    }

    /** Daily totals for every day of [month], zero-filled. */
    fun dailyTotals(
        txns: Iterable<TransactionEntry>,
        month: YearMonth,
    ): List<DayTotal> {
        val start = month.atDay(1).toEpochDay()
        val end = month.atEndOfMonth().toEpochDay()
        val days = (end - start + 1).toInt()
        val income = LongArray(days)
        val expense = LongArray(days)
        for (t in txns) {
            if (t.occurredOn < start || t.occurredOn > end) continue
            val idx = (t.occurredOn - start).toInt()
            if (t.type == TxnType.INCOME) income[idx] += t.amountMinor else expense[idx] += t.amountMinor
        }
        return (0 until days).map { i ->
            DayTotal(start + i, income[i], expense[i])
        }
    }

    /** Monthly totals for the last [months] months ending with [endMonth]. */
    fun monthlyTotals(
        txns: Iterable<TransactionEntry>,
        endMonth: YearMonth,
        months: Int,
    ): List<MonthTotal> {
        val startMonth = endMonth.minusMonths((months - 1).toLong())
        val startDay = startMonth.atDay(1).toEpochDay()
        val incomeBy = HashMap<Long, Long>()
        val expenseBy = HashMap<Long, Long>()
        for (t in txns) {
            if (t.occurredOn < startDay) continue
            val ym = YearMonth.from(LocalDate.ofEpochDay(t.occurredOn))
            if (ym.isBefore(startMonth) || ym.isAfter(endMonth)) continue
            val key = ym.year.toLong() * 12 + ym.monthValue
            if (t.type == TxnType.INCOME) {
                incomeBy.merge(key, t.amountMinor, Long::plus)
            } else {
                expenseBy.merge(key, t.amountMinor, Long::plus)
            }
        }
        return (0 until months).map { i ->
            val ym = startMonth.plusMonths(i.toLong())
            val key = ym.year.toLong() * 12 + ym.monthValue
            MonthTotal(ym.year, ym.monthValue, incomeBy[key] ?: 0L, expenseBy[key] ?: 0L)
        }
    }
}
