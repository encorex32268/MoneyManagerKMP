package core.domain.util

actual object AppLogger {
    actual fun setDebugEnabled(enabled: Boolean) {
    }

    actual fun e(tag: String, message: String, throwable: Throwable?) {
    }

    actual fun d(tag: String, message: String) {
    }

    actual fun i(tag: String, message: String) {
    }
}
