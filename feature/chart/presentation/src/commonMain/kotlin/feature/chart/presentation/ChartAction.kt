package feature.chart.presentation

sealed interface ChartAction {
    data class OnDatePick(
        val isInit: Boolean = false,
        val year: Int? = null,
        val month: Int? = null
    ) : ChartAction

    data class OnGotoDetail(
        val typeId: Long
    ) : ChartAction
}
