package core.domain.model

import kotlinx.serialization.Serializable


@Serializable
data class Category(
    val id: Int,
    val name: String = "",
    val order: Int? = null,
    val typeId: Long? = null
)