package com.drdisagree.teledrive.presentation.navigation

import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.drdisagree.teledrive.presentation.applock.HiddenFilesAuthorization
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.compose.resources.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import org.koin.compose.koinInject
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.gallery_loved_images
import com.drdisagree.teledrive.resources.gallery_loved_videos
import com.drdisagree.teledrive.resources.gallery_loved_audio
import com.drdisagree.teledrive.resources.album_not_in_folder
import com.drdisagree.teledrive.resources.collection_favorites_title
import com.drdisagree.teledrive.presentation.channels.ChannelsScreen
import com.drdisagree.teledrive.presentation.collection.CollectionScreen
import com.drdisagree.teledrive.presentation.collection.CollectionType
import com.drdisagree.teledrive.presentation.applock.HiddenFilesGate
import com.drdisagree.teledrive.presentation.files.FilesScreen
import com.drdisagree.teledrive.presentation.gallery.GalleryScreen
import com.drdisagree.teledrive.presentation.home.HomeScreen
import com.drdisagree.teledrive.presentation.navigateTopLevel
import com.drdisagree.teledrive.presentation.platform.LocalPlatformScreens
import com.drdisagree.teledrive.presentation.navigation.NavigationTransitions.isPeerSwitch
import com.drdisagree.teledrive.presentation.navigation.NavigationTransitions.movesForward
import com.drdisagree.teledrive.presentation.note.NoteEditorScreen
import com.drdisagree.teledrive.presentation.onboarding.OnboardingScreen
import com.drdisagree.teledrive.presentation.search.SearchScreen
import com.drdisagree.teledrive.presentation.proxy.ProxyScreen
import com.drdisagree.teledrive.presentation.settings.ExclusionsScreen
import com.drdisagree.teledrive.presentation.settings.SettingsScreen
import com.drdisagree.teledrive.presentation.settings.SettingsSectionScreen
import com.drdisagree.teledrive.presentation.settings.SettingsSectionType
import com.drdisagree.teledrive.presentation.transfers.TransfersScreen
import com.drdisagree.teledrive.presentation.trash.TrashScreen
import com.drdisagree.teledrive.presentation.navigation.components.UnderBottomBar

