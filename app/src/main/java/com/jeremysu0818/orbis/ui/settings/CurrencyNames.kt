package com.jeremysu0818.orbis.ui.settings

import java.util.Currency
import java.util.Locale

/** Localized currency display name, e.g. "US Dollar (USD)". */
internal fun currencyDisplayName(locale: Locale, code: String): String {
    val display = try {
        // Explicit getter: Kotlin's synthetic property `displayName` comes from
        // the no-arg overload and cannot be invoked with a Locale argument.
        Currency.getInstance(code).getDisplayName(locale)
    } catch (e: IllegalArgumentException) {
        null
    }
    return if (display != null) "$display ($code)" else code
}