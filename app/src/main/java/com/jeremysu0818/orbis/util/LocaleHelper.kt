package com.jeremysu0818.orbis.util

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.jeremysu0818.orbis.data.prefs.LanguageStore
import java.util.Locale

/**
 * In-app language switching that works across all supported API levels:
 *
 *  - API 33+: uses the platform per-app [LocaleManager];
 *  - API 26-32: wraps the base context with an overridden locale in
 *    [android.app.Activity.attachBaseContext] (sourced synchronously from
 *    [LanguageStore]).
 *
 * After changing the language the activity is recreated so every string,
 * formatter and color resource re-resolves immediately.
 */
object LocaleHelper {

    /** Resolves a language tag ("system", "en", "zh-TW", "ja", "ko") to a Locale. */
    fun resolveLanguageTag(tag: String?): Locale? = when (tag) {
        null, LanguageStore.SYSTEM, "" -> null
        else -> Locale.forLanguageTag(tag).takeIf { it.language.isNotEmpty() }
    }

    /** The locale whose strings are currently active for this context. */
    fun activeLocale(context: Context): Locale =
        context.resources.configuration.locales?.get(0) ?: Locale.getDefault()

    /** Wraps a base context with the persisted in-app locale, if any. */
    fun wrapBaseContext(base: Context): Context {
        val tag = LanguageStore.peek(base)
        val locale = resolveLanguageTag(tag) ?: return base
        val config = Configuration(base.resources.configuration)
        config.setLocales(android.os.LocaleList.forLanguageTags(locale.toLanguageTag()))
        return base.createConfigurationContext(config)
    }

    /**
     * Persists [tag] and recreates [activity] so the new language applies to
     * the whole UI. [tag] = LanguageStore.SYSTEM restores system behavior.
     */
    fun applyLanguage(activity: android.app.Activity, tag: String) {
        LanguageStore.get(activity).set(tag)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = activity.getSystemService(LocaleManager::class.java)
            localeManager.applicationLocales =
                if (tag == LanguageStore.SYSTEM) {
                    android.os.LocaleList.getEmptyLocaleList()
                } else {
                    android.os.LocaleList.forLanguageTags(tag)
                }
        }
        activity.recreate()
    }
}
