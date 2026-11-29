package feature.home.presentation.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navOptions
import androidx.navigation.navigation
import androidx.navigation.toRoute
import core.presentation.navigation.NavigationLayoutType
import feature.home.presentation.HomeScreenRoot
import feature.home.presentation.add.AddScreenRoot
import feature.home.presentation.add.type.TypesScreenRoot
import feature.home.presentation.add.type.category.TypeCategoryEditScreenRoot
import feature.home.presentation.edit.EditExpenseScreenRoot

fun NavGraphBuilder.homeGraph(
    navController: NavHostController,
    navigationLayoutType: NavigationLayoutType
) {
    navigation(
        route = HomeRoutes.GRAPH,
        startDestination = HomeRoutes.HOME
    ) {
        composable(HomeRoutes.HOME) {
            HomeScreenRoot(
                onGotoAddScreen = {
                    navController.navigate(
                        HomeRoutes.HomeAdd(expenseId = null),
                        navOptions = navOptions {
                            launchSingleTop = true
                        }
                    )
                },
                onGotoEditScreen = { expenseId ->
                    navController.navigate(
                        HomeRoutes.HomeEdit(expenseId = expenseId),
                        navOptions = navOptions {
                            launchSingleTop = true
                        }
                    )
                },
                navigationLayoutType = navigationLayoutType
            )
        }
        composable<HomeRoutes.HomeAdd> {
            val homeAdd = it.toRoute<HomeRoutes.HomeAdd>()
            AddScreenRoot(
                expenseId = homeAdd.expenseId,
                onGoBack = {
                    navController.navigateUp()
                },
                onGoToCategoryEditClick = {
                    navController.navigate(
                        route = HomeRoutes.Types,
                        navOptions = navOptions {
                            launchSingleTop = true
                        }
                    )
                },
                navigationLayoutType = navigationLayoutType
            )
        }
        composable<HomeRoutes.HomeEdit> {
            val expenseId = it.toRoute<HomeRoutes.HomeEdit>().expenseId
            EditExpenseScreenRoot(
                expenseId = expenseId,
                onGoBack = {
                    navController.navigateUp()
                },
                onGotoAddScreen = { toAddExpenseId ->
                    navController.navigate(
                        HomeRoutes.HomeAdd(expenseId = toAddExpenseId)
                    )
                }
            )
        }
        composable<HomeRoutes.Types> {
            TypesScreenRoot(
                onBack = {
                    navController.navigateUp()
                },
                navigateToTypeCategoryEdit = { typeUi ->
                    navController.navigate(
                        HomeRoutes.TypeCategoryEdit(typeId = typeUi.id),
                        navOptions = navOptions {
                            launchSingleTop = true
                        }
                    )
                }
            )
        }
        composable<HomeRoutes.TypeCategoryEdit> {
            val typeId = it.toRoute<HomeRoutes.TypeCategoryEdit>().typeId
            TypeCategoryEditScreenRoot(
                typeId = typeId,
                onBack = {
                    navController.navigateUp()
                },
                navigationLayoutType = navigationLayoutType
            )
        }
    }
}
