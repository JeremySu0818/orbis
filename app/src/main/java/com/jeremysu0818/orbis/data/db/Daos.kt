package com.jeremysu0818.orbis.data.db

import android.content.ContentValues
import android.database.Cursor
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.IntervalType
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.PeriodType
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TransactionWithCategory
import com.jeremysu0818.orbis.domain.model.TxnType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Central write/read executor. Every successful write transaction bumps
 [ChangeBus], which re-triggers all observed queries — the app-wide
 * invalidation mechanism (offline-first, no server sync needed).
 */
class DbOps(
    private val helper: LedgerDatabase,
    private val bus: ChangeBus,
) {
    /**
     * Runs [block] inside a write transaction. Reentrant: nested calls join
     * the outermost transaction (which performs the commit and bus bump).
     */
    suspend fun <T> tx(block: (SQLiteDatabase) -> T): T = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        if (db.inTransaction()) {
            block(db)
        } else {
            db.beginTransaction()
            try {
                val result = block(db)
                db.setTransactionSuccessful()
                bus.bump()
                result
            } finally {
                db.endTransaction()
            }
        }
    }

    suspend fun <T> read(block: (SQLiteDatabase) -> T): T =
        withContext(Dispatchers.IO) { block(helper.readableDatabase) }
}

/** Version counter that invalidates cached queries on every write. */
class ChangeBus {
    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val version: kotlinx.coroutines.flow.StateFlow<Long> = _version
    fun bump() {
        _version.value = _version.value + 1
    }
}

/** Re-runs [query] whenever the bus version changes. */
fun <T> observe(bus: ChangeBus, query: suspend () -> T): Flow<T> =
    bus.version.flatMapLatest { kotlinx.coroutines.flow.flow { emit(query()) } }
        .flowOn(Dispatchers.IO)

// ---------------------------------------------------------------------------
// Mappers
// ---------------------------------------------------------------------------

fun Cursor.ledger(): Ledger = Ledger(
    id = getLong(getColumnIndexOrThrow("id")),
    name = getString(getColumnIndexOrThrow("name")),
    sortOrder = getInt(getColumnIndexOrThrow("sort_order")),
    createdAt = getLong(getColumnIndexOrThrow("created_at")),
)

fun Cursor.category(): Category = Category(
    id = getLong(getColumnIndexOrThrow("id")),
    ledgerId = getLong(getColumnIndexOrThrow("ledger_id")),
    name = getString(getColumnIndexOrThrow("name")),
    iconKey = getString(getColumnIndexOrThrow("icon_key")),
    colorKey = getString(getColumnIndexOrThrow("color_key")),
    type = TxnType.fromDb(getInt(getColumnIndexOrThrow("type"))),
    isSystem = getInt(getColumnIndexOrThrow("is_system")) == 1,
    sortOrder = getInt(getColumnIndexOrThrow("sort_order")),
)

fun Cursor.transaction(): TransactionEntry = TransactionEntry(
    id = getLong(getColumnIndexOrThrow("id")),
    ledgerId = getLong(getColumnIndexOrThrow("ledger_id")),
    categoryId = getLong(getColumnIndexOrThrow("category_id")),
    type = TxnType.fromDb(getInt(getColumnIndexOrThrow("type"))),
    amountMinor = getLong(getColumnIndexOrThrow("amount_minor")),
    note = getString(getColumnIndexOrThrow("note")),
    occurredOn = getLong(getColumnIndexOrThrow("occurred_on")),
    recurringRuleId = if (isNull(getColumnIndexOrThrow("recurring_rule_id"))) null
    else getLong(getColumnIndexOrThrow("recurring_rule_id")),
    createdAt = getLong(getColumnIndexOrThrow("created_at")),
    updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
)

fun Cursor.budget(): Budget = Budget(
    id = getLong(getColumnIndexOrThrow("id")),
    ledgerId = getLong(getColumnIndexOrThrow("ledger_id")),
    categoryId = if (isNull(getColumnIndexOrThrow("category_id"))) null
    else getLong(getColumnIndexOrThrow("category_id")),
    periodType = PeriodType.fromDb(getString(getColumnIndexOrThrow("period_type"))),
    amountMinor = getLong(getColumnIndexOrThrow("amount_minor")),
)

