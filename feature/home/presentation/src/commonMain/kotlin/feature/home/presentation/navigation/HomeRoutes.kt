package feature.home.presentation.navigation

import kotlinx.serialization.Serializable

object HomeRoutes {
    const val GRAPH = "HomeGraph"
    const val HOME = "Home"

    @Serializable
    data class HomeAdd(
        val expenseId: String? = null
    )

    @Serializable
    data object Types

    @Serializable
    data class TypeCategoryEdit(
        val typeId: String
    )

    @Serializable
    data class HomeEdit(
        val expenseId: String
    )
}
