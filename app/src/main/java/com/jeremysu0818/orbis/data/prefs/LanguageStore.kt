package com.jeremysu0818.orbis.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Boot-critical language preference.
 *
 * Stored in SharedPreferences because [android.app.Activity.attachBaseContext]
 * must resolve the locale synchronously before any coroutine/DI infrastructure
 * exists. Everything else lives in DataStore (see [SettingsStore]).
 */
class LanguageStore private constructor(private val prefs: android.content.SharedPreferences) {

    private val _current = MutableStateFlow(prefs.getString(KEY_LANGUAGE, SYSTEM) ?: SYSTEM)
    val current: StateFlow<String> = _current

    fun set(tag: String) {
        prefs.edit().putString(KEY_LANGUAGE, tag).apply()
        _current.value = tag
    }

    companion object {
        const val SYSTEM = "system"
        const val EN = "en"
        const val ZH_TW = "zh-TW"
        const val JA = "ja"
        const val KO = "ko"

        val SUPPORTED: List<String> = listOf(SYSTEM, EN, ZH_TW, JA, KO)

        private const val PREFS_NAME = "orbis_boot"
        private const val KEY_LANGUAGE = "language"

        @Volatile
        private var instance: LanguageStore? = null

        fun get(context: Context): LanguageStore =
            instance ?: synchronized(this) {
                instance ?: LanguageStore(
                    context.applicationContext
                        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                ).also { instance = it }
            }

        /** Synchronous read used from Activity.attachBaseContext. */
        fun peek(context: Context): String =
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE, SYSTEM) ?: SYSTEM
    }
}
