package com.jeremysu0818.orbis.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.domain.RecurrenceEngine
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.format.Money
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.IntervalType
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.RecurringRule
import com.jeremysu0818.orbis.domain.model.RuleStatus
import com.jeremysu0818.orbis.domain.model.TransactionEntry
import com.jeremysu0818.orbis.domain.model.TxnType
import com.jeremysu0818.orbis.ui.EditorRequest
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.ConfirmDialog
import com.jeremysu0818.orbis.ui.components.ConnectedToggleGroup
import com.jeremysu0818.orbis.ui.components.DateFieldRow
import com.jeremysu0818.orbis.ui.components.EpochDayPickerDialog
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.theme.amountInputStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

data class EditorResult(val messageRes: Int, val close: Boolean = true)

class EditorViewModel(
    private val container: com.jeremysu0818.orbis.di.AppContainer,
    private val ledgerId: Long,
    private val request: EditorRequest,
) : ViewModel() {

    data class UiState(
        val loaded: Boolean = false,
        val isRuleMode: Boolean = false,
        val isEditing: Boolean = false,
        val type: TxnType = TxnType.EXPENSE,
        val amountText: String = "",
        val categoryId: Long? = null,
        val dateEpochDay: Long = DayUtil.today(),
        val note: String = "",
        val recurring: Boolean = false,
        val interval: IntervalType = IntervalType.MONTHLY,
        val startOn: Long = DayUtil.today(),
        val hasEnd: Boolean = false,
        val endOn: Long? = null,
        val ruleStatus: RuleStatus? = null,
        val nextOccurrenceEpochDay: Long? = null,
        val amountErrorRes: Int? = null,
        val categoryErrorRes: Int? = null,
        val currencyCode: String = "USD",
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    val env = container.environment

    val categories: StateFlow<List<Category>> =
        container.categoryRepository.observeCategories(ledgerId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val environment = container.environment.value
            val exponent = Money.exponentFor(environment.settings.currencyCode)
            val base = UiState(
                loaded = true,
                currencyCode = environment.settings.currencyCode,
                dateEpochDay = DayUtil.today(),
                startOn = DayUtil.today(),
            )
            _state.value = when {
                request.isRuleEdit -> {
                    val rule = container.recurringRepository.byId(request.ruleId)
                    if (rule == null) {
                        base
                    } else {
                        base.copy(
                            isRuleMode = true,
                            isEditing = true,
                            type = rule.type,
                            amountText = plainAmount(rule.amountMinor, exponent),
                            categoryId = rule.categoryId,
                            note = rule.note,
                            recurring = true,
                            interval = rule.interval,
                            startOn = rule.startOn,
                            hasEnd = rule.endOn != null,
                            endOn = rule.endOn,
                            ruleStatus = rule.status,
                            nextOccurrenceEpochDay = rule.nextOn.takeIf { it != Long.MAX_VALUE },
                        )
                    }
                }
                request.isEdit -> {
                    val txn = container.transactionRepository.byId(request.transactionId)
                    if (txn == null) {
                        base
                    } else {
                        base.copy(
                            isEditing = true,
                            type = txn.type,
                            amountText = plainAmount(txn.amountMinor, exponent),
                            categoryId = txn.categoryId,
                            dateEpochDay = txn.occurredOn,
                            note = txn.note,
                        )
                    }
                }
                else -> base
            }
        }
    }

    private fun plainAmount(minor: Long, exponent: Int): String =
        Money.toBigDecimal(minor, exponent).toPlainString()

    // ---- user actions ----

    fun setType(type: TxnType) {
        _state.value = _state.value.copy(type = type)
    }

    fun setAmount(text: String) {
        _state.value = _state.value.copy(amountText = text, amountErrorRes = null)
    }

    fun setCategory(id: Long) {
        _state.value = _state.value.copy(categoryId = id, categoryErrorRes = null)
    }

    fun setDate(epochDay: Long) {
        _state.value = _state.value.copy(dateEpochDay = epochDay)
    }

    fun setNote(note: String) {
        _state.value = _state.value.copy(note = note)
    }

    fun setRecurring(enabled: Boolean) {
        _state.value = _state.value.let { s ->
            s.copy(
                recurring = enabled,
                startOn = if (enabled && !s.isEditing) s.dateEpochDay else s.startOn,
            )
        }
    }

    fun setInterval(interval: IntervalType) {
        _state.value = _state.value.copy(interval = interval)
    }

    fun setStartOn(epochDay: Long) {
        _state.value = _state.value.copy(startOn = epochDay)
    }

    fun setHasEnd(hasEnd: Boolean) {
        _state.value = _state.value.let { s ->
            s.copy(
                hasEnd = hasEnd,
                endOn = if (hasEnd && s.endOn == null) s.startOn + 90 else s.endOn,
            )
        }
    }

    fun setEndOn(epochDay: Long) {
        _state.value = _state.value.copy(endOn = epochDay)
    }

    fun pauseRule() {
        val id = request.ruleId
        if (id == RecurringRule.NO_ID) return
        viewModelScope.launch {
            container.recurringRepository.pause(id)
            _state.value = _state.value.copy(ruleStatus = RuleStatus.PAUSED)
        }
    }

    fun resumeRule() {
        val id = request.ruleId
        if (id == RecurringRule.NO_ID) return
        viewModelScope.launch {
            container.recurringRepository.resume(id, DayUtil.today())
            val rule = container.recurringRepository.byId(id)
            _state.value = _state.value.copy(
                ruleStatus = rule?.status,
                nextOccurrenceEpochDay = rule?.nextOn?.takeIf { it != Long.MAX_VALUE },
            )
        }
    }

    fun deleteRule(onDone: () -> Unit) {
        val id = request.ruleId
        if (id == RecurringRule.NO_ID) return
        viewModelScope.launch {
            container.recurringRepository.delete(id)
            onDone()
        }
    }

    fun deleteTransaction(onDone: () -> Unit) {
        val id = request.transactionId
        if (id == TransactionEntry.NO_ID) return
        viewModelScope.launch {
            container.transactionRepository.delete(id)
            onDone()
        }
    }

    /** Validates and persists; [onResult] receives the snackbar message. */
    fun save(onResult: (EditorResult) -> Unit) {
        val s = _state.value
        val environment = container.environment.value
        val amountMinor = Money.parse(
            s.amountText,
            environment.settings.currencyCode,
            environment.locale,
        )
        when {
            s.amountText.isBlank() -> {
                _state.value = s.copy(amountErrorRes = R.string.error_amount_required)
                return
            }
            amountMinor == null -> {
                _state.value = s.copy(amountErrorRes = R.string.error_amount_invalid)
                return
            }
            amountMinor <= 0 -> {
                _state.value = s.copy(amountErrorRes = R.string.error_amount_non_positive)
                return
            }
        }
        val categoryId = s.categoryId
        if (categoryId == null) {
            _state.value = s.copy(categoryErrorRes = R.string.error_category_required)
            return
        }
        viewModelScope.launch {
            if (s.isRuleMode) {
                saveRule(s, amountMinor, categoryId, onResult)
            } else if (s.isEditing) {
                saveTransactionEdit(s, amountMinor, categoryId, onResult)
            } else {
                saveNew(s, amountMinor, categoryId, onResult)
            }
        }
    }

    private suspend fun saveRule(
        s: UiState,
        amountMinor: Long,
        categoryId: Long,
        onResult: (EditorResult) -> Unit,
    ) {
        val existing = container.recurringRepository.byId(request.ruleId) ?: return
        val today = DayUtil.today()
        val updated = existing.copy(
            categoryId = categoryId,
            type = s.type,
            amountMinor = amountMinor,
            note = s.note,
            interval = s.interval,
            startOn = s.startOn,
            endOn = s.endOn.takeIf { s.hasEnd },
            updatedAt = System.currentTimeMillis(),
        )
        val next = RecurrenceEngine.firstOccurrenceAfter(updated, today - 1)
        val withNext = if (next == null) {
            updated.copy(nextOn = Long.MAX_VALUE, status = RuleStatus.COMPLETED)
        } else {
            updated.copy(
                nextOn = next,
                status = if (existing.status == RuleStatus.PAUSED) {
                    RuleStatus.PAUSED
                } else {
                    RuleStatus.ACTIVE
                },
            )
        }
        container.recurringRepository.save(withNext)
        onResult(EditorResult(R.string.recurring_rule_updated))
    }

    private suspend fun saveTransactionEdit(
        s: UiState,
        amountMinor: Long,
        categoryId: Long,
        onResult: (EditorResult) -> Unit,
    ) {
        val existing = container.transactionRepository.byId(request.transactionId) ?: return
        container.transactionRepository.save(
            existing.copy(
                categoryId = categoryId,
                type = s.type,
                amountMinor = amountMinor,
                note = s.note,
                occurredOn = s.dateEpochDay,
            ),
        )
        onResult(EditorResult(R.string.transaction_updated))
    }

    private suspend fun saveNew(
        s: UiState,
        amountMinor: Long,
        categoryId: Long,
        onResult: (EditorResult) -> Unit,
    ) {
        if (s.recurring) {
            val today = DayUtil.today()
            val rule = RecurringRule(
                ledgerId = ledgerId,
                categoryId = categoryId,
                type = s.type,
                amountMinor = amountMinor,
                note = s.note,
                interval = s.interval,
                startOn = s.startOn,
                endOn = s.endOn.takeIf { s.hasEnd },
                nextOn = 0L, // replaced below before persisting
                status = RuleStatus.ACTIVE,
            )
            val next = RecurrenceEngine.firstOccurrenceAfter(rule, today - 1)
            val finalRule = if (next == null) {
                rule.copy(nextOn = Long.MAX_VALUE, status = RuleStatus.COMPLETED)
            } else {
                rule.copy(nextOn = next)
            }
            val ruleId = container.recurringRepository.save(finalRule)
            if (ruleId > 0) {
                container.recurrenceSync.syncRule(ruleId, today)
            }
            onResult(EditorResult(R.string.recurring_rule_created))
        } else {
            container.transactionRepository.save(
                TransactionEntry(
                    ledgerId = ledgerId,
                    categoryId = categoryId,
                    type = s.type,
                    amountMinor = amountMinor,
                    note = s.note,
                    occurredOn = s.dateEpochDay,
                ),
            )
            onResult(EditorResult(R.string.transaction_saved))
        }
    }
}

