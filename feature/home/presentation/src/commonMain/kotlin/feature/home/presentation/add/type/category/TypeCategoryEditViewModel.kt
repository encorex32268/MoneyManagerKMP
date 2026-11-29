package feature.home.presentation.add.type.category

import core.domain.util.UUID
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.domain.mapper.toType
import core.domain.mapper.toTypeUi
import core.domain.model.Type
import core.domain.repository.TypeRepository
import core.presentation.model.CategoryUi
import feature.home.presentation.add.type.TypeUi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TypeCategoryEditViewModel(
    private val typeId: String,
    private val repository: TypeRepository,
) : ViewModel() {

    private var hasInitialized = false
    private var baselineType: Type? = null

    private val _state = MutableStateFlow(TypeCategoryEditState())
    val state = _state
        .onStart {
            if (!hasInitialized) {
                hasInitialized = true
                val found = repository.getTypes()
                    .firstOrNull()
                    ?.firstOrNull { it.id == typeId }
                if (found != null) {
                    baselineType = found
                    _state.update { it.copy(typeUi = found.toTypeUi()) }
                }
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            _state.value,
        )

    private val _uiEvent = Channel<TypeCategoryEditUiEvent>()
    val uiEvent = _uiEvent.receiveAsFlow()

    fun onAction(event: TypeCategoryEditAction) {
        when (event) {
            TypeCategoryEditAction.OnBackClick -> {
                viewModelScope.launch {
                    val currentUi = _state.value.typeUi
                    val normalized = currentUi.normalizeCategories()
                    val normalizedType = normalized.toType()
                    val baseline = baselineType
                    if (baseline != null && normalizedType != baseline) {
                        repository.update(type = normalizedType)
                        baselineType = normalizedType
                    }
                    _uiEvent.send(TypeCategoryEditUiEvent.OnBack)
                }
            }
            TypeCategoryEditAction.OnSaveClick -> {
                val updateData = _state.value.typeUi.normalizeCategories()
                val updateType = updateData.toType()
                viewModelScope.launch {
                    repository.update(type = updateType)
                    baselineType = updateType
                    _state.update { it.copy(typeUi = updateData) }
                    _uiEvent.send(TypeCategoryEditUiEvent.OnSavedShow)
                }
            }
            is TypeCategoryEditAction.OnItemAdd -> {
                val eventItem = event.categoryUi
                if (eventItem.name.trim().isEmpty()) return
                _state.update { current ->
                    val newItem = CategoryUi(
                        id = eventItem.id,
                        name = eventItem.name,
                        order = eventItem.order,
                        typeId = current.typeUi.typeIdTimestamp,
                        isClick = eventItem.isClick,
                        colorArgb = current.typeUi.colorArgb,
                        uuid = UUID().generateUUIDInt(),
                    )
                    current.copy(
                        typeUi = current.typeUi.copy(
                            categories = current.typeUi.categories + newItem
                        )
                    )
                }
            }
            is TypeCategoryEditAction.OnItemRemove -> {
                _state.update { current ->
                    current.copy(
                        typeUi = current.typeUi.copy(
                            categories = current.typeUi.categories.filterNot { it == event.categoryUi }
                        )
                    )
                }
            }
            is TypeCategoryEditAction.OnItemMove -> {
                _state.update { current ->
                    val list = current.typeUi.categories
                    val from = event.fromIndex
                    val to = event.toIndex
                    if (from !in list.indices || to !in list.indices || from == to) {
                        return@update current
                    }
                    val mutable = list.toMutableList().apply {
                        add(to, removeAt(from))
                    }
                    current.copy(
                        typeUi = current.typeUi.copy(categories = mutable)
                    )
                }
            }
            is TypeCategoryEditAction.OnTypeEdit -> {
                _state.update { current ->
                    current.copy(
                        typeUi = current.typeUi.copy(
                            name = event.name,
                            colorArgb = event.colorArgb,
                        )
                    )
                }
            }
        }
    }

    private fun TypeUi.normalizeCategories(): TypeUi = copy(
        categories = categories.mapIndexed { index, categoryUi ->
            categoryUi.copy(
                order = index,
                typeId = typeIdTimestamp,
                colorArgb = colorArgb,
            )
        }
    )
}
