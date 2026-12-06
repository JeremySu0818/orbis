package com.jeremysu0818.orbis.ui.budgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.BudgetEngine
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.model.Budget
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.PeriodType
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TxnType
import com.jeremysu0818.orbis.ui.EditorRequest
import com.jeremysu0818.orbis.ui.RootViewModel
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.components.AppAlertDialog
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.ConfirmDialog
import com.jeremysu0818.orbis.ui.components.ConnectedToggleGroup
import com.jeremysu0818.orbis.ui.components.DateFieldRow
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.components.SectionHeader
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.theme.moneyStyle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

class BudgetsViewModel(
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
        /** Editable plain amount text (no symbol/grouping). */
        val amountPlain: String,
        val remainingText: String,
        val fraction: Float,
        val isOver: Boolean,
        val periodLabelRes: Int,
        val categoryId: Long?,
        val period: PeriodType,
    )

    data class RuleRow(
        val id: Long,
        val title: String,
        val subtitle: String,
        val amountText: String,
        val isIncome: Boolean,
        val iconKey: String,
        val colorKey: String,
        val intervalLabelRes: Int,
        val status: RuleStatus,
        val nextText: String?,
    )

    data class UiState(
        val budgets: List<BudgetRow> = emptyList(),
        val rules: List<RuleRow> = emptyList(),
        val categories: List<Category> = emptyList(),
    )

    val env = container.environment

    val ui: StateFlow<UiState> = combine(
        container.budgetRepository.observeBudgets(ledgerId),
        container.recurringRepository.observeRules(ledgerId),
        container.categoryRepository.observeCategories(ledgerId),
        container.transactionRepository.observeAll(ledgerId),
        container.environment,
    ) { budgets, rules, categories, txns, environment ->
        val ctx = container.appContext
        val f = environment.formatters
        val currency = environment.settings.currencyCode
        val today = LocalDate.ofEpochDay(DayUtil.today())
        val categoriesById = categories.associateBy { it.id }
        val progress = BudgetEngine.progressAll(
            budgets,
            txns.map { it.transaction },
            today,
            categoriesById,
        ).sortedByDescending { it.progressFraction }

        val budgetRows = progress.map { p ->
            val isCategory = p.budget.categoryId != null
            BudgetRow(
                id = p.budget.id,
                title = if (isCategory) {
                    p.category?.name ?: ctx.getString(R.string.no_category_budget)
                } else {
                    ctx.getString(R.string.budget_total)
                },
                iconKey = p.category?.iconKey ?: "budget",
                colorKey = p.category?.colorKey ?: "0",
                spentText = f.currency(p.spentMinor, currency),
                amountText = f.currency(p.budget.amountMinor, currency),
                amountPlain = com.jeremysu0818.orbis.domain.format.Money
                    .toBigDecimal(p.budget.amountMinor, com.jeremysu0818.orbis.domain.format.Money.exponentFor(currency))
                    .toPlainString(),
                remainingText = if (p.isOverBudget) {
                    ctx.getString(R.string.budget_over_by, f.currency(-p.remainingMinor, currency))
                } else {
                    ctx.getString(R.string.budget_remaining, f.currency(p.remainingMinor, currency))
                },
                fraction = p.progressFraction,
                isOver = p.isOverBudget,
                periodLabelRes = if (p.budget.periodType == PeriodType.WEEKLY) {
                    R.string.period_weekly
                } else {
                    R.string.period_monthly
                },
                categoryId = p.budget.categoryId,
                period = p.budget.periodType,
            )
        }

        val ruleRows = rules.map { rule ->
            val category = categoriesById[rule.categoryId]
            RuleRow(
                id = rule.id,
                title = category?.name ?: ctx.getString(R.string.cat_other_expense),
                subtitle = rule.note.ifBlank {
                    ctx.getString(intervalLabelResFor(rule.interval))
                },
                amountText = f.currency(rule.amountMinor, currency),
                isIncome = rule.type == TxnType.INCOME,
                iconKey = category?.iconKey ?: "other_expense",
                colorKey = category?.colorKey ?: "6",
                intervalLabelRes = intervalLabelResFor(rule.interval),
                status = rule.status,
                nextText = rule.nextOn.takeIf { it != Long.MAX_VALUE }?.let {
                    f.mediumDate.format(DayUtil.ofEpochDay(it))
                },
            )
        }

        UiState(budgetRows, ruleRows, categories)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun parseAmount(text: String): Long? {
        val environment = env.value
        if (text.isBlank()) return null
        return com.jeremysu0818.orbis.domain.format.Money.parse(
            text,
            environment.settings.currencyCode,
            environment.locale,
        )?.takeIf { it > 0 }
    }

    fun saveBudget(
        existingId: Long,
        amountText: String,
        categoryId: Long?,
        period: PeriodType,
    ): Long? {
        val amount = parseAmount(amountText) ?: return null
        viewModelScope.launch {
            container.budgetRepository.save(
                Budget(
                    id = existingId,
                    ledgerId = ledgerId,
                    categoryId = categoryId,
                    periodType = period,
                    amountMinor = amount,
                ),
            )
        }
        return amount
    }

    fun deleteBudget(id: Long) {
        viewModelScope.launch { container.budgetRepository.delete(id) }
    }

    fun pauseRule(id: Long) {
        viewModelScope.launch { container.recurringRepository.pause(id) }
    }

    fun resumeRule(id: Long) {
        viewModelScope.launch { container.recurringRepository.resume(id, DayUtil.today()) }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch { container.recurringRepository.delete(id) }
    }
}

