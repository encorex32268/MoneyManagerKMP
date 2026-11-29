package feature.analytics.presentation.backup

import feature.analytics.domain.BackupFile
import feature.analytics.domain.BackupRepository
import feature.analytics.domain.BackupResult
import feature.analytics.domain.util.backup.BackupError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeBackupRepository : BackupRepository {
    var backupResult = BackupResult()
    var restoreResult = BackupResult()
    var backupCalls = 0
    var restoreCalled = false
    var throwOnBackup: Throwable? = null
    var backupGate: CompletableDeferred<Unit>? = null

    override suspend fun backup(): BackupResult {
        backupCalls++
        backupGate?.await()
        throwOnBackup?.let { throw it }
        return backupResult
    }

    override suspend fun restoreData(backupFile: BackupFile): BackupResult {
        restoreCalled = true
        return restoreResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `OnBackup emits TaskSuccess when repository succeeds`() = runTest {
        val repo = FakeBackupRepository()
        val vm = BackupViewModel(repo)

        vm.onAction(BackupAction.OnBackup)

        assertEquals(BackupUiEvent.TaskSuccess, vm.uiEvent.first())
        assertFalse(vm.state.value.isProgressing)
    }

    @Test
    fun `OnBackup emits SendError when repository returns error`() = runTest {
        val repo = FakeBackupRepository().apply {
            backupResult = BackupResult(error = BackupError.LocalError.DOWNLOADS_PATH_IS_EMPTY)
        }
        val vm = BackupViewModel(repo)

        vm.onAction(BackupAction.OnBackup)

        assertEquals(BackupUiEvent.SendError(BackupError.LocalError.DOWNLOADS_PATH_IS_EMPTY), vm.uiEvent.first())
    }

    @Test
    fun `OnImport with null file does not call restoreData`() = runTest {
        val repo = FakeBackupRepository()
        val vm = BackupViewModel(repo)

        vm.onAction(BackupAction.OnImport(null))

        assertEquals(false, repo.restoreCalled)
    }

    @Test
    fun `OnBackup ignores duplicate calls while isProgressing is true`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeBackupRepository().apply { backupGate = gate }
        val vm = BackupViewModel(repo)

        vm.onAction(BackupAction.OnBackup)
        assertTrue(vm.state.value.isProgressing)

        vm.onAction(BackupAction.OnBackup)
        assertEquals(1, repo.backupCalls)

        gate.complete(Unit)
        assertFalse(vm.state.value.isProgressing)
        assertEquals(BackupUiEvent.TaskSuccess, vm.uiEvent.first())
    }

    @Test
    fun `OnBackup catches unexpected exception resets isProgressing and emits SendError`() = runTest {
        val repo = FakeBackupRepository().apply { throwOnBackup = IllegalStateException("IO error") }
        val vm = BackupViewModel(repo)

        vm.onAction(BackupAction.OnBackup)

        assertFalse(vm.state.value.isProgressing)
        assertEquals(BackupUiEvent.SendError(BackupError.LocalError.BACKUP_FAILED), vm.uiEvent.first())
    }
}
