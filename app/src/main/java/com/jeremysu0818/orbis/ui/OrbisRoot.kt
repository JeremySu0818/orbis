package com.jeremysu0818.orbis.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.foundation.layout.WindowInsets
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.data.prefs.AppSettings
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.ui.budgets.BudgetsScreen
import com.jeremysu0818.orbis.ui.categories.CategoriesScreen
import com.jeremysu0818.orbis.ui.home.HomeScreen
import com.jeremysu0818.orbis.ui.ledgers.LedgersScreen
import com.jeremysu0818.orbis.ui.settings.SettingsScreen
import com.jeremysu0818.orbis.ui.stats.StatsScreen
import com.jeremysu0818.orbis.ui.transactions.EditTransactionSheet
import com.jeremysu0818.orbis.ui.transactions.TransactionsScreen
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val STATS = "stats"
    const val BUDGETS = "budgets"
    const val SETTINGS = "settings"
    const val TRANSACTIONS = "transactions"
    const val LEDGERS = "ledgers"
    const val CATEGORIES = "categories"
}

/** What the add/edit sheet should show. NO_IDs mean "create new". */
data class EditorRequest(
    val transactionId: Long = TransactionEntry.NO_ID,
    val ruleId: Long = RecurringRule.NO_ID,
) {
    val isRuleEdit: Boolean get() = ruleId != RecurringRule.NO_ID
    val isEdit: Boolean get() = transactionId != TransactionEntry.NO_ID
}

/** Cross-screen callbacks handed to every screen. */
class UiActions(
    val openEditor: (EditorRequest) -> Unit,
    val navigate: (String) -> Unit,
    val back: () -> Unit,
    val snackbarHost: SnackbarHostState,
)

data class RootState(
    val settings: AppSettings = AppSettings(),
    val ledgers: List<Ledger> = emptyList(),
    val ledger: Ledger? = null,
)

/** Resolves the active ledger (selected id, falling back to the first). */
class RootViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<RootState> = combine(
        container.settingsStore.settings,
        container.ledgerRepository.observeLedgers(),
    ) { settings, ledgers ->
        RootState(
            settings = settings,
            ledgers = ledgers,
            ledger = ledgers.firstOrNull { it.id == settings.selectedLedgerId }
                ?: ledgers.firstOrNull(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RootState())

    fun selectLedger(id: Long) {
        viewModelScope.launch { container.settingsStore.setSelectedLedgerId(id) }
    }
}

private data class NavDestination(
    val route: String,
    val icon: ImageVector,
    val labelRes: Int,
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(Routes.HOME, Icons.Rounded.Home, R.string.nav_home),
    NavDestination(Routes.STATS, Icons.Rounded.Insights, R.string.nav_stats),
    NavDestination(Routes.BUDGETS, Icons.Rounded.AccountBalanceWallet, R.string.nav_budgets),
    NavDestination(Routes.SETTINGS, Icons.Rounded.Settings, R.string.nav_settings),
)

/**
 * App shell: adaptive navigation (short bar on compact, wide rail on
 * medium+) plus the shared transaction editor sheet.
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun OrbisRoot() {
    val rootVm: RootViewModel = orbisViewModel { RootViewModel(it) }
    val root by rootVm.state.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val railState = rememberWideNavigationRailState()
    var editorRequest by remember { mutableStateOf<EditorRequest?>(null) }
    val context = LocalContext.current

    val activity = remember(context) { context.findActivity() }
    val windowSizeClass = activity?.let { calculateWindowSizeClass(it) }
    val useRail = windowSizeClass != null &&
        windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
    val scope = rememberCoroutineScope()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // System back pops the nav stack whenever there is anything above the
    // start destination (pushed tabs like transactions or a budgets page
    // opened via 顯示全部, plus the drill-in routes). On Home the stack is
    // one deep, so back stays free to leave the app. Dialogs (editor sheet,
    // filter sheet) consume back before this ever sees it.
    BackHandler(enabled = navController.previousBackStackEntry != null) {
        navController.popBackStack()
    }

    val actions = remember(snackbarHostState, navController) {
        UiActions(
            openEditor = { editorRequest = it },
            navigate = { route -> navController.navigate(route) },
            back = { navController.popBackStack() },
            snackbarHost = snackbarHostState,
        )
    }
    val ledgerId = root.ledger?.id ?: Ledger.NO_ID

    fun select(dest: String) {
        // Plain pop-to-start + singleTop. The saveState/restoreState variants
        // resurrect saved back-stack entries and, combined with launchSingleTop,
        // no-op or swap tabs when the selected slot is tapped from a pushed
        // route (home → 顯示全部 → budgets → home trap). Screen state lives in
        // per-entry ViewModels, which pop discards regardless, so saving the
        // entry buys nothing here.
        navController.navigate(dest) {
            popUpTo(Routes.HOME) { inclusive = false }
            launchSingleTop = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!useRail) {
                // Baseline NavigationBar on purpose: the alpha's
                // ShortNavigationBar misroutes touches between items and
                // drops the selected item from the accessibility tree.
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    NAV_DESTINATIONS.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { select(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(stringResource(dest.labelRes)) },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { inner ->
        Row(Modifier.fillMaxSize().padding(inner)) {
            if (useRail) {
                WideNavigationRail(
                    state = railState,
                    colors = androidx.compose.material3.WideNavigationRailDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    NAV_DESTINATIONS.forEach { dest ->
                        WideNavigationRailItem(
                            selected = currentRoute == dest.route,
                            onClick = { select(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(stringResource(dest.labelRes)) },
                            railExpanded = railState.currentValue ==
                                androidx.compose.material3.WideNavigationRailValue.Expanded,
                        )
                    }
                }
            }
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        actions = actions,
                        ledgerId = ledgerId,
                        ledgerName = root.ledger?.name.orEmpty(),
                        ledgers = root.ledgers,
                        onSelectLedger = rootVm::selectLedger,
                        onManageLedgers = { navController.navigate(Routes.LEDGERS) },
                    )
                }
                composable(Routes.STATS) { StatsScreen(actions) }
                composable(Routes.BUDGETS) { BudgetsScreen(actions) }
                composable(Routes.SETTINGS) { SettingsScreen(actions, activity) }
                composable(Routes.TRANSACTIONS) { TransactionsScreen(actions) }
                composable(Routes.LEDGERS) { LedgersScreen(actions) }
                composable(Routes.CATEGORIES) { CategoriesScreen(actions) }
            }
        }
    }

    editorRequest?.let { request ->
        EditTransactionSheet(
            request = request,
            ledgerId = ledgerId,
            onDismiss = { editorRequest = null },
            onResult = { result ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(result.messageRes))
                }
            },
            onManageCategories = {
                editorRequest = null
                navController.navigate(Routes.CATEGORIES)
            },
        )
    }
}

private tailrec fun android.content.Context.findActivity(): ComponentActivity? =
    when (this) {
        is ComponentActivity -> this
        is android.content.ContextWrapper -> baseContext.findActivity()
        else -> null
    }