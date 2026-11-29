package feature.chart.presentation.navigation

import kotlinx.serialization.Serializable

object ChartRoutes {
    const val GRAPH = "ChartGraph"
    const val CHART = "Chart"

    @Serializable
    data class ChartDetail(
        val typeId: Long,
        val year: Int,
        val month: Int,
    )
}
