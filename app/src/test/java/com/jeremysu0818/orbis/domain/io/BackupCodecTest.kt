package com.jeremysu0818.orbis.domain.io

import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.IntervalType
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.PeriodType
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCodecTest {

    private fun sampleDoc() = BackupCodec.BackupDocument(
        formatVersion = BackupCodec.CURRENT_FORMAT_VERSION,
        appVersion = "1.0.0",
        exportedAtMillis = 1_767_225_600_000L,
        currencyCode = "TWD",
        ledgers = listOf(
            Ledger(id = 1L, name = "主要帳本", sortOrder = 0, createdAt = 100L),
            Ledger(id = 2L, name = "Travel \"2026\"", sortOrder = 1, createdAt = 200L),
        ),
        categories = listOf(
            Category(id = 10L, ledgerId = 1L, name = "餐飲", iconKey = "food", colorKey = "0", type = TxnType.EXPENSE, isSystem = true, sortOrder = 0),
            Category(id = 11L, ledgerId = 2L, name = "Salary", iconKey = "salary", colorKey = "1", type = TxnType.INCOME, sortOrder = 1),
        ),
        transactions = listOf(
            TransactionEntry(
                id = 100L, ledgerId = 1L, categoryId = 10L, type = TxnType.EXPENSE,
                amountMinor = 12_345L, note = "午餐, 換行\n测试", occurredOn = 20_000L,
                recurringRuleId = null, createdAt = 1L, updatedAt = 2L,
            ),
            TransactionEntry(
                id = 101L, ledgerId = 2L, categoryId = 11L, type = TxnType.INCOME,
                amountMinor = 500_000L, note = "", occurredOn = 20_001L,
                recurringRuleId = 7L, createdAt = 3L, updatedAt = 4L,
            ),
        ),
        budgets = listOf(
            Budget(id = 5L, ledgerId = 1L, categoryId = 10L, periodType = PeriodType.MONTHLY, amountMinor = 100_000L),
            Budget(id = 6L, ledgerId = 1L, categoryId = null, periodType = PeriodType.WEEKLY, amountMinor = 5_000L),
        ),
        recurringRules = listOf(
            RecurringRule(
                id = 7L, ledgerId = 2L, categoryId = 11L, type = TxnType.INCOME,
                amountMinor = 500_000L, note = "monthly", interval = IntervalType.MONTHLY,
                startOn = 19_000L, endOn = null, nextOn = 20_500L, status = RuleStatus.ACTIVE,
                createdAt = 5L, updatedAt = 6L,
            ),
        ),
    )

    @Test
    fun roundTripPreservesEverything() {
        val doc = sampleDoc()
        val json = BackupCodec.encode(doc)
        val decoded = BackupCodec.decode(json)
        assertEquals(doc, decoded)
    }

    @Test
    fun encodesNullsForOptionalFields() {
        val json = BackupCodec.encode(sampleDoc())
        org.junit.Assert.assertTrue(json.contains("\"recurringRuleId\":null"))
        org.junit.Assert.assertTrue(json.contains("\"endOn\":null"))
    }

    @Test
    fun unicodeSurvivesRoundTrip() {
        val decoded = BackupCodec.decode(BackupCodec.encode(sampleDoc()))
        assertEquals("主要帳本", decoded.ledgers[0].name)
        assertEquals("午餐, 換行\n测试", decoded.transactions[0].note)
        assertEquals("Travel \"2026\"", decoded.ledgers[1].name)
    }

    @Test
    fun decodeRejectsUnknownFutureVersion() {
        val doc = sampleDoc()
        val json = BackupCodec.encode(doc).replace("\"formatVersion\":1", "\"formatVersion\":99")
        assertThrows(BackupCodec.BackupException::class.java) { BackupCodec.decode(json) }
    }

    @Test
    fun decodeRejectsInvalidJson() {
        assertThrows(BackupCodec.BackupException::class.java) { BackupCodec.decode("{not json") }
    }

    @Test
    fun decodeRejectsEmptyBackup() {
        val json = """{"formatVersion":1,"ledgers":[],"categories":[],"transactions":[]}"""
        assertThrows(BackupCodec.BackupException::class.java) { BackupCodec.decode(json) }
    }

    @Test
    fun decodeRejectsDanglingLedgerReference() {
        val json = """
            {"formatVersion":1,
             "ledgers":[{"id":1,"name":"A","sortOrder":0,"createdAt":0}],
             "categories":[{"id":2,"ledgerId":99,"name":"X","iconKey":"food","colorKey":"0","type":0,"isSystem":false,"sortOrder":0}],
             "transactions":[]}
        """.trimIndent()
        assertThrows(BackupCodec.BackupException::class.java) { BackupCodec.decode(json) }
    }

    @Test
    fun decodeMissingSectionsYieldEmptyLists() {
        val json = """{"formatVersion":1,"ledgers":[{"id":1,"name":"A"}]}"""
        val decoded = BackupCodec.decode(json)
        assertEquals(1, decoded.ledgers.size)
        assertEquals(0, decoded.transactions.size)
        assertEquals(0, decoded.budgets.size)
        assertEquals(0, decoded.recurringRules.size)
        assertNull(decoded.currencyCode)
        assertEquals("", decoded.appVersion)
    }
}
