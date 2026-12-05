package com.jeremysu0818.orbis.data.sync

import com.jeremysu0818.orbis.data.db.DbOps
import com.jeremysu0818.orbis.data.db.RecurringRuleDao
import com.jeremysu0818.orbis.data.db.TransactionDao
import com.jeremysu0818.orbis.domain.RecurrenceEngine
import com.jeremysu0818.orbis.domain.model.RuleStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Materializes due transactions from active recurring rules.
 *
 * Runs fully offline: at app start, on every resume of the activity and after
 * rule edits. Rules whose end date has passed are marked COMPLETED.
 */
class RecurrenceSync(
    private val ops: DbOps,
    private val ruleDao: RecurringRuleDao,
    private val transactionDao: TransactionDao,
) {
    /**
     * Brings all active rules up to date as of [todayEpochDay].
     * Returns the number of transactions created.
     */
    suspend fun syncAll(todayEpochDay: Long): Int = withContext(Dispatchers.IO) {
        var created = 0
        val rules = ruleDao.listActive()
        if (rules.isEmpty()) return@withContext 0
        ops.tx {
            for (rule in rules) {
                val (entries, updated) = RecurrenceEngine.materializeDue(rule, todayEpochDay, System.currentTimeMillis())
                for (e in entries) {
                    val id = insertRaw(it, e)
                    created++
                    if (id <= 0) break
                }
                if (updated.status != rule.status || updated.nextOn != rule.nextOn) {
                    updateRuleRaw(it, updated)
                }
            }
        }
        created
    }

    /** Materializes a single rule (e.g. right after the user creates it). */
    suspend fun syncRule(ruleId: Long, todayEpochDay: Long): Int = withContext(Dispatchers.IO) {
        val rule = ruleDao.byId(ruleId) ?: return@withContext 0
        if (rule.status != RuleStatus.ACTIVE) return@withContext 0
        var created = 0
        ops.tx {
            val (entries, updated) = RecurrenceEngine.materializeDue(rule, todayEpochDay, System.currentTimeMillis())
            for (e in entries) {
                insertRaw(it, e)
                created++
            }
            if (updated.status != rule.status || updated.nextOn != rule.nextOn) {
                updateRuleRaw(it, updated)
            }
        }
        created
    }

    private fun insertRaw(
        db: android.database.sqlite.SQLiteDatabase,
        e: com.jeremysu0818.orbis.domain.model.TransactionEntry,
    ): Long {
        val values = android.content.ContentValues().apply {
            put("ledger_id", e.ledgerId)
            put("category_id", e.categoryId)
            put("type", com.jeremysu0818.orbis.domain.model.TxnType.toDb(e.type))
            put("amount_minor", e.amountMinor)
            put("note", e.note)
            put("occurred_on", e.occurredOn)
            put("recurring_rule_id", e.recurringRuleId)
            put("created_at", e.createdAt)
            put("updated_at", e.updatedAt)
        }
        return db.insert("transactions", null, values)
    }

    private fun updateRuleRaw(
        db: android.database.sqlite.SQLiteDatabase,
        r: com.jeremysu0818.orbis.domain.model.RecurringRule,
    ) {
        val values = android.content.ContentValues().apply {
            put("next_on", r.nextOn)
            put("status", RuleStatus.toDb(r.status))
            put("updated_at", r.updatedAt)
        }
        db.update("recurring_rules", values, "id = ?", arrayOf("${r.id}"))
    }
}
