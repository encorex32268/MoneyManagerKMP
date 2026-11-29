package core.data.platform

import android.os.Environment

actual fun getDownloadsPath(): String {
    return Environment.getExternalStoragePublicDirectory(
        Environment.DIRECTORY_DOWNLOADS
    ).path
}
