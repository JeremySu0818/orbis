package com.jeremysu0818.orbis.ui.stats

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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.jeremysu0818.orbis.ui.charts.StatLine
import com.jeremysu0818.orbis.ui.components.CategoryBadge
import com.jeremysu0818.orbis.ui.components.EmptyState
import com.jeremysu0818.orbis.ui.components.SectionHeader
import com.jeremysu0818.orbis.ui.orbisViewModel
import com.jeremysu0818.orbis.ui.theme.categoryChartColor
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
            BarRow(
                label = f.formatMonthYear(YearMonth.of(m.year, m.monthValue)),
                value = value.toFloat(),
                description = "${f.formatMonthYear(YearMonth.of(m.year, m.monthValue))}: " +
                    f.currency(value.toLong(), currency),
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
        val typeLabel = if (type == TxnType.INCOME) {
            ctx.getString(R.string.stats_income)
        } else {
            ctx.getString(R.string.stats_expense)
        }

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

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.stats_title)) }) },
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // Month selector
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = vm::previousMonth) {
                        Icon(
                            Icons.Rounded.ChevronLeft,
                            contentDescription = stringResource(R.string.cd_previous_month),
                        )
                    }
                    Text(
                        text = state.monthLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    IconButton(onClick = vm::nextMonth, enabled = state.canGoNext) {
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = stringResource(R.string.cd_next_month),
                        )
                    }
                }
            }

            // Summary card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StatColumn(stringResource(R.string.income), state.incomeText)
                        StatColumn(stringResource(R.string.expense), state.expenseText)
                        StatColumn(stringResource(R.string.net_saving), state.netText, emphasized = true)
                    }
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
                // Breakdown type toggle
                item {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.breakdownType == TxnType.EXPENSE,
                            onClick = { vm.setType(TxnType.EXPENSE) },
                            label = { Text(stringResource(R.string.stats_expense)) },
                        )
                        FilterChip(
                            selected = state.breakdownType == TxnType.INCOME,
                            onClick = { vm.setType(TxnType.INCOME) },
                            label = { Text(stringResource(R.string.stats_income)) },
                        )
                    }
                }

                // Donut + legend
                if (state.slices.isNotEmpty()) {
                    item {
                        SectionHeader(text = stringResource(R.string.category_breakdown))
                    }
                    item {
                        val dark = com.jeremysu0818.orbis.ui.theme.LocalDarkTheme.current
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
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DonutChart(
                                segments = segments,
                                contentDescription = description,
                                chartSize = 150.dp,
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                state.slices.take(5).forEach { slice ->
                                    ChartLegendRow(
                                        color = categoryChartColor(slice.colorKey),
                                        label = slice.name,
                                        value = slice.percentText,
                                        trailing = slice.amountText,
                                    )
                                }
                                if (state.slices.size > 5) {
                                    Text(
                                        text = "+${state.slices.size - 5}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // Daily trend
                item { SectionHeader(text = stringResource(R.string.daily_trend)) }
                item {
                    val barDescription = state.dailyBars
                        .filter { it.value > 0f }
                        .joinToString("; ") { it.description }
                        .ifEmpty { ctx.getString(R.string.no_data) }
                    Box(Modifier.padding(horizontal = 16.dp)) {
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
                        )
                    }
                }

                // Monthly trend
                item { SectionHeader(text = stringResource(R.string.monthly_trend)) }
                item {
                    val monthDescription = state.monthlyBars
                        .filter { it.value > 0f }
                        .joinToString("; ") { it.description }
                        .ifEmpty { ctx.getString(R.string.no_data) }
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        BarChart(
                            bars = state.monthlyBars.map { row ->
                                BarDatum(
                                    value = row.value,
                                    color = MaterialTheme.colorScheme.secondary,
                                    description = row.description,
                                )
                            },
                            contentDescription = monthDescription,
                            height = 140.dp,
                        )
                    }
                }

                // Averages
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            state.avgDailyText?.let {
                                StatLine(stringResource(R.string.average_daily_expense), it)
                            }
                            state.biggestCategoryText?.let {
                                StatLine(stringResource(R.string.biggest_category), it)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, emphasized: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = if (emphasized) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.titleSmall
            },
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}