package com.jeremysu0818.orbis.domain.model

/**
 * Core domain models. All monetary values are stored as [Long] minor units
 * (e.g. cents) to avoid floating point errors. All dates are stored as
 * epoch-day [Long] values (java.time.LocalDate.toEpochDay) so they are
 * timezone independent.
 */

enum class TxnType {
    EXPENSE,
    INCOME;

    val isIncome: Boolean get() = this == INCOME

    companion object {
        fun fromDb(value: Int): TxnType = if (value == 1) INCOME else EXPENSE
        fun toDb(type: TxnType): Int = if (type == INCOME) 1 else 0
    }
}

enum class PeriodType {
    MONTHLY,
    WEEKLY;

    companion object {
        fun fromDb(value: String): PeriodType =
            if (value == "WEEKLY") WEEKLY else MONTHLY

        fun toDb(type: PeriodType): String = type.name
    }
}

enum class IntervalType {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY;

    companion object {
        fun fromDb(value: String): IntervalType =
            entries.firstOrNull { it.name == value } ?: MONTHLY

        fun toDb(interval: IntervalType): String = interval.name
    }
}

enum class RuleStatus {
    ACTIVE,
    PAUSED,
    COMPLETED;

    companion object {
        fun fromDb(value: String): RuleStatus =
            entries.firstOrNull { it.name == value } ?: ACTIVE

        fun toDb(status: RuleStatus): String = status.name
    }
}

/** App theme preference. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class Ledger(
    val id: Long = NO_ID,
    val name: String,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
) {
    companion object {
        const val NO_ID = -1L
    }
}

data class Category(
    val id: Long = NO_ID,
    val ledgerId: Long,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val type: TxnType,
    val isSystem: Boolean = false,
    val sortOrder: Int = 0,
) {
    companion object {
        const val NO_ID = -1L
    }
}

data class TransactionEntry(
    val id: Long = NO_ID,
    val ledgerId: Long,
    val categoryId: Long,
    val type: TxnType,
    /** Amount in currency minor units; always positive. Type decides sign. */
    val amountMinor: Long,
    val note: String = "",
    /** Epoch day of the transaction. */
    val occurredOn: Long,
    val recurringRuleId: Long? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    companion object {
        const val NO_ID = -1L
    }
}

data class Budget(
    val id: Long = NO_ID,
    val ledgerId: Long,
    /** null means a whole-ledger budget. */
    val categoryId: Long?,
    val periodType: PeriodType,
    val amountMinor: Long,
) {
    companion object {
        const val NO_ID = -1L
    }
}

data class RecurringRule(
    val id: Long = NO_ID,
    val ledgerId: Long,
    val categoryId: Long,
    val type: TxnType,
    val amountMinor: Long,
    val note: String = "",
    val interval: IntervalType,
    /** Epoch day of the first occurrence. */
    val startOn: Long,
    /** Inclusive last allowed occurrence epoch day, null = never ends. */
    val endOn: Long? = null,
    /** Epoch day of the next occurrence to materialize. */
    val nextOn: Long,
    val status: RuleStatus,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    companion object {
        const val NO_ID = -1L
    }
}

/** Transaction joined with its category for display. */
data class TransactionWithCategory(
    val transaction: TransactionEntry,
    val category: Category?,
)

/** Budget joined with computed spending for a reference period. */
data class BudgetProgress(
    val budget: Budget,
    val category: Category?,
    val spentMinor: Long,
    val remainingMinor: Long,
    val progressFraction: Float,
    val isOverBudget: Boolean,
) {
    val amountMinor: Long get() = budget.amountMinor
}

/** A category slice used by charts. */
data class CategorySlice(
    val categoryId: Long,
    val categoryName: String,
    val iconKey: String,
    val colorKey: String,
    val amountMinor: Long,
    val fraction: Float,
)

/** One point of a daily series. */
data class DayTotal(
    val epochDay: Long,
    val incomeMinor: Long,
    val expenseMinor: Long,
)

/** One point of a monthly series. */
data class MonthTotal(
    val year: Int,
    val monthValue: Int,
    val incomeMinor: Long,
    val expenseMinor: Long,
)
