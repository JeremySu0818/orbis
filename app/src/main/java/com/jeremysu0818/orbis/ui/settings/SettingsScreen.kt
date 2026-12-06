package com.jeremysu0818.orbis.ui.settings

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.data.prefs.AppSettings
import com.jeremysu0818.orbis.data.prefs.LanguageStore
import com.jeremysu0818.orbis.data.repo.ImportReport
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.ThemeMode
import com.jeremysu0818.orbis.ui.RootViewModel
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.components.AppAlertDialog
import com.jeremysu0818.orbis.ui.components.ConfirmDialog
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.util.LocaleHelper
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

sealed interface FileOpResult {
    data class CsvExported(val ledgerId: Long) : FileOpResult

    data class CsvImported(val report: ImportReport) : FileOpResult

    data object JsonExported : FileOpResult

    data class Restored(val transactions: Int) : FileOpResult

    data object Erased : FileOpResult

    data class Failed(val errorRes: Int) : FileOpResult
}

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val env = container.environment

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.settingsStore.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.settingsStore.setDynamicColor(enabled) }
    }

    fun setCurrency(code: String) {
        viewModelScope.launch { container.settingsStore.setCurrencyCode(code) }
    }

    private suspend fun currentLedgerId(): Long {
        val settings = container.settingsStore.settings.first()
        val selected = settings.selectedLedgerId
        if (selected != null && container.ledgerRepository.byId(selected) != null) return selected
        return container.ledgerRepository.listAll().firstOrNull()?.id ?: Ledger.NO_ID
    }

    fun exportCsv(uri: Uri, onResult: (FileOpResult) -> Unit) {
        viewModelScope.launch {
            val ledgerId = currentLedgerId()
            if (ledgerId == Ledger.NO_ID) {
                onResult(FileOpResult.Failed(R.string.no_ledgers_title))
                return@launch
            }
            val text = container.backupRepository.exportCsv(ledgerId)
            val ok = writeText(uri, text)
            onResult(
                if (ok) FileOpResult.CsvExported(ledgerId)
                else FileOpResult.Failed(R.string.file_write_error),
            )
        }
    }

    fun importCsv(uri: Uri, onResult: (FileOpResult) -> Unit) {
        viewModelScope.launch {
            val text = readText(uri)
            if (text == null) {
                onResult(FileOpResult.Failed(R.string.file_read_error))
                return@launch
            }
            val environment = container.environment.value
            val report = container.backupRepository.importCsv(
                text,
                environment.settings.currencyCode,
                environment.locale,
            )
            onResult(FileOpResult.CsvImported(report))
        }
    }

    fun exportJson(uri: Uri, onResult: (FileOpResult) -> Unit) {
        viewModelScope.launch {
            val version = runCatching {
                container.appContext.packageManager
                    .getPackageInfo(container.appContext.packageName, 0)
                    .versionName
            }.getOrNull() ?: "1.0.0"
            val text = container.backupRepository.exportJson(version)
            val ok = writeText(uri, text)
            onResult(
                if (ok) FileOpResult.JsonExported else FileOpResult.Failed(R.string.file_write_error),
            )
        }
    }

    fun restoreJson(uri: Uri, onResult: (FileOpResult) -> Unit) {
        viewModelScope.launch {
            val text = readText(uri)
            if (text == null) {
                onResult(FileOpResult.Failed(R.string.file_read_error))
                return@launch
            }
            val result = runCatching { container.backupRepository.restoreJson(text) }
            result.fold(
                onSuccess = { count -> onResult(FileOpResult.Restored(count)) },
                onFailure = { onResult(FileOpResult.Failed(R.string.generic_error)) },
            )
        }
    }

    fun clearAll(onResult: (FileOpResult) -> Unit) {
        viewModelScope.launch {
            container.backupRepository.clearAllData()
            container.settingsStore.setSelectedLedgerId(null)
            onResult(FileOpResult.Erased)
        }
    }

    private suspend fun readText(uri: Uri): String? = runCatching {
        container.appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
    }.getOrNull()

    private suspend fun writeText(uri: Uri, text: String): Boolean = runCatching {
        container.appContext.contentResolver.openOutputStream(uri, "w")?.bufferedWriter()?.use {
            it.write(text)
        }
        true
    }.getOrDefault(false)
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

private val CURRENCY_CODES = listOf(
    "USD", "EUR", "GBP", "JPY", "KRW", "TWD", "CNY", "HKD", "SGD", "AUD", "CAD", "CHF",
)