private fun intervalLabelResFor(interval: com.jeremysu0818.orbis.domain.model.IntervalType): Int =
    when (interval) {
        com.jeremysu0818.orbis.domain.model.IntervalType.DAILY -> R.string.interval_daily
        com.jeremysu0818.orbis.domain.model.IntervalType.WEEKLY -> R.string.interval_weekly
        com.jeremysu0818.orbis.domain.model.IntervalType.MONTHLY -> R.string.interval_monthly
        com.jeremysu0818.orbis.domain.model.IntervalType.YEARLY -> R.string.interval_yearly
    }

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

/**
 * Budgets: progress rows gathered in tonal containers (state lives in the
 * progress color, not in card borders), rules with inline pause/resume.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsScreen(actions: UiActions) {
    val ctx = LocalContext.current
    val rootVm: RootViewModel = orbisViewModel { RootViewModel(it) }
    val root by rootVm.state.collectAsStateWithLifecycle()
    val ledgerId = root.ledger?.id ?: Ledger.NO_ID
    if (ledgerId == Ledger.NO_ID) {
        EmptyState(
            icon = Icons.Rounded.Savings,
            title = stringResource(R.string.no_ledgers_title),
            body = stringResource(R.string.no_ledgers_body),
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val vm: BudgetsViewModel = orbisViewModel(key = "budgets-$ledgerId") {
        BudgetsViewModel(it, ledgerId)
    }
    val state by vm.ui.collectAsStateWithLifecycle()

    var editorTarget by remember { mutableStateOf<BudgetEditorTarget?>(null) }
    var deleteBudgetTarget by remember { mutableStateOf<BudgetsViewModel.BudgetRow?>(null) }
    var deleteRuleTarget by remember { mutableStateOf<BudgetsViewModel.RuleRow?>(null) }

    // Same scroll-aware behaviour as Home: the extended FAB steps aside while
    // the list scrolls down (so rule rows stay readable) and springs back on
    // any scroll up or at the top.
    val listState = rememberLazyListState()
    var fabVisible by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow {
            listState.firstVisibleItemIndex to
                listState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            val scrollingDown = index > previousIndex ||
                (index == previousIndex && offset > previousOffset)
            fabVisible = (index == 0 && offset == 0) || !scrollingDown
            previousIndex = index
            previousOffset = offset
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.budgets_title)) }) },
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
                    onClick = { editorTarget = BudgetEditorTarget(null) },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_budget)) },
                    expanded = true,
                    modifier = Modifier.testTag("budget_add_fab"),
                )
            }
        },
        // Zero content insets: the root shell's NavigationBar already reserves
        // the bottom system-bar inset — padding it again here would strand the
        // list short of the nav bar. Horizontal safe area kept for cutouts.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        // Only the top bar height pads the viewport: the FAB floats over the
        // list (standard M3 pattern) and the scrollable area reaches the nav
        // bar. Reserving the FAB band *and* extra bottom padding outside the
        // viewport instead stranded the last rows in a dead zone above the
        // nav bar, so content appeared clipped before the bar.
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = inner.calculateTopPadding())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 120.dp),
        ) {
            if (state.budgets.isEmpty() && state.rules.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Savings,
                        title = stringResource(R.string.no_budgets_title),
                        body = stringResource(R.string.no_budgets_body),
                        actionLabel = stringResource(R.string.add_budget),
                        onAction = { editorTarget = BudgetEditorTarget(null) },
                    )
                }
            }
            if (state.budgets.isNotEmpty()) {
                // No section header here: the TopAppBar title already names
                // this group, and repeating it directly beneath would read
                // as template residue. The rules group below keeps its own
                // header because it is a distinct subject.
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(MaterialTheme.shapes.largeIncreased)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.budgets.forEach { row ->
                            BudgetRowView(
                                row = row,
                                onEdit = { editorTarget = BudgetEditorTarget(row) },
                                onDelete = { deleteBudgetTarget = row },
                            )
                        }
                    }
                }
            }
            if (state.rules.isNotEmpty()) {
                item { SectionHeader(text = stringResource(R.string.recurring_rules_title)) }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(MaterialTheme.shapes.largeIncreased)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.rules.forEach { row ->
                            RuleRowView(
                                row = row,
                                onClick = { actions.openEditor(EditorRequest(ruleId = row.id)) },
                                onTogglePause = {
                                    if (row.status == RuleStatus.ACTIVE) vm.pauseRule(row.id)
                                    else vm.resumeRule(row.id)
                                },
                                onDelete = { deleteRuleTarget = row },
                            )
                        }
                    }
                }
            }
        }
    }

    editorTarget?.let { target ->
        androidx.compose.runtime.key(target.existing?.id ?: -1L) {
            BudgetEditDialog(
                target = target,
                categories = state.categories.filter { it.type == TxnType.EXPENSE },
                parseAmount = vm::parseAmount,
                onDismiss = { editorTarget = null },
                onSave = { amountText, categoryId, period ->
                    vm.saveBudget(target.existing?.id ?: Budget.NO_ID, amountText, categoryId, period)
                    editorTarget = null
                },
            )
        }
    }

    deleteBudgetTarget?.let { row ->
        ConfirmDialog(
            title = stringResource(R.string.delete_budget_title),
            body = stringResource(R.string.delete_budget_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { deleteBudgetTarget = null },
            onConfirm = {
                deleteBudgetTarget = null
                vm.deleteBudget(row.id)
            },
        )
    }

    deleteRuleTarget?.let { row ->
        ConfirmDialog(
            title = stringResource(R.string.delete_rule_title),
            body = stringResource(R.string.delete_rule_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { deleteRuleTarget = null },
            onConfirm = {
                deleteRuleTarget = null
                vm.deleteRule(row.id)
            },
        )
    }
}

private data class BudgetEditorTarget(val existing: BudgetsViewModel.BudgetRow?)

/** One budget progress row inside the consolidated container. */
@Composable
private fun BudgetRowView(
    row: BudgetsViewModel.BudgetRow,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val progress by animateFloatAsState(
        targetValue = row.fraction.coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "budget-progress",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 10.dp),
    ) {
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
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.cd_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

/** One recurring rule row: tap to edit, toggle to pause/resume. */
@Composable
private fun RuleRowView(
    row: BudgetsViewModel.RuleRow,
    onClick: () -> Unit,
    onTogglePause: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
            )
            Text(
                text = buildString {
                    append(stringResource(row.intervalLabelRes))
                    row.nextText?.let { append(" · ").append(it) }
                    if (row.status == RuleStatus.PAUSED) {
                        append(" · ").append(ctx.getString(R.string.rule_paused))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = (if (row.isIncome) "+" else "\u2212") + row.amountText,
            style = moneyStyle(MaterialTheme.typography.titleSmall),
        )
        if (row.status != RuleStatus.COMPLETED) {
            IconToggleButton(
                checked = row.status == RuleStatus.PAUSED,
                onCheckedChange = { onTogglePause() },
            ) {
                Icon(
                    imageVector = if (row.status == RuleStatus.ACTIVE) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = stringResource(
                        if (row.status == RuleStatus.ACTIVE) R.string.pause_rule
                        else R.string.resume_rule,
                    ),
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.cd_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BudgetEditDialog(
    target: BudgetEditorTarget,
    categories: List<Category>,
    parseAmount: (String) -> Long?,
    onDismiss: () -> Unit,
    onSave: (amountText: String, categoryId: Long?, period: PeriodType) -> Unit,
) {
    val existing = target.existing
    var amountText by remember { mutableStateOf(existing?.amountPlain.orEmpty()) }
    var categoryScope by remember { mutableStateOf(existing?.categoryId != null) }
    var categoryId by remember { mutableStateOf(existing?.categoryId) }
    var period by remember { mutableStateOf(existing?.period ?: PeriodType.MONTHLY) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    AppAlertDialog(
        title = stringResource(
            if (existing != null) R.string.edit_budget else R.string.add_budget,
        ),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_save),
        dismissLabel = stringResource(R.string.action_cancel),
        onConfirm = {
            if (parseAmount(amountText) == null) {
                errorRes = R.string.error_budget_amount_required
            } else {
                onSave(amountText, if (categoryScope) categoryId else null, period)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Scope: total vs category (connected single-choice).
            ConnectedToggleGroup(
                options = listOf(false, true),
                selectedIndex = { if (categoryScope) 1 else 0 },
                onSelect = { categoryScope = it == 1 },
                labelOf = { isCategory ->
                    stringResource(
                        if (isCategory) R.string.budget_category else R.string.budget_total,
                    )
                },
            )
            if (categoryScope) {
                androidx.compose.foundation.layout.Box {
                    DateFieldRow(
                        label = stringResource(R.string.filter_category),
                        value = categories.firstOrNull { it.id == categoryId }?.name,
                        placeholder = stringResource(R.string.error_category_required),
                        onClick = { categoryMenuOpen = true },
                    )
                    DropdownMenu(
                        expanded = categoryMenuOpen,
                        onDismissRequest = { categoryMenuOpen = false },
                    ) {
                        categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category.name) },
                                onClick = {
                                    categoryId = category.id
                                    categoryMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    errorRes = null
                },
                label = { Text(stringResource(R.string.budget_amount_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = errorRes != null,
                supportingText = errorRes?.let { res ->
                    { Text(stringResource(res), color = MaterialTheme.colorScheme.error) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            // Period: monthly vs weekly (connected single-choice).
            ConnectedToggleGroup(
                options = listOf(PeriodType.MONTHLY, PeriodType.WEEKLY),
                selectedIndex = { if (period == PeriodType.WEEKLY) 1 else 0 },
                onSelect = { index ->
                    period = if (index == 1) PeriodType.WEEKLY else PeriodType.MONTHLY
                },
                labelOf = { periodType ->
                    stringResource(
                        if (periodType == PeriodType.WEEKLY) R.string.period_weekly
                        else R.string.period_monthly,
                    )
                },
            )
        }
    }
}