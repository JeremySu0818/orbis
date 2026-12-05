package com.jeremysu0818.orbis.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jeremysu0818.orbis.OrbisApp
import com.jeremysu0818.orbis.di.AppContainer

/** Provided once at the composition root by MainActivity. */
val LocalAppContainer = staticCompositionLocalOf<OrbisApp> {
    error("OrbisApp container not provided")
}

/**
 * ViewModel access bound to the manual DI container. [key] recreates the
 * ViewModel when it changes (e.g. when the active ledger switches).
 *
 * Inline + reified so [T] can be resolved without an explicit class token.
 */
@Composable
inline fun <reified T : ViewModel> orbisViewModel(
    key: String? = null,
    crossinline creator: (AppContainer) -> T,
): T {
    val container = LocalAppContainer.current.container
    return viewModel(
        key = key,
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <V : ViewModel> create(modelClass: Class<V>): V =
                creator(container) as V
        },
    )
}