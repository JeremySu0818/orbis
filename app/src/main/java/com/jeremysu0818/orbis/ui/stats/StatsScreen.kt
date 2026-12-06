package com.jeremysu0818.orbis.ui.stats

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeremysu0818.orbis.R
import com.jeremysu0818.orbis.di.AppContainer
import com.jeremysu0818.orbis.domain.Statistics
import com.jeremysu0818.orbis.domain.format.DayUtil
import com.jeremysu0818.orbis.domain.model.Category
import com.jeremysu0818.orbis.domain.model.Ledger
import com.jeremysu0818.orbis.domain.model.TxnType
import com.jeremysu0818.orbis.ui.RootViewModel
import com.jeremysu0818.orbis.ui.UiActions
import com.jeremysu0818.orbis.ui.charts.BarChart
import com.jeremysu0818.orbis.ui.charts.BarDatum
import com.jeremysu0818.orbis.ui.charts.ChartLegendRow
import com.jeremysu0818.orbis.ui.charts.DonutChart
import com.jeremysu0818.orbis.ui.charts.DonutSegment
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.ConnectedToggleGroup
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.components.MetricTile
import com.jeremysu0818.orbis.ui.components.SectionHeader
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.theme.categoryChartColor
import com.jeremysu0818.orbis.ui.theme.moneyStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth

// ---------------------------------------------------------------------------
// ViewModel
// ---------------------------------------------------------------------------