fun Cursor.recurringRule(): RecurringRule = RecurringRule(
    id = getLong(getColumnIndexOrThrow("id")),
    ledgerId = getLong(getColumnIndexOrThrow("ledger_id")),
    categoryId = getLong(getColumnIndexOrThrow("category_id")),
    type = TxnType.fromDb(getInt(getColumnIndexOrThrow("type"))),
    amountMinor = getLong(getColumnIndexOrThrow("amount_minor")),
    note = getString(getColumnIndexOrThrow("note")),
    interval = IntervalType.fromDb(getString(getColumnIndexOrThrow("interval"))),
    startOn = getLong(getColumnIndexOrThrow("start_on")),
    endOn = if (isNull(getColumnIndexOrThrow("end_on"))) null else getLong(getColumnIndexOrThrow("end_on")),
    nextOn = getLong(getColumnIndexOrThrow("next_on")),
    status = RuleStatus.fromDb(getString(getColumnIndexOrThrow("status"))),
    createdAt = getLong(getColumnIndexOrThrow("created_at")),
    updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
)

// ---------------------------------------------------------------------------
// DAOs
// ---------------------------------------------------------------------------

class LedgerDao(private val ops: DbOps) {

    suspend fun listAll(): List<Ledger> = ops.read { db ->
        db.query("ledgers", null, null, null, null, null, "sort_order ASC, id ASC").use { c ->
            buildList { while (c.moveToNext()) add(c.ledger()) }
        }
    }

    suspend fun byId(id: Long): Ledger? = ops.read { db ->
        db.query("ledgers", null, "id = ?", arrayOf("$id"), null, null, null).use { c ->
            if (c.moveToFirst()) c.ledger() else null
        }
    }

    suspend fun byName(name: String): Ledger? = ops.read { db ->
        db.query("ledgers", null, "name = ?", arrayOf(name), null, null, null).use { c ->
            if (c.moveToFirst()) c.ledger() else null
        }
    }

