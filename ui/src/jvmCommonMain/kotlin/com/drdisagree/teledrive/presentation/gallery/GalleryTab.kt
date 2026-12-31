package com.drdisagree.teledrive.presentation.gallery

import org.jetbrains.compose.resources.StringResource
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_category_audio
import com.drdisagree.teledrive.resources.gallery_tab_albums
import com.drdisagree.teledrive.resources.gallery_tab_all
import com.drdisagree.teledrive.resources.gallery_tab_photos
import com.drdisagree.teledrive.resources.gallery_tab_videos

enum class GalleryTab(
    val labelRes: StringResource,
    val categories: List<FileCategory> = listOf(FileCategory.IMAGE, FileCategory.VIDEO)
) {
    ALL(Res.string.gallery_tab_all),
    PHOTOS(Res.string.gallery_tab_photos, listOf(FileCategory.IMAGE)),
    VIDEOS(Res.string.gallery_tab_videos, listOf(FileCategory.VIDEO)),
    AUDIO(Res.string.common_category_audio, listOf(FileCategory.AUDIO)),
    ALBUMS(Res.string.gallery_tab_albums)
}
