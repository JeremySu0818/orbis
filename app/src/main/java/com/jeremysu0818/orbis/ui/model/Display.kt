package com.jeremysu0818.orbis.ui.model

import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.format.L10nFormatters
import com.jeremysu0818.orbis.domain.model.TransactionWithCategory
import com.jeremysu0818.orbis.domain.model.TxnType

/**
 * Pre-formatted display model for a transaction, produced by ViewModels so
 * composables stay dumb and locale handling lives in one place.
 */
data class TxnDisplay(
    val id: Long,
    val title: String,
    val note: String,
    /** Formatted absolute amount, e.g. "$12.34". */
    val amountText: String,
    val isIncome: Boolean,
    val iconKey: String,
    val colorKey: String,
    val occurredOn: Long,
    val isRecurring: Boolean,
    val categoryId: Long,
)

/** A day of transactions with its totals, used for grouped lists. */
data class DayGroup(
    val epochDay: Long,
    val items: List<TxnDisplay>,
    /** Formatted day totals (null when that side is zero). */
    val incomeText: String?,
    val expenseText: String?,
)

fun TransactionWithCategory.toDisplay(
    formatters: L10nFormatters,
    currencyCode: String,
    fallbackName: String,
): TxnDisplay = TxnDisplay(
    id = transaction.id,
    title = category?.name ?: fallbackName,
    note = transaction.note,
    amountText = formatters.currency(transaction.amountMinor, currencyCode),
    isIncome = transaction.type == TxnType.INCOME,
    iconKey = category?.iconKey
        ?: if (transaction.type == TxnType.INCOME) "other_income" else "other_expense",
    colorKey = category?.colorKey ?: "6",
    occurredOn = transaction.occurredOn,
    isRecurring = transaction.recurringRuleId != null,
    categoryId = transaction.categoryId,
)

/**
 * Groups raw transactions by day (input must be sorted by date, as produced
 * by the DAO) and formats per-day totals from minor units.
 */
fun List<TransactionWithCategory>.toDayGroups(
    formatters: L10nFormatters,
    currencyCode: String,
    fallbackName: String,
): List<DayGroup> {
    val groups = mutableListOf<DayGroup>()
    var currentDay = Long.MIN_VALUE
    var currentItems = mutableListOf<TxnDisplay>()
    var currentIncome = 0L
    var currentExpense = 0L

    fun flush() {
        if (currentItems.isEmpty()) return
        groups += DayGroup(
            epochDay = currentDay,
            items = currentItems.toList(),
            incomeText = if (currentIncome > 0) {
                formatters.currency(currentIncome, currencyCode)
            } else {
                null
            },
            expenseText = if (currentExpense > 0) {
                formatters.currency(currentExpense, currencyCode)
            } else {
                null
            },
        )
        currentItems = mutableListOf()
        currentIncome = 0L
        currentExpense = 0L
    }

    for (item in this) {
        val t = item.transaction
        if (t.occurredOn != currentDay) {
            flush()
            currentDay = t.occurredOn
        }
        currentItems += item.toDisplay(formatters, currencyCode, fallbackName)
        if (t.type == TxnType.INCOME) currentIncome += t.amountMinor
        else currentExpense += t.amountMinor
    }
    flush()
    return groups
}

/** "Today"/"Yesterday" labels or a localized medium date. */
fun dayLabel(
    epochDay: Long,
    todayEpochDay: Long,
    formatters: L10nFormatters,
    todayLabel: String,
    yesterdayLabel: String,
): String = when (epochDay) {
    todayEpochDay -> todayLabel
    todayEpochDay - 1 -> yesterdayLabel
    else -> formatters.mediumDate.format(DayUtil.ofEpochDay(epochDay))
}