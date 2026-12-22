package com.drdisagree.teledrive.core.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Screens that show secrets (passphrase entry) register here while visible so
 * the Android window can force FLAG_SECURE for exactly that time, whatever
 * the screenshot settings say.
 */
object SensitiveScreens {

    private val _visibleCount = MutableStateFlow(0)
    val visibleCount: StateFlow<Int> = _visibleCount.asStateFlow()

    fun acquire() = _visibleCount.update { it + 1 }

    fun release() = _visibleCount.update { (it - 1).coerceAtLeast(0) }
}
