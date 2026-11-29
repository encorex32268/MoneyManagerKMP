package feature.chart.presentation

import core.domain.date.DateConverter

data class ChartState(
    val items: List<core.domain.model.chart.Chart> = emptyList(),
    val totalExpense: Long = 0L,
    val spendingLimit: Long = 0L,
    val nowDateYear: String = DateConverter.getNowDate().year.toString(),
    val nowDateMonth: String = DateConverter.getNowDate().monthNumber.toString(),
)
