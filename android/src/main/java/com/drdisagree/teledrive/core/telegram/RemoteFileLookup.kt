package com.drdisagree.teledrive.core.telegram

import org.drinkless.tdlib.TdApi

/** Use TDLib's type-neutral resolution for persisted remote identifiers. */
internal fun remoteFileLookup(remoteFileId: String): TdApi.GetRemoteFile =
    TdApi.GetRemoteFile(remoteFileId, null)
