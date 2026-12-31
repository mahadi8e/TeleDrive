package com.drdisagree.teledrive.presentation.gallery

import com.drdisagree.teledrive.domain.model.FileCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryAudioTabTest {
    @Test fun audioTabFollowsVideosAndPrecedesAlbums() {
        assertEquals(
            listOf(GalleryTab.ALL, GalleryTab.PHOTOS, GalleryTab.VIDEOS, GalleryTab.AUDIO, GalleryTab.ALBUMS),
            GalleryTab.entries.toList()
        )
    }

    @Test fun audioIsExclusiveToAudioTab() {
        val photosAndVideos = listOf(FileCategory.IMAGE, FileCategory.VIDEO)
        assertEquals(photosAndVideos, GalleryTab.ALL.categories)
        assertEquals(listOf(FileCategory.IMAGE), GalleryTab.PHOTOS.categories)
        assertEquals(listOf(FileCategory.VIDEO), GalleryTab.VIDEOS.categories)
        assertEquals(listOf(FileCategory.AUDIO), GalleryTab.AUDIO.categories)
        assertEquals(photosAndVideos, GalleryTab.ALBUMS.categories)
    }
}
