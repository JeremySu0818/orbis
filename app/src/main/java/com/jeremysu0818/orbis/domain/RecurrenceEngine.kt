package com.jeremysu0818.orbis.domain

import com.jeremysu0818.orbis.domain.model.IntervalType
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TxnType
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import java.time.LocalDate

/**
 * Pure date math for recurring transactions. Occurrences are anchored to the
 * rule start date so monthly/yearly schedules never drift (e.g. Jan 31 ->
 * Feb 28 -> Mar 31, not Mar 28).
 */
object RecurrenceEngine {

    /** Safety cap for a single materialization pass. */
    const val MAX_OCCURRENCES_PER_PASS = 1000

    /**
     * Returns the first occurrence strictly after [fromEpochDay], anchored to
     * the day-of-month of [anchorEpochDay] for monthly/yearly intervals.
     */
    fun nextAfter(
        fromEpochDay: Long,
        interval: IntervalType,
        anchorEpochDay: Long,
    ): Long {
        val from = LocalDate.ofEpochDay(fromEpochDay)
        val anchor = LocalDate.ofEpochDay(anchorEpochDay)
        return when (interval) {
            IntervalType.DAILY -> fromEpochDay + 1
            IntervalType.WEEKLY -> fromEpochDay + 7
            IntervalType.MONTHLY -> nextAnchored(from, anchor.dayOfMonth, yearly = false)
            IntervalType.YEARLY -> nextAnchored(from, anchor.dayOfMonth, yearly = true)
        }
    }

    private fun nextAnchored(from: LocalDate, anchorDayOfMonth: Int, yearly: Boolean): Long {
        var cursor = if (yearly) from.withDayOfMonth(1).plusYears(1)
        else from.withDayOfMonth(1).plusMonths(1)
        while (true) {
            val day = minOf(anchorDayOfMonth, cursor.lengthOfMonth())
            val candidate = cursor.withDayOfMonth(day)
            if (candidate.isAfter(from)) return candidate.toEpochDay()
            cursor = if (yearly) cursor.plusYears(1) else cursor.plusMonths(1)
        }
    }

    /**
     * Computes all epoch days at or after [fromEpochDay] following the rule
     * cadence, up to and including [throughEpochDay] (inclusive) and the rule
     * end date. The start date itself is included when >= fromEpochDay.
     */
    fun occurrences(
        rule: RecurringRule,
        fromEpochDay: Long,
        throughEpochDay: Long,
    ): List<Long> {
        val result = mutableListOf<Long>()
        if (rule.startOn > throughEpochDay) return result
        var cursor = rule.startOn
        var guard = 0
        while (cursor <= throughEpochDay && guard < MAX_OCCURRENCES_PER_PASS) {
            val endReached = rule.endOn != null && cursor > rule.endOn
            if (endReached) break
            if (cursor >= fromEpochDay) result += cursor
            cursor = nextAfter(cursor, rule.interval, rule.startOn)
            guard++
        }
        return result
    }

    /**
     * Returns the first occurrence strictly after [fromEpochDay], or null when
     * the rule has already ended (endOn passed). Grid-aware: weekly rules snap
     * to the start-date weekday, monthly/yearly rules honor the anchor day.
     */
    fun firstOccurrenceAfter(rule: RecurringRule, fromEpochDay: Long): Long? {
        val start = rule.startOn
        val result: Long = when {
            fromEpochDay < start -> start
            rule.interval == IntervalType.DAILY -> fromEpochDay + 1
            rule.interval == IntervalType.WEEKLY -> {
                val k = (fromEpochDay - start) / 7
                start + (k + 1) * 7
            }
            else -> {
                val base = LocalDate.ofEpochDay(maxOf(start, fromEpochDay - 400))
                var cursor = base.toEpochDay()
                var found = -1L
                for (i in 0 until 96) {
                    val advanced = nextAfter(cursor, rule.interval, start)
                    if (advanced > fromEpochDay) {
                        found = advanced
                        break
                    }
                    cursor = advanced
                }
                found
            }
        }
        if (result == -1L || result == Long.MAX_VALUE) return null
        if (rule.endOn != null && result > rule.endOn) return null
        return result
    }

    /**
     * Materializes due transactions for one rule. Returns the new transactions
     * and the updated rule (advanced nextOn / status). [todayEpochDay] is the
     * last day that may be materialized.
     */
    fun materializeDue(
        rule: RecurringRule,
        todayEpochDay: Long,
        nowMillis: Long,
    ): Pair<List<TransactionEntry>, RecurringRule> {
        if (rule.status != RuleStatus.ACTIVE) return emptyList<TransactionEntry>() to rule
        val effectiveThrough = minOf(
            todayEpochDay,
            rule.endOn ?: Long.MAX_VALUE,
        )
        if (rule.nextOn > effectiveThrough) return emptyList<TransactionEntry>() to rule

        val created = mutableListOf<TransactionEntry>()
        var nextOn = rule.nextOn
        var guard = 0
        while (nextOn <= effectiveThrough && guard < MAX_OCCURRENCES_PER_PASS) {
            created += TransactionEntry(
                ledgerId = rule.ledgerId,
                categoryId = rule.categoryId,
                type = rule.type,
                amountMinor = rule.amountMinor,
                note = rule.note,
                occurredOn = nextOn,
                recurringRuleId = rule.id,
                createdAt = nowMillis,
                updatedAt = nowMillis,
            )
            val advanced = nextAfter(nextOn, rule.interval, rule.startOn)
            val endReached = rule.endOn != null && advanced > rule.endOn
            nextOn = advanced
            if (endReached) {
                return created to rule.copy(
                    nextOn = Long.MAX_VALUE,
                    status = RuleStatus.COMPLETED,
                    updatedAt = nowMillis,
                )
            }
            guard++
        }
        return created to rule.copy(nextOn = nextOn, updatedAt = nowMillis)
    }
}
