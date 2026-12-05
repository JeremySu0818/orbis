package com.jeremysu0818.orbis.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.jeremysu0818.orbis.ui.components.DateFieldRow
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

    fun clearTypes() = update { it.copy(types = emptySet()) }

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
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var showAmountDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pickingFrom by remember { mutableStateOf(true) }
    var rangeFrom by remember { mutableStateOf<Long?>(null) }
    var rangeThrough by remember { mutableStateOf<Long?>(null) }
    var minText by remember { mutableStateOf("") }
    var maxText by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.transactions_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.back) {
                        Icon(
                            Icons.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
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

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = state.filter.types.isEmpty(),
                        onClick = vm::clearTypes,
                        label = { Text(stringResource(R.string.all)) },
                    )
                }
                item {
                    FilterChip(
                        selected = com.jeremysu0818.orbis.domain.model.TxnType.INCOME in state.filter.types,
                        onClick = { vm.toggleType(com.jeremysu0818.orbis.domain.model.TxnType.INCOME) },
                        label = { Text(stringResource(R.string.income)) },
                    )
                }
                item {
                    FilterChip(
                        selected = com.jeremysu0818.orbis.domain.model.TxnType.EXPENSE in state.filter.types,
                        onClick = { vm.toggleType(com.jeremysu0818.orbis.domain.model.TxnType.EXPENSE) },
                        label = { Text(stringResource(R.string.expense)) },
                    )
                }
                item {
                    Box {
                        FilterChip(
                            selected = state.filter.categoryIds.isNotEmpty(),
                            onClick = { showCategoryMenu = true },
                            label = { Text(stringResource(R.string.filter_category)) },
                        )
                        DropdownMenu(
                            expanded = showCategoryMenu,
                            onDismissRequest = { showCategoryMenu = false },
                        ) {
                            Box(Modifier.heightIn(max = 360.dp)) {
                                LazyColumn {
                                    items(state.categories, key = { it.id }) { category ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { vm.toggleCategory(category.id) }
                                                .padding(horizontal = 12.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(
                                                checked = category.id in state.filter.categoryIds,
                                                onCheckedChange = { vm.toggleCategory(category.id) },
                                            )
                                            Text(category.name)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    FilterChip(
                        selected = state.filter.from != null || state.filter.through != null,
                        onClick = {
                            rangeFrom = state.filter.from
                            rangeThrough = state.filter.through
                            showRangeDialog = true
                        },
                        label = { Text(stringResource(R.string.filter_date)) },
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter.minAmountMinor != null ||
                            state.filter.maxAmountMinor != null,
                        onClick = {
                            minText = state.filter.minAmountMinor?.let {
                                env.formatters.currency(it, env.settings.currencyCode, showSymbol = false)
                            }.orEmpty()
                            maxText = state.filter.maxAmountMinor?.let {
                                env.formatters.currency(it, env.settings.currencyCode, showSymbol = false)
                            }.orEmpty()
                            showAmountDialog = true
                        },
                        label = { Text(stringResource(R.string.filter_amount)) },
                    )
                }
                item {
                    Box {
                        FilterChip(
                            selected = state.filter.sort != TxnSort.DATE_DESC,
                            onClick = { showSortMenu = true },
                            label = { Text(stringResource(sortLabelRes(state.filter.sort))) },
                        )
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            TxnSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(sortLabelRes(sort))) },
                                    onClick = {
                                        vm.setSort(sort)
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
                if (state.filter.isActive) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = vm::clearFilters,
                            label = { Text(stringResource(R.string.clear_filters)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Cancel,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.results_count, state.resultCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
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
                    modifier = Modifier.fillMaxSize(),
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

    // ---- Dialogs ----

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

@Composable
private fun TransactionGroupsList(
    groups: List<DayGroup>,
    today: Long,
    formatters: com.jeremysu0818.orbis.domain.format.L10nFormatters,
    ctx: android.content.Context,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        items(groups, key = { "d-${it.epochDay}" }) { group ->
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dayLabel(
                            group.epochDay, today, formatters,
                            ctx.getString(R.string.today),
                            ctx.getString(R.string.yesterday),
                        ),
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
        TransactionRow(item = item, onClick = onClick, dateText = dateText)
    }
}

private fun sortLabelRes(sort: TxnSort): Int = when (sort) {
    TxnSort.DATE_DESC -> R.string.sort_date_newest
    TxnSort.DATE_ASC -> R.string.sort_date_oldest
    TxnSort.AMOUNT_DESC -> R.string.sort_amount_highest
    TxnSort.AMOUNT_ASC -> R.string.sort_amount_lowest
}