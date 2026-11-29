package feature.analytics.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.domain.model.Expense
import core.domain.date.DateConverter
import core.domain.date.DateConverter.getNowDate
import core.domain.date.toEpochMilliseconds
import core.domain.date.toLocalDateTime
import core.domain.date.toStringDateByTimestamp
import core.domain.date.toStringDateMByTimestamp
import core.domain.date.toStringDateMDByTimestamp
import feature.analytics.domain.AnalyticsRepository
import feature.analytics.presentation.model.DataPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

class AnalyticsViewModel(
    private val repository: AnalyticsRepository,
    private val nowDateProvider: () -> LocalDateTime = { getNowDate() },
) : ViewModel() {

    private val filterState = MutableStateFlow(FilterState())

    val state: StateFlow<AnalyticsState> = combine(
        repository.getAllExpense(),
        filterState
    ) { allExpenses, filter ->
        val expenses = allExpenses.filter { !it.isIncome }
        val nowDate = nowDateProvider()
        val displayYear = if (filter.dateFilter == DateFilter.ONE_MONTH) {
            filter.selectedYear ?: nowDate.year
        } else {
            nowDate.year
        }
        val displayMonth = if (filter.dateFilter == DateFilter.ONE_MONTH) {
            filter.selectedMonth ?: nowDate.monthNumber
        } else {
            nowDate.monthNumber
        }
        val (dataPoints, expenseSum) = filterExpenseByDate(
            dateFilter = filter.dateFilter,
            items = expenses,
            selectedYear = filter.selectedYear,
            selectedMonth = filter.selectedMonth
        )
        val dateRangeText = buildDateRangeText(
            dateFilter = filter.dateFilter,
            items = expenses,
            displayYear = displayYear,
            displayMonth = displayMonth,
        )
        AnalyticsState(
            nowDateYear = displayYear.toString(),
            nowDateMonth = displayMonth.toString(),
            dateFilter = filter.dateFilter,
            dateRangeText = dateRangeText,
            dataPoints = dataPoints,
            selectedDataPoint = filter.selectedDataPoint,
            expenseSum = expenseSum
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AnalyticsState()
    )

    fun onAction(event: AnalyticsAction) {
        when (event) {
            is AnalyticsAction.OnDateFilterChange -> onDateFilterChange(event.dateFilter)
            is AnalyticsAction.OnSelectDataPoint -> onSelectDataPoint(event.dataPoint)
            is AnalyticsAction.OnDatePick -> onDatePick(event.year, event.month)
            else -> Unit
        }
    }

    private fun onDateFilterChange(dateFilter: DateFilter) {
        filterState.update {
            it.copy(
                dateFilter = dateFilter,
                selectedYear = null,
                selectedMonth = null,
                selectedDataPoint = null
            )
        }
    }

    private fun onSelectDataPoint(dataPoint: DataPoint?) {
        filterState.update {
            it.copy(selectedDataPoint = dataPoint)
        }
    }

    private fun onDatePick(year: Int?, month: Int?) {
        if (filterState.value.dateFilter != DateFilter.ONE_MONTH) return
        filterState.update {
            it.copy(
                selectedYear = year,
                selectedMonth = month,
                selectedDataPoint = null
            )
        }
    }

    private fun filterExpenseByDate(
        dateFilter: DateFilter,
        items: List<Expense>,
        selectedYear: Int? = null,
        selectedMonth: Int? = null
    ): Pair<List<DataPoint>, Long> {
        return when (dateFilter) {
            DateFilter.ALL -> {
                val sum = items.sumOf { it.cost }
                val points = items
                    .sortedBy { it.timestamp }
                    .groupBy { it.timestamp.toStringDateMByTimestamp() }
                    .map {
                        DataPoint(
                            x = it.key.length.toFloat(),
                            y = it.value.sumOf { expense -> expense.cost }.toFloat(),
                            xLabel = it.key
                        )
                    }
                points to sum
            }
            DateFilter.ONE_MONTH -> {
                val nowDate = nowDateProvider()
                val (startTime, endTime) = DateConverter.getMonthStartAndEndTime(
                    year = selectedYear ?: nowDate.year,
                    month = selectedMonth ?: nowDate.monthNumber
                )
                val filtered = items.filter { it.timestamp in LongRange(startTime, endTime) }
                val sum = filtered.sumOf { it.cost }
                val points = filtered
                    .sortedBy { it.timestamp }
                    .groupBy { it.timestamp.toStringDateMDByTimestamp() }
                    .map {
                        DataPoint(
                            x = it.key.length.toFloat(),
                            y = it.value.sumOf { expense -> expense.cost }.toFloat(),
                            xLabel = it.key
                        )
                    }
                points to sum
            }
            else -> {
                val range = getTimestampRangeByDateFilter(dateFilter)
                val filtered = items.filter { it.timestamp in range }
                val sum = filtered.sumOf { it.cost }
                val points = filtered
                    .sortedBy { it.timestamp }
                    .groupBy {
                        when (dateFilter) {
                            DateFilter.SEVEN_DAYS -> it.timestamp.toStringDateMDByTimestamp()
                            DateFilter.ONE_MONTH -> it.timestamp.toStringDateMDByTimestamp()
                            DateFilter.THREE_MONTHS,
                            DateFilter.SIX_MONTHS,
                            DateFilter.ONE_YEAR -> it.timestamp.toStringDateMByTimestamp()
                            else -> it.timestamp.toStringDateByTimestamp()
                        }
                    }
                    .map {
                        DataPoint(
                            x = it.key.length.toFloat(),
                            y = it.value.sumOf { expense -> expense.cost }.toFloat(),
                            xLabel = it.key
                        )
                    }
                points to sum
            }
        }
    }

    private fun getTimestampRangeByDateFilter(
        dateFilter: DateFilter = DateFilter.SEVEN_DAYS
    ): LongRange {
        val now = nowDateProvider()
        val nowDate = LocalDate(
            now.year,
            now.monthNumber,
            now.dayOfMonth
        ).plus(DatePeriod(days = 1))
        return when (dateFilter) {
            DateFilter.SEVEN_DAYS -> {
                val startDayOfMonth = nowDate.toEpochMilliseconds()
                val sevenDaysBefore = nowDate.minus(DatePeriod(days = 7)).toEpochMilliseconds()
                LongRange(sevenDaysBefore, startDayOfMonth)
            }
            DateFilter.ONE_MONTH -> {
                val pair = DateConverter.getMonthStartAndEndTime(
                    year = nowDate.year,
                    month = nowDate.monthNumber
                )
                LongRange(pair.first, pair.second)
            }
            DateFilter.THREE_MONTHS -> {
                val startDayOfMonth = nowDate.toEpochMilliseconds()
                val minus3MonthsLocalDate = nowDate.minus(DatePeriod(months = 3))
                val endDay = LocalDate(
                    minus3MonthsLocalDate.year,
                    minus3MonthsLocalDate.monthNumber,
                    1
                ).toEpochMilliseconds()
                LongRange(endDay, startDayOfMonth)
            }
            DateFilter.SIX_MONTHS -> {
                val startDayOfMonth = nowDate.toEpochMilliseconds()
                val minus6MonthsLocalDate = nowDate.minus(DatePeriod(months = 6))
                val endDay = LocalDate(
                    minus6MonthsLocalDate.year,
                    minus6MonthsLocalDate.monthNumber,
                    1
                ).toEpochMilliseconds()
                LongRange(endDay, startDayOfMonth)
            }
            DateFilter.ONE_YEAR -> {
                val startDayOfMonth = nowDate.toEpochMilliseconds()
                val endDate = LocalDate(
                    now.year,
                    1,
                    1
                ).toEpochMilliseconds()
                LongRange(endDate, startDayOfMonth)
            }
            DateFilter.ALL -> LongRange(1, 1)
        }
    }

    private fun buildDateRangeText(
        dateFilter: DateFilter,
        items: List<Expense>,
        displayYear: Int,
        displayMonth: Int,
    ): String {
        val now = nowDateProvider()
        val today = LocalDate(now.year, now.monthNumber, now.dayOfMonth)
        return when (dateFilter) {
            DateFilter.SEVEN_DAYS -> {
                val start = today.minus(DatePeriod(days = 6))
                formatDateRange(start, today)
            }
            DateFilter.ONE_MONTH -> {
                val (_, endMs) = DateConverter.getMonthStartAndEndTime(
                    year = displayYear,
                    month = displayMonth,
                )
                val start = LocalDate(displayYear, displayMonth, 1)
                val endDt = endMs.toLocalDateTime()
                val end = LocalDate(endDt.year, endDt.monthNumber, endDt.dayOfMonth)
                formatDateRange(start, end)
            }
            DateFilter.THREE_MONTHS -> {
                val tomorrow = today.plus(DatePeriod(days = 1))
                val minus3Months = tomorrow.minus(DatePeriod(months = 3))
                val start = LocalDate(minus3Months.year, minus3Months.monthNumber, 1)
                formatDateRange(start, today)
            }
            DateFilter.SIX_MONTHS -> {
                val tomorrow = today.plus(DatePeriod(days = 1))
                val minus6Months = tomorrow.minus(DatePeriod(months = 6))
                val start = LocalDate(minus6Months.year, minus6Months.monthNumber, 1)
                formatDateRange(start, today)
            }
            DateFilter.ONE_YEAR -> {
                val start = LocalDate(now.year, 1, 1)
                formatDateRange(start, today)
            }
            DateFilter.ALL -> {
                val minTs = items.minOfOrNull { it.timestamp } ?: return ""
                val maxTs = items.maxOfOrNull { it.timestamp } ?: return ""
                val startDt = minTs.toLocalDateTime()
                val endDt = maxTs.toLocalDateTime()
                formatDateRange(
                    LocalDate(startDt.year, startDt.monthNumber, startDt.dayOfMonth),
                    LocalDate(endDt.year, endDt.monthNumber, endDt.dayOfMonth),
                )
            }
        }
    }

    private fun formatDateRange(start: LocalDate, end: LocalDate): String {
        return "${start.year}/${start.monthNumber}/${start.dayOfMonth} - ${end.year}/${end.monthNumber}/${end.dayOfMonth}"
    }
}
