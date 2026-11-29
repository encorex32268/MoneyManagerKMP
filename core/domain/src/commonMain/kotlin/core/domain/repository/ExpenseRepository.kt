package core.domain.repository

import core.domain.model.Expense
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface ExpenseRepository {

    fun getExpenseByTime(
        startTimeOfMonth: Long,
        endTimeOfMonth: Long
    ): Flow<List<Expense>>

    fun getRecentlyExpenses() : Flow<List<Expense>>

    fun getAllNonIncome(): Flow<List<Expense>> =
        getAll().map { list -> list.filter { !it.isIncome } }

    fun getExpenseByTypeId(
        typeId: Long
    ): Flow<List<Expense>>

    fun getExpense(
        expense: Expense
    ): Flow<Expense?>

    fun getExpenseById(id: String): Flow<Expense?> =
        getExpense(Expense(id = id, categoryId = 0, typeId = 0L, description = ""))

    suspend fun delete(expense: Expense)
    suspend fun deleteByTypeId(typeId: Long) {}
    suspend fun update(expense: Expense)
    suspend fun insert(expense: Expense)

    fun getAll(): Flow<List<Expense>>

    suspend fun restore(expenseList: List<Expense>)

}