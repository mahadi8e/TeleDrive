package com.drdisagree.teledrive.core.media

import java.io.File

interface MediaMetadataExtractor {

    fun extract(file: File, mimeType: String): MediaInfo

    /** Temporary legacy scan: platform implementations can inspect bounded remote media ranges. */
    suspend fun remoteVideoDuration(entity: com.drdisagree.teledrive.data.local.entity.FileEntity): Long? = null
}
