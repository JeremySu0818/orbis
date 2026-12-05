package com.jeremysu0818.orbis.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.jeremysu0818.orbis.domain.model.TransactionWithCategory
import com.jeremysu0818.orbis.ui.EditorRequest
import com.jeremysu0818.orbis.ui.Routes
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.components.SectionHeader
import com.jeremysu0818.orbis.ui.components.TransactionRow
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.model.DayGroup
import com.jeremysu0818.orbis.ui.model.dayLabel
import com.jeremysu0818.orbis.ui.model.toDayGroups
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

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
        val fraction: Float,
        val isOver: Boolean,
    )

    data class UiState(
        val incomeText: String = "",
        val expenseText: String = "",
        val balanceText: String = "",
        val vsLastMonthText: String? = null,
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
                fraction = p.progressFraction,
                isOver = p.isOverBudget,
            )
        }

        val recent = txns.take(RECENT_LIMIT)
        val days = recent.toDayGroups(f, currency, ctx.getString(R.string.cat_other_expense))

        return UiState(
            incomeText = f.currency(thisMonth.incomeMinor, currency),
            expenseText = f.currency(thisMonth.expenseMinor, currency),
            balanceText = f.currency(thisMonth.netMinor, currency),
            vsLastMonthText = vsText,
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
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val today = remember { DayUtil.today() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    LedgerSwitcher(
                        ledgerName = ledgerName,
                        ledgers = ledgers,
                        onSelect = onSelectLedger,
                        onManage = onManageLedgers,
                    )
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { actions.openEditor(EditorRequest()) },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_transaction)) },
                modifier = Modifier.testTag("home_add_fab"),
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(bottom = 88.dp),
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                MonthlySummaryCard(
                    incomeText = state.incomeText,
                    expenseText = state.expenseText,
                    balanceText = state.balanceText,
                    vsLastMonthText = state.vsLastMonthText,
                    monthLabel = env.formatters.formatMonthYear(DayUtil.yearMonthOf(today)),
                )
            }
            if (state.budgets.isNotEmpty()) {
                item {
                    SectionHeader(
                        text = stringResource(R.string.budget_progress),
                        trailing = {
                            androidx.compose.material3.TextButton(
                                onClick = { actions.navigate(Routes.BUDGETS) },
                            ) { Text(stringResource(R.string.see_all)) }
                        },
                    )
                }
                items(state.budgets, key = { "b-${it.id}" }) { row ->
                    BudgetCard(row)
                }
            }
            item {
                SectionHeader(
                    text = stringResource(R.string.recent_transactions),
                    trailing = {
                        androidx.compose.material3.TextButton(
                            onClick = { actions.navigate(Routes.TRANSACTIONS) },
                        ) { Text(stringResource(R.string.see_all)) }
                    },
                )
            }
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
            } else {
                items(state.days, key = { "d-${it.epochDay}" }) { group ->
                    DaySection(
                        group = group,
                        headerText = dayLabel(
                            epochDay = group.epochDay,
                            todayEpochDay = today,
                            formatters = env.formatters,
                            todayLabel = ctx.getString(R.string.today),
                            yesterdayLabel = ctx.getString(R.string.yesterday),
                        ),
                        onClick = { actions.openEditor(EditorRequest(transactionId = it.id)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerSwitcher(
    ledgerName: String,
    ledgers: List<Ledger>,
    onSelect: (Long) -> Unit,
    onManage: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clickable { expanded = true }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = ledgerName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = stringResource(R.string.cd_ledger_switcher))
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

@Composable
private fun MonthlySummaryCard(
    incomeText: String,
    expenseText: String,
    balanceText: String,
    vsLastMonthText: String?,
    monthLabel: String,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = monthLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
            Spacer(Modifier.size(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SummaryColumn(
                    label = stringResource(R.string.income),
                    value = incomeText,
                    modifier = Modifier.weight(1f),
                )
                SummaryColumn(
                    label = stringResource(R.string.expense),
                    value = expenseText,
                    modifier = Modifier.weight(1f),
                )
                SummaryColumn(
                    label = stringResource(R.string.balance),
                    value = balanceText,
                    modifier = Modifier.weight(1f),
                    emphasized = true,
                )
            }
            if (vsLastMonthText != null) {
                Spacer(Modifier.size(8.dp))
                Text(
                    text = vsLastMonthText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun SummaryColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
        )
        Text(
            text = value,
            style = if (emphasized) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.titleSmall
            },
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BudgetCard(row: HomeViewModel.BudgetRow) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(
                    iconKey = row.iconKey,
                    colorKey = row.colorKey,
                    contentDescription = null,
                    size = 32.dp,
                    iconSize = 18.dp,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${row.spentText} / ${row.amountText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(10.dp))
            LinearProgressIndicator(
                progress = { row.fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                color = if (row.isOver) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Spacer(Modifier.size(6.dp))
            Text(
                text = row.remainingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (row.isOver) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun DaySection(
    group: DayGroup,
    headerText: String,
    onClick: (com.jeremysu0818.orbis.ui.model.TxnDisplay) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = headerText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(8.dp))
            val totals = listOfNotNull(group.expenseText, group.incomeText)
                .joinToString(" · ")
            if (totals.isNotBlank()) {
                Text(
                    text = totals,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        group.items.forEach { item ->
            TransactionRow(item = item, onClick = { onClick(item) })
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