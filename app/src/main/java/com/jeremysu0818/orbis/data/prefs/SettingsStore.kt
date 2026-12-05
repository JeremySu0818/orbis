package com.jeremysu0818.orbis.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.jeremysu0818.orbis.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "orbis_settings")

/** Persisted app settings (everything except the boot-critical language). */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val currencyCode: String = "USD",
    val selectedLedgerId: Long? = null,
)

class SettingsStore(private val context: Context) {

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            dynamicColor = prefs[KEY_DYNAMIC] ?: defaultDynamicColor(),
            currencyCode = prefs[KEY_CURRENCY] ?: defaultCurrencyFor(context),
            selectedLedgerId = prefs[KEY_LEDGER],
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[KEY_THEME] = mode.name }

    suspend fun setDynamicColor(enabled: Boolean) = edit { it[KEY_DYNAMIC] = enabled }

    suspend fun setCurrencyCode(code: String) = edit { it[KEY_CURRENCY] = code }

    suspend fun setSelectedLedgerId(id: Long?) = edit { prefs: MutablePreferences ->
        if (id == null) prefs.remove(KEY_LEDGER) else prefs[KEY_LEDGER] = id
    }

    private suspend fun edit(block: (MutablePreferences) -> Unit) {
        context.dataStore.edit(block)
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC = booleanPreferencesKey("dynamic_color")
        private val KEY_CURRENCY = stringPreferencesKey("currency_code")
        private val KEY_LEDGER = longPreferencesKey("selected_ledger_id")

        fun defaultDynamicColor(): Boolean =
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

        /**
         * Reasonable currency default: the in-app language wins when set
         * explicitly, otherwise the device locale region is used. Only
         * consulted until the user picks a currency themselves.
         */
        fun defaultCurrencyFor(context: Context): String {
            val region = when (LanguageStore.peek(context)) {
                LanguageStore.EN -> "US"
                LanguageStore.ZH_TW -> "TW"
                LanguageStore.JA -> "JP"
                LanguageStore.KO -> "KR"
                else -> context.resources.configuration.locales?.get(0)?.country
                    ?: Locale.getDefault().country
            }
            return currencyForRegion(region)
        }

        fun currencyForRegion(region: String): String = when (region) {
            "TW" -> "TWD"
            "JP" -> "JPY"
            "KR" -> "KRW"
            "CN" -> "CNY"
            "HK" -> "HKD"
            "SG" -> "SGD"
            "GB" -> "GBP"
            "AU", "NZ" -> "AUD"
            "AT", "BE", "HR", "CY", "EE", "FI", "FR", "DE", "GR", "IE", "IT",
            "LV", "LT", "LU", "MT", "NL", "PT", "SK", "SI", "ES", "SE", "RE",
            "MF", "BL", "PM", "TF", "AX",
            -> "EUR"
            else -> "USD"
        }
    }
}