// ---------------------------------------------------------------------------
// Sheet UI
// ---------------------------------------------------------------------------

/**
 * The add/edit sheet: a hero amount input carries the session, with type and
 * interval as connected toggle groups and categories as badged chips.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionSheet(
    request: EditorRequest,
    ledgerId: Long,
    onDismiss: () -> Unit,
    onResult: (EditorResult) -> Unit,
    onManageCategories: () -> Unit,
) {
    if (ledgerId == Ledger.NO_ID) {
        onDismiss()
        return
    }
    // A fresh ViewModel per sheet open: the store key must change every time
    // the editor is invoked, otherwise a reused VM would keep the previous
    // session's amount/category state.
    val openToken = remember(request) { System.nanoTime() }
    val vm: EditorViewModel = orbisViewModel(
        key = "editor-${request.transactionId}-${request.ruleId}-$openToken",
    ) { EditorViewModel(it, ledgerId, request) }
    val state by vm.state.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val env by vm.env.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showDatePicker by remember { mutableStateOf(false) }
    var dateTarget by remember { mutableStateOf(DateTarget.TRANSACTION) }
    var deleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        if (!state.loaded) {
            Spacer(Modifier.size(200.dp))
            return@ModalBottomSheet
        }
        val typeCategories = categories.filter { it.type == state.type }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = when {
                    state.isRuleMode -> stringResource(R.string.recurring_rules_title)
                    state.isEditing -> stringResource(R.string.edit_transaction)
                    else -> stringResource(R.string.add_transaction)
                },
                style = MaterialTheme.typography.headlineSmall,
            )

            // Type: connected single-choice group.
            ConnectedToggleGroup(
                options = listOf(TxnType.EXPENSE, TxnType.INCOME),
                selectedIndex = { if (state.type == TxnType.INCOME) 1 else 0 },
                onSelect = { index ->
                    vm.setType(if (index == 1) TxnType.INCOME else TxnType.EXPENSE)
                },
                labelOf = { type ->
                    stringResource(
                        if (type == TxnType.INCOME) R.string.income else R.string.expense,
                    )
                },
            )

            // Hero amount: oversized numeral, no box; the error text below
            // carries validation state.
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = state.currencyCode,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    OutlinedTextField(
                        value = state.amountText,
                        onValueChange = vm::setAmount,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.amount_placeholder),
                                style = amountInputStyle(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        textStyle = amountInputStyle(),
                        isError = state.amountErrorRes != null,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            disabledBorderColor = Color.Transparent,
                            errorBorderColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("amount_field"),
                    )
                }
                state.amountErrorRes?.let { res ->
                    Text(
                        text = stringResource(res),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Category chips with squircle badges.
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.filter_category),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onManageCategories) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.new_category),
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(typeCategories, key = { it.id }) { category ->
                        FilterChip(
                            selected = state.categoryId == category.id,
                            onClick = { vm.setCategory(category.id) },
                            label = { Text(category.name, maxLines = 1) },
                            leadingIcon = {
                                CategoryBadge(
                                    iconKey = category.iconKey,
                                    colorKey = category.colorKey,
                                    contentDescription = null,
                                    size = 22.dp,
                                    iconSize = 14.dp,
                                )
                            },
                        )
                    }
                }
                state.categoryErrorRes?.let { res ->
                    Text(
                        text = stringResource(res),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            // Date (transaction mode only)
            if (!state.isRuleMode) {
                DateFieldRow(
                    label = stringResource(R.string.date_label),
                    value = env.formatters.mediumDate.format(DayUtil.ofEpochDay(state.dateEpochDay)),
                    placeholder = DayUtil.ofEpochDay(state.dateEpochDay).toString(),
                    onClick = {
                        dateTarget = DateTarget.TRANSACTION
                        showDatePicker = true
                    },
                )
            }

            // Note
            OutlinedTextField(
                value = state.note,
                onValueChange = vm::setNote,
                label = { Text(stringResource(R.string.note_optional)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Recurring toggle (new transactions only)
            if (!state.isRuleMode && !state.isEditing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.recurring_transaction),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.recurring_transaction_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.recurring,
                        onCheckedChange = vm::setRecurring,
                        modifier = Modifier.testTag("recurring_switch"),
                    )
                }
            }

            if (state.recurring || state.isRuleMode) {
                HorizontalDivider()
                Text(
                    text = stringResource(R.string.interval),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ConnectedToggleGroup(
                    options = IntervalType.entries.toList(),
                    selectedIndex = { IntervalType.entries.indexOf(state.interval) },
                    onSelect = { index -> vm.setInterval(IntervalType.entries[index]) },
                    labelOf = { interval -> stringResource(intervalLabelRes(interval)) },
                )
                DateFieldRow(
                    label = stringResource(R.string.starts_on),
                    value = env.formatters.mediumDate.format(DayUtil.ofEpochDay(state.startOn)),
                    placeholder = state.startOn.toString(),
                    onClick = {
                        dateTarget = DateTarget.START
                        showDatePicker = true
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.never_ends),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = state.hasEnd, onCheckedChange = vm::setHasEnd)
                }
                if (state.hasEnd) {
                    DateFieldRow(
                        label = stringResource(R.string.ends_on),
                        value = state.endOn?.let {
                            env.formatters.mediumDate.format(DayUtil.ofEpochDay(it))
                        }.orEmpty(),
                        placeholder = state.endOn?.toString().orEmpty(),
                        onClick = {
                            dateTarget = DateTarget.END
                            showDatePicker = true
                        },
                    )
                }
            }

            // Rule status + pause/resume
            if (state.isRuleMode && state.ruleStatus != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(
                            when (state.ruleStatus) {
                                RuleStatus.ACTIVE -> R.string.rule_active
                                RuleStatus.PAUSED -> R.string.rule_paused
                                RuleStatus.COMPLETED -> R.string.rule_completed
                                null -> R.string.rule_active
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.weight(1f))
                    if (state.ruleStatus == RuleStatus.ACTIVE) {
                        TextButton(onClick = vm::pauseRule) {
                            Text(stringResource(R.string.pause_rule))
                        }
                    }
                    if (state.ruleStatus == RuleStatus.PAUSED) {
                        TextButton(onClick = vm::resumeRule) {
                            Text(stringResource(R.string.resume_rule))
                        }
                    }
                }
                state.nextOccurrenceEpochDay?.let { next ->
                    Text(
                        text = "${stringResource(R.string.next_occurrence)}: " +
                            env.formatters.mediumDate.format(DayUtil.ofEpochDay(next)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.ruleStatus == RuleStatus.PAUSED) {
                    Text(
                        text = stringResource(R.string.rule_paused_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Save
            Button(
                onClick = {
                    vm.save { result ->
                        onDismiss()
                        onResult(result)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_button")
                    .padding(top = 8.dp),
            ) {
                Text(stringResource(R.string.action_save))
            }

            // Delete existing entities
            if (state.isEditing) {
                val isRule = state.isRuleMode
                TextButton(
                    onClick = { deleteConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (isRule) R.string.delete_rule_title else R.string.action_delete,
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        EpochDayPickerDialog(
            initialEpochDay = when (dateTarget) {
                DateTarget.START -> state.startOn
                DateTarget.END -> state.endOn
                DateTarget.TRANSACTION -> state.dateEpochDay
            },
            onDismiss = { showDatePicker = false },
            onPicked = { epochDay ->
                when (dateTarget) {
                    DateTarget.START -> vm.setStartOn(epochDay)
                    DateTarget.END -> vm.setEndOn(epochDay)
                    DateTarget.TRANSACTION -> vm.setDate(epochDay)
                }
                showDatePicker = false
            },
        )
    }

    if (deleteConfirm) {
        val isRule = state.isRuleMode
        ConfirmDialog(
            title = stringResource(
                if (isRule) R.string.delete_rule_title else R.string.delete_transaction_title,
            ),
            body = stringResource(
                if (isRule) R.string.delete_rule_body else R.string.delete_transaction_body,
            ),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { deleteConfirm = false },
            onConfirm = {
                deleteConfirm = false
                if (isRule) {
                    vm.deleteRule {
                        onDismiss()
                        onResult(EditorResult(R.string.rule_deleted))
                    }
                } else {
                    vm.deleteTransaction {
                        onDismiss()
                        onResult(EditorResult(R.string.transaction_deleted))
                    }
                }
            },
        )
    }
}

private enum class DateTarget { TRANSACTION, START, END }

private fun intervalLabelRes(interval: IntervalType): Int = when (interval) {
    IntervalType.DAILY -> R.string.interval_daily
    IntervalType.WEEKLY -> R.string.interval_weekly
    IntervalType.MONTHLY -> R.string.interval_monthly
    IntervalType.YEARLY -> R.string.interval_yearly
}