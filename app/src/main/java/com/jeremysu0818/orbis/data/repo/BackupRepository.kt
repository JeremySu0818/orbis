package com.jeremysu0818.orbis.data.repo

import android.content.ContentValues
import android.content.Context
import com.jeremysu0818.orbis.data.db.BudgetDao
import com.jeremysu0818.orbis.data.db.CategoryDao
import com.jeremysu0818.orbis.data.db.DbOps
import com.jeremysu0818.orbis.data.db.LedgerDao
import com.jeremysu0818.orbis.data.db.LedgerDatabase
import com.jeremysu0818.orbis.data.db.RecurringRuleDao
import com.jeremysu0818.orbis.data.db.TransactionDao
import com.jeremysu0818.orbis.data.prefs.SettingsStore
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.format.Money
import com.jeremysu0818.orbis.domain.io.BackupCodec
import com.jeremysu0818.orbis.domain.io.Csv
import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Locale

/** Outcome of a CSV import. */
data class ImportReport(
    val inserted: Int,
    val errors: List<CsvError>,
) {
    data class CsvError(val line: Int, val code: String, val arg: String = "")
}

/**
 * Data interchange: CSV export/import for spreadsheets and full JSON
 * backup/restore. Everything is local (SAF documents chosen by the user).
 */
class BackupRepository(
    private val ops: DbOps,
    private val ledgerDao: LedgerDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val budgetDao: BudgetDao,
    private val ruleDao: RecurringRuleDao,
    private val settingsStore: SettingsStore,
    private val context: Context,
) {

    // ---------- JSON backup ----------

    suspend fun exportJson(appVersion: String): String {
        val settings = settingsStore.settings.first()
        val doc = BackupCodec.BackupDocument(
            formatVersion = BackupCodec.CURRENT_FORMAT_VERSION,
            appVersion = appVersion,
            exportedAtMillis = System.currentTimeMillis(),
            currencyCode = settings.currencyCode,
            ledgers = ledgerDao.listAll(),
            categories = categoryDao.listAll(),
            transactions = transactionDao.listAllWithIds(),
            budgets = budgetDao.listAllWithIds(),
            recurringRules = ruleDao.listAllWithIds(),
        )
        return BackupCodec.encode(doc)
    }

    /**
     * Replaces all app data with the backup content. Throws
     * [BackupCodec.BackupException] on invalid input; nothing is modified in
     * that case (the whole operation runs in one transaction).
     */
    suspend fun restoreJson(text: String): Int = ops.tx { db ->
        val doc = BackupCodec.decode(text)
        db.delete("transactions", null, null)
        db.delete("budgets", null, null)
        db.delete("recurring_rules", null, null)
        db.delete("categories", null, null)
        db.delete("ledgers", null, null)
        for (l in doc.ledgers) insertLedgerRaw(db, l)
        for (c in doc.categories) insertCategoryRaw(db, c)
        for (r in doc.recurringRules) insertRuleRaw(db, r)
        for (t in doc.transactions) insertTransactionRaw(db, t)
        for (b in doc.budgets) insertBudgetRaw(db, b)
        doc.transactions.size
    }

    suspend fun clearAllData() = ops.tx { db ->
        db.delete("transactions", null, null)
        db.delete("budgets", null, null)
        db.delete("recurring_rules", null, null)
        db.delete("categories", null, null)
        db.delete("ledgers", null, null)
        Unit
    }

    // ---------- CSV ----------

    /** Exports one ledger's transactions as RFC 4180 CSV. */
    suspend fun exportCsv(ledgerId: Long): String {
        val ledger = ledgerDao.byId(ledgerId) ?: return Csv.HEADER + "\n"
        val currency = settingsStore.settings.first().currencyCode
        val exponent = Money.exponentFor(currency)
        val txns = transactionDao.query(ledgerId)
        val sb = StringBuilder()
        sb.append(Csv.HEADER).append("\n")
        for (t in txns) {
            val amount = Money.toBigDecimal(t.transaction.amountMinor, exponent).toPlainString()
            sb.append(
                Csv.buildRow(
                    DayUtil.formatIsoDate(t.transaction.occurredOn),
                    if (t.transaction.type == TxnType.INCOME) "income" else "expense",
                    t.category?.name ?: "",
                    amount,
                    t.transaction.note,
                    ledger.name,
                ),
            ).append("\n")
        }
        return sb.toString()
    }

    /**
     * Imports CSV rows. Ledgers are matched by exact name and created when
     * missing (together with their system categories); categories are matched
     * case-insensitively within the ledger and created as custom categories
     * when missing. Returns a per-row report.
     */
    suspend fun importCsv(
        text: String,
        currencyCode: String,
        locale: Locale,
    ): ImportReport = withContext(Dispatchers.IO) {
        val parsed = Csv.parse(text)
        val errors = parsed.errors.map {
            ImportReport.CsvError(it.row, it.code.name, it.arg)
        }.toMutableList()
        val ledgerCache = HashMap<String, Long>()
        val categoryCache = HashMap<String, Long>()
        var inserted = 0
        // Read existing ledgers before opening the write transaction (DAO
        // queries are suspending; the tx block itself is not).
        for (l in ledgerDao.listAll()) ledgerCache[l.name.lowercase(Locale.ROOT)] = l.id
        ops.tx { db ->

            for (row in parsed.rows) {
                val ledgerName = row.ledger
                if (ledgerName.isNullOrBlank()) {
                    errors += ImportReport.CsvError(row.line, "MISSING_LEDGER")
                    continue
                }
                val ledgerKey = ledgerName.lowercase(Locale.ROOT)
                val ledgerId = ledgerCache[ledgerKey] ?: run {
                    val now = System.currentTimeMillis()
                    val newId = LedgerDatabase.insertLedger(db, ledgerName, 0, now)
                    LedgerDatabase.seedSystemCategories(db, newId, context)
                    ledgerCache[ledgerKey] = newId
                    newId
                }

                val dateEpochDay = DayUtil.parseIsoDate(row.date)
                if (dateEpochDay == null) {
                    errors += ImportReport.CsvError(row.line, "BAD_DATE", row.date)
                    continue
                }
                val type = if (row.type == "income") TxnType.INCOME else TxnType.EXPENSE
                val amountMinor = Money.parse(row.amount, currencyCode, locale)
                if (amountMinor == null || amountMinor <= 0) {
                    errors += ImportReport.CsvError(row.line, "BAD_AMOUNT", row.amount)
                    continue
                }

                val cacheKey = "$ledgerId:${row.category.lowercase(Locale.ROOT)}"
                val categoryId = categoryCache[cacheKey] ?: run {
                    val existing = findCategoryByName(db, ledgerId, row.category)
                    if (existing != null) {
                        categoryCache[cacheKey] = existing
                        existing
                    } else {
                        val iconKey = if (type == TxnType.INCOME) "other_income" else "other_expense"
                        val values = ContentValues().apply {
                            put("ledger_id", ledgerId)
                            put("name", row.category)
                            put("icon_key", iconKey)
                            put("color_key", "6")
                            put("type", TxnType.toDb(type))
                            put("is_system", 0)
                            put("sort_order", 900)
                        }
                        db.insert("categories", null, values)
                    }
                }

                val now = System.currentTimeMillis()
                val values = ContentValues().apply {
                    put("ledger_id", ledgerId)
                    put("category_id", categoryId)
                    put("type", TxnType.toDb(type))
                    put("amount_minor", kotlin.math.abs(amountMinor))
                    put("note", row.note)
                    put("occurred_on", dateEpochDay)
                    put("created_at", now)
                    put("updated_at", now)
                }
                val id = db.insert("transactions", null, values)
                if (id > 0) inserted++ else errors += ImportReport.CsvError(row.line, "INSERT_FAILED")
            }
        }
        ImportReport(inserted, errors)
    }

    private fun findCategoryByName(db: android.database.sqlite.SQLiteDatabase, ledgerId: Long, name: String): Long? {
        db.query(
            "categories", arrayOf("id"), "ledger_id = ? AND name = ? COLLATE NOCASE",
            arrayOf("$ledgerId", name), null, null, null,
        ).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else null
        }
    }

    // ---------- raw inserts preserving ids (restore path) ----------

    private fun insertLedgerRaw(db: android.database.sqlite.SQLiteDatabase, l: Ledger) {
        val values = ContentValues().apply {
            put("id", l.id)
            put("name", l.name)
            put("sort_order", l.sortOrder)
            put("created_at", l.createdAt)
        }
        db.insertOrThrow("ledgers", null, values)
    }

    private fun insertCategoryRaw(db: android.database.sqlite.SQLiteDatabase, c: Category) {
        val values = ContentValues().apply {
            put("id", c.id)
            put("ledger_id", c.ledgerId)
            put("name", c.name)
            put("icon_key", c.iconKey)
            put("color_key", c.colorKey)
            put("type", TxnType.toDb(c.type))
            put("is_system", if (c.isSystem) 1 else 0)
            put("sort_order", c.sortOrder)
        }
        db.insertOrThrow("categories", null, values)
    }

    private fun insertTransactionRaw(db: android.database.sqlite.SQLiteDatabase, t: TransactionEntry) {
        val values = ContentValues().apply {
            put("id", t.id)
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

    private fun insertBudgetRaw(db: android.database.sqlite.SQLiteDatabase, b: Budget) {
        val values = ContentValues().apply {
            put("id", b.id)
            put("ledger_id", b.ledgerId)
            if (b.categoryId != null) put("category_id", b.categoryId)
            put("period_type", com.jeremysu0818.orbis.domain.model.PeriodType.toDb(b.periodType))
            put("amount_minor", b.amountMinor)
        }
        db.insertOrThrow("budgets", null, values)
    }

    private fun insertRuleRaw(db: android.database.sqlite.SQLiteDatabase, r: RecurringRule) {
        val values = ContentValues().apply {
            put("id", r.id)
            put("ledger_id", r.ledgerId)
            put("category_id", r.categoryId)
            put("type", TxnType.toDb(r.type))
            put("amount_minor", r.amountMinor)
            put("note", r.note)
            put("interval", com.jeremysu0818.orbis.domain.model.IntervalType.toDb(r.interval))
            put("start_on", r.startOn)
            if (r.endOn != null) put("end_on", r.endOn)
            put("next_on", r.nextOn)
            put("status", com.jeremysu0818.orbis.domain.model.RuleStatus.toDb(r.status))
            put("created_at", r.createdAt)
            put("updated_at", r.updatedAt)
        }
        db.insertOrThrow("recurring_rules", null, values)
    }
}
