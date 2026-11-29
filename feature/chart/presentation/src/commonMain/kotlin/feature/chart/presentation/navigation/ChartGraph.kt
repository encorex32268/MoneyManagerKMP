package feature.chart.presentation.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navOptions
import androidx.navigation.navigation
import androidx.navigation.toRoute
import core.presentation.navigation.NavigationLayoutType
import feature.chart.presentation.ChartScreenRoot
import feature.chart.presentation.chartdetail.DetailScreenRoot

fun NavGraphBuilder.chartGraph(
    navController: NavHostController,
    navigationLayoutType: NavigationLayoutType
) {
    navigation(
        route = ChartRoutes.GRAPH,
        startDestination = ChartRoutes.CHART
    ) {
        composable(ChartRoutes.CHART) {
            ChartScreenRoot(
                onGotoDetail = { typeId, year, month ->
                    navController.navigate(
                        ChartRoutes.ChartDetail(
                            typeId = typeId,
                            year = year,
                            month = month,
                        ),
                        navOptions = navOptions {
                            launchSingleTop = true
                        }
                    )
                },
                navigationLayoutType = navigationLayoutType
            )
        }
        composable<ChartRoutes.ChartDetail> {
            val chartDetail = it.toRoute<ChartRoutes.ChartDetail>()
            DetailScreenRoot(
                typeId = chartDetail.typeId,
                year = chartDetail.year,
                month = chartDetail.month,
                onBack = {
                    navController.navigateUp()
                }
            )
        }
    }
}
