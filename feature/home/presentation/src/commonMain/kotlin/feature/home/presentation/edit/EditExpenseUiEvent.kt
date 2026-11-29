package feature.home.presentation.edit

sealed interface EditExpenseUiEvent {
    data object OnBack : EditExpenseUiEvent
    data class OnGoAddScreen(
        val expenseId: String
    ) : EditExpenseUiEvent
    data object HideKeyboard : EditExpenseUiEvent
}
