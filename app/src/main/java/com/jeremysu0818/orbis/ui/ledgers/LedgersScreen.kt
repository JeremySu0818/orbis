package com.jeremysu0818.orbis.ui.ledgers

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.ui.RootViewModel
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.components.AppAlertDialog
import com.jeremysu0818.orbis.ui.components.ConfirmDialog
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.orbisViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

class LedgersViewModel(private val container: AppContainer) : ViewModel() {

    data class LedgerRow(
        val id: Long,
        val name: String,
        val countText: String,
        val isSelected: Boolean,
    )

    data class UiState(
        val rows: List<LedgerRow> = emptyList(),
    )

    val ui: StateFlow<UiState> = combine(
        container.ledgerRepository.observeLedgers(),
        container.settingsStore.settings,
        container.environment,
    ) { ledgers, settings, environment ->
        // Counts are read lazily per ledger; observeLedgers already emits on changes.
        val ctx = container.appContext
        UiState(
            rows = ledgers.map { ledger ->
                LedgerRow(
                    id = ledger.id,
                    name = ledger.name,
                    countText = "", // filled below in a second pass
                    isSelected = ledger.id == settings.selectedLedgerId,
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** Counts flow separately so the list stays reactive. */
    private val countsFlow = MutableStateFlow<Map<Long, Long>>(emptyMap())

    val rowsWithCounts: StateFlow<List<LedgerRow>> = combine(
        ui,
        countsFlow,
    ) { state, counts ->
        state.rows.map { row ->
            val count = counts[row.id] ?: 0L
            row.copy(
                countText = container.appContext
                    .getString(R.string.transactions_count, count),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            container.ledgerRepository.observeLedgers().collect { ledgers ->
                val counts = ledgers.associate { ledger ->
                    ledger.id to container.ledgerRepository.transactionCount(ledger.id)
                }
                countsFlow.value = counts
            }
        }
    }

    fun create(name: String, onDone: () -> Unit, onError: (Int) -> Unit) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onError(R.string.ledger_name_required)
            return
        }
        viewModelScope.launch {
            if (container.ledgerRepository.byName(trimmed) != null) {
                onError(R.string.ledger_name_duplicate)
                return@launch
            }
            container.ledgerRepository.create(trimmed)
            onDone()
        }
    }

    fun rename(id: Long, name: String, onDone: () -> Unit, onError: (Int) -> Unit) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            onError(R.string.ledger_name_required)
            return
        }
        viewModelScope.launch {
            val existing = container.ledgerRepository.byName(trimmed)
            if (existing != null && existing.id != id) {
                onError(R.string.ledger_name_duplicate)
                return@launch
            }
            val changed = container.ledgerRepository.rename(id, trimmed)
            if (changed > 0) onDone()
        }
    }

    fun delete(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            container.ledgerRepository.delete(id)
            onDone()
        }
    }
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

@Composable
fun LedgersScreen(actions: UiActions) {
    val ctx = LocalContext.current
    val rootVm: RootViewModel = orbisViewModel { RootViewModel(it) }
    val root by rootVm.state.collectAsStateWithLifecycle()
    val vm: LedgersViewModel = orbisViewModel(key = "ledgers") { LedgersViewModel(it) }
    val rows by vm.rowsWithCounts.collectAsStateWithLifecycle()

    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LedgersViewModel.LedgerRow?>(null) }
    var deleteTarget by remember { mutableStateOf<LedgersViewModel.LedgerRow?>(null) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ledgers_title)) },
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
        // Zero content insets: the root shell's NavigationBar already reserves
        // the bottom system-bar inset — padding it again here would strand the
        // list short of the nav bar. Horizontal safe area kept for cutouts.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        if (rows.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = stringResource(R.string.no_ledgers_title),
                body = stringResource(R.string.no_ledgers_body),
                actionLabel = stringResource(R.string.new_ledger),
                onAction = { showCreate = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(rows, key = { it.id }) { row ->
                    LedgerPill(
                        row = row,
                        onSelect = { rootVm.selectLedger(row.id) },
                        onRename = { renameTarget = row },
                        onDelete = { deleteTarget = row },
                    )
                }
                item {
                    Surface(
                        onClick = { showCreate = true },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                start = 16.dp,
                                top = 12.dp,
                                bottom = 12.dp,
                                end = 16.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.new_ledger),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        NameEditDialog(
            title = stringResource(R.string.new_ledger),
            label = stringResource(R.string.ledger_name),
            initial = "",
            errorRes = errorRes,
            onDismiss = {
                showCreate = false
                errorRes = null
            },
            onSubmit = { name ->
                vm.create(
                    name,
                    onDone = { showCreate = false; errorRes = null },
                    onError = { errorRes = it },
                )
            },
        )
    }

    renameTarget?.let { row ->
        NameEditDialog(
            title = stringResource(R.string.rename_ledger),
            label = stringResource(R.string.ledger_name),
            initial = row.name,
            errorRes = errorRes,
            onDismiss = {
                renameTarget = null
                errorRes = null
            },
            onSubmit = { name ->
                vm.rename(
                    row.id,
                    name,
                    onDone = { renameTarget = null; errorRes = null },
                    onError = { errorRes = it },
                )
            },
        )
    }

    deleteTarget?.let { row ->
        val isLast = rows.size == 1
        ConfirmDialog(
            title = stringResource(
                if (isLast) R.string.delete_ledger else R.string.delete_ledger,
            ),
            body = stringResource(
                if (isLast) R.string.delete_ledger_body_empty
                else R.string.delete_ledger_body,
            ),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                vm.delete(row.id) {
                    // If the deleted ledger was selected, RootViewModel falls back
                    // to the first remaining ledger automatically.
                }
            },
        )
    }
}

/** One ledger as a selectable tonal pill; the selected one wears secondaryContainer. */
@Composable
private fun LedgerPill(
    row: LedgersViewModel.LedgerRow,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        onClick = onSelect,
        shape = MaterialTheme.shapes.large,
        color = if (row.isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.AccountBalanceWallet,
                contentDescription = null,
                tint = if (row.isSelected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (row.isSelected) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    text = row.countText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRename) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.cd_edit),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
}

@Composable
private fun NameEditDialog(
    title: String,
    label: String,
    initial: String,
    errorRes: Int?,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AppAlertDialog(
        title = title,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_save),
        dismissLabel = stringResource(R.string.action_cancel),
        onConfirm = { onSubmit(text) },
    ) {
        Column {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                isError = errorRes != null,
                supportingText = errorRes?.let { res ->
                    { Text(stringResource(res), color = MaterialTheme.colorScheme.error) }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}