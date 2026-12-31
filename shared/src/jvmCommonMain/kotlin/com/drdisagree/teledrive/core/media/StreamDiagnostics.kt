package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.telegram.TelegramException
import java.io.IOException
import javax.crypto.AEADBadTagException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

internal enum class StreamStep(val label: String) {
    RESOLVE("Resolve"), RANGE("Range"), WAIT("Wait"), STATE("State"),
    READ("Read"), HEADER("Header"), DECRYPT("Decrypt")
}

// Only fixed categories are written to exported logs; never paths, file IDs, keys or exception text.
internal fun streamFailureTag(step: StreamStep, failure: Exception): String {
    val reason = when (failure) {
        is TimeoutCancellationException -> "Timeout"
        is TelegramException -> when {
            failure.message.contains("FILE_REFERENCE", ignoreCase = true) -> "FileRef"
            failure.message.contains("FILE_ID_INVALID", ignoreCase = true) -> "FileId"
            failure.code == 400 -> "BadRequest"
            failure.code == 401 -> "Auth"
            failure.code == 403 -> "Forbidden"
            failure.code == 404 -> "Missing"
            failure.code == 429 -> "RateLimit"
            failure.code >= 500 -> "Server"
            else -> "Telegram"
        }
        is AEADBadTagException -> "AuthTag"
        is IOException -> "Io"
        is IllegalArgumentException -> "Invalid"
        else -> "Other"
    }
    return "TdStream${step.label}$reason"
}

internal suspend fun <T> traceStreamStep(step: StreamStep, block: suspend () -> T): T =
    try {
        block()
    } catch (failure: Exception) {
        if (failure !is CancellationException || failure is TimeoutCancellationException) {
            SafeLog.w(streamFailureTag(step, failure), "Media stream operation failed", failure)
        }
        throw failure
    }