class StatsViewModel(
    private val container: AppContainer,
    private val ledgerId: Long,
) : ViewModel() {

    data class SliceRow(
        val categoryId: Long,
        val name: String,
        val iconKey: String,
        val colorKey: String,
        val amountText: String,
        val percentText: String,
        val fraction: Float,
    )

    data class BarRow(
        val label: String,
        val value: Float,
        val description: String,
        /** Short caption for the chart axis (empty skips the slot). */
        val axisLabel: String = "",
    )

    data class UiState(
        val monthLabel: String = "",
        val canGoNext: Boolean = false,
        val incomeText: String = "",
        val expenseText: String = "",
        val netText: String = "",
        val breakdownType: TxnType = TxnType.EXPENSE,
        val slices: List<SliceRow> = emptyList(),
        val dailyBars: List<BarRow> = emptyList(),
        val monthlyBars: List<BarRow> = emptyList(),
        val avgDailyText: String? = null,
        val biggestCategoryText: String? = null,
        val hasData: Boolean = false,
    )

    private val monthFlow = MutableStateFlow(DayUtil.yearMonthOf(DayUtil.today()))
    private val typeFlow = MutableStateFlow(TxnType.EXPENSE)

    /** Locale/currency environment for chart axis labels. */
    val env = container.environment

    val ui: StateFlow<UiState> = combine(
        container.transactionRepository.observeAll(ledgerId),
        container.categoryRepository.observeCategories(ledgerId),
        monthFlow,
        typeFlow,
        container.environment,
    ) { txns, categories, month, type, environment ->
        compute(txns, categories, month, type, environment)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    private fun compute(
        txns: List<com.jeremysu0818.orbis.domain.model.TransactionWithCategory>,
        categories: List<Category>,
        month: YearMonth,
        type: TxnType,
        environment: com.jeremysu0818.orbis.di.AppEnvironment,
    ): UiState {
        val ctx = container.appContext
        val f = environment.formatters
        val currency = environment.settings.currencyCode
        val entries = txns.map { it.transaction }
        val start = DayUtil.startOfMonth(month)
        val end = DayUtil.endOfMonth(month)
        val summary = Statistics.summarizeInWindow(entries, start, end)
        val categoriesById = categories.associateBy { it.id }

        val slices = Statistics.breakdown(
            entries.filter { it.occurredOn in start..end },
            type,
            categoryName = { id -> categoriesById[id]?.name ?: ctx.getString(R.string.cat_other_expense) },
            iconKey = { id -> categoriesById[id]?.iconKey ?: "other_expense" },
            colorKey = { id -> categoriesById[id]?.colorKey ?: "6" },
        ).map { slice ->
            SliceRow(
                categoryId = slice.categoryId,
                name = slice.categoryName,
                iconKey = slice.iconKey,
                colorKey = slice.colorKey,
                amountText = f.currency(slice.amountMinor, currency),
                percentText = f.percent(slice.fraction),
                fraction = slice.fraction,
            )
        }

        val daily = Statistics.dailyTotals(entries, month)
        val dailyBars = daily.map { day ->
            val value = if (type == TxnType.INCOME) day.incomeMinor else day.expenseMinor
            BarRow(
                label = f.formatDayOfMonth(day.epochDay),
                value = value.toFloat(),
                description = "${f.formatDayOfMonth(day.epochDay)}: " +
                    f.currency(value.toLong(), currency),
            )
        }

        val monthly = Statistics.monthlyTotals(entries, month, 6)
        val monthlyBars = monthly.map { m ->
            val value = if (type == TxnType.INCOME) m.incomeMinor else m.expenseMinor
            val shortMonth = java.time.Month.of(m.monthValue).getDisplayName(
                java.time.format.TextStyle.SHORT,
                environment.locale,
            )
            BarRow(
                label = f.formatMonthYear(YearMonth.of(m.year, m.monthValue)),
                value = value.toFloat(),
                description = "${f.formatMonthYear(YearMonth.of(m.year, m.monthValue))}: " +
                    f.currency(value.toLong(), currency),
                axisLabel = shortMonth,
            )
        }

        val today = DayUtil.today()
        val daysInPeriod = if (month == DayUtil.yearMonthOf(today)) {
            ((today - start) + 1).toInt().coerceAtLeast(1)
        } else {
            (end - start + 1).toInt()
        }
        val expenseTypeAmount = if (type == TxnType.EXPENSE) summary.expenseMinor else summary.incomeMinor
        val avgDaily = if (daysInPeriod > 0) expenseTypeAmount / daysInPeriod else 0L

        val biggest = slices.firstOrNull()

        return UiState(
            monthLabel = f.formatMonthYear(month),
            canGoNext = month.isBefore(YearMonth.now()),
            incomeText = f.currency(summary.incomeMinor, currency),
            expenseText = f.currency(summary.expenseMinor, currency),
            netText = f.currency(summary.netMinor, currency),
            breakdownType = type,
            slices = slices,
            dailyBars = dailyBars,
            monthlyBars = monthlyBars,
            avgDailyText = if (summary.isEmpty) {
                null
            } else {
                "${f.currency(avgDaily, currency)}"
            },
            biggestCategoryText = biggest?.let { "${it.name} · ${it.amountText}" },
            hasData = !summary.isEmpty,
        )
    }

    fun previousMonth() {
        monthFlow.value = monthFlow.value.minusMonths(1)
    }

    fun nextMonth() {
        val next = monthFlow.value.plusMonths(1)
        if (!next.isAfter(YearMonth.now())) monthFlow.value = next
    }

    fun setType(type: TxnType) {
        typeFlow.value = type
    }
}

// ---------------------------------------------------------------------------
// Screen
// ---------------------------------------------------------------------------

/**
 * Stats: an editorial month header (no app bar — the month *is* the title),
 * three metric tiles with the net emphasized, and charts that read like
 * almanac plates.
 */
@Composable
fun StatsScreen(actions: UiActions) {
    val ctx = LocalContext.current
    val rootVm: RootViewModel = orbisViewModel { RootViewModel(it) }
    val root by rootVm.state.collectAsStateWithLifecycle()
    val ledgerId = root.ledger?.id ?: Ledger.NO_ID
    if (ledgerId == Ledger.NO_ID) {
        EmptyState(
            icon = Icons.Rounded.Insights,
            title = stringResource(R.string.no_ledgers_title),
            body = stringResource(R.string.no_ledgers_body),
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val vm: StatsViewModel = orbisViewModel(key = "stats-$ledgerId") {
        StatsViewModel(it, ledgerId)
    }
    val state by vm.ui.collectAsStateWithLifecycle()
    val env by vm.env.collectAsStateWithLifecycle()
    // The legend previews the top five categories; "+N" expands the rest.
    var legendExpanded by rememberSaveable(state.monthLabel, state.breakdownType) {
        mutableStateOf(false)
    }
    // The average follows the selected breakdown type: expense or income.
    val averageDailyLabel = stringResource(
        if (state.breakdownType == TxnType.INCOME) {
            R.string.average_daily_income
        } else {
            R.string.average_daily_expense
        },
    )
    // Axis ticks reuse the active locale and currency, compacted for the gutter.
    val axisAmount: (Long) -> String = { minor ->
        env.formatters.compactCurrency(minor, env.settings.currencyCode)
    }

    // Zero content insets: the root shell's NavigationBar already reserves the
    // bottom system-bar inset — padding it again here would strand the list
    // short of the nav bar. The status bar is padded explicitly below, and the
    // horizontal safe area is kept for landscape cutouts (mirrors HomeScreen).
    Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            // Editorial header: page title + month navigation.
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.stats_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.size(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.monthLabel,
                            style = moneyStyle(MaterialTheme.typography.titleMedium),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = vm::previousMonth) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                contentDescription = stringResource(R.string.cd_previous_month),
                            )
                        }
                        IconButton(onClick = vm::nextMonth, enabled = state.canGoNext) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = stringResource(R.string.cd_next_month),
                            )
                        }
                    }
                }
            }

            // Metric tiles: net gets the emphasized container.
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricTile(
                        label = stringResource(R.string.income),
                        value = state.incomeText,
                        icon = Icons.Rounded.ArrowDownward,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = stringResource(R.string.expense),
                        value = state.expenseText,
                        icon = Icons.Rounded.ArrowUpward,
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile(
                        label = stringResource(R.string.net_saving),
                        value = state.netText,
                        emphasized = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!state.hasData) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Insights,
                        title = stringResource(R.string.no_data),
                        body = stringResource(R.string.empty_transactions_body),
                    )
                }
            } else {
                // Breakdown type: connected single-choice group.
                item {
                    ConnectedToggleGroup(
                        options = listOf(TxnType.EXPENSE, TxnType.INCOME),
                        selectedIndex = {
                            if (state.breakdownType == TxnType.INCOME) 1 else 0
                        },
                        onSelect = { index ->
                            vm.setType(
                                if (index == 1) TxnType.INCOME else TxnType.EXPENSE,
                            )
                        },
                        labelOf = { type ->
                            stringResource(
                                if (type == TxnType.INCOME) R.string.stats_income
                                else R.string.stats_expense,
                            )
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                // Donut + legend, total in the middle.
                if (state.slices.isNotEmpty()) {
                    item {
                        SectionHeader(text = stringResource(R.string.category_breakdown))
                    }
                    item {
                        val segments = state.slices.map { slice ->
                            DonutSegment(
                                fraction = slice.fraction,
                                color = categoryChartColor(slice.colorKey),
                                description = ctx.getString(
                                    R.string.chart_segment,
                                    slice.name,
                                    slice.amountText,
                                    slice.percentText,
                                ),
                            )
                        }
                        val description = segments.joinToString("; ") { it.description }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DonutChart(
                                segments = segments,
                                contentDescription = description,
                                chartSize = 150.dp,
                                center = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = stringResource(
                                                if (state.breakdownType == TxnType.INCOME) {
                                                    R.string.stats_income
                                                } else {
                                                    R.string.stats_expense
                                                },
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = if (state.breakdownType == TxnType.INCOME) {
                                                state.incomeText
                                            } else {
                                                state.expenseText
                                            },
                                            style = moneyStyle(MaterialTheme.typography.titleSmall),
                                            maxLines = 1,
                                        )
                                    }
                                },
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(
                                Modifier
                                    .weight(1f)
                                    .animateContentSize(),
                            ) {
                                val visible = if (legendExpanded) {
                                    state.slices
                                } else {
                                    state.slices.take(5)
                                }
                                visible.forEach { slice ->
                                    ChartLegendRow(
                                        color = categoryChartColor(slice.colorKey),
                                        label = slice.name,
                                        value = slice.percentText,
                                        trailing = slice.amountText,
                                    )
                                }
                                if (state.slices.size > 5) {
                                    val hiddenCount = state.slices.size - 5
                                    TextButton(
                                        onClick = { legendExpanded = !legendExpanded },
                                        contentPadding = PaddingValues(
                                            horizontal = 8.dp,
                                            vertical = 4.dp,
                                        ),
                                        modifier = Modifier.padding(top = 2.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (legendExpanded) {
                                                Icons.Rounded.ExpandLess
                                            } else {
                                                Icons.Rounded.ExpandMore
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (legendExpanded) {
                                                stringResource(R.string.stats_legend_show_less)
                                            } else {
                                                stringResource(
                                                    R.string.stats_legend_show_more,
                                                    hiddenCount,
                                                )
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Daily trend with the daily average in the header.
                item {
                    SectionHeader(
                        text = stringResource(R.string.daily_trend),
                        trailing = state.avgDailyText?.let { avg ->
                            {
                                Text(
                                    text = "$averageDailyLabel $avg",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                    )
                }
                item {
                    val barDescription = state.dailyBars
                        .filter { it.value > 0f }
                        .joinToString("; ") { it.description }
                        .ifEmpty { ctx.getString(R.string.no_data) }
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        BarChart(
                            bars = state.dailyBars.map { row ->
                                BarDatum(
                                    value = row.value,
                                    color = if (state.breakdownType == TxnType.INCOME) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    description = row.description,
                                )
                            },
                            contentDescription = barDescription,
                            height = 140.dp,
                            // Sparse axis: first, middle and last day only.
                            labels = state.dailyBars.mapIndexed { index, row ->
                                val last = state.dailyBars.lastIndex
                                when (index) {
                                    0, last, state.dailyBars.size / 2 -> row.label
                                    else -> ""
                                }
                            },
                            axisValueLabel = axisAmount,
                        )
                    }
                }

                // Monthly trend.
                item { SectionHeader(text = stringResource(R.string.monthly_trend)) }
                item {
                    val monthDescription = state.monthlyBars
                        .filter { it.value > 0f }
                        .joinToString("; ") { it.description }
                        .ifEmpty { ctx.getString(R.string.no_data) }
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        BarChart(
                            bars = state.monthlyBars.map { row ->
                                BarDatum(
                                    value = row.value,
                                    color = if (state.breakdownType == TxnType.INCOME) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    description = row.description,
                                )
                            },
                            contentDescription = monthDescription,
                            height = 140.dp,
                            labels = state.monthlyBars.map { it.axisLabel },
                            axisValueLabel = axisAmount,
                        )
                    }
                }

                // Derived stats as quiet tiles.
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.avgDailyText?.let { avg ->
                            MetricTile(
                                label = averageDailyLabel,
                                value = avg,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        state.biggestCategoryText?.let { biggest ->
                            MetricTile(
                                label = stringResource(R.string.biggest_category),
                                value = biggest,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}