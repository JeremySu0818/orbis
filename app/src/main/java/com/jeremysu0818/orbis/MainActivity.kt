package com.jeremysu0818.orbis

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.jeremysu0818.orbis.data.prefs.AppSettings
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.model.ThemeMode
import com.jeremysu0818.orbis.ui.OrbisRoot
import com.jeremysu0818.orbis.ui.LocalAppContainer
import com.jeremysu0818.orbis.ui.theme.OrbisTheme
import com.jeremysu0818.orbis.util.LocaleHelper
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** Applies the in-app language before any resources are inflated. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapBaseContext(newBase))
    }

    private val app: OrbisApp get() = application as OrbisApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by app.container.settingsStore.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            OrbisTheme(
                darkTheme = darkTheme,
                dynamicColor = settings.dynamicColor,
            ) {
                CompositionLocalProvider(LocalAppContainer provides app) {
                    OrbisRoot()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Materialize any recurring transactions that came due while the app
        // was closed; the UI observes the database and refreshes automatically.
        lifecycleScope.launch {
            runCatching { app.container.runStartupSync() }
        }
    }
}