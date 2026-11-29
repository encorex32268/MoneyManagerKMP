package feature.home.presentation.add.type

import core.domain.util.UUID
import core.presentation.model.CategoryUi

data class TypeUi(
    val id: String = UUID().generateUUID(),
    val typeIdHex: String = id,
    val typeIdTimestamp: Long,
    val name: String,
    val colorArgb: Int,
    val order: Int,
    val isShow: Boolean = true,
    val categories: List<CategoryUi> = emptyList()
)
