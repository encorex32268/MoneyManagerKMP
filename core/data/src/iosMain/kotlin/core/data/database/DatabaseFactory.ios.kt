package core.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
actual class DatabaseFactory {
    actual fun create(): RoomDatabase.Builder<MoneyManagerDatabase> {
        val appSupportDir = applicationSupportDirectory()
        val targetPath = "$appSupportDir/${MoneyManagerDatabase.DB_NAME}"
        val legacyDir = documentDirectory()
        if (legacyDir != null) {
            migrateLegacyDatabaseIfNeeded(
                legacyDir = legacyDir,
                targetDir = appSupportDir,
                dbName = MoneyManagerDatabase.DB_NAME
            )
        }
        return Room.databaseBuilder<MoneyManagerDatabase>(
            name = targetPath
        )
    }

    private fun applicationSupportDirectory(): String {
        val fileManager = NSFileManager.defaultManager
        val url = fileManager.URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null
        )
        return requireNotNull(url?.path)
    }

    private fun documentDirectory(): String? {
        val url = NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = false,
            error = null
        )
        return url?.path
    }

    private fun migrateLegacyDatabaseIfNeeded(
        legacyDir: String,
        targetDir: String,
        dbName: String
    ) {
        val fileManager = NSFileManager.defaultManager
        val targetDb = "$targetDir/$dbName"
        val legacyDb = "$legacyDir/$dbName"
        if (!fileManager.fileExistsAtPath(targetDb) && fileManager.fileExistsAtPath(legacyDb)) {
            listOf("", "-wal", "-shm").forEach { suffix ->
                val src = "$legacyDb$suffix"
                val dst = "$targetDb$suffix"
                if (fileManager.fileExistsAtPath(src) && !fileManager.fileExistsAtPath(dst)) {
                    fileManager.moveItemAtPath(src, toPath = dst, error = null)
                }
            }
        }
    }
}
