package feature.analytics.presentation.backup

import feature.analytics.domain.BackupFile

sealed interface BackupAction {
    data object OnBackup : BackupAction
    data class OnImport(
        val backupFile: BackupFile?
    ) : BackupAction
    data object OnBackClick : BackupAction
}
