package com.jeremysu0818.orbis.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.BudgetEngine
import com.jeremysu0818.orbis.domain.Statistics
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.PeriodType
import com.jeremysu0818.orbis.domain.model.TransactionWithCategory
import com.jeremysu0818.orbis.ui.EditorRequest
import com.jeremysu0818.orbis.ui.Routes
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.DayHeader
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.components.SectionHeader
import com.jeremysu0818.orbis.ui.components.TransactionRow
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.model.DayGroup
import com.jeremysu0818.orbis.ui.model.dayLabel
import com.jeremysu0818.orbis.ui.model.toDayGroups
import com.jeremysu0818.orbis.ui.theme.heroMoneyStyle
import com.jeremysu0818.orbis.ui.theme.moneyStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

class HomeViewModel(
    private val container: AppContainer,
    private val ledgerId: Long,
) : ViewModel() {

    data class BudgetRow(
        val id: Long,
        val title: String,
        val iconKey: String,
        val colorKey: String,
        val spentText: String,
        val amountText: String,
        val remainingText: String,
        val percentText: String,
        val fraction: Float,
        val isOver: Boolean,
        val periodLabelRes: Int,
    )

    data class UiState(
        val incomeText: String = "",
        val expenseText: String = "",
        val balanceText: String = "",
        val vsLastMonthText: String? = null,
        val vsLastMonthUp: Boolean = false,
        val budgets: List<BudgetRow> = emptyList(),
        val days: List<DayGroup> = emptyList(),
        val hasTransactions: Boolean = false,
    )

    val env = container.environment

    val ui: StateFlow<UiState> = combine(
        container.transactionRepository.observeAll(ledgerId),
        container.budgetRepository.observeBudgets(ledgerId),
        container.categoryRepository.observeCategories(ledgerId),
        container.environment,
    ) { txns, budgets, categories, environment ->
        computeState(txns, budgets, categories, environment)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private fun computeState(
        txns: List<TransactionWithCategory>,
        budgets: List<Budget>,
        categories: List<Category>,
        environment: com.jeremysu0818.orbis.di.AppEnvironment,
    ): UiState {
        val ctx = container.appContext
        val f = environment.formatters
        val currency = environment.settings.currencyCode
        val today = DayUtil.today()
        val month = DayUtil.yearMonthOf(today)
        val thisMonth = Statistics.summarizeInWindow(
            txns.map { it.transaction },
            DayUtil.startOfMonth(month),
            DayUtil.endOfMonth(month),
        )
        val lastMonth = Statistics.summarizeInWindow(
            txns.map { it.transaction },
            DayUtil.startOfMonth(month.minusMonths(1)),
            DayUtil.endOfMonth(month.minusMonths(1)),
        )
        val vsText = if (lastMonth.expenseMinor > 0 && thisMonth.expenseMinor > 0) {
            val fraction =
                (thisMonth.expenseMinor - lastMonth.expenseMinor).toFloat() /
                    lastMonth.expenseMinor.toFloat()
            "${f.percent(fraction)} ${ctx.getString(R.string.vs_last_month)}"
        } else {
            null
        }

        val categoriesById = categories.associateBy { it.id }
        val progress = BudgetEngine.progressAll(
            budgets,
            txns.map { it.transaction },
            LocalDate.ofEpochDay(today),
            categoriesById,
        ).sortedByDescending { it.progressFraction }

        val budgetRows = progress.map { p ->
            val isCategory = p.budget.categoryId != null
            val title = if (isCategory) {
                p.category?.name ?: ctx.getString(R.string.no_category_budget)
            } else {
                ctx.getString(R.string.budget_total)
            }
            BudgetRow(
                id = p.budget.id,
                title = title,
                iconKey = p.category?.iconKey ?: "budget",
                colorKey = p.category?.colorKey ?: "0",
                spentText = f.currency(p.spentMinor, currency),
                amountText = f.currency(p.budget.amountMinor, currency),
                remainingText = if (p.isOverBudget) {
                    ctx.getString(R.string.budget_over_by, f.currency(-p.remainingMinor, currency))
                } else {
                    ctx.getString(
                        R.string.budget_remaining,
                        f.currency(p.remainingMinor, currency),
                    )
                },
                percentText = f.percent(p.progressFraction.coerceAtMost(9.99f)),
                fraction = p.progressFraction,
                isOver = p.isOverBudget,
                periodLabelRes = if (p.budget.periodType == PeriodType.WEEKLY) {
                    R.string.period_weekly
                } else {
                    R.string.period_monthly
                },
            )
        }

        val recent = txns.take(RECENT_LIMIT)
        val days = recent.toDayGroups(f, currency, ctx.getString(R.string.cat_other_expense))

        return UiState(
            incomeText = f.currency(thisMonth.incomeMinor, currency),
            expenseText = f.currency(thisMonth.expenseMinor, currency),
            balanceText = f.currency(thisMonth.netMinor, currency),
            vsLastMonthText = vsText,
            vsLastMonthUp = thisMonth.expenseMinor >= lastMonth.expenseMinor,
            budgets = budgetRows,
            days = days,
            hasTransactions = txns.isNotEmpty(),
        )
    }

    private companion object {
        const val RECENT_LIMIT = 10
    }
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

@Composable
fun HomeScreen(
    actions: UiActions,
    ledgerId: Long,
    ledgerName: String,
    ledgers: List<Ledger>,
    onSelectLedger: (Long) -> Unit,
    onManageLedgers: () -> Unit,
) {
    if (ledgerId == Ledger.NO_ID) {
        NoLedgersState(onCreate = onManageLedgers)
        return
    }
    val vm: HomeViewModel = orbisViewModel(key = "home-$ledgerId") {
        HomeViewModel(it, ledgerId)
    }
    val state by vm.ui.collectAsStateWithLifecycle()
    val env by vm.env.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val today = remember { DayUtil.today() }
    val monthLabel = remember(env, today) {
        env.formatters.formatMonthYear(DayUtil.yearMonthOf(today))
    }

    // The extended FAB steps aside while the ledger scrolls down so it never
    // covers a transaction amount, and springs back on any scroll up (or at
    // the top). The list keeps a 96dp bottom inset so the last row clears it.
    val transactionListState = rememberLazyListState()
    var fabVisible by remember { mutableStateOf(true) }
    LaunchedEffect(transactionListState) {
        var previousIndex = transactionListState.firstVisibleItemIndex
        var previousOffset = transactionListState.firstVisibleItemScrollOffset
        snapshotFlow {
            transactionListState.firstVisibleItemIndex to
                transactionListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            val scrollingDown = index > previousIndex ||
                (index == previousIndex && offset > previousOffset)
            fabVisible = (index == 0 && offset == 0) || !scrollingDown
            previousIndex = index
            previousOffset = offset
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            AnimatedVisibility(
                visible = fabVisible,
                enter = fadeIn(animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec()) +
                    scaleIn(
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        initialScale = 0.8f,
                    ),
                exit = fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleOut(
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        targetScale = 0.8f,
                    ),
            ) {
                MediumExtendedFloatingActionButton(
                    onClick = { actions.openEditor(EditorRequest()) },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_transaction)) },
                    expanded = true,
                    modifier = Modifier.testTag("home_add_fab"),
                )
            }
        },
    ) { inner ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            val wide = maxWidth >= 840.dp
            if (wide) {
                // Expanded windows reveal a second pane instead of stretching.
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 96.dp),
                    ) {
                        LedgerSwitcherRow(ledgerName, ledgers, onSelectLedger, onManageLedgers)
                        HomeHero(state, monthLabel)
                        if (state.budgets.isNotEmpty()) {
                            BudgetsPanel(state.budgets)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 96.dp),
                        state = transactionListState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        item {
                            SectionHeader(
                                text = stringResource(R.string.recent_transactions),
                                trailing = { SeeAll { actions.navigate(Routes.TRANSACTIONS) } },
                            )
                        }
                        RecentDays(state, today, env, ctx, actions)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                        .align(Alignment.TopCenter),
                    state = transactionListState,
                    contentPadding = PaddingValues(bottom = 96.dp),
                ) {
                    item {
                        LedgerSwitcherRow(ledgerName, ledgers, onSelectLedger, onManageLedgers)
                    }
                    item { HomeHero(state, monthLabel) }
                    if (state.budgets.isNotEmpty()) {
                        item {
                            SectionHeader(
                                text = stringResource(R.string.budget_progress),
                                trailing = { SeeAll { actions.navigate(Routes.BUDGETS) } },
                            )
                        }
                        item { BudgetsPanel(state.budgets) }
                    }
                    item {
                        SectionHeader(
                            text = stringResource(R.string.recent_transactions),
                            trailing = { SeeAll { actions.navigate(Routes.TRANSACTIONS) } },
                        )
                    }
                    RecentDays(state, today, env, ctx, actions)
                }
            }
        }
    }
}

