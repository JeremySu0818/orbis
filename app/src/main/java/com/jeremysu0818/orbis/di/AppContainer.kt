package com.jeremysu0818.orbis.di

import android.content.Context
import com.jeremysu0818.orbis.data.db.BudgetDao
import com.jeremysu0818.orbis.data.db.CategoryDao
import com.jeremysu0818.orbis.data.db.ChangeBus
import com.jeremysu0818.orbis.data.db.DbOps
import com.jeremysu0818.orbis.data.db.LedgerDao
import com.jeremysu0818.orbis.data.db.LedgerDatabase
import com.jeremysu0818.orbis.data.db.RecurringRuleDao
import com.jeremysu0818.orbis.data.db.TransactionDao
import com.jeremysu0818.orbis.data.prefs.AppSettings
import com.jeremysu0818.orbis.data.prefs.LanguageStore
import com.jeremysu0818.orbis.data.prefs.SettingsStore
import com.jeremysu0818.orbis.data.repo.BackupRepository
import com.jeremysu0818.orbis.data.repo.BudgetRepository
import com.jeremysu0818.orbis.data.repo.CategoryRepository
import com.jeremysu0818.orbis.data.repo.LedgerRepository
import com.jeremysu0818.orbis.data.repo.RecurringRepository
import com.jeremysu0818.orbis.data.repo.TransactionRepository
import com.jeremysu0818.orbis.data.sync.RecurrenceSync
import com.jeremysu0818.orbis.domain.format.L10nFormatters
import com.jeremysu0818.orbis.util.LocaleHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Locale

/** Everything the app environment resolves to for the current settings. */
data class AppEnvironment(
    val settings: com.jeremysu0818.orbis.data.prefs.AppSettings,
    val locale: Locale,
    val formatters: L10nFormatters,
    val languageTag: String,
)

/**
 * Manual dependency container (no reflection/DI framework): constructed once
 * in [com.jeremysu0818.orbis.OrbisApp] and handed to ViewModels through the
 * application instance.
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob())

    val changeBus = ChangeBus()
    val database = LedgerDatabase.getInstance(context)
    val dbOps = DbOps(database, changeBus)

    val settingsStore = SettingsStore(context)
    val languageStore = LanguageStore.get(context)

    private val ledgerDao = LedgerDao(dbOps)
    private val categoryDao = CategoryDao(dbOps)
    private val transactionDao = TransactionDao(dbOps)
    private val budgetDao = BudgetDao(dbOps)
    private val ruleDao = RecurringRuleDao(dbOps)

    val ledgerRepository = LedgerRepository(ledgerDao, dbOps, changeBus, context)
    val categoryRepository = CategoryRepository(categoryDao, changeBus)
    val transactionRepository = TransactionRepository(transactionDao, changeBus)
    val budgetRepository = BudgetRepository(budgetDao, changeBus)
    val recurringRepository = RecurringRepository(ruleDao, changeBus)
    val backupRepository = BackupRepository(
        dbOps, ledgerDao, categoryDao, transactionDao, budgetDao, ruleDao, settingsStore, context,
    )
    val recurrenceSync = RecurrenceSync(dbOps, ruleDao, transactionDao)

    /**
     * Settings + effective locale + ready-to-use formatters. The locale is
     * resolved from the in-app language preference (or the device locale for
     * "system"), which is what all date/number/currency rendering uses.
     */
    val environment: StateFlow<AppEnvironment> =
        combine(settingsStore.settings, languageStore.current) { settings, tag ->
            val locale = LocaleHelper.resolveLanguageTag(tag)
                ?: context.resources.configuration.locales?.get(0)
                ?: Locale.getDefault()
            AppEnvironment(settings, locale, L10nFormatters(locale), tag)
        }.stateIn(appScope, SharingStarted.Eagerly, initialEnvironment(context))

    private fun initialEnvironment(context: Context): AppEnvironment {
        val settings = AppSettings(
            currencyCode = SettingsStore.defaultCurrencyFor(context),
        )
        val locale = context.resources.configuration.locales?.get(0) ?: Locale.getDefault()
        return AppEnvironment(settings, locale, L10nFormatters(locale), LanguageStore.SYSTEM)
    }

    /** One-shot startup hook: materialize recurring transactions. */
    suspend fun runStartupSync() {
        recurrenceSync.syncAll(com.jeremysu0818.orbis.domain.format.DayUtil.today())
    }
}
