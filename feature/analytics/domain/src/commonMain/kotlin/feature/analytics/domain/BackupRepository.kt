package feature.analytics.domain

interface BackupRepository {
    suspend fun backup(): BackupResult
    suspend fun restoreData(backupFile: BackupFile): BackupResult
}
