package feature.home.presentation.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import core.domain.model.Expense
import core.domain.repository.ExpenseRepository
import core.domain.repository.TypeRepository
import core.presentation.mapper.toExpense
import core.presentation.mapper.toExpenseUi
import core.presentation.model.ExpenseUi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EditExpenseViewModel(
    private val expenseId: String,
    private val repository: ExpenseRepository,
    private val typeRepository: TypeRepository
): ViewModel() {

    private var hasInitialLoadedData = false

    private val _state = MutableStateFlow(EditExpenseState())
    val state = _state
        .onStart {
            if (!hasInitialLoadedData){
                initData()
                hasInitialLoadedData = true
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            _state.value
        )


    private val _uiEvent = Channel<EditExpenseUiEvent>()
    val uiEvent = _uiEvent.receiveAsFlow()

    private var currentText = ""

    fun onAction(event: EditExpenseAction){
        when(event){
            EditExpenseAction.OnDelete -> onDelete()
            is EditExpenseAction.OnContentChange -> onContentChange(event.text)
            EditExpenseAction.OnBackClick -> onBackClick()
            EditExpenseAction.OnGoAddScreenClick -> onGoAddScreenClick()
            EditExpenseAction.OnSaveClick -> onSaveClick()
        }
    }

    private fun initData() {
        combine(
            repository.getExpenseById(expenseId),
            typeRepository.getTypes(),
        ) { dbExpense, types ->
            if (dbExpense == null) {
                _state.update { it.copy(currentExpenseUi = null) }
                return@combine
            }
            val currentType = types.find { it.typeIdTimestamp == dbExpense.typeId }
            val mappedUi = dbExpense.toExpenseUi().let { ui ->
                if (currentType != null) ui.copy(colorRGB = currentType.colorArgb) else ui
            }
            _state.update { currentState ->
                val hasUnsavedNote = currentState.isShowSaveIcon && currentState.currentExpenseUi != null
                val preservedContent = if (hasUnsavedNote) {
                    currentState.currentExpenseUi.content
                } else {
                    currentText = dbExpense.content
                    mappedUi.content
                }
                currentState.copy(
                    currentExpenseUi = mappedUi.copy(content = preservedContent)
                )
            }
        }.launchIn(viewModelScope)
    }

    private fun onSaveClick() {
        val currentState = _state.value
        val expenseUi = currentState.currentExpenseUi
        updateExpense(
            expenseUi = expenseUi,
            onUpdateDone = {
                currentText = expenseUi?.content?:currentText
                _state.update {
                    it.copy(
                        isShowSaveIcon = false
                    )
                }
                viewModelScope.launch {
                    _uiEvent.send(EditExpenseUiEvent.HideKeyboard)
                }
            }
        )

    }

    private fun onGoAddScreenClick() {
        val currentState = _state.value
        val expenseUi = currentState.currentExpenseUi
        updateExpense(
            expenseUi = expenseUi,
            onUpdateDone = {
                viewModelScope.launch {
                    _uiEvent.send(EditExpenseUiEvent.OnGoAddScreen(expenseId))
                }
            }
        )
    }

    private fun onBackClick() {
        val currentState = _state.value
        val expenseUi = currentState.currentExpenseUi
        if (expenseUi == null) {
            viewModelScope.launch {
                _uiEvent.send(EditExpenseUiEvent.OnBack)
            }
            return
        }
        updateExpense(
            expenseUi = expenseUi,
            onUpdateDone = {
                viewModelScope.launch {
                    _uiEvent.send(EditExpenseUiEvent.OnBack)
                }
            }
        )
    }

    private fun onContentChange(text: String) {
        val currentState = _state.value
        val contentChangExpense = currentState.currentExpenseUi?.copy(
            content = text
        )
        _state.update {
            it.copy(
                currentExpenseUi = contentChangExpense,
                isShowSaveIcon = currentText != text
            )
        }
    }

    private fun onDelete() {
        val currentExpenseUi = _state.value.currentExpenseUi
        currentExpenseUi?.let { expenseUi ->
            viewModelScope.launch {
                repository.delete(expense = expenseUi.toExpense())
                _uiEvent.send(EditExpenseUiEvent.OnBack)
            }
        }?:return
    }


    private fun updateExpense(
        expenseUi: ExpenseUi?,
        onUpdateDone: () -> Unit = {}
    ){
        if (expenseUi == null) return
        viewModelScope.launch {
            if (currentText != expenseUi.content){
                repository.update(
                    expense = expenseUi.toExpense()
                )
            }
            onUpdateDone()
        }
    }
}