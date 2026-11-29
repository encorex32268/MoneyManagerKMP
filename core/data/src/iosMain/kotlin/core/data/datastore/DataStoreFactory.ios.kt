package core.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
actual class DataStoreFactory {
    actual fun create(): DataStore<Preferences> {
        return createPreferencesDataStore(
            producePath = {
                val fileManager = NSFileManager.defaultManager
                val appSupportUrl = fileManager.URLForDirectory(
                    directory = NSApplicationSupportDirectory,
                    inDomain = NSUserDomainMask,
                    appropriateForURL = null,
                    create = true,
                    error = null
                )
                val targetDir = requireNotNull(appSupportUrl?.path)
                val targetPath = "$targetDir/$DATA_STORE_FILE_NAME"
                val legacyUrl = fileManager.URLForDirectory(
                    directory = NSDocumentDirectory,
                    inDomain = NSUserDomainMask,
                    appropriateForURL = null,
                    create = false,
                    error = null
                )
                val legacyPath = legacyUrl?.path?.let { "$it/$DATA_STORE_FILE_NAME" }
                if (
                    legacyPath != null &&
                    !fileManager.fileExistsAtPath(targetPath) &&
                    fileManager.fileExistsAtPath(legacyPath)
                ) {
                    fileManager.moveItemAtPath(legacyPath, toPath = targetPath, error = null)
                }
                targetPath
            }
        )
    }
}
