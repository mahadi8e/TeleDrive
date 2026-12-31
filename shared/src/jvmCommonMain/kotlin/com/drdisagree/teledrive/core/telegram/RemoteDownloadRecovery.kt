package com.drdisagree.teledrive.core.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen

/**
 * A saved remote ID can become unusable between sessions. Keep the fast path for normal
 * downloads; recover once from the original message, never a filename search or another drive.
 */
fun TelegramClient.downloadWithReferenceRecovery(
    remoteFileId: String,
    chatId: Long?,
    messageId: Long?,
    remoteUniqueId: String?,
    onReference: (String) -> Unit = {}
): Flow<TelegramDownloadEvent> = flow {
    var current = remoteFileId
    var completed = false
    emitAll(flow {
        onReference(current)
        downloadDocument(current).collect { event ->
            if (event is TelegramDownloadEvent.Completed) completed = true
            emit(event)
        }
    }.retryWhen { cause, attempt ->
        if (completed || attempt != 0L || chatId == null || messageId == null ||
            cause !is TelegramException || cause.code !in setOf(400, 404)) {
            return@retryWhen false
        }
        val fresh = getDocument(chatId, messageId) ?: return@retryWhen false
        if (fresh.chatId != chatId || fresh.messageId != messageId ||
            fresh.remoteFileId.isBlank() ||
            (!remoteUniqueId.isNullOrBlank() && fresh.uniqueFileId != remoteUniqueId)) {
            return@retryWhen false
        }
        current = fresh.remoteFileId
        true
    })
}
