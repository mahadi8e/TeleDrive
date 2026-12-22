package com.drdisagree.teledrive.presentation.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri

/**
 * The tg://login link is a bearer login token, so it is only ever handed to a
 * known Telegram app by explicit package — never to whichever app claimed the
 * tg scheme. With no verified Telegram app installed, callers fall back to
 * showing the QR code for scanning.
 *
 * On Android 11+ tg: handlers are only visible through the manifest's queries block.
 */
class AndroidTelegramLinkOpener(
    private val context: Context
) : TelegramLinkOpener {

    override val canOpenTelegram: Boolean
        get() = verifiedTelegramPackage() != null

    override fun open(link: String): Boolean = runCatching {
        val uri = link.toUri()
        if (uri.scheme != "tg" || uri.host != "login") return false
        val target = verifiedTelegramPackage() ?: return false
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri)
                .setPackage(target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    private fun verifiedTelegramPackage(): String? {
        val probe = Intent(Intent.ACTION_VIEW, "tg://login".toUri())
        val handlers = context.packageManager
            .queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
        return TELEGRAM_PACKAGES.firstOrNull { it in handlers }
    }

    private companion object {
        val TELEGRAM_PACKAGES = listOf(
            "org.telegram.messenger",
            "org.telegram.messenger.web",
            "org.thunderdog.challegram"
        )
    }
}
