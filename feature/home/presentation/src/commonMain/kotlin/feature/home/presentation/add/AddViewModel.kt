package feature.home.presentation.add

import core.domain.util.AppLogger

import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.domain.mapper.toCategoryUi
import core.domain.mapper.toTypeUi
import core.domain.model.Expense
import core.domain.model.Type
import core.domain.repository.ExpenseRepository
import core.domain.repository.TypeRepository
import core.presentation.CategoryList
import core.domain.date.DateConverter
import core.domain.date.toLocalDateTime
import core.domain.date.toTimestamp
import core.presentation.model.CategoryUi
import feature.home.presentation.add.type.TypeUi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import moneymanagerkmp.composeapp.generated.resources.Res
import moneymanagerkmp.composeapp.generated.resources.recently
import org.jetbrains.compose.resources.getString

class AddViewModel(
    private val repository: ExpenseRepository,
    private val typeRepository: TypeRepository,
    private val expenseId: String? = null,
    private val recentlyLabelProvider: suspend () -> String = { getString(Res.string.recently) }
) : ViewModel() {

    companion object {
        private const val COST_MAX_LENGTH = 10
    }

    private var isInitialed = false
    private var hasInitializedForm = false
    private var isSaving = false

    private val _uiEvent = Channel<AddUiEvent>()
    val uiEvent = _uiEvent.receiveAsFlow()

    private val _state = MutableStateFlow(AddState())
    val state = _state.onStart {
        if (!isInitialed) {
            setUpData()
            isInitialed = true
        }
    }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            _state.value
        )

    fun onAction(event: AddAction) {
        when (event) {
            AddAction.OnBack -> Unit
            AddAction.OnGoToCategoryEditClick -> Unit
            is AddAction.OnDescriptionChange -> onDescriptionChange(event.description)
            is AddAction.OnCostChange -> onCostChange(event.text)
            AddAction.OnDeleteTextClick -> onDeleteTextClick()
            is AddAction.OnSelectedDate -> onDateSelected(event.timestamp)
            is AddAction.OnItemSelected -> {
                onItemSelected(
                    categoryUi = event.categoryUi,
                    description = event.description,
                    isRecently = event.isRecently
                )
            }
            AddAction.OnSaveClick -> onSaveClick()
            AddAction.CreateDefaultType -> createDefaultType()
        }
    }

    private fun createDefaultType() {
        viewModelScope.launch {
            val types = mutableListOf<Type>()
            val defaultCategories = CategoryList.items.groupBy { it.typeId }
            val baseTimestamp = DateConverter.getNowDate().toTimestamp()
            defaultCategories.onEachIndexed { index, entry ->
                val typeId = entry.key ?: 0
                val typeName = CategoryList.getTypeStringById(typeId = typeId)
                val typeColor = CategoryList.getColorByTypeId(id = typeId).toArgb()
                val groupTimestamp = baseTimestamp + (index + 1)
                types.add(
                    Type(
                        typeIdTimestamp = groupTimestamp,
                        name = typeName,
                        colorArgb = typeColor,
                        order = index,
                        categories = entry.value.mapIndexed { catIndex, category ->
                            val description = CategoryList.getCategoryNameById(category.id.toLong())
                            category.copy(
                                order = catIndex,
                                name = description,
                                typeId = groupTimestamp
                            )
                        }
                    )
                )
            }
            types.forEach {
                typeRepository.insert(it)
            }
        }
    }

    private fun onSaveClick() {
        if (isSaving) return
        val currentState = _state.value
        val parsedCost = currentState.cost.toLongOrNull() ?: 0L
        val selectedCategory = currentState.categoryUi ?: return
        if (parsedCost <= 0L) return

        isSaving = true
        viewModelScope.launch {
            try {
                val nowDate = DateConverter.getNowDate()
                val stateNowDate = currentState.nowLocalDateTime ?: nowDate
                val existing = currentState.currentExpense
                val existingDate = existing?.timestamp?.toLocalDateTime()
                val isSameExistingDate = existingDate != null &&
                    existingDate.year == stateNowDate.year &&
                    existingDate.monthNumber == stateNowDate.monthNumber &&
                    existingDate.dayOfMonth == stateNowDate.dayOfMonth

                val timestamp = if (isSameExistingDate) {
                    existing.timestamp
                } else {
                    val expenseIsToday = (nowDate.year == stateNowDate.year) &&
                        (nowDate.monthNumber == stateNowDate.monthNumber) &&
                        (nowDate.dayOfMonth == stateNowDate.dayOfMonth)
                    LocalDateTime(
                        year = stateNowDate.year,
                        monthNumber = stateNowDate.monthNumber,
                        dayOfMonth = stateNowDate.dayOfMonth,
                        hour = if (!expenseIsToday) 0 else nowDate.hour,
                        minute = if (!expenseIsToday) 0 else nowDate.minute,
                        second = if (!expenseIsToday) 0 else nowDate.second,
                        nanosecond = if (!expenseIsToday) 0 else nowDate.nanosecond
                    ).toTimestamp()
                }

                if (existing == null) {
                    val expense = Expense(
                        typeId = selectedCategory.typeId ?: 0L,
                        categoryId = selectedCategory.id,
                        description = currentState.description,
                        cost = parsedCost,
                        timestamp = timestamp
                    )
                    repository.insert(expense)
                } else {
                    val updateExpense = existing.copy(
                        description = currentState.description,
                        typeId = selectedCategory.typeId ?: 0L,
                        categoryId = selectedCategory.id,
                        cost = parsedCost,
                        timestamp = timestamp,
                    )
                    repository.update(updateExpense)
                }
                _uiEvent.send(AddUiEvent.Success)
            } finally {
                isSaving = false
            }
        }
    }

    private fun onItemSelected(
        categoryUi: CategoryUi?,
        description: String,
        isRecently: Boolean
    ) {
        AppLogger.d("AddViewModel onItemSelected" , "categoryUi ${categoryUi}")
        if (isRecently) {
            _state.update { state ->
                state.copy(
                    recentlyItems = state.recentlyItems?.copy(
                        categories = state.recentlyItems.categories.map {
                            if (categoryUi?.typeId == it.typeId && categoryUi?.order == it.order) {
                                it.copy(isClick = true)
                            } else {
                                it.copy(isClick = false)
                            }
                        }
                    ),
                    types = state.types.map {
                        it.copy(
                            categories = it.categories.map { category ->
                                category.copy(isClick = false)
                            }
                        )
                    }
                )
            }
        } else {
            _state.update {state ->
                state.copy(
                    recentlyItems = state.recentlyItems?.copy(
                        categories = state.recentlyItems.categories.map {
                            it.copy(isClick = false)
                        }
                    ),
                    types = state.types.map {
                        it.copy(
                            categories = it.categories.map { category ->
                                if (categoryUi?.typeId == category.typeId && categoryUi?.order == category.order) {
                                    category.copy(isClick = true)
                                } else {
                                    category.copy(isClick = false)
                                }
                            }
                        )
                    }
                )
            }

        }
        _state.update {
            it.copy(
                categoryUi = categoryUi,
                description = description
            )
        }
    }

    private fun onDateSelected(timestamp: Long) {
        val utcDateTime = Instant.fromEpochMilliseconds(timestamp).toLocalDateTime(TimeZone.UTC)
        val localDateTime = LocalDateTime(
            year = utcDateTime.year,
            monthNumber = utcDateTime.monthNumber,
            dayOfMonth = utcDateTime.dayOfMonth,
            hour = 0,
            minute = 0,
            second = 0,
        )
        _state.update {
            it.copy(
                year = localDateTime.year,
                monthNumber = localDateTime.monthNumber,
                dayOfMonth = localDateTime.dayOfMonth,
                nowLocalDateTime = localDateTime
            )
        }
    }

    private fun onDeleteTextClick() {
        val currentCost = _state.value.cost
        if (currentCost.trim().isEmpty()) return
        _state.update {
            it.copy(
                cost = currentCost.dropLast(1)
            )
        }
    }

    private fun onCostChange(costString: String) {
        val currentCost = _state.value.cost
        val nextCost = when {
            currentCost == "0" -> {
                if (costString == "0" || costString == "000") return
                costString
            }
            currentCost.length + costString.length > COST_MAX_LENGTH -> return
            else -> currentCost + costString
        }
        _state.update {
            it.copy(
                cost = nextCost
            )
        }
    }

    private fun onDescriptionChange(description: String) {
        _state.update {
            it.copy(
                description = description
            )
        }
    }


    private fun setUpData() {
        val recentlyExpense = repository.getRecentlyExpenses()
        val types = typeRepository.getTypes()
        val targetExpenseFlow = if (expenseId != null) {
            repository.getExpenseById(expenseId)
        } else {
            flowOf(null)
        }
        combine(recentlyExpense, types, targetExpenseFlow) { recentlyExpenseFlow, typeFlow, expense ->
            val localDateTime = expense?.timestamp?.toLocalDateTime() ?: DateConverter.getNowDate()
            var isIconClicked = false
            val recentlyType = TypeUi(
                typeIdTimestamp = -1,
                name = recentlyLabelProvider(),
                colorArgb = -1,
                isShow = true,
                order = 0,
                categories = recentlyExpenseFlow
                    .mapIndexed { index, recentlyExpense ->
                        AppLogger.d("AddViewModel setUpData","${recentlyExpense}")
                        val findType = typeFlow.find { type ->
                            type.typeIdTimestamp == recentlyExpense.typeId
                        }
                        val colorArgb = findType?.colorArgb ?: CategoryList.getColorByTypeId(
                            recentlyExpense.typeId
                        ).toArgb()

                        val isSameIconFound = recentlyExpense.idString == expense?.idString
                        if (isSameIconFound) {
                            isIconClicked = true
                        }
                        CategoryUi(
                            id = recentlyExpense.categoryId,
                            name = recentlyExpense.description,
                            order = index,
                            typeId = recentlyExpense.typeId,
                            isClick = recentlyExpense.idString == expense?.idString,
                            colorArgb = colorArgb
                        )
                    }
            )
            val typeFlowResult = typeFlow
                .filter { it.isShow }
                .mapIndexed { _, type ->
                    type.toTypeUi().copy(
                        categories = type.categories.map {
                            it.toCategoryUi().copy(
                                typeId = type.typeIdTimestamp,
                                colorArgb = type.colorArgb,
                                isClick = if (isIconClicked) false else expense?.typeId == it.typeId && expense?.categoryId == it.id
                        )
                    }
                )
            }
            _state.update { current ->
                if (!hasInitializedForm) {
                    hasInitializedForm = true
                    current.copy(
                        types = typeFlowResult.sortedBy { it.order },
                        recentlyItems = recentlyType,
                        year = localDateTime.year,
                        monthNumber = localDateTime.monthNumber,
                        dayOfMonth = localDateTime.dayOfMonth,
                        nowLocalDateTime = localDateTime,
                        currentExpense = expense,
                        cost = expense?.let { expense.cost.toString() } ?: "0",
                        categoryUi = expense?.let {
                            val findType = typeFlow.find { type ->
                                type.typeIdTimestamp == it.typeId
                            }
                            val colorArgb =
                                findType?.colorArgb ?: CategoryList.getColorByTypeId(it.typeId).toArgb()
                            CategoryUi(
                                typeId = expense.typeId,
                                id = expense.categoryId,
                                isClick = true,
                                order = 0,
                                name = expense.description,
                                colorArgb = colorArgb
                            )
                        },
                        description = expense?.description ?: "",
                        isLoading = false
                    )
                } else {
                    current.copy(
                        types = typeFlowResult.sortedBy { it.order },
                        recentlyItems = recentlyType,
                        isLoading = false
                    )
                }
            }
        }.launchIn(viewModelScope)
    }
}