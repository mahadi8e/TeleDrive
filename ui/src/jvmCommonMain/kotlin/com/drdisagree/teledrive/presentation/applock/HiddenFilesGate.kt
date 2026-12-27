package com.drdisagree.teledrive.presentation.applock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.HiddenFilesLockTimeout
import com.drdisagree.teledrive.presentation.platform.LocalHiddenFilesGate
import kotlinx.coroutines.delay
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.collection_hidden_title
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.hidden_files_verify_biometric
import com.drdisagree.teledrive.resources.lock_unlock
import org.jetbrains.compose.resources.stringResource

/** Compose the hidden collection only after successful device-lock verification or an explicitly unsecured device. */
@Composable
internal fun HiddenFilesGate(
    onBack: () -> Unit,
    lockEnabled: Boolean = true,
    timeoutMinutes: Int = HiddenFilesLockTimeout.DEFAULT_MINUTES,
    authorization: HiddenFilesAuthorization = remember { HiddenFilesAuthorization() },
    content: @Composable () -> Unit
) {
    val gate = LocalHiddenFilesGate.current
    if (!lockEnabled || gate == null) {
        content()
        return
    }

    if (authorization.unlocked && authorization.foreground) {
        // All descendants share the original grant time. A route change only
        // reschedules the remaining interval; it does not extend the unlock.
        val remaining = authorization.remainingMillis(timeoutMinutes)
        LaunchedEffect(authorization, authorization.attempt, timeoutMinutes) {
            while (authorization.unlocked && authorization.foreground) {
                val wait = authorization.remainingMillis(timeoutMinutes)
                if (wait <= 0L) {
                    authorization.expireIfDue(timeoutMinutes)
                    break
                }
                delay(wait)
            }
        }
        // Never compose private content after the deadline, even if navigation
        // caused the previous timer to be cancelled before it could run.
        if (remaining > 0L) {
            content()
            return
        }
    }

    val title = stringResource(Res.string.collection_hidden_title)
    val subtitle = stringResource(Res.string.hidden_files_verify_biometric)
    LaunchedEffect(authorization, authorization.attempt, authorization.foreground) {
        val token = authorization.beginAuthentication() ?: return@LaunchedEffect
        gate.require(
            title = title,
            subtitle = subtitle,
            onDenied = { reason -> authorization.deny(token, reason) },
            onConfirmed = { authorization.confirm(token) }
        )
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(20.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(authorization.message ?: subtitle, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(24.dp))
            Button(onClick = authorization::retry, enabled = !authorization.pending && authorization.foreground) {
                Text(stringResource(Res.string.lock_unlock))
            }
            TextButton(onClick = onBack) { Text(stringResource(Res.string.common_back)) }
        }
    }
}

/**
 * Volatile, per-navigation-subtree authorization. A callback from an old or
 * dismissed prompt cannot authorize a new session, and child routes share it.
 */
internal class HiddenFilesAuthorization(
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    var unlocked by mutableStateOf(false)
        private set
    var foreground by mutableStateOf(true)
        private set
    var pending by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var attempt by mutableIntStateOf(0)
        private set

    private var generation = 0L
    private var grantedAtMillis: Long? = null
    private var confirmedWhileStopped = false
    private var invalidated = false

    fun beginAuthentication(): Long? {
        if (invalidated || !foreground || unlocked || pending || confirmedWhileStopped) return null
        pending = true
        message = null
        return ++generation
    }

    fun confirm(token: Long) {
        if (invalidated || token != generation || !pending) return
        pending = false
        grantedAtMillis = nowMillis()
        if (foreground) unlocked = true else confirmedWhileStopped = true
    }

    fun deny(token: Long, reason: String?) {
        if (invalidated || token != generation || !pending) return
        pending = false
        message = reason
    }

    fun retry() {
        if (!pending && foreground && !invalidated) attempt++
    }

    fun onStarted() {
        if (invalidated) return
        foreground = true
        // The system's PIN/password screen may temporarily stop the host.
        // Honor a successful result only when the host is visible again.
        if (confirmedWhileStopped) {
            confirmedWhileStopped = false
            unlocked = true
        }
    }

    fun remainingMillis(minutes: Int): Long {
        val grantedAt = grantedAtMillis ?: return 0L
        val duration = HiddenFilesLockTimeout.validated(minutes) * 60_000L
        return (duration - (nowMillis() - grantedAt).coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun expireIfDue(minutes: Int): Boolean {
        if (!unlocked || remainingMillis(minutes) > 0L) return false
        relock()
        return true
    }

    private fun relock() {
        unlocked = false
        grantedAtMillis = null
        pending = false
        confirmedWhileStopped = false
        message = null
        generation++
        attempt++
    }

    fun onStopped() {
        if (invalidated) return
        foreground = false
        if (unlocked) relock()
    }

    fun invalidate() {
        invalidated = true
        grantedAtMillis = null
        generation++
        unlocked = false
        pending = false
        confirmedWhileStopped = false
        message = null
    }
}
