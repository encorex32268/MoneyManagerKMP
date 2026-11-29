package feature.analytics.presentation

import core.domain.date.DateConverter
import feature.analytics.presentation.model.DataPoint

data class AnalyticsState(
    val nowDateYear: String = DateConverter.getNowDate().year.toString(),
    val nowDateMonth: String = DateConverter.getNowDate().monthNumber.toString(),
    val dateFilter: DateFilter = DateFilter.SEVEN_DAYS,
    val dateRangeText: String = "",
    val dataPoints: List<DataPoint> = emptyList(),
    val selectedDataPoint: DataPoint? = null,
    val expenseSum: Long = 0
)

enum class DateFilter(val text: String) {
    SEVEN_DAYS("7D"),
    ONE_MONTH("1M"),
    THREE_MONTHS("3M"),
    SIX_MONTHS("6M"),
    ONE_YEAR("1Y"),
    ALL("All")
}
