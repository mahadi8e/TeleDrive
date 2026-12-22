package com.drdisagree.teledrive.core.common

import kotlin.concurrent.Volatile

/**
 * Messages must never contain phone numbers, API credentials or file contents.
 * Everything is still passed through [LogRedactor], and throwables are logged
 * as class + redacted message only — never a raw stack trace with paths, ids
 * or tokens embedded in exception text.
 */
object SafeLog {

    var verbose: Boolean = false

    @Volatile
    var sink: LogSink? = null

    fun d(tag: String, message: String) {
        if (!verbose) return
        val safe = LogRedactor.redact(message)
        logDebug(tag, safe)
        sink?.write('D', tag, safe, null)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        val safe = describe(message, throwable)
        logWarn(tag, safe, null)
        sink?.write('W', tag, safe, null)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val safe = describe(message, throwable)
        logError(tag, safe, null)
        sink?.write('E', tag, safe, null)
    }

    private fun describe(message: String, throwable: Throwable?): String {
        val safe = LogRedactor.redact(message)
        if (throwable == null) return safe
        val type = throwable::class.simpleName ?: "Throwable"
        val detail = throwable.message?.let { ": ${LogRedactor.redact(it)}" }.orEmpty()
        return "$safe [$type$detail]"
    }
}
