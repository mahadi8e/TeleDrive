package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.common.AppError

/** Bounded WorkManager retries only for recoverable failures; never retry missing consent or credentials. */
fun shouldRetryAutomaticBackup(error: AppError, attempt: Int): Boolean {
    if (attempt >= 3) return false
    return when (error) {
        AppError.NetworkUnavailable,
        is AppError.Timeout,
        is AppError.RateLimited,
        is AppError.Unknown -> true
        is AppError.TelegramError -> error.code <= 0 || error.code == 429 || error.code in 500..599
        else -> false
    }
}
