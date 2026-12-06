package com.jeremysu0818.orbis.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.data.repo.CategoryRepository
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.TxnType
import com.jeremysu0818.orbis.ui.RootViewModel
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.components.AppAlertDialog
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.ConfirmDialog
import com.jeremysu0818.orbis.ui.components.ConnectedToggleGroup
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.icons.CategoryIcons
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.theme.categoryPaletteSwatches
import com.jeremysu0818.orbis.domain.color.CategoryPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

class CategoriesViewModel(
    private val container: AppContainer,
    private val ledgerId: Long,
) : ViewModel() {

    data class UiState(
        val categories: List<Category> = emptyList(),
    )

    val ui: StateFlow<UiState> = container.categoryRepository
        .observeCategories(ledgerId)
        .combine(container.environment) { categories, _ -> UiState(categories) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private val _deleteMessage = MutableStateFlow<Int?>(null)
    val deleteMessage: StateFlow<Int?> = _deleteMessage.asStateFlow()

    fun create(
        name: String,
        iconKey: String,
        colorKey: String,
        type: TxnType,
        onDone: () -> Unit,
        onError: (Int) -> Unit,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onError(R.string.category_name_required)
            return
        }
        viewModelScope.launch {
            if (container.categoryRepository.findByName(ledgerId, trimmed) != null) {
                onError(R.string.category_name_duplicate)
                return@launch
            }
            val order = container.categoryRepository.nextSortOrder(ledgerId)
            container.categoryRepository.create(
                Category(
                    ledgerId = ledgerId,
                    name = trimmed,
                    iconKey = iconKey,
                    colorKey = colorKey,
                    type = type,
                    sortOrder = order,
                ),
            )
            onDone()
        }
    }

    fun update(
        id: Long,
        name: String,
        iconKey: String,
        colorKey: String,
        type: TxnType,
        onDone: () -> Unit,
        onError: (Int) -> Unit,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onError(R.string.category_name_required)
            return
        }
        viewModelScope.launch {
            val existing = container.categoryRepository.findByName(ledgerId, trimmed)
            if (existing != null && existing.id != id) {
                onError(R.string.category_name_duplicate)
                return@launch
            }
            container.categoryRepository.update(id, trimmed, iconKey, colorKey, type)
            onDone()
        }
    }

    fun delete(category: Category, onDeleted: () -> Unit) {
        viewModelScope.launch {
            when (val result = container.categoryRepository.delete(category)) {
                is CategoryRepository.DeleteResult.Deleted -> {
                    _deleteMessage.value = R.string.category_deleted
                    onDeleted()
                }
                is CategoryRepository.DeleteResult.InUse -> {
                    _deleteMessage.value = R.string.category_in_use
                    inUseCount.value = result.count
                }
                is CategoryRepository.DeleteResult.System -> {
                    _deleteMessage.value = R.string.system_category_locked
                }
            }
        }
    }

    private val inUseCount = MutableStateFlow(0L)
    val inUse: StateFlow<Long> = inUseCount.asStateFlow()

    fun consumeDeleteMessage() {
        _deleteMessage.value = null
    }
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

