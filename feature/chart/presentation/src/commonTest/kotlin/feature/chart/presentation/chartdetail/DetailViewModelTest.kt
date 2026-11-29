package feature.chart.presentation.chartdetail

import core.domain.model.Expense
import core.domain.model.Type
import core.domain.repository.ExpenseRepository
import core.domain.repository.TypeRepository
import core.domain.date.toTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class FakeDetailExpenseRepo : ExpenseRepository {
    val expenses = MutableStateFlow<List<Expense>>(emptyList())
    override fun getExpenseByTime(startTimeOfMonth: Long, endTimeOfMonth: Long): Flow<List<Expense>> =
        expenses.map { list -> list.filter { it.timestamp in startTimeOfMonth..endTimeOfMonth } }
    override fun getRecentlyExpenses(): Flow<List<Expense>> = expenses
    override fun getExpenseByTypeId(typeId: Long): Flow<List<Expense>> = expenses
    override fun getExpense(expense: Expense): Flow<Expense?> = MutableStateFlow(null)
    override suspend fun delete(expense: Expense) {}
    override suspend fun update(expense: Expense) {}
    override suspend fun insert(expense: Expense) {}
    override fun getAll(): Flow<List<Expense>> = expenses
    override suspend fun restore(expenseList: List<Expense>) {}
}

private class FakeDetailTypeRepo : TypeRepository {
    val types = MutableStateFlow<List<Type>>(emptyList())
    override fun getTypes(): Flow<List<Type>> = types
    override suspend fun update(type: Type) {}
    override suspend fun insert(type: Type) {}
    override suspend fun delete(type: Type) {}
    override suspend fun updateAllSortedTypes(types: List<Type>) {}
    override suspend fun restore(types: List<Type>) {}
}

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @AfterTest
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `loads matching type expenses for month excludes income and updates reactively`() = runTest {
        val expenseRepo = FakeDetailExpenseRepo()
        val typeRepo = FakeDetailTypeRepo().apply {
            types.value = listOf(Type(id = "t1", typeIdTimestamp = 100L, name = "Food", colorArgb = -50, order = 0))
        }
        val may1 = LocalDateTime(2025, 5, 1, 10, 0, 0).toTimestamp()
        expenseRepo.expenses.value = listOf(
            Expense(id = "1", categoryId = 1, typeId = 100L, description = "Lunch", cost = 200L, timestamp = may1),
            Expense(id = "2", categoryId = 1, typeId = 100L, description = "Refund", isIncome = true, cost = 50L, timestamp = may1),
            Expense(id = "3", categoryId = 2, typeId = 200L, description = "Other", cost = 900L, timestamp = may1),
        )

        val vm = DetailViewModel(100L, 2025, 5, expenseRepo, typeRepo)
        val job = backgroundScope.launch(testDispatcher) { vm.state.collect {} }

        assertEquals(200L, vm.state.value.total)
        assertEquals("Food", vm.state.value.type.name)
        assertEquals(1, vm.state.value.items.size)

        expenseRepo.expenses.value = expenseRepo.expenses.value + Expense(
            id = "4", categoryId = 1, typeId = 100L, description = "Dinner", cost = 300L, timestamp = may1
        )
        assertEquals(500L, vm.state.value.total)
        job.cancel()
    }
}
