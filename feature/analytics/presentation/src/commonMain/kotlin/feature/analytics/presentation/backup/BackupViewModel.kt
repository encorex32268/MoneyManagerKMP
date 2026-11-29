package feature.analytics.presentation.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import feature.analytics.domain.BackupFile
import feature.analytics.domain.BackupRepository
import feature.analytics.domain.util.backup.BackupError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BackupViewModel(
    private val backupRepository: BackupRepository
) : ViewModel() {

    private val _state = MutableStateFlow(BackupState())
    val state = _state.asStateFlow()

    private val _uiEvent = Channel<BackupUiEvent>(Channel.BUFFERED)
    val uiEvent = _uiEvent.receiveAsFlow()

    fun onAction(event: BackupAction) {
        when (event) {
            BackupAction.OnBackup -> backup()
            is BackupAction.OnImport -> {
                event.backupFile?.let {
                    restoreData(it)
                }
            }
            BackupAction.OnBackClick -> Unit
        }
    }

    private fun backup() {
        if (_state.value.isProgressing) return
        _state.update { it.copy(isProgressing = true) }
        viewModelScope.launch {
            try {
                val result = backupRepository.backup()
                val error = result.error
                if (error == null) {
                    _uiEvent.send(BackupUiEvent.TaskSuccess)
                } else {
                    _uiEvent.send(BackupUiEvent.SendError(error))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiEvent.send(BackupUiEvent.SendError(BackupError.LocalError.BACKUP_FAILED))
            } finally {
                _state.update { it.copy(isProgressing = false) }
            }
        }
    }

    private fun restoreData(
        backupFile: BackupFile
    ) {
        if (_state.value.isProgressing) return
        _state.update { it.copy(isProgressing = true) }
        viewModelScope.launch {
            try {
                val result = backupRepository.restoreData(backupFile)
                val error = result.error
                if (error == null) {
                    _uiEvent.send(BackupUiEvent.TaskSuccess)
                } else {
                    _uiEvent.send(BackupUiEvent.SendError(error))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _uiEvent.send(BackupUiEvent.SendError(BackupError.LocalError.RESTORE_EXCEPTION))
            } finally {
                _state.update { it.copy(isProgressing = false) }
            }
        }
    }
}
