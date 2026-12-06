package com.jeremysu0818.orbis.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.domain.model.TxnType

/**
 * Local SQLite storage. The app is fully offline: every byte lives in this
 * database (plus DataStore preferences for app settings).
 */
class LedgerDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext: Context = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        createSchema(db)
        seedDefaultData(db, appContext)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the initial schema. Future migrations should be added
        // here step by step (oldVersion+1 .. newVersion). Destructive
        // recreation is intentionally avoided: user data must survive.
        if (oldVersion < 2) {
            // v2: housing and subscriptions were seeded with the same chart
            // color key, so both donut segments rendered the same green.
            // Move subscriptions to the red accent. Only rows still holding
            // the old seed value change, so user-customized colors survive.
            db.execSQL(
                "UPDATE categories SET color_key = '9' " +
                    "WHERE is_system = 1 AND icon_key = 'subscriptions' AND color_key = '2'",
            )
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    companion object {
        const val DB_NAME = "orbis.db"
        const val DB_VERSION = 2

        @Volatile
        private var instance: LedgerDatabase? = null

        fun getInstance(context: Context): LedgerDatabase =
            instance ?: synchronized(this) {
                instance ?: LedgerDatabase(context).also { instance = it }
            }

        fun createSchema(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE ledgers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    sort_order INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE categories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    ledger_id INTEGER NOT NULL REFERENCES ledgers(id) ON DELETE CASCADE,
                    name TEXT NOT NULL,
                    icon_key TEXT NOT NULL,
                    color_key TEXT NOT NULL,
                    type INTEGER NOT NULL,
                    is_system INTEGER NOT NULL DEFAULT 0,
                    sort_order INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_categories_ledger ON categories(ledger_id)")
            db.execSQL(
                """
                CREATE TABLE recurring_rules (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    ledger_id INTEGER NOT NULL REFERENCES ledgers(id) ON DELETE CASCADE,
                    category_id INTEGER NOT NULL REFERENCES categories(id),
                    type INTEGER NOT NULL,
                    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
                    note TEXT NOT NULL DEFAULT '',
                    interval TEXT NOT NULL,
                    start_on INTEGER NOT NULL,
                    end_on INTEGER,
                    next_on INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_rules_due ON recurring_rules(ledger_id, status, next_on)")
            db.execSQL(
                """
                CREATE TABLE transactions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    ledger_id INTEGER NOT NULL REFERENCES ledgers(id) ON DELETE CASCADE,
                    category_id INTEGER NOT NULL REFERENCES categories(id),
                    type INTEGER NOT NULL,
                    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0),
                    note TEXT NOT NULL DEFAULT '',
                    occurred_on INTEGER NOT NULL,
                    recurring_rule_id INTEGER REFERENCES recurring_rules(id) ON DELETE SET NULL,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_txns_ledger_day ON transactions(ledger_id, occurred_on)")
            db.execSQL("CREATE INDEX idx_txns_category ON transactions(category_id)")
            db.execSQL("CREATE INDEX idx_txns_rule ON transactions(recurring_rule_id)")
            db.execSQL(
                """
                CREATE TABLE budgets (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    ledger_id INTEGER NOT NULL REFERENCES ledgers(id) ON DELETE CASCADE,
                    category_id INTEGER REFERENCES categories(id) ON DELETE CASCADE,
                    period_type TEXT NOT NULL,
                    amount_minor INTEGER NOT NULL CHECK(amount_minor > 0)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_budgets_ledger ON budgets(ledger_id)")
        }

        /** Seeds the initial ledger with localized system categories. */
        fun seedDefaultData(db: SQLiteDatabase, context: Context? = null) {
            // Seeding with localized names happens through LedgerRepository
            // (it has access to resources); this variant inserts English
            // fallbacks used only by tests/tools.
            if (context == null) return
            val now = System.currentTimeMillis()
            db.beginTransaction()
            try {
                val ledgerId = insertLedger(db, context.getString(R.string.default_ledger_name), 0, now)
                seedSystemCategories(db, ledgerId, context)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        fun insertLedger(db: SQLiteDatabase, name: String, sortOrder: Int, now: Long): Long {
            val values = android.content.ContentValues().apply {
                put("name", name)
                put("sort_order", sortOrder)
                put("created_at", now)
            }
            return db.insertOrThrow("ledgers", null, values)
        }

        fun insertCategory(
            db: SQLiteDatabase,
            ledgerId: Long,
            name: String,
            iconKey: String,
            colorKey: String,
            type: TxnType,
            isSystem: Boolean,
            sortOrder: Int,
        ): Long {
            val values = android.content.ContentValues().apply {
                put("ledger_id", ledgerId)
                put("name", name)
                put("icon_key", iconKey)
                put("color_key", colorKey)
                put("type", TxnType.toDb(type))
                put("is_system", if (isSystem) 1 else 0)
                put("sort_order", sortOrder)
            }
            return db.insertOrThrow("categories", null, values)
        }

        /** Default category set created for every new ledger. */
        fun seedSystemCategories(db: SQLiteDatabase, ledgerId: Long, context: Context) {
            val expense = listOf(
                Triple(R.string.cat_food, "food", "0"),
                Triple(R.string.cat_transport, "transport", "5"),
                Triple(R.string.cat_groceries, "groceries", "1"),
                Triple(R.string.cat_housing, "housing", "2"),
                Triple(R.string.cat_utilities, "utilities", "8"),
                Triple(R.string.cat_health, "health", "9"),
                Triple(R.string.cat_entertainment, "entertainment", "7"),
                Triple(R.string.cat_shopping, "shopping", "3"),
                Triple(R.string.cat_education, "education", "5"),
                Triple(R.string.cat_travel, "travel", "4"),
                Triple(R.string.cat_subscriptions, "subscriptions", "9"),
                Triple(R.string.cat_other_expense, "other_expense", "6"),
            )
            val income = listOf(
                Triple(R.string.cat_salary, "salary", "1"),
                Triple(R.string.cat_bonus, "bonus", "8"),
                Triple(R.string.cat_investment, "investment", "7"),
                Triple(R.string.cat_refund, "refund", "4"),
                Triple(R.string.cat_other_income, "other_income", "6"),
            )
            expense.forEachIndexed { i, (nameRes, icon, color) ->
                insertCategory(db, ledgerId, context.getString(nameRes), icon, color, TxnType.EXPENSE, true, i)
            }
            income.forEachIndexed { i, (nameRes, icon, color) ->
                insertCategory(db, ledgerId, context.getString(nameRes), icon, color, TxnType.INCOME, true, i)
            }
        }
    }
}
