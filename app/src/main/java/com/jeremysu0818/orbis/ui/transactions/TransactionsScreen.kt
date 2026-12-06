package com.jeremysu0818.orbis.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.data.db.TxnFilter
import com.jeremysu0818.orbis.data.db.TxnSort
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.format.Money
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.ui.EditorRequest
import com.jeremysu0818.orbis.ui.RootViewModel
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.components.AppAlertDialog
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.DateFieldRow
import com.jeremysu0818.orbis.ui.components.ConnectedToggleGroup
import com.jeremysu0818.orbis.ui.components.DayHeader
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.components.EpochDayPickerDialog
import com.jeremysu0818.orbis.ui.components.TransactionRow
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.model.DayGroup
import com.jeremysu0818.orbis.ui.model.TxnDisplay
import com.jeremysu0818.orbis.ui.model.dayLabel
import com.jeremysu0818.orbis.ui.model.toDayGroups
import com.jeremysu0818.orbis.ui.model.toDisplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

data class FilterState(
    val query: String = "",
    val types: Set<com.jeremysu0818.orbis.domain.model.TxnType> = emptySet(),
    val categoryIds: Set<Long> = emptySet(),
    val from: Long? = null,
    val through: Long? = null,
    val minAmountMinor: Long? = null,
    val maxAmountMinor: Long? = null,
    val sort: TxnSort = TxnSort.DATE_DESC,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || types.isNotEmpty() || categoryIds.isNotEmpty() ||
            from != null || through != null || minAmountMinor != null || maxAmountMinor != null

    val isDateSort: Boolean
        get() = sort == TxnSort.DATE_DESC || sort == TxnSort.DATE_ASC

    fun toDaoFilter(): TxnFilter = TxnFilter(
        query = query.takeIf { it.isNotBlank() },
        types = types.takeIf { it.isNotEmpty() },
        categoryIds = categoryIds.takeIf { it.isNotEmpty() },
        fromEpochDay = from,
        throughEpochDay = through,
        minAmountMinor = minAmountMinor,
        maxAmountMinor = maxAmountMinor,
        sort = sort,
    )
}