@Composable
private fun SeeAll(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(stringResource(R.string.see_all)) }
}

/** Day-grouped recent transactions as lazy list items. */
private fun androidx.compose.foundation.lazy.LazyListScope.RecentDays(
    state: HomeViewModel.UiState,
    today: Long,
    env: com.jeremysu0818.orbis.di.AppEnvironment,
    ctx: android.content.Context,
    actions: UiActions,
) {
    if (!state.hasTransactions) {
        item {
            EmptyState(
                icon = Icons.Rounded.ReceiptLong,
                title = stringResource(R.string.empty_transactions_title),
                body = stringResource(R.string.empty_transactions_body),
                actionLabel = stringResource(R.string.add_transaction),
                onAction = { actions.openEditor(EditorRequest()) },
            )
        }
        return
    }
    items(state.days, key = { "d-${it.epochDay}" }) { group ->
        Column {
            DayHeader(
                label = dayLabel(
                    epochDay = group.epochDay,
                    todayEpochDay = today,
                    formatters = env.formatters,
                    todayLabel = ctx.getString(R.string.today),
                    yesterdayLabel = ctx.getString(R.string.yesterday),
                ),
                totals = listOfNotNull(group.expenseText, group.incomeText)
                    .joinToString(" · "),
            )
            group.items.forEach { item ->
                TransactionRow(
                    item = item,
                    onClick = { actions.openEditor(EditorRequest(transactionId = item.id)) },
                )
            }
        }
    }
}

