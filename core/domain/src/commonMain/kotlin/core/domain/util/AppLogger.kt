package core.domain.util

expect object AppLogger {
    fun setDebugEnabled(enabled: Boolean)
    fun e(tag: String, message: String, throwable: Throwable? = null)
    fun d(tag: String, message: String)
    fun i(tag: String, message: String)
}