class TransactionsViewModel(
    private val container: AppContainer,
    private val ledgerId: Long,
) : ViewModel() {

    data class UiState(
        val groups: List<DayGroup> = emptyList(),
        val flat: List<TxnDisplay> = emptyList(),
        val resultCount: Int = 0,
        val filter: FilterState = FilterState(),
        val categories: List<Category> = emptyList(),
        val dateSort: Boolean = true,
    )

    val env = container.environment
    private val filterFlow = MutableStateFlow(FilterState())

    val ui: StateFlow<UiState> = combine(
        container.transactionRepository.observeFiltered(
            ledgerId,
            filterFlow.map { it.toDaoFilter() },
        ),
        container.categoryRepository.observeCategories(ledgerId),
        filterFlow,
        container.environment,
    ) { txns, categories, filter, environment ->
        val ctx = container.appContext
        val f = environment.formatters
        val currency = environment.settings.currencyCode
        val fallback = ctx.getString(R.string.cat_other_expense)
        val displays = txns.map { it.toDisplay(f, currency, fallback) }
        UiState(
            groups = if (filter.isDateSort) txns.toDayGroups(f, currency, fallback) else emptyList(),
            flat = if (filter.isDateSort) emptyList() else displays,
            resultCount = txns.size,
            filter = filter,
            categories = categories,
            dateSort = filter.isDateSort,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private var lastDeleted: TransactionEntry? = null

    fun setQuery(query: String) = update { it.copy(query = query) }

    fun toggleType(type: com.jeremysu0818.orbis.domain.model.TxnType) = update { state ->
        val types = state.types.toMutableSet()
        if (!types.add(type)) types.remove(type)
        state.copy(
            types = if (types.size == com.jeremysu0818.orbis.domain.model.TxnType.entries.size) {
                emptySet()
            } else {
                types
            },
        )
    }

    /** Single-choice type selection used by the connected toggle group. */
    fun selectTypeIndex(index: Int) = update { state ->
        when (index) {
            0 -> state.copy(types = emptySet())
            1 -> state.copy(types = setOf(com.jeremysu0818.orbis.domain.model.TxnType.INCOME))
            else -> state.copy(types = setOf(com.jeremysu0818.orbis.domain.model.TxnType.EXPENSE))
        }
    }

    fun toggleCategory(id: Long) = update { state ->
        val ids = state.categoryIds.toMutableSet()
        if (!ids.add(id)) ids.remove(id)
        state.copy(categoryIds = ids)
    }

    fun setRange(from: Long?, through: Long?) = update { it.copy(from = from, through = through) }

    fun setAmountRange(minText: String, maxText: String) = update { state ->
        val environment = env.value
        state.copy(
            minAmountMinor = parseAmount(minText, environment),
            maxAmountMinor = parseAmount(maxText, environment),
        )
    }

    private fun parseAmount(
        text: String,
        environment: com.jeremysu0818.orbis.di.AppEnvironment,
    ): Long? {
        if (text.isBlank()) return null
        return Money.parse(text, environment.settings.currencyCode, environment.locale)
            ?.takeIf { it > 0 }
    }

    fun setSort(sort: TxnSort) = update { it.copy(sort = sort) }

    fun clearFilters() = update { FilterState(sort = it.sort) }

    private fun update(block: (FilterState) -> FilterState) {
        filterFlow.value = block(filterFlow.value)
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            val entry = container.transactionRepository.byId(id) ?: return@launch
            container.transactionRepository.delete(id)
            lastDeleted = entry
        }
    }

    fun undoDelete() {
        val entry = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            container.transactionRepository.save(entry.copy(id = TransactionEntry.NO_ID))
        }
    }
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(actions: UiActions) {
    val ctx = LocalContext.current
    val rootVm: RootViewModel = orbisViewModel { RootViewModel(it) }
    val root by rootVm.state.collectAsStateWithLifecycle()
    val ledgerId = root.ledger?.id ?: Ledger.NO_ID
    if (ledgerId == Ledger.NO_ID) {
        EmptyState(
            icon = Icons.Rounded.Search,
            title = stringResource(R.string.no_ledgers_title),
            body = stringResource(R.string.no_ledgers_body),
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val vm: TransactionsViewModel = orbisViewModel(key = "txns-$ledgerId") {
        TransactionsViewModel(it, ledgerId)
    }
    val state by vm.ui.collectAsStateWithLifecycle()
    val env by vm.env.collectAsStateWithLifecycle()
    val today = remember { DayUtil.today() }
    val scope = rememberCoroutineScope()

    var searchActive by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var showAmountDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pickingFrom by remember { mutableStateOf(true) }
    var rangeFrom by remember { mutableStateOf<Long?>(null) }
    var rangeThrough by remember { mutableStateOf<Long?>(null) }
    var minText by remember { mutableStateOf("") }
    var maxText by remember { mutableStateOf("") }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(R.string.transactions_title)) },
                scrollBehavior = scrollBehavior,
                // Drill-in route with no navigation slot: keep a visible up
                // affordance next to the system back gesture.
                navigationIcon = {
                    IconButton(onClick = actions.back) {
                        Icon(
                            Icons.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    val active = state.filter.isActive
                    IconButton(
                        onClick = { showFilters = true },
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = stringResource(R.string.cd_filters),
                            tint = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                },
            )
        },
        // Zero content insets: the root shell's NavigationBar already reserves
        // the bottom system-bar inset — padding it again here would strand the
        // list short of the nav bar. Horizontal safe area kept for cutouts.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            SearchBar(
                query = state.filter.query,
                onQueryChange = vm::setQuery,
                onSearch = { searchActive = false },
                active = searchActive,
                onActiveChange = { searchActive = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.cd_search),
                    )
                },
            ) { }

            Text(
                text = stringResource(R.string.results_count, state.resultCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )

            if (state.resultCount == 0) {
                EmptyState(
                    icon = Icons.Rounded.Search,
                    title = stringResource(
                        if (state.filter.isActive) R.string.no_results_title
                        else R.string.empty_transactions_title,
                    ),
                    body = stringResource(
                        if (state.filter.isActive) R.string.no_results_body
                        else R.string.empty_transactions_body,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (state.dateSort) {
                TransactionGroupsList(
                    groups = state.groups,
                    today = today,
                    formatters = env.formatters,
                    ctx = ctx,
                    scrollBehavior = scrollBehavior,
                    onOpen = { actions.openEditor(EditorRequest(transactionId = it)) },
                    onDelete = { id ->
                        vm.delete(id)
                        scope.launch {
                            val result = actions.snackbarHost.showSnackbar(
                                message = ctx.getString(R.string.transaction_deleted),
                                actionLabel = ctx.getString(R.string.action_undo),
                                withDismissAction = true,
                            )
                            if (result == SnackbarResult.ActionPerformed) vm.undoDelete()
                        }
                    },
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(state.flat, key = { "t-${it.id}" }) { item ->
                        DismissibleTransactionRow(
                            item = item,
                            dateText = dayLabel(
                                item.occurredOn, today, env.formatters,
                                ctx.getString(R.string.today),
                                ctx.getString(R.string.yesterday),
                            ),
                            onClick = { actions.openEditor(EditorRequest(transactionId = item.id)) },
                            onDelete = {
                                vm.delete(item.id)
                                scope.launch {
                                    val result = actions.snackbarHost.showSnackbar(
                                        message = ctx.getString(R.string.transaction_deleted),
                                        actionLabel = ctx.getString(R.string.action_undo),
                                        withDismissAction = true,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) vm.undoDelete()
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showFilters) {
        FilterSheet(
            state = state,
            vm = vm,
            formatters = env.formatters,
            onOpenRange = {
                rangeFrom = state.filter.from
                rangeThrough = state.filter.through
                showRangeDialog = true
            },
            onOpenAmount = {
                minText = state.filter.minAmountMinor?.let {
                    env.formatters.currency(it, env.settings.currencyCode, showSymbol = false)
                }.orEmpty()
                maxText = state.filter.maxAmountMinor?.let {
                    env.formatters.currency(it, env.settings.currencyCode, showSymbol = false)
                }.orEmpty()
                showAmountDialog = true
            },
            onDismiss = { showFilters = false },
            sortLabelRes = sortLabelRes(state.filter.sort),
        )
    }

    if (showRangeDialog) {
        AppAlertDialog(
            title = stringResource(R.string.filter_date),
            onDismiss = { showRangeDialog = false },
            confirmLabel = stringResource(R.string.action_apply),
            onConfirm = {
                vm.setRange(rangeFrom, rangeThrough)
                showRangeDialog = false
            },
            dismissLabel = stringResource(R.string.action_cancel),
        ) {
            Column {
                DateFieldRow(
                    label = stringResource(R.string.date_from),
                    value = rangeFrom?.let {
                        env.formatters.mediumDate.format(DayUtil.ofEpochDay(it))
                    },
                    placeholder = stringResource(R.string.all),
                    onClick = {
                        pickingFrom = true
                        showDatePicker = true
                    },
                )
                Spacer(Modifier.size(8.dp))
                DateFieldRow(
                    label = stringResource(R.string.date_to),
                    value = rangeThrough?.let {
                        env.formatters.mediumDate.format(DayUtil.ofEpochDay(it))
                    },
                    placeholder = stringResource(R.string.all),
                    onClick = {
                        pickingFrom = false
                        showDatePicker = true
                    },
                )
            }
        }
    }

    if (showDatePicker) {
        EpochDayPickerDialog(
            initialEpochDay = if (pickingFrom) rangeFrom else rangeThrough,
            onDismiss = { showDatePicker = false },
            onPicked = { epochDay ->
                if (pickingFrom) rangeFrom = epochDay else rangeThrough = epochDay
                showDatePicker = false
            },
        )
    }

    if (showAmountDialog) {
        AppAlertDialog(
            title = stringResource(R.string.filter_amount),
            onDismiss = { showAmountDialog = false },
            confirmLabel = stringResource(R.string.action_apply),
            onConfirm = {
                vm.setAmountRange(minText, maxText)
                showAmountDialog = false
            },
            dismissLabel = stringResource(R.string.action_cancel),
        ) {
            Column {
                OutlinedTextField(
                    value = minText,
                    onValueChange = { minText = it },
                    label = { Text(stringResource(R.string.amount_min)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(8.dp))
                OutlinedTextField(
                    value = maxText,
                    onValueChange = { maxText = it },
                    label = { Text(stringResource(R.string.amount_max)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Filter sheet: every facet in one place instead of a chip row, with live
 * results behind the scrim.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(
    state: TransactionsViewModel.UiState,
    vm: TransactionsViewModel,
    formatters: com.jeremysu0818.orbis.domain.format.L10nFormatters,
    onOpenRange: () -> Unit,
    onOpenAmount: () -> Unit,
    onDismiss: () -> Unit,
    sortLabelRes: Int,
) {
    val ctx = LocalContext.current
    var sortMenuOpen by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.filters),
                style = MaterialTheme.typography.titleLarge,
            )

            // Type
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.filter_type),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val selectedIndex = when {
                    state.filter.types.isEmpty() -> 0
                    com.jeremysu0818.orbis.domain.model.TxnType.INCOME in state.filter.types -> 1
                    else -> 2
                }
                ConnectedToggleGroup(
                    options = listOf(
                        stringResource(R.string.all),
                        stringResource(R.string.income),
                        stringResource(R.string.expense),
                    ),
                    selectedIndex = { selectedIndex },
                    onSelect = vm::selectTypeIndex,
                    labelOf = { it },
                )
            }

            // Category multi-select
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.filter_category),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    state.categories.forEach { category ->
                        FilterChip(
                            selected = category.id in state.filter.categoryIds,
                            onClick = { vm.toggleCategory(category.id) },
                            label = { Text(category.name, maxLines = 1) },
                            leadingIcon = {
                                CategoryBadge(
                                    iconKey = category.iconKey,
                                    colorKey = category.colorKey,
                                    contentDescription = null,
                                    size = 20.dp,
                                    iconSize = 12.dp,
                                )
                            },
                        )
                    }
                }
            }

            // Date range
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.filter_date),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpenRange) {
                    Text(
                        text = listOfNotNull(
                            state.filter.from?.let {
                                formatters.mediumDate.format(DayUtil.ofEpochDay(it))
                            },
                            state.filter.through?.let {
                                formatters.mediumDate.format(DayUtil.ofEpochDay(it))
                            },
                        ).joinToString(" – ").ifBlank { ctx.getString(R.string.all) },
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }

            // Amount range
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.filter_amount),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpenAmount) {
                    Text(
                        text = if (state.filter.minAmountMinor != null ||
                            state.filter.maxAmountMinor != null
                        ) {
                            stringResource(R.string.filter_amount)
                        } else {
                            stringResource(R.string.all)
                        },
                    )
                }
            }

            // Sort
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.sort),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.weight(1f))
                Box {
                    TextButton(onClick = { sortMenuOpen = true }) {
                        Text(
                            text = stringResource(sortLabelRes),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false },
                    ) {
                        TxnSort.entries.forEach { sort ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(sortLabelRes(sort))) },
                                onClick = {
                                    vm.setSort(sort)
                                    sortMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.filter.isActive) {
                    TextButton(onClick = vm::clearFilters) {
                        Icon(
                            Icons.Rounded.Cancel,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.clear_filters))
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }
    }
}

@Composable
private fun TransactionGroupsList(
    groups: List<DayGroup>,
    today: Long,
    formatters: com.jeremysu0818.orbis.domain.format.L10nFormatters,
    ctx: android.content.Context,
    scrollBehavior: TopAppBarScrollBehavior,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(groups, key = { "d-${it.epochDay}" }) { group ->
            Column {
                DayHeader(
                    label = dayLabel(
                        group.epochDay, today, formatters,
                        ctx.getString(R.string.today),
                        ctx.getString(R.string.yesterday),
                    ),
                    totals = listOfNotNull(group.expenseText, group.incomeText)
                        .joinToString(" · "),
                )
                group.items.forEach { item ->
                    DismissibleTransactionRow(
                        item = item,
                        onClick = { onOpen(item.id) },
                        onDelete = { onDelete(item.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DismissibleTransactionRow(
    item: TxnDisplay,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    dateText: String? = null,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                false
            } else {
                true
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.cd_delete),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        // Opaque foreground: the dismiss background must only show while
        // swiping, never through the row.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            TransactionRow(item = item, onClick = onClick, dateText = dateText)
        }
    }
}

private fun sortLabelRes(sort: TxnSort): Int = when (sort) {
    TxnSort.DATE_DESC -> R.string.sort_date_newest
    TxnSort.DATE_ASC -> R.string.sort_date_oldest
    TxnSort.AMOUNT_DESC -> R.string.sort_amount_highest
    TxnSort.AMOUNT_ASC -> R.string.sort_amount_lowest
}