package com.drdisagree.teledrive.presentation.trash

import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.TrashItem
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.model.ViewMode
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import com.drdisagree.teledrive.testing.unused
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrashLayoutTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(dispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun `trash follows gallery settings not files settings while keeping selection`() = runTest(dispatcher) {
        val settings = object : SettingsRepository by unused() {
            override val preferences = MutableStateFlow(UserPreferences(
                viewMode = ViewMode.LIST, gridSize = 2,
                galleryViewMode = ViewMode.GRID, galleryGridSize = 4
            ))
        }
        val item = TrashItem.File(file())
        val trash = object : TrashRepository by unused() {
            override fun observeTrash() = flowOf(listOf(item))
            override suspend fun trashedChildCounts(folderIds: List<String>) = emptyMap<String, Int>()
        }
        val model = TrashViewModel(trash, settings)
        try {
            val grid = model.uiState.first { !it.loading }
            assertEquals(ViewMode.GRID, grid.viewMode)
            assertEquals(4, grid.gridSize)
            model.toggleSelection(item.id)
            settings.preferences.value = settings.preferences.value.copy(
                galleryViewMode = ViewMode.LIST, galleryGridSize = 6
            )
            val list = model.uiState.first { it.viewMode == ViewMode.LIST && it.selection.contains(item.id) }
            assertEquals(6, list.gridSize)
            assertEquals(setOf(item.id), list.selection)
            assertEquals(grid.rows, list.rows)
        } finally {
            // Let stateIn's children finish cancellation while Main still uses the test scheduler.
            model.viewModelScope.coroutineContext[Job]!!.cancelAndJoin()
        }
    }

    @Test
    fun `only top level files become grid tiles and folder descendants remain unselectable`() {
        val item = TrashItem.File(file())
        val folder = TrashItem.Folder(DriveFolder(
            id = "folder", parentId = null, name = "Folder",
            isHidden = false, isArchived = false, isFavorite = false,
            trashedAt = 1, createdAt = 1, modifiedAt = 1
        ))
        val root = TrashRow(item, 0, false, false)
        val child = TrashRow(item, 1, false, false)
        val folderRow = TrashRow(folder, 0, true, true)
        assertTrue(root.useGridTile && root.selectable)
        assertFalse(child.useGridTile || child.selectable)
        assertFalse(folderRow.useGridTile)
        assertTrue(folderRow.selectable)
    }

    private fun file() = DriveFile(
        id = "photo", folderId = null, name = "photo.jpg", sizeBytes = 1,
        mimeType = "image/jpeg", category = FileCategory.IMAGE,
        localPath = null, contentHash = null, chatId = null, messageId = null,
        remoteFileId = null, remoteUniqueId = null, backupState = BackupState.BACKED_UP,
        isHidden = false, isArchived = false, isFavorite = false,
        isEncrypted = false, width = null, height = null, durationMs = null,
        trashedAt = 1, createdAt = 1, modifiedAt = 1, addedAt = 1
    )
}