@Composable
fun AppNavHost(
    navController: NavHostController,
    startDestination: Route,
    tabSwitch: TabSwitch,
    modifier: Modifier = Modifier,
    verticalTabMotion: Boolean = false
) {
    val currentEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(currentEntry) { tabSwitch.end() }
    // A hidden navigation subtree shares one in-memory authorization, never
    // saved across a process restart or a departure to a regular destination.
    val hiddenId = currentEntry?.hiddenSessionId()
    val authorization = remember(hiddenId) { HiddenFilesAuthorization() }
    val session = rememberUpdatedState(hiddenId?.let { HiddenRouteSession(it, authorization) })
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, authorization) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> authorization.onStarted()
                Lifecycle.Event.ON_STOP -> authorization.onStopped()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            authorization.invalidate()
        }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabEnterFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabEnterFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisEnter(forward = true, rtl = rtl)
            }
        },
        exitTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabExitFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabExitFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisExit(forward = true, rtl = rtl)
            }
        },
        popEnterTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabEnterFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabEnterFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisEnter(forward = false, rtl = rtl)
            }
        },
        popExitTransition = {
            val tab = tabSwitch.forward
            when {
                tab != null -> tabExitFor(verticalTabMotion, tab, rtl)
                isPeerSwitch() -> tabExitFor(verticalTabMotion, movesForward(), rtl)
                else -> NavigationTransitions.sharedAxisExit(forward = false, rtl = rtl)
            }
        }
    ) {
        composable<Route.Onboarding> {
            OnboardingScreen(
                onOpenProxy = { navController.navigateOnce(Route.Proxy) },
                onFinished = {
                    navController.navigateOnce(Route.Home) {
                        popUpTo(Route.Onboarding) { inclusive = true }
                    }
                }
            )
        }
        composable<Route.Home> {
            UnderBottomBar {
                HomeScreen(
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id))
                    },
                    onOpenFolder = { navController.navigateOnce(Route.Files(it)) },
                    onOpenTransfers = { navController.navigateOnce(Route.Transfers) },
                    onOpenTrash = { navController.navigateOnce(Route.Trash) },
                    onOpenChannels = { navController.navigateOnce(Route.Channels) },
                    onOpenCollection = { navController.navigateOnce(Route.Collection(it.name)) },
                    onOpenAllFiles = {
                        navigateTopLevel(
                            navController,
                            tabSwitch,
                            TopLevelDestination.HOME.ordinal,
                            TopLevelDestination.FILES
                        )
                    },
                    onOpenCategory = { navController.navigateOnce(Route.Search(it.name)) },
                    onOpenBackupSettings = {
                        navController.navigateOnce(
                            Route.SettingsSection(SettingsSectionType.BACKUP.name)
                        )
                    },
                    onOpenSecuritySettings = {
                        navController.navigateOnce(
                            Route.SettingsSection(SettingsSectionType.SECURITY.name)
                        )
                    }
                )
            }
        }
        composable<Route.Files> { entry ->
            val filesRoute = entry.toRoute<Route.Files>()
            val hiddenSessionId = filesRoute.hiddenSessionId
            GuardHiddenDestination(hiddenSessionId, session.value, { navController.popBackStackOnce() }) {
            UnderBottomBar {
                val isRoot = filesRoute.folderId == null
                FilesScreen(
                    focusFileId = filesRoute.focusFileId,
                    onOpenFolder = { navController.navigateOnce(Route.Files(it, hiddenSessionId = hiddenSessionId)) },
                    onOpenCrumb = { folderId ->
                        val route = Route.Files(folderId, hiddenSessionId = hiddenSessionId)
                        if (!navController.popBackStack(route, inclusive = false)) {
                            navController.navigateOnce(route)
                        }
                    },
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id).copy(hiddenSessionId = hiddenSessionId))
                    },
                    onOpenSearch = { folderId -> navController.navigateOnce(Route.Search(folderId = folderId, hiddenSessionId = hiddenSessionId)) },
                    onOpenHiddenFiles = {
                        val root = Route.Collection(CollectionType.HIDDEN.name)
                        if (hiddenSessionId == null || !navController.popBackStack(root, inclusive = false)) {
                            navController.navigateOnce(root)
                        }
                    },
                    onNewNote = { folderId ->
                        navController.navigateOnce(Route.NoteEditor(folderId = folderId, hiddenSessionId = hiddenSessionId))
                    },
                    onEditNote = { fileId, title ->
                        navController.navigateOnce(
                            Route.NoteEditor(fileId = fileId, title = title, hiddenSessionId = hiddenSessionId)
                        )
                    },
                    onBack = if (isRoot && hiddenSessionId == null) null else ({ navController.popBackStackOnce() }),
                    onReplaceFolder = { survivorId ->
                        navController.navigate(Route.Files(survivorId, hiddenSessionId = hiddenSessionId)) {
                            popUpTo(filesRoute) { inclusive = true }
                        }
                    }
                )
            }
            }
        }
        composable<Route.Gallery> {
            UnderBottomBar {
                val unfiledAlbumName = stringResource(Res.string.album_not_in_folder)
                val favoritesAlbumName = stringResource(Res.string.collection_favorites_title)
                val lovedImages = stringResource(Res.string.gallery_loved_images)
                val lovedVideos = stringResource(Res.string.gallery_loved_videos)
                val lovedAudio = stringResource(Res.string.gallery_loved_audio)
                GalleryScreen(
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id))
                    },
                    onOpenAlbum = { album ->
                        navController.navigateOnce(
                            Route.GalleryAlbum(
                                folderId = album.folderId,
                                title = when (album.favoriteCategory?.name) {
                                    "IMAGE" -> lovedImages
                                    "VIDEO" -> lovedVideos
                                    "AUDIO" -> lovedAudio
                                    else -> if (album.favorites) favoritesAlbumName else album.name ?: unfiledAlbumName
                                },
                                favorites = album.favorites,
                                favoriteCategory = album.favoriteCategory?.name
                            )
                        )
                    },
                    onOpenFolder = { folderId, fileId ->
                        navController.navigateOnce(Route.Files(folderId, fileId))
                    }
                )
            }
        }
        composable<Route.GalleryAlbum> {
            UnderBottomBar {
                GalleryScreen(
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id))
                    },
                    onOpenFolder = { folderId, fileId ->
                        navController.navigateOnce(Route.Files(folderId, fileId))
                    },
                    onBack = { navController.popBackStackOnce() }
                )
            }
        }
        composable<Route.Preview>(
            enterTransition = { NavigationTransitions.previewEnter() },
            exitTransition = { NavigationTransitions.fadeThroughExit() },
            popEnterTransition = { NavigationTransitions.fadeThroughEnter() },
            popExitTransition = { NavigationTransitions.previewExit() }
        ) { entry ->
            val hiddenSessionId = entry.toRoute<Route.Preview>().hiddenSessionId
            GuardHiddenDestination(hiddenSessionId, session.value, { navController.popBackStackOnce() }) {
                LocalPlatformScreens.current.Preview(
                    onBack = { navController.popBackStackOnce() },
                    onEditNote = { fileId, title ->
                        navController.navigateOnce(
                            Route.NoteEditor(fileId = fileId, title = title, hiddenSessionId = hiddenSessionId)
                        )
                    }
                )
            }
        }
        composable<Route.Transfers> {
            TransfersScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Search> { entry ->
            val hiddenSessionId = entry.toRoute<Route.Search>().hiddenSessionId
            GuardHiddenDestination(hiddenSessionId, session.value, { navController.popBackStackOnce() }) {
                SearchScreen(
                    onBack = { navController.popBackStackOnce() },
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id).copy(hiddenSessionId = hiddenSessionId))
                    },
                    onOpenFolder = { folderId, fileId ->
                        navController.navigateOnce(Route.Files(folderId, fileId, hiddenSessionId))
                    }
                )
            }
        }
        composable<Route.Collection> { entry ->
            val hiddenSessionId = entry.hiddenSessionId()
            GuardHiddenDestination(hiddenSessionId, session.value, { navController.popBackStackOnce() }) {
                CollectionScreen(
                    onBack = { navController.popBackStackOnce() },
                    onOpenFile = { id, sequence ->
                        navController.navigateOnce(sequence.routeFor(id).copy(hiddenSessionId = hiddenSessionId))
                    },
                    onOpenFolder = { navController.navigateOnce(Route.Files(it, hiddenSessionId = hiddenSessionId)) }
                )
            }
        }
        composable<Route.NoteEditor> { entry ->
            val hiddenSessionId = entry.toRoute<Route.NoteEditor>().hiddenSessionId
            GuardHiddenDestination(hiddenSessionId, session.value, { navController.popBackStackOnce() }) {
                NoteEditorScreen(onBack = { navController.popBackStackOnce() })
            }
        }
        composable<Route.Channels> {
            ChannelsScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Trash> {
            TrashScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Settings> {
            UnderBottomBar {
                SettingsScreen(
                    onBack = null,
                    onOpenSection = { section ->
                        navController.navigateOnce(Route.SettingsSection(section.name))
                    }
                )
            }
        }
        composable<Route.SettingsSection> { entry ->
            val route = entry.toRoute<Route.SettingsSection>()
            val section = SettingsSectionType.entries
                .firstOrNull { it.name == route.section }
                ?: SettingsSectionType.ACCOUNT
            SettingsSectionScreen(
                section = section,
                onOpenChannels = { navController.navigateOnce(Route.Channels) },
                onBack = { navController.popBackStackOnce() },
                onOpenExclusions = { navController.navigateOnce(Route.Exclusions) },
                onOpenProxy = { navController.navigateOnce(Route.Proxy) },
                onLoggedOut = {
                    navController.navigateOnce(Route.Onboarding) {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }
        composable<Route.Exclusions> {
            ExclusionsScreen(onBack = { navController.popBackStackOnce() })
        }
        composable<Route.Proxy> {
            ProxyScreen(onBack = { navController.popBackStackOnce() })
        }
    }
}

private data class HiddenRouteSession(val id: String, val authorization: HiddenFilesAuthorization)

private fun NavBackStackEntry.hiddenSessionId(): String? = when {
    destination.hasRoute(Route.Collection::class) ->
        if (toRoute<Route.Collection>().type == CollectionType.HIDDEN.name) id else null
    destination.hasRoute(Route.Files::class) -> toRoute<Route.Files>().hiddenSessionId
    destination.hasRoute(Route.Preview::class) -> toRoute<Route.Preview>().hiddenSessionId
    destination.hasRoute(Route.Search::class) -> toRoute<Route.Search>().hiddenSessionId
    destination.hasRoute(Route.NoteEditor::class) -> toRoute<Route.NoteEditor>().hiddenSessionId
    else -> null
}

@Composable
private fun GuardHiddenDestination(
    hiddenSessionId: String?,
    session: HiddenRouteSession?,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    if (hiddenSessionId == null) {
        content()
        return
    }

    // An outgoing hidden destination may still be composed during navigation.
    // Never show it after its session is no longer the active one.
    val authorization = session?.takeIf { it.id == hiddenSessionId }?.authorization ?: return
    val settingsRepository = koinInject<SettingsRepository>()
    val preferences by settingsRepository.preferences.collectAsStateWithLifecycle(initialValue = null)
    preferences?.let { prefs ->
        HiddenFilesGate(
            onBack = onBack,
            lockEnabled = prefs.hiddenFilesLockEnabled,
            timeoutMinutes = prefs.hiddenFilesLockTimeoutMinutes,
            authorization = authorization,
            content = content
        )
    }
}

private fun tabEnterFor(vertical: Boolean, forward: Boolean, rtl: Boolean) =
    if (vertical) NavigationTransitions.tabEnterVertical(forward)
    else NavigationTransitions.tabEnter(forward, rtl)

private fun tabExitFor(vertical: Boolean, forward: Boolean, rtl: Boolean) =
    if (vertical) NavigationTransitions.tabExitVertical(forward)
    else NavigationTransitions.tabExit(forward, rtl)