    suspend fun countLedgers(): Long = ops.read { db ->
        db.rawQuery("SELECT COUNT(*) FROM ledgers", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    suspend fun insert(name: String, now: Long): Long = ops.tx { db ->
        LedgerDatabase.insertLedger(db, name, nextSortOrder(db), now)
    }

    private fun nextSortOrder(db: SQLiteDatabase): Int {
        db.rawQuery("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM ledgers", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    suspend fun rename(id: Long, name: String): Int = ops.tx { db ->
        val values = ContentValues().apply { put("name", name) }
        db.update("ledgers", values, "id = ?", arrayOf("$id"))
    }

    suspend fun delete(id: Long): Int = ops.tx { db ->
        db.delete("ledgers", "id = ?", arrayOf("$id"))
    }
}

class CategoryDao(private val ops: DbOps) {

    suspend fun listForLedger(ledgerId: Long): List<Category> = ops.read { db ->
        db.query(
            "categories", null, "ledger_id = ?", arrayOf("$ledgerId"),
            null, null, "is_system DESC, sort_order ASC, id ASC",
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.category()) }
        }
    }

    suspend fun listAll(): List<Category> = ops.read { db ->
        db.query("categories", null, null, null, null, null, "ledger_id ASC, sort_order ASC").use { c ->
            buildList { while (c.moveToNext()) add(c.category()) }
        }
    }

    suspend fun byId(id: Long): Category? = ops.read { db ->
        db.query("categories", null, "id = ?", arrayOf("$id"), null, null, null).use { c ->
            if (c.moveToFirst()) c.category() else null
        }
    }

    suspend fun findByName(ledgerId: Long, name: String): Category? = ops.read { db ->
        db.query(
            "categories", null, "ledger_id = ? AND name = ? COLLATE NOCASE",
            arrayOf("$ledgerId", name), null, null, null,
        ).use { c ->
            if (c.moveToFirst()) c.category() else null
        }
    }

    suspend fun countByLedger(ledgerId: Long): Long = ops.read { db ->
        db.rawQuery("SELECT COUNT(*) FROM categories WHERE ledger_id = ?", arrayOf("$ledgerId")).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    suspend fun countTransactions(categoryId: Long): Long = ops.read { db ->
        db.rawQuery("SELECT COUNT(*) FROM transactions WHERE category_id = ?", arrayOf("$categoryId")).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    suspend fun countTransactionsForLedger(ledgerId: Long): Long = ops.read { db ->
        db.rawQuery("SELECT COUNT(*) FROM transactions WHERE ledger_id = ?", arrayOf("$ledgerId")).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    suspend fun insert(category: Category): Long = ops.tx { db ->
        val values = ContentValues().apply {
            put("ledger_id", category.ledgerId)
            put("name", category.name)
            put("icon_key", category.iconKey)
            put("color_key", category.colorKey)
            put("type", TxnType.toDb(category.type))
            put("is_system", if (category.isSystem) 1 else 0)
            put("sort_order", category.sortOrder)
        }
        db.insertOrThrow("categories", null, values)
    }

    suspend fun update(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        type: TxnType,
    ): Int = ops.tx { db ->
        val values = ContentValues().apply {
            put("name", name)
            put("icon_key", iconKey)
            put("color_key", colorKey)
            put("type", TxnType.toDb(type))
        }
        db.update("categories", values, "id = ?", arrayOf("$id"))
    }

    suspend fun delete(id: Long): Int = ops.tx { db ->
        db.delete("categories", "id = ?", arrayOf("$id"))
    }

    suspend fun deleteAllForLedger(ledgerId: Long): Int = ops.tx { db ->
        db.delete("categories", "ledger_id = ?", arrayOf("$ledgerId"))
    }
}

/** Filter specification for transaction queries. */
data class TxnFilter(
    val query: String? = null,
    val types: Set<TxnType>? = null,
    val categoryIds: Set<Long>? = null,
    val fromEpochDay: Long? = null,
    val throughEpochDay: Long? = null,
    val minAmountMinor: Long? = null,
    val maxAmountMinor: Long? = null,
    val sort: TxnSort = TxnSort.DATE_DESC,
)

enum class TxnSort { DATE_DESC, DATE_ASC, AMOUNT_DESC, AMOUNT_ASC }

class TransactionDao(private val ops: DbOps) {

    private fun buildWhere(
        ledgerId: Long,
        filter: TxnFilter?,
    ): Pair<String, Array<String>> {
        val clauses = mutableListOf("t.ledger_id = ?")
        val args = mutableListOf("$ledgerId")
        if (filter != null) {
            filter.query?.takeIf { it.isNotBlank() }?.let { q ->
                clauses.add("(t.note LIKE ? ESCAPE '\\' OR c.name LIKE ? ESCAPE '\\')")
                val like = "%${q.replace("%", "\\%").replace("_", "\\_")}%"
                args += like
                args += like
            }
            filter.types?.takeIf { it.isNotEmpty() }?.let { types ->
                clauses.add("t.type IN (${types.joinToString(",") { "?" }})")
                args += types.map { "${TxnType.toDb(it)}" }
            }
            filter.categoryIds?.takeIf { it.isNotEmpty() }?.let { ids ->
                clauses.add("t.category_id IN (${ids.joinToString(",") { "?" }})")
                args += ids.map { "$it" }
            }
            filter.fromEpochDay?.let {
                clauses.add("t.occurred_on >= ?")
                args += "$it"
            }
            filter.throughEpochDay?.let {
                clauses.add("t.occurred_on <= ?")
                args += "$it"
            }
            filter.minAmountMinor?.let {
                clauses.add("t.amount_minor >= ?")
                args += "$it"
            }
            filter.maxAmountMinor?.let {
                clauses.add("t.amount_minor <= ?")
                args += "$it"
            }
        }
        return clauses.joinToString(" AND ") to args.toTypedArray()
    }

    private fun orderFor(sort: TxnSort): String = when (sort) {
        TxnSort.DATE_DESC -> "t.occurred_on DESC, t.id DESC"
        TxnSort.DATE_ASC -> "t.occurred_on ASC, t.id ASC"
        TxnSort.AMOUNT_DESC -> "t.amount_minor DESC, t.occurred_on DESC"
        TxnSort.AMOUNT_ASC -> "t.amount_minor ASC, t.occurred_on ASC"
    }

    private val joinSql =
        "FROM transactions t LEFT JOIN categories c ON c.id = t.category_id"

    private val projection = arrayOf(
        "t.id", "t.ledger_id", "t.category_id", "t.type", "t.amount_minor", "t.note",
        "t.occurred_on", "t.recurring_rule_id", "t.created_at", "t.updated_at",
        "c.id AS c_id", "c.ledger_id AS c_ledger_id", "c.name AS c_name",
        "c.icon_key AS c_icon", "c.color_key AS c_color", "c.type AS c_type",
        "c.is_system AS c_system", "c.sort_order AS c_sort",
    )

    suspend fun query(ledgerId: Long, filter: TxnFilter? = null): List<TransactionWithCategory> =
        ops.read { db ->
            val (where, args) = buildWhere(ledgerId, filter)
            val sort = filter?.sort ?: TxnSort.DATE_DESC
            db.rawQuery(
                "SELECT ${projection.joinToString(", ")} $joinSql WHERE $where ORDER BY ${orderFor(sort)}",
                args,
            ).use { c ->
                buildList {
                    val idIdx = c.getColumnIndexOrThrow("c_id")
                    while (c.moveToNext()) {
                        if (c.isNull(idIdx)) {
                            add(
                                TransactionWithCategory(c.transaction(), null),
                            )
                        } else {
                            add(
                                TransactionWithCategory(
                                    c.transaction(),
                                    Category(
                                        id = c.getLong(c.getColumnIndexOrThrow("c_id")),
                                        ledgerId = c.getLong(c.getColumnIndexOrThrow("c_ledger_id")),
                                        name = c.getString(c.getColumnIndexOrThrow("c_name")),
                                        iconKey = c.getString(c.getColumnIndexOrThrow("c_icon")),
                                        colorKey = c.getString(c.getColumnIndexOrThrow("c_color")),
                                        type = TxnType.fromDb(c.getInt(c.getColumnIndexOrThrow("c_type"))),
                                        isSystem = c.getInt(c.getColumnIndexOrThrow("c_system")) == 1,
                                        sortOrder = c.getInt(c.getColumnIndexOrThrow("c_sort")),
                                    ),
                                ),
                            )
                        }
                    }
                }
            }
        }

    suspend fun byId(id: Long): TransactionEntry? = ops.read { db ->
        db.query("transactions", null, "id = ?", arrayOf("$id"), null, null, null).use { c ->
            if (c.moveToFirst()) c.transaction() else null
        }
    }

    suspend fun countForLedger(ledgerId: Long): Long = ops.read { db ->
        db.rawQuery("SELECT COUNT(*) FROM transactions WHERE ledger_id = ?", arrayOf("$ledgerId")).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    suspend fun countForCategory(categoryId: Long): Long = ops.read { db ->
        db.rawQuery("SELECT COUNT(*) FROM transactions WHERE category_id = ?", arrayOf("$categoryId")).use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    /** All transactions with original ids, used by backup export. */
    suspend fun listAllWithIds(): List<TransactionEntry> = ops.read { db ->
        db.query("transactions", null, null, null, null, null, "id ASC").use { c ->
            buildList { while (c.moveToNext()) add(c.transaction()) }
        }
    }

    suspend fun insert(t: TransactionEntry): Long = ops.tx { db ->
        val values = ContentValues().apply {
            put("ledger_id", t.ledgerId)
            put("category_id", t.categoryId)
            put("type", TxnType.toDb(t.type))
            put("amount_minor", t.amountMinor)
            put("note", t.note)
            put("occurred_on", t.occurredOn)
            if (t.recurringRuleId != null) put("recurring_rule_id", t.recurringRuleId)
            put("created_at", t.createdAt)
            put("updated_at", t.updatedAt)
        }
        db.insertOrThrow("transactions", null, values)
    }

    suspend fun update(t: TransactionEntry): Int = ops.tx { db ->
        val values = ContentValues().apply {
            put("ledger_id", t.ledgerId)
            put("category_id", t.categoryId)
            put("type", TxnType.toDb(t.type))
            put("amount_minor", t.amountMinor)
            put("note", t.note)
            put("occurred_on", t.occurredOn)
            put("recurring_rule_id", t.recurringRuleId)
            put("updated_at", t.updatedAt)
        }
        db.update("transactions", values, "id = ?", arrayOf("${t.id}"))
    }

    suspend fun delete(id: Long): Int = ops.tx { db ->
        db.delete("transactions", "id = ?", arrayOf("$id"))
    }
}

class BudgetDao(private val ops: DbOps) {

    suspend fun listAllWithIds(): List<Budget> = ops.read { db ->
        db.query("budgets", null, null, null, null, null, "id ASC").use { c ->
            buildList { while (c.moveToNext()) add(c.budget()) }
        }
    }

    suspend fun listForLedger(ledgerId: Long): List<Budget> = ops.read { db ->
        db.query("budgets", null, "ledger_id = ?", arrayOf("$ledgerId"), null, null, "id ASC").use { c ->
            buildList { while (c.moveToNext()) add(c.budget()) }
        }
    }

    suspend fun byId(id: Long): Budget? = ops.read { db ->
        db.query("budgets", null, "id = ?", arrayOf("$id"), null, null, null).use { c ->
            if (c.moveToFirst()) c.budget() else null
        }
    }

    suspend fun findByCategory(ledgerId: Long, categoryId: Long): Budget? = ops.read { db ->
        db.query(
            "budgets", null, "ledger_id = ? AND category_id = ?",
            arrayOf("$ledgerId", "$categoryId"), null, null, null,
        ).use { c ->
            if (c.moveToFirst()) c.budget() else null
        }
    }

    suspend fun insert(b: Budget): Long = ops.tx { db ->
        val values = ContentValues().apply {
            put("ledger_id", b.ledgerId)
            if (b.categoryId != null) put("category_id", b.categoryId)
            put("period_type", PeriodType.toDb(b.periodType))
            put("amount_minor", b.amountMinor)
        }
        db.insertOrThrow("budgets", null, values)
    }

    suspend fun update(b: Budget): Int = ops.tx { db ->
        val values = ContentValues().apply {
            put("category_id", b.categoryId)
            put("period_type", PeriodType.toDb(b.periodType))
            put("amount_minor", b.amountMinor)
        }
        db.update("budgets", values, "id = ?", arrayOf("${b.id}"))
    }

    suspend fun delete(id: Long): Int = ops.tx { db ->
        db.delete("budgets", "id = ?", arrayOf("$id"))
    }
}

class RecurringRuleDao(private val ops: DbOps) {

    suspend fun listAllWithIds(): List<RecurringRule> = ops.read { db ->
        db.query("recurring_rules", null, null, null, null, null, "id ASC").use { c ->
            buildList { while (c.moveToNext()) add(c.recurringRule()) }
        }
    }

    suspend fun listForLedger(ledgerId: Long): List<RecurringRule> = ops.read { db ->
        db.query("recurring_rules", null, "ledger_id = ?", arrayOf("$ledgerId"), null, null, "id ASC").use { c ->
            buildList { while (c.moveToNext()) add(c.recurringRule()) }
        }
    }

    suspend fun listActive(): List<RecurringRule> = ops.read { db ->
        db.query(
            "recurring_rules", null, "status = ?",
            arrayOf(RuleStatus.toDb(RuleStatus.ACTIVE)), null, null, "id ASC",
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.recurringRule()) }
        }
    }

    suspend fun byId(id: Long): RecurringRule? = ops.read { db ->
        db.query("recurring_rules", null, "id = ?", arrayOf("$id"), null, null, null).use { c ->
            if (c.moveToFirst()) c.recurringRule() else null
        }
    }

    suspend fun insert(r: RecurringRule): Long = ops.tx { db ->
        val values = ContentValues().apply {
            put("ledger_id", r.ledgerId)
            put("category_id", r.categoryId)
            put("type", TxnType.toDb(r.type))
            put("amount_minor", r.amountMinor)
            put("note", r.note)
            put("interval", IntervalType.toDb(r.interval))
            put("start_on", r.startOn)
            put("end_on", r.endOn)
            put("next_on", r.nextOn)
            put("status", RuleStatus.toDb(r.status))
            put("created_at", r.createdAt)
            put("updated_at", r.updatedAt)
        }
        db.insertOrThrow("recurring_rules", null, values)
    }

    suspend fun update(r: RecurringRule): Int = ops.tx { db ->
        val values = ContentValues().apply {
            put("category_id", r.categoryId)
            put("type", TxnType.toDb(r.type))
            put("amount_minor", r.amountMinor)
            put("note", r.note)
            put("interval", IntervalType.toDb(r.interval))
            put("start_on", r.startOn)
            put("end_on", r.endOn)
            put("next_on", r.nextOn)
            put("status", RuleStatus.toDb(r.status))
            put("updated_at", r.updatedAt)
        }
        db.update("recurring_rules", values, "id = ?", arrayOf("${r.id}"))
    }

    suspend fun delete(id: Long): Int = ops.tx { db ->
        db.delete("recurring_rules", "id = ?", arrayOf("$id"))
    }
}
