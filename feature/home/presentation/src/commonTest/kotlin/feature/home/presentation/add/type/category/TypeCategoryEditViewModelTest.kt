package feature.home.presentation.add.type.category

import core.domain.model.Category
import core.domain.model.Type
import core.domain.repository.TypeRepository
import core.presentation.model.CategoryUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class FakeCategoryEditTypeRepo : TypeRepository {
    val types = MutableStateFlow<List<Type>>(emptyList())
    var updateCount = 0
    var lastUpdated: Type? = null

    override fun getTypes(): Flow<List<Type>> = types
    override suspend fun update(type: Type) {
        updateCount++
        lastUpdated = type
    }
    override suspend fun insert(type: Type) {}
    override suspend fun delete(type: Type) {}
    override suspend fun updateAllSortedTypes(types: List<Type>) {}
    override suspend fun restore(types: List<Type>) {}
}

@OptIn(ExperimentalCoroutinesApi::class)
class TypeCategoryEditViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleType(): Type = Type(
        id = "t1",
        typeIdHex = "t1",
        typeIdTimestamp = 100L,
        name = "Food",
        colorArgb = -100,
        order = 0,
        isShow = true,
        categories = listOf(
            Category(id = 1, name = "Breakfast", order = 0, typeId = 100L),
            Category(id = 2, name = "Lunch", order = 1, typeId = 100L)
        )
    )

    @Test
    fun `OnBackClick without changes skips update and emits OnBack`() = runTest {
        val repo = FakeCategoryEditTypeRepo().apply { types.value = listOf(sampleType()) }
        val vm = TypeCategoryEditViewModel("t1", repo)
        val job = backgroundScope.launch(testDispatcher) { vm.state.collect {} }

        vm.onAction(TypeCategoryEditAction.OnBackClick)

        assertEquals(0, repo.updateCount)
        assertEquals(TypeCategoryEditUiEvent.OnBack, vm.uiEvent.first())
        job.cancel()
    }

    @Test
    fun `OnItemAdd rejects blank names and adds valid category with type color`() = runTest {
        val repo = FakeCategoryEditTypeRepo().apply { types.value = listOf(sampleType()) }
        val vm = TypeCategoryEditViewModel("t1", repo)
        val job = backgroundScope.launch(testDispatcher) { vm.state.collect {} }

        vm.onAction(TypeCategoryEditAction.OnItemAdd(CategoryUi(id = 3, name = "   ", order = 2, typeId = 100L, isClick = false)))
        assertEquals(2, vm.state.value.typeUi.categories.size)

        vm.onAction(TypeCategoryEditAction.OnItemAdd(CategoryUi(id = 3, name = "Dinner 🍜", order = 2, typeId = 100L, isClick = false)))
        assertEquals(3, vm.state.value.typeUi.categories.size)
        assertEquals("Dinner 🍜", vm.state.value.typeUi.categories.last().name)
        assertEquals(-100, vm.state.value.typeUi.categories.last().colorArgb)
        job.cancel()
    }

    @Test
    fun `OnItemMove reorders categories and OnSaveClick normalizes order indices and updates baseline`() = runTest {
        val repo = FakeCategoryEditTypeRepo().apply { types.value = listOf(sampleType()) }
        val vm = TypeCategoryEditViewModel("t1", repo)
        val job = backgroundScope.launch(testDispatcher) { vm.state.collect {} }

        vm.onAction(
            TypeCategoryEditAction.OnItemMove(
                fromIndex = 0,
                toIndex = 1,
            )
        )
        assertEquals(listOf("Lunch", "Breakfast"), vm.state.value.typeUi.categories.map { it.name })

        vm.onAction(TypeCategoryEditAction.OnSaveClick)
        assertEquals(1, repo.updateCount)
        assertEquals(listOf(0, 1), repo.lastUpdated?.categories?.map { it.order })
        assertEquals(TypeCategoryEditUiEvent.OnSavedShow, vm.uiEvent.first())

        // Pressing back after saving should not trigger a duplicate update
        vm.onAction(TypeCategoryEditAction.OnBackClick)
        assertEquals(1, repo.updateCount)
        assertEquals(TypeCategoryEditUiEvent.OnBack, vm.uiEvent.first())
        job.cancel()
    }

    @Test
    fun `OnItemMove ignores out of bounds indices without throwing`() = runTest {
        val repo = FakeCategoryEditTypeRepo().apply { types.value = listOf(sampleType()) }
        val vm = TypeCategoryEditViewModel("t1", repo)
        val job = backgroundScope.launch(testDispatcher) { vm.state.collect {} }

        vm.onAction(
            TypeCategoryEditAction.OnItemMove(
                fromIndex = -1,
                toIndex = 5,
            )
        )
        assertEquals(listOf("Breakfast", "Lunch"), vm.state.value.typeUi.categories.map { it.name })
        job.cancel()
    }

    @Test
    fun `OnItemRemove removes item and OnBackClick persists changes`() = runTest {
        val repo = FakeCategoryEditTypeRepo().apply { types.value = listOf(sampleType()) }
        val vm = TypeCategoryEditViewModel("t1", repo)
        val job = backgroundScope.launch(testDispatcher) { vm.state.collect {} }

        val first = vm.state.value.typeUi.categories.first()
        vm.onAction(TypeCategoryEditAction.OnItemRemove(first))
        assertEquals(listOf("Lunch"), vm.state.value.typeUi.categories.map { it.name })

        vm.onAction(TypeCategoryEditAction.OnBackClick)
        assertEquals(1, repo.updateCount)
        assertEquals(TypeCategoryEditUiEvent.OnBack, vm.uiEvent.first())
        job.cancel()
    }
}