@Composable
private fun LedgerSwitcherRow(
    ledgerName: String,
    ledgers: List<Ledger>,
    onSelect: (Long) -> Unit,
    onManage: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Surface(
            onClick = { expanded = true },
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = ledgerName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    Icons.Rounded.ArrowDropDown,
                    contentDescription = stringResource(R.string.cd_ledger_switcher),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ledgers.forEach { ledger ->
                val selected = ledger.name == ledgerName
                DropdownMenuItem(
                    text = { Text(ledger.name) },
                    leadingIcon = {
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                        } else {
                            Spacer(Modifier.size(24.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(ledger.id)
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.manage_ledgers)) },
                onClick = {
                    expanded = false
                    onManage()
                },
            )
        }
    }
}

/** The hero: editorial month, oversized balance numeral, quiet metrics. */
@Composable
private fun HomeHero(
    state: HomeViewModel.UiState,
    monthLabel: String,
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = monthLabel,
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = stringResource(R.string.balance),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp, bottom = 6.dp),
            )
            Text(
                text = state.balanceText,
                style = heroMoneyStyle(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.size(20.dp))
        Row {
            HeroMetric(
                label = stringResource(R.string.income),
                value = state.incomeText,
                icon = Icons.Rounded.ArrowDownward,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(24.dp))
            HeroMetric(
                label = stringResource(R.string.expense),
                value = state.expenseText,
                icon = Icons.Rounded.ArrowUpward,
                modifier = Modifier.weight(1f),
            )
        }
        state.vsLastMonthText?.let { vs ->
            Spacer(Modifier.size(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (state.vsLastMonthUp) {
                        Icons.Rounded.TrendingUp
                    } else {
                        Icons.Rounded.TrendingDown
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = vs,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HeroMetric(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(2.dp))
        Text(
            text = value,
            style = moneyStyle(MaterialTheme.typography.titleMedium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** All budget rows gathered in one tonal panel; state lives in color. */
@Composable
private fun BudgetsPanel(rows: List<HomeViewModel.BudgetRow>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(MaterialTheme.shapes.largeIncreased)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        rows.forEach { row -> BudgetRowView(row) }
    }
}

@Composable
private fun BudgetRowView(row: HomeViewModel.BudgetRow) {
    val progress by animateFloatAsState(
        targetValue = row.fraction.coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "budget-progress",
    )
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(
                iconKey = row.iconKey,
                colorKey = row.colorKey,
                contentDescription = null,
                size = 32.dp,
                iconSize = 18.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(row.periodLabelRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${row.spentText} / ${row.amountText}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(10.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            color = if (row.isOver) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            },
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            // The track end already reads as the budget ceiling; the default
            // stop-indicator dot would float at 100% and misread as "spent".
            drawStopIndicator = {},
        )
        Spacer(Modifier.size(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = row.remainingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (row.isOver) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = row.percentText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NoLedgersState(onCreate: () -> Unit) {
    EmptyState(
        icon = Icons.Rounded.ReceiptLong,
        title = stringResource(R.string.no_ledgers_title),
        body = stringResource(R.string.no_ledgers_body),
        actionLabel = stringResource(R.string.create_ledger),
        onAction = onCreate,
        modifier = Modifier.fillMaxSize(),
    )
}