@Composable
fun CategoriesScreen(actions: UiActions) {
    val ctx = LocalContext.current
    val rootVm: RootViewModel = orbisViewModel { RootViewModel(it) }
    val root by rootVm.state.collectAsStateWithLifecycle()
    val ledgerId = root.ledger?.id ?: Ledger.NO_ID
    if (ledgerId == Ledger.NO_ID) {
        EmptyState(
            icon = Icons.Rounded.Add,
            title = stringResource(R.string.no_ledgers_title),
            body = stringResource(R.string.no_ledgers_body),
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val vm: CategoriesViewModel = orbisViewModel(key = "cats-$ledgerId") {
        CategoriesViewModel(it, ledgerId)
    }
    val state by vm.ui.collectAsStateWithLifecycle()
    val deleteMessage by vm.deleteMessage.collectAsStateWithLifecycle()
    val inUseCount by vm.inUse.collectAsStateWithLifecycle()

    var typeFilter by remember { mutableStateOf(TxnType.EXPENSE) }
    var editorTarget by remember { mutableStateOf<CategoryEditorTarget?>(null) }
    var deleteTarget by remember { mutableStateOf<Category?>(null) }
    var createError by remember { mutableStateOf<Int?>(null) }

    val visible = state.categories.filter { it.type == typeFilter }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.categories_title)) },
                navigationIcon = {
                    IconButtonBack(actions)
                },
            )
        },
        floatingActionButton = {
            MediumExtendedFloatingActionButton(
                onClick = {
                    createError = null
                    editorTarget = CategoryEditorTarget(existing = null, type = typeFilter)
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.new_category)) },
                expanded = true,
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
            ConnectedToggleGroup(
                options = listOf(TxnType.EXPENSE, TxnType.INCOME),
                selectedIndex = { if (typeFilter == TxnType.INCOME) 1 else 0 },
                onSelect = { index ->
                    typeFilter = if (index == 1) TxnType.INCOME else TxnType.EXPENSE
                },
                labelOf = { type ->
                    stringResource(
                        if (type == TxnType.INCOME) R.string.income else R.string.expense,
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (visible.isEmpty()) {
                EmptyState(
                    icon = CategoryIcons.iconFor("other_expense"),
                    title = stringResource(R.string.empty_transactions_title),
                    body = stringResource(R.string.empty_transactions_body),
                    actionLabel = stringResource(R.string.new_category),
                    onAction = { editorTarget = CategoryEditorTarget(null, typeFilter) },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = 88.dp,
                    ),
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.largeIncreased)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            visible.forEach { category ->
                                CategoryRow(
                                    category = category,
                                    onEdit = {
                                        createError = null
                                        editorTarget = CategoryEditorTarget(category, category.type)
                                    },
                                    onDelete = { deleteTarget = category },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editorTarget?.let { target ->
        CategoryEditDialog(
            target = target,
            errorRes = createError,
            onDismiss = {
                editorTarget = null
                createError = null
            },
            onSubmit = { name, iconKey, colorKey, type ->
                val existing = target.existing
                if (existing == null) {
                    vm.create(name, iconKey, colorKey, type, onDone = {
                        editorTarget = null
                        createError = null
                    }, onError = { createError = it })
                } else {
                    vm.update(existing.id, name, iconKey, colorKey, type, onDone = {
                        editorTarget = null
                        createError = null
                    }, onError = { createError = it })
                }
            },
        )
    }

    deleteTarget?.let { category ->
        ConfirmDialog(
            title = stringResource(R.string.delete_category),
            body = stringResource(R.string.delete_transaction_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                vm.delete(category) { }
            },
        )
    }

    // Show delete-result feedback once, then clear the trigger.
    val pendingMessage = deleteMessage
    androidx.compose.runtime.LaunchedEffect(pendingMessage) {
        val res = pendingMessage ?: return@LaunchedEffect
        val message = if (res == R.string.category_in_use) {
            ctx.getString(res, inUseCount)
        } else {
            ctx.getString(res)
        }
        actions.snackbarHost.showSnackbar(message)
        vm.consumeDeleteMessage()
    }
}

@Composable
private fun IconButtonBack(actions: UiActions) {
    androidx.compose.material3.IconButton(onClick = actions.back) {
        Icon(
            Icons.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
        )
    }
}

/** One category row inside the consolidated container. */
@Composable
private fun CategoryRow(
    category: Category,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(
            iconKey = category.iconKey,
            colorKey = category.colorKey,
            contentDescription = null,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.titleSmall,
            )
            if (category.isSystem) {
                Text(
                    text = stringResource(R.string.system_badge),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onEdit) {
            Icon(
                Icons.Rounded.Edit,
                contentDescription = stringResource(R.string.action_edit),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!category.isSystem) {
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

data class CategoryEditorTarget(
    val existing: Category?,
    val type: TxnType,
)

@OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)
@Composable
private fun CategoryEditDialog(
    target: CategoryEditorTarget,
    errorRes: Int?,
    onDismiss: () -> Unit,
    onSubmit: (name: String, iconKey: String, colorKey: String, type: TxnType) -> Unit,
) {
    val existing = target.existing
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: "food") }
    var colorKey by remember { mutableStateOf(existing?.colorKey ?: "0") }
    var type by remember { mutableStateOf(target.type) }
    val swatches = categoryPaletteSwatches()

    AppAlertDialog(
        title = stringResource(
            if (existing != null) R.string.edit_category else R.string.new_category,
        ),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_save),
        dismissLabel = stringResource(R.string.action_cancel),
        onConfirm = { onSubmit(name, iconKey, colorKey, type) },
    ) {
        Column(
            Modifier
                .heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.category_name)) },
                singleLine = true,
                isError = errorRes != null,
                supportingText = errorRes?.let { res ->
                    { Text(stringResource(res), color = MaterialTheme.colorScheme.error) }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )

            ConnectedToggleGroup(
                options = listOf(TxnType.EXPENSE, TxnType.INCOME),
                selectedIndex = { if (type == TxnType.INCOME) 1 else 0 },
                onSelect = { index ->
                    type = if (index == 1) TxnType.INCOME else TxnType.EXPENSE
                },
                labelOf = { txnType ->
                    stringResource(
                        if (txnType == TxnType.INCOME) R.string.income else R.string.expense,
                    )
                },
            )

            Text(
                text = stringResource(R.string.pick_icon),
                style = MaterialTheme.typography.labelLarge,
            )
            // Icon grid (5 columns) in squircle cells — the app's container motif.
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CategoryIcons.ALL.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { option ->
                            val selected = option.key == iconKey
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(MaterialShapes.Cookie4Sided.toShape())
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    )
                                    .clickable { iconKey = option.key },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    option.icon,
                                    contentDescription = option.key,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        // Fill remaining slots so the grid stays aligned.
                        repeat(5 - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.pick_color),
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                swatches.forEachIndexed { index, color ->
                    val key = "$index"
                    val selected = key == colorKey
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(color)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        width = 3.dp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        shape = CircleShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { colorKey = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}