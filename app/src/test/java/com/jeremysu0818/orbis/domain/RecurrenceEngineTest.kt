package com.jeremysu0818.orbis.domain

import com.jeremysu0818.orbis.domain.model.IntervalType
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurrenceEngineTest {

    private fun rule(
        interval: IntervalType,
        startOn: String,
        endOn: String? = null,
        nextOn: String? = null,
        status: RuleStatus = RuleStatus.ACTIVE,
    ) = RecurringRule(
        id = 1L,
        ledgerId = 1L,
        categoryId = 10L,
        type = TxnType.EXPENSE,
        amountMinor = 10_000L,
        interval = interval,
        startOn = LocalDate.parse(startOn).toEpochDay(),
        endOn = endOn?.let { LocalDate.parse(it).toEpochDay() },
        nextOn = (nextOn ?: startOn).let { LocalDate.parse(it).toEpochDay() },
        status = status,
    )

    @Test
    fun dailyAdvancesOneDay() {
        val r = rule(IntervalType.DAILY, "2026-01-01")
        assertEquals(LocalDate.parse("2026-01-02").toEpochDay(), RecurrenceEngine.nextAfter(r.startOn, r.interval, r.startOn))
        val occ = RecurrenceEngine.occurrences(r, r.startOn, LocalDate.parse("2026-01-05").toEpochDay())
        assertEquals(
            listOf("2026-01-01", "2026-01-02", "2026-01-03", "2026-01-04", "2026-01-05").map { LocalDate.parse(it).toEpochDay() },
            occ,
        )
    }

    @Test
    fun weeklyAdvancesSevenDays() {
        val r = rule(IntervalType.WEEKLY, "2026-01-05") // Monday
        val occ = RecurrenceEngine.occurrences(r, r.startOn, LocalDate.parse("2026-01-26").toEpochDay())
        assertEquals(
            listOf("2026-01-05", "2026-01-12", "2026-01-19", "2026-01-26").map { LocalDate.parse(it).toEpochDay() },
            occ,
        )
        assertEquals(LocalDate.parse("2026-01-12").toEpochDay(), LocalDate.parse("2026-01-05").toEpochDay().let { RecurrenceEngine.nextAfter(it, IntervalType.WEEKLY, it) })
    }

    @Test
    fun monthlyKeepsAnchorDayOfMonth() {
        // Start Jan 31: Feb must clamp to 28 (2026 not a leap year) but March returns to 31.
        val r = rule(IntervalType.MONTHLY, "2026-01-31")
        val occ = RecurrenceEngine.occurrences(r, r.startOn, LocalDate.parse("2026-04-05").toEpochDay())
        assertEquals(
            listOf("2026-01-31", "2026-02-28", "2026-03-31").map { LocalDate.parse(it).toEpochDay() },
            occ,
        )
    }

    @Test
    fun monthlyLeapYearAnchor() {
        // Feb 29 anchor in a leap year; following year clamps to Feb 28.
        val r = rule(IntervalType.MONTHLY, "2028-01-29")
        val occ = RecurrenceEngine.occurrences(r, r.startOn, LocalDate.parse("2029-03-05").toEpochDay())
        assertEquals(
            listOf("2028-01-29", "2028-02-29", "2028-03-29", "2028-04-29", "2028-05-29", "2028-06-29",
                "2028-07-29", "2028-08-29", "2028-09-29", "2028-10-29", "2028-11-29", "2028-12-29",
                "2029-01-29", "2029-02-28").map { LocalDate.parse(it).toEpochDay() },
            occ,
        )
    }

    @Test
    fun yearlyHandlesLeapDay() {
        val r = rule(IntervalType.YEARLY, "2028-02-29")
        val next = RecurrenceEngine.nextAfter(r.startOn, r.interval, r.startOn)
        assertEquals(LocalDate.parse("2029-02-28").toEpochDay(), next)
        val next2 = RecurrenceEngine.nextAfter(next, r.interval, r.startOn)
        assertEquals(LocalDate.parse("2030-02-28").toEpochDay(), next2)
    }

    @Test
    fun materializeCreatesDueTransactionsAndAdvances() {
        val r = rule(IntervalType.MONTHLY, "2026-01-15", nextOn = "2026-01-15")
        val today = LocalDate.parse("2026-03-20").toEpochDay()
        val (created, updated) = RecurrenceEngine.materializeDue(r, today, nowMillis = 0L)
        assertEquals(3, created.size)
        assertEquals(
            listOf("2026-01-15", "2026-02-15", "2026-03-15").map { LocalDate.parse(it).toEpochDay() },
            created.map { it.occurredOn },
        )
        assertEquals(LocalDate.parse("2026-04-15").toEpochDay(), updated.nextOn)
        assertEquals(RuleStatus.ACTIVE, updated.status)
        assertTrue(created.all { it.amountMinor == 10_000L && it.ledgerId == 1L && it.categoryId == 10L })
        assertTrue(created.all { it.recurringRuleId == 1L })
    }

    @Test
    fun materializeRespectsEndDateAndCompletes() {
        val r = rule(IntervalType.WEEKLY, "2026-01-05", endOn = "2026-01-19", nextOn = "2026-01-05")
        val today = LocalDate.parse("2026-06-01").toEpochDay()
        val (created, updated) = RecurrenceEngine.materializeDue(r, today, nowMillis = 0L)
        assertEquals(3, created.size)
        assertEquals(RuleStatus.COMPLETED, updated.status)
    }

    @Test
    fun materializeSkipsPausedRules() {
        val r = rule(IntervalType.DAILY, "2026-01-01", status = RuleStatus.PAUSED)
        val (created, updated) = RecurrenceEngine.materializeDue(r, LocalDate.parse("2026-01-10").toEpochDay(), 0L)
        assertTrue(created.isEmpty())
        assertEquals(RuleStatus.PAUSED, updated.status)
    }

    @Test
    fun materializeNothingDueIsNoop() {
        val r = rule(IntervalType.MONTHLY, "2026-06-15", nextOn = "2026-06-15")
        val (created, updated) = RecurrenceEngine.materializeDue(r, LocalDate.parse("2026-06-01").toEpochDay(), 0L)
        assertTrue(created.isEmpty())
        assertEquals(r.nextOn, updated.nextOn)
    }

    @Test
    fun materializeCapsAtSafetyLimit() {
        val r = rule(IntervalType.DAILY, "2000-01-01", nextOn = "2000-01-01")
        val today = LocalDate.parse("2026-12-05").toEpochDay()
        val (created, _) = RecurrenceEngine.materializeDue(r, today, 0L)
        assertEquals(RecurrenceEngine.MAX_OCCURRENCES_PER_PASS, created.size)
    }

    @Test
    fun occurrencesFromMidpointOnlyReturnsLaterDates() {
        val r = rule(IntervalType.MONTHLY, "2026-01-10")
        val from = LocalDate.parse("2026-03-01").toEpochDay()
        val occ = RecurrenceEngine.occurrences(r, from, LocalDate.parse("2026-05-31").toEpochDay())
        assertEquals(
            listOf("2026-03-10", "2026-04-10", "2026-05-10").map { LocalDate.parse(it).toEpochDay() },
            occ,
        )
    }

    @Test
    fun firstOccurrenceAfterWeeklySnapsToGrid() {
        // Weekly rule starting Monday 2026-01-05; querying from Wednesday
        // must return the next Monday, not Wednesday+7.
        val r = rule(IntervalType.WEEKLY, "2026-01-05")
        val from = LocalDate.parse("2026-03-11").toEpochDay() // Wednesday
        val next = RecurrenceEngine.firstOccurrenceAfter(r, from)
        assertEquals(LocalDate.parse("2026-03-16").toEpochDay(), next) // Monday
    }

    @Test
    fun firstOccurrenceAfterMonthlyKeepsAnchor() {
        val r = rule(IntervalType.MONTHLY, "2026-01-31")
        val from = LocalDate.parse("2026-02-10").toEpochDay()
        val next = RecurrenceEngine.firstOccurrenceAfter(r, from)
        // Feb 31 clamps to Feb 28, which is > Feb 10.
        assertEquals(LocalDate.parse("2026-02-28").toEpochDay(), next)
    }

    @Test
    fun firstOccurrenceAfterDaily() {
        val r = rule(IntervalType.DAILY, "2026-01-01")
        val from = LocalDate.parse("2026-06-01").toEpochDay()
        assertEquals(LocalDate.parse("2026-06-02").toEpochDay(), RecurrenceEngine.firstOccurrenceAfter(r, from))
    }

    @Test
    fun firstOccurrenceAfterYearlyLeap() {
        val r = rule(IntervalType.YEARLY, "2028-02-29")
        val from = LocalDate.parse("2028-03-01").toEpochDay()
        val next = RecurrenceEngine.firstOccurrenceAfter(r, from)
        assertEquals(LocalDate.parse("2029-02-28").toEpochDay(), next)
    }

    @Test
    fun firstOccurrenceAfterReturnsNullWhenEnded() {
        val r = rule(IntervalType.MONTHLY, "2026-01-10", endOn = "2026-03-10")
        val from = LocalDate.parse("2026-03-15").toEpochDay()
        assertEquals(null, RecurrenceEngine.firstOccurrenceAfter(r, from))
    }

    @Test
    fun firstOccurrenceAfterBeforeStartReturnsStart() {
        val r = rule(IntervalType.MONTHLY, "2026-06-15")
        val from = LocalDate.parse("2026-01-01").toEpochDay()
        assertEquals(LocalDate.parse("2026-06-15").toEpochDay(), RecurrenceEngine.firstOccurrenceAfter(r, from))
    }
}
