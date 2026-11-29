package feature.chart.presentation.chartdetail

import core.domain.model.Expense
import core.domain.model.Type

data class DetailState(
    val total: Long = 0L,
    val type: Type = Type(
        typeIdTimestamp = 0L,
        name = "",
        colorArgb = 0,
        order = 0,
    ),
    val items: List<Pair<String, List<Expense>>> = emptyList(),
)
