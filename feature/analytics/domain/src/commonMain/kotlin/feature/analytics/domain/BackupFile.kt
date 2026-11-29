package feature.analytics.domain

class BackupFile(
    val readBytes: suspend () -> ByteArray,
)
