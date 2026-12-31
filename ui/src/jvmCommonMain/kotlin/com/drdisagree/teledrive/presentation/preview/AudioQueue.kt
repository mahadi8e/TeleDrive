package com.drdisagree.teledrive.presentation.preview

import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory

/** Keep the current view's sort order, excluding private/deleted/non-audio rows. */
internal fun audioQueueFiles(selected: DriveFile, ordered: List<DriveFile>): List<DriveFile> {
    fun eligible(file: DriveFile) = file.category == FileCategory.AUDIO &&
        !file.isHidden && !file.isTrashed && (file.hasLocalCopy || file.hasRemoteCopy)
    if (!eligible(selected)) return emptyList()
    val filtered = ordered.filter(::eligible).distinctBy { it.id }
    return if (filtered.any { it.id == selected.id }) filtered else listOf(selected)
}
