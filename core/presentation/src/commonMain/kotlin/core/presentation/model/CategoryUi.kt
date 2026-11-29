package core.presentation.model

data class CategoryUi(
    val id: Int,
    val name: String,
    val order: Int,
    val typeId: Long? = null,
    val isClick: Boolean,
    val colorArgb: Int? = null,
    val uuid: Int = 0
)
