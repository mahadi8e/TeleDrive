package com.drdisagree.teledrive.domain.model

/** Maximum unlocked session duration. Independent of the whole-app lock. */
object HiddenFilesLockTimeout {
    const val DEFAULT_MINUTES = 10
    val range = 10..60

    fun validated(minutes: Int?): Int = minutes?.takeIf { it in range } ?: DEFAULT_MINUTES
}
