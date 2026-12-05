package com.jeremysu0818.orbis

import android.app.Application
import com.jeremysu0818.orbis.di.AppContainer
import kotlinx.coroutines.launch

class OrbisApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Materialize any due recurring transactions in the background at
        // startup; the UI observes the database and updates automatically.
        container.appScope.launch {
            runCatching { container.runStartupSync() }
        }
    }
}
