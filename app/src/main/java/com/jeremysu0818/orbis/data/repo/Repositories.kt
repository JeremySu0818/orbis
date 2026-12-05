package com.jeremysu0818.orbis.data.repo

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.jeremysu0818.orbis.data.db.BudgetDao
import com.jeremysu0818.orbis.data.db.CategoryDao
import com.jeremysu0818.orbis.data.db.ChangeBus
import com.jeremysu0818.orbis.data.db.DbOps
import com.jeremysu0818.orbis.data.db.LedgerDao
import com.jeremysu0818.orbis.data.db.LedgerDatabase
import com.jeremysu0818.orbis.data.db.RecurringRuleDao
import com.jeremysu0818.orbis.data.db.TransactionDao
import com.jeremysu0818.orbis.data.db.TxnFilter
import com.jeremysu0818.orbis.data.db.observe
import com.jeremysu0818.orbis.domain.RecurrenceEngine
import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TransactionWithCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

/**
 * Ledger (帳本) management. Creating a ledger seeds the localized system
 * category set; deleting cascades to all of its data via foreign keys.
 */
class LedgerRepository(
    private val dao: LedgerDao,
    private val ops: DbOps,
    private val bus: ChangeBus,
    private val context: Context,
) {
    fun observeLedgers(): Flow<List<Ledger>> = observe(bus) { dao.listAll() }

    suspend fun listAll(): List<Ledger> = dao.listAll()

    suspend fun byId(id: Long): Ledger? = dao.byId(id)

    suspend fun byName(name: String): Ledger? = dao.byName(name)

    suspend fun create(name: String): Long = ops.tx { db ->
        val now = System.currentTimeMillis()
        val ledgerId = LedgerDatabase.insertLedger(db, name, nextSortOrder(db), now)
        LedgerDatabase.seedSystemCategories(db, ledgerId, context)
        ledgerId
    }

    private fun nextSortOrder(db: SQLiteDatabase): Int {
        db.rawQuery("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM ledgers", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    suspend fun rename(id: Long, name: String): Int = dao.rename(id, name)

    suspend fun delete(id: Long): Int = dao.delete(id)

    suspend fun transactionCount(ledgerId: Long): Long = ops.read { db ->
        db.rawQuery("SELECT COUNT(*) FROM transactions WHERE ledger_id = ?", arrayOf("$ledgerId"))
            .use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
    }
}

/** Custom + system categories of a ledger. */
class CategoryRepository(
    private val dao: CategoryDao,
    private val bus: ChangeBus,
) {
    sealed interface DeleteResult {
        data object Deleted : DeleteResult

        /** Category still referenced by transactions; deletion refused. */
        data class InUse(val count: Long) : DeleteResult

        /** System categories ship with every ledger and cannot be removed. */
        data object System : DeleteResult
    }

    fun observeCategories(ledgerId: Long): Flow<List<Category>> =
        observe(bus) { dao.listForLedger(ledgerId) }

    suspend fun listForLedger(ledgerId: Long): List<Category> = dao.listForLedger(ledgerId)

    suspend fun byId(id: Long): Category? = dao.byId(id)

    suspend fun findByName(ledgerId: Long, name: String): Category? =
        dao.findByName(ledgerId, name)

    suspend fun create(category: Category): Long = dao.insert(category)

    suspend fun update(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        type: com.jeremysu0818.orbis.domain.model.TxnType,
    ): Int = dao.update(id, name, iconKey, colorKey, type)

    suspend fun delete(category: Category): DeleteResult {
        if (category.isSystem) return DeleteResult.System
        val usage = dao.countTransactions(category.id)
        if (usage > 0) return DeleteResult.InUse(usage)
        dao.delete(category.id)
        return DeleteResult.Deleted
    }

    suspend fun nextSortOrder(ledgerId: Long): Int =
        dao.listForLedger(ledgerId).size
}

/** Transaction CRUD + observed, filterable queries. */
class TransactionRepository(
    private val dao: TransactionDao,
    private val bus: ChangeBus,
) {
    fun observeAll(ledgerId: Long): Flow<List<TransactionWithCategory>> =
        observe(bus) { dao.query(ledgerId) }

    /** Re-queries whenever the filter state or any write bumps the bus. */
    fun observeFiltered(
        ledgerId: Long,
        filterFlow: Flow<TxnFilter?>,
    ): Flow<List<TransactionWithCategory>> =
        filterFlow.flatMapLatest { filter -> observe(bus) { dao.query(ledgerId, filter) } }

    suspend fun query(ledgerId: Long, filter: TxnFilter? = null): List<TransactionWithCategory> =
        dao.query(ledgerId, filter)

    suspend fun byId(id: Long): TransactionEntry? = dao.byId(id)

    suspend fun save(entry: TransactionEntry): Long {
        val now = System.currentTimeMillis()
        return if (entry.id == TransactionEntry.NO_ID) {
            dao.insert(entry.copy(createdAt = now, updatedAt = now))
        } else {
            dao.update(entry.copy(updatedAt = now))
            entry.id
        }
    }

    suspend fun delete(id: Long): Int = dao.delete(id)

    suspend fun countForLedger(ledgerId: Long): Long = dao.countForLedger(ledgerId)

    suspend fun countForCategory(categoryId: Long): Long = dao.countForCategory(categoryId)
}

/** Budget CRUD + observed list. */
class BudgetRepository(
    private val dao: BudgetDao,
    private val bus: ChangeBus,
) {
    fun observeBudgets(ledgerId: Long): Flow<List<Budget>> =
        observe(bus) { dao.listForLedger(ledgerId) }

    suspend fun byId(id: Long): Budget? = dao.byId(id)

    suspend fun save(budget: Budget): Long {
        return if (budget.id == Budget.NO_ID) {
            dao.insert(budget)
        } else {
            dao.update(budget)
            budget.id
        }
    }

    suspend fun delete(id: Long): Int = dao.delete(id)
}

/** Recurring rule CRUD + observed list. */
class RecurringRepository(
    private val dao: RecurringRuleDao,
    private val bus: ChangeBus,
) {
    fun observeRules(ledgerId: Long): Flow<List<RecurringRule>> =
        observe(bus) { dao.listForLedger(ledgerId) }

    suspend fun listForLedger(ledgerId: Long): List<RecurringRule> = dao.listForLedger(ledgerId)

    suspend fun byId(id: Long): RecurringRule? = dao.byId(id)

    suspend fun save(rule: RecurringRule): Long {
        val now = System.currentTimeMillis()
        return if (rule.id == RecurringRule.NO_ID) {
            dao.insert(rule.copy(createdAt = now, updatedAt = now))
        } else {
            dao.update(rule.copy(updatedAt = now))
            rule.id
        }
    }

    suspend fun delete(id: Long): Int = dao.delete(id)

    suspend fun pause(id: Long): Int {
        val rule = dao.byId(id) ?: return 0
        return dao.update(rule.copy(status = RuleStatus.PAUSED, updatedAt = System.currentTimeMillis()))
    }

    /**
     * Resumes a paused rule. Missed occurrences during the pause are skipped:
     * the rule restarts at the first upcoming occurrence after
     * [todayEpochDay] instead of dumping a backlog.
     */
    suspend fun resume(id: Long, todayEpochDay: Long): Int {
        val rule = dao.byId(id) ?: return 0
        val next = RecurrenceEngine.firstOccurrenceAfter(rule, todayEpochDay)
        return if (next == null) {
            dao.update(
                rule.copy(
                    status = RuleStatus.COMPLETED,
                    nextOn = Long.MAX_VALUE,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        } else {
            dao.update(
                rule.copy(
                    status = RuleStatus.ACTIVE,
                    nextOn = next,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }
}
