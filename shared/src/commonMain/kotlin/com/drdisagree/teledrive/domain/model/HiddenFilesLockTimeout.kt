package com.drdisagree.teledrive.domain.model

/** Maximum unlocked session duration. Independent of the whole-app lock. */
object HiddenFilesLockTimeout {
    const val DEFAULT_MINUTES = 10
    val options = listOf(10, 20, 30, 40, 50, 60)

    fun validated(minutes: Int?): Int = minutes?.takeIf { it in options } ?: DEFAULT_MINUTES
}