@Composable
fun SettingsScreen(actions: UiActions, activity: ComponentActivity?) {
    val ctx = LocalContext.current
    val vm: SettingsViewModel = orbisViewModel { SettingsViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val env by vm.env.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var importReport by remember { mutableStateOf<ImportReport?>(null) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        uri?.let {
            vm.exportCsv(it) { result -> handleResult(result, ctx, actions, scope, onReport = { importReport = it }) }
        }
    }
    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let {
            vm.importCsv(it) { result -> handleResult(result, ctx, actions, scope, onReport = { importReport = it }) }
        }
    }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let {
            vm.exportJson(it) { result -> handleResult(result, ctx, actions, scope, onReport = { importReport = it }) }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { pendingRestore = it }
    }

    val todayName = remember { DayUtil.formatIsoDate(DayUtil.today()) }

    // Zero content insets: the root shell's NavigationBar already reserves the
    // bottom system-bar inset — padding it again here would strand the list
    // short of the nav bar. The TopAppBar handles the status bar, and the
    // horizontal safe area is kept for landscape cutouts (mirrors HomeScreen).
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item { SectionLabel(stringResource(R.string.appearance)) }
            item {
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Rounded.DarkMode,
                        title = stringResource(R.string.theme),
                        summary = stringResource(themeSummaryRes(settings.themeMode)),
                        onClick = { showThemeDialog = true },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.dynamic_color),
                        summary = stringResource(R.string.dynamic_color_summary),
                        onClick = null,
                        trailing = {
                            Switch(
                                checked = settings.dynamicColor &&
                                    android.os.Build.VERSION.SDK_INT >=
                                    android.os.Build.VERSION_CODES.S,
                                onCheckedChange = vm::setDynamicColor,
                                enabled = android.os.Build.VERSION.SDK_INT >=
                                    android.os.Build.VERSION_CODES.S,
                            )
                        },
                    )
                }
            }

            item { SectionLabel(stringResource(R.string.language)) }
            item {
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Rounded.Translate,
                        title = stringResource(R.string.language),
                        summary = languageLabel(ctx, env.languageTag),
                        onClick = { showLanguageDialog = true },
                    )
                }
            }

            item { SectionLabel(stringResource(R.string.currency)) }
            item {
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Rounded.AttachMoney,
                        title = stringResource(R.string.currency),
                        summary = ctx.getString(
                            R.string.currency_summary,
                            currencyDisplayName(env.locale, settings.currencyCode),
                        ),
                        onClick = { showCurrencyDialog = true },
                    )
                }
            }

            item { SectionLabel(stringResource(R.string.data_section)) }
            item {
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Rounded.Upload,
                        title = stringResource(R.string.export_csv),
                        summary = stringResource(R.string.export_csv_summary),
                        onClick = { exportCsvLauncher.launch("orbis-$todayName.csv") },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Download,
                        title = stringResource(R.string.import_csv),
                        summary = stringResource(R.string.import_csv_summary),
                        onClick = { importCsvLauncher.launch(arrayOf("*/*")) },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Backup,
                        title = stringResource(R.string.backup_json),
                        summary = stringResource(R.string.backup_json_summary),
                        onClick = { backupLauncher.launch("orbis-backup-$todayName.json") },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Restore,
                        title = stringResource(R.string.restore_json),
                        summary = stringResource(R.string.restore_json_summary),
                        onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.DeleteForever,
                        title = stringResource(R.string.clear_data),
                        summary = stringResource(R.string.clear_data_summary),
                        titleColor = MaterialTheme.colorScheme.error,
                        iconTone = IconTone.Destructive,
                        onClick = { showClearConfirm = true },
                    )
                }
            }

            item { SectionLabel(stringResource(R.string.about)) }
            item {
                val version = remember {
                    runCatching {
                        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                    }.getOrNull().orEmpty()
                }
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Rounded.Info,
                        title = stringResource(R.string.version_label, version),
                        summary = stringResource(R.string.about_summary),
                        onClick = null,
                    )
                }
            }
        }
    }

    if (showThemeDialog) {
        RadioListDialog(
            title = stringResource(R.string.theme),
            options = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK),
            selected = settings.themeMode,
            labelOf = { mode -> stringResource(themeSummaryRes(mode)) },
            onSelect = {
                vm.setThemeMode(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showLanguageDialog) {
        RadioListDialog(
            title = stringResource(R.string.language),
            options = LanguageStore.SUPPORTED,
            selected = env.languageTag,
            labelOf = { tag ->
                when (tag) {
                    LanguageStore.SYSTEM -> stringResource(R.string.language_system)
                    LanguageStore.EN -> stringResource(R.string.language_en)
                    LanguageStore.ZH_TW -> stringResource(R.string.language_zh_tw)
                    LanguageStore.JA -> stringResource(R.string.language_ja)
                    LanguageStore.KO -> stringResource(R.string.language_ko)
                    else -> tag
                }
            },
            onSelect = { tag ->
                showLanguageDialog = false
                if (activity != null) {
                    LocaleHelper.applyLanguage(activity, tag)
                } else {
                    LanguageStore.get(ctx).set(tag)
                }
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showCurrencyDialog) {
        RadioListDialog(
            title = stringResource(R.string.currency),
            options = CURRENCY_CODES,
            selected = settings.currencyCode,
            labelOf = { code -> currencyDisplayName(env.locale, code) },
            onSelect = {
                vm.setCurrency(it)
                showCurrencyDialog = false
            },
            onDismiss = { showCurrencyDialog = false },
        )
    }

    pendingRestore?.let { uri ->
        ConfirmDialog(
            title = stringResource(R.string.restore_warning_title),
            body = stringResource(R.string.restore_warning_body),
            confirmLabel = stringResource(R.string.action_ok),
            destructive = true,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { pendingRestore = null },
            onConfirm = {
                pendingRestore = null
                vm.restoreJson(uri) { result ->
                    handleResult(result, ctx, actions, scope, onReport = { importReport = it })
                }
            },
        )
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.clear_data_warning_title),
            body = stringResource(R.string.clear_data_warning_body),
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            dismissLabel = stringResource(R.string.action_cancel),
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                vm.clearAll { result ->
                    handleResult(result, ctx, actions, scope, onReport = { importReport = it })
                }
            },
        )
    }

    importReport?.let { report ->
        AppAlertDialog(
            title = stringResource(R.string.import_report_title),
            onDismiss = { importReport = null },
            confirmLabel = stringResource(R.string.action_close),
            onConfirm = { importReport = null },
        ) {
            Column {
                Text(stringResource(R.string.import_imported_count, report.inserted))
                if (report.errors.isNotEmpty()) {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.import_error_count, report.errors.size),
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.size(4.dp))
                    Column(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                        report.errors.take(20).forEach { error ->
                            Text(
                                text = ctx.getString(
                                    R.string.row_error,
                                    error.line,
                                    errorText(ctx, error.code, error.arg),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (report.errors.size > 20) {
                            Text(
                                text = "…",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.import_csv_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun errorText(ctx: android.content.Context, code: String, arg: String): String =
    when (code) {
        "BAD_DATE" -> ctx.getString(R.string.err_bad_date, arg)
        "BAD_AMOUNT" -> ctx.getString(R.string.err_bad_amount, arg)
        "MISSING_DATE" -> ctx.getString(R.string.err_missing_date)
        "MISSING_TYPE" -> ctx.getString(R.string.err_missing_type)
        "BAD_TYPE" -> ctx.getString(R.string.err_bad_type, arg)
        "MISSING_CATEGORY" -> ctx.getString(R.string.err_missing_category)
        "MISSING_LEDGER" -> ctx.getString(R.string.err_missing_ledger)
        "TOO_FEW_COLUMNS" -> ctx.getString(R.string.err_too_few_columns)
        "INSERT_FAILED" -> ctx.getString(R.string.err_insert_failed)
        else -> code
    }

private fun handleResult(
    result: FileOpResult,
    ctx: android.content.Context,
    actions: UiActions,
    scope: kotlinx.coroutines.CoroutineScope,
    onReport: (ImportReport?) -> Unit,
) {
    scope.launch {
        when (result) {
            is FileOpResult.CsvExported ->
                actions.snackbarHost.showSnackbar(ctx.getString(R.string.export_done))
            is FileOpResult.CsvImported -> onReport(result.report)
            is FileOpResult.JsonExported ->
                actions.snackbarHost.showSnackbar(ctx.getString(R.string.backup_done))
            is FileOpResult.Restored ->
                actions.snackbarHost.showSnackbar(
                    ctx.getString(R.string.restore_done, result.transactions),
                )
            is FileOpResult.Erased ->
                actions.snackbarHost.showSnackbar(ctx.getString(R.string.clear_done))
            is FileOpResult.Failed ->
                actions.snackbarHost.showSnackbar(ctx.getString(result.errorRes))
        }
    }
}

private fun themeSummaryRes(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

private fun languageLabel(ctx: android.content.Context, tag: String): String = when (tag) {
    LanguageStore.SYSTEM -> ctx.getString(R.string.language_system)
    LanguageStore.EN -> ctx.getString(R.string.language_en)
    LanguageStore.ZH_TW -> ctx.getString(R.string.language_zh_tw)
    LanguageStore.JA -> ctx.getString(R.string.language_ja)
    LanguageStore.KO -> ctx.getString(R.string.language_ko)
    else -> tag
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

/** One tonal pill per row, stacked with the segmented-list gap. */
@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        content()
    }
}

private enum class IconTone { Standard, Destructive }

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    summary: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    iconTone: IconTone = IconTone.Standard,
) {
    val (chipContainer, chipContent) = when (iconTone) {
        IconTone.Standard ->
            MaterialTheme.colorScheme.secondaryContainer to
                MaterialTheme.colorScheme.onSecondaryContainer
        IconTone.Destructive ->
            MaterialTheme.colorScheme.errorContainer to
                MaterialTheme.colorScheme.onErrorContainer
    }
    val body: @Composable () -> Unit = {
        ListItem(
            modifier = Modifier.fillMaxWidth(),
            leadingContent = {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(MaterialShapes.Cookie4Sided.toShape())
                        .background(chipContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = chipContent,
                    )
                }
            },
            headlineContent = { Text(text = title, color = titleColor) },
            supportingContent = summary?.let {
                {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            trailingContent = trailing,
        )
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            body()
        }
    } else {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            body()
        }
    }
}

@Composable
private fun <T> RadioListDialog(
    title: String,
    options: List<T>,
    selected: T,
    labelOf: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = option == selected,
                            onClick = { onSelect(option) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(labelOf(option))
                    }
                }
            }
        },
        confirmButton = {},
    )
}