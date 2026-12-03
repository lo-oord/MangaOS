package com.mangaos.app.presentation.navigation

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.ui.components.AppDrawer
import com.mangaos.app.core.ui.components.AppDialog
import com.mangaos.app.core.ui.components.AppTopBar
import com.mangaos.app.core.ui.components.LocalTopBarSearch
import com.mangaos.app.core.ui.components.TopBarSearchController
import com.mangaos.app.core.ui.components.ViewModeToggle
import com.mangaos.app.core.util.findActivity
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.domain.model.AppSettings
import com.mangaos.app.domain.model.MangaViewMode
import com.mangaos.app.domain.model.UserProfile
import com.mangaos.app.presentation.settings.SettingsSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun MainScaffold(
    profile: UserProfile?,
    unreadNotifications: Int,
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val drawerDestination = DrawerDestination.fromRoute(currentRoute)
    val isDrawerRoot = drawerDestination != null

    val viewMode by ServiceLocator.settings.viewMode.collectAsStateWithLifecycle(
        initialValue = MangaViewMode.GRID,
    )
    val showsViewToggle = currentRoute in listOf(
        DrawerDestination.LATEST.route,
        DrawerDestination.MANGA.route,
        DrawerDestination.LIBRARY.route,
    )
    val appSettings by ServiceLocator.settings.appSettings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    var showExitDialog by remember { mutableStateOf(false) }
    var restoredDestination by remember { mutableStateOf(false) }
    val activity = LocalContext.current.findActivity()
    val pendingTarget by NavigationRequests.pending.collectAsStateWithLifecycle()
    // One search controller for the shell: whichever searchable screen is on top registers its
    // own query with the shared bar, and nothing about the query lives here.
    val search = remember { TopBarSearchController() }

    // A notification tap that started the app is applied once the main graph exists.
    LaunchedEffect(pendingTarget) {
        val target = pendingTarget ?: return@LaunchedEffect
        NavigationRequests.consume()
        target.notificationId?.let { ServiceLocator.notifications.markRead(it) }
        val route = if (target.local) {
            Routes.localDetail(target.sourceId, target.mangaId)
        } else {
            Routes.mangaDetail(target.sourceId, target.mangaId)
        }
        navController.navigate(route) { launchSingleTop = true }
    }

    LaunchedEffect(Unit) {
        val preferences = ServiceLocator.settings.appSettings.first()
        if (preferences.restoreLastScreen) {
            val saved = ServiceLocator.settings.lastDestination.first()
            if (saved != null && DrawerDestination.fromRoute(saved) != null && saved != currentRoute) {
                navController.navigate(saved) {
                    popUpTo(DrawerDestination.startRoute) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        restoredDestination = true
    }

    LaunchedEffect(currentRoute, restoredDestination) {
        if (restoredDestination && isDrawerRoot && currentRoute != null) {
            ServiceLocator.settings.setLastDestination(currentRoute)
        }
    }

    BackHandler(enabled = isDrawerRoot && appSettings.confirmExit) {
        showExitDialog = true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // A drawer never covers the whole screen: 84% wide, at most 360dp.
        val drawerWidth = minOf(maxWidth * 0.84f, 360.dp)

        ModalNavigationDrawer(
            drawerState = drawerState,
            // The side drawer belongs to the main tabs only. Inside a work's details the
            // gesture must scroll the page, never slide a menu over it.
            gesturesEnabled = isDrawerRoot,
            scrimColor = Color.Black.copy(alpha = 0.42f),
            drawerContent = {
                AppDrawer(
                    profile = profile,
                    unreadNotifications = unreadNotifications,
                    currentRoute = currentRoute,
                    modifier = Modifier.width(drawerWidth),
                    onNavigate = { target ->
                        scope.launch { drawerState.close() }
                        if (currentRoute != target.route) {
                            navController.navigate(target.route) {
                                popUpTo(DrawerDestination.startRoute) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onNotificationsClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.NOTIFICATIONS) { launchSingleTop = true }
                    },
                    onProfileClick = {
                        scope.launch { drawerState.close() }
                        navController.navigate(Routes.PROFILE) { launchSingleTop = true }
                    },
                )
            },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (currentRoute != Routes.MANGA_DETAIL && currentRoute != Routes.LOCAL_DETAIL &&
                    currentRoute?.startsWith("reader") != true
                ) {
                    AppTopBar(
                        title = topBarTitle(currentRoute),
                        navigationIcon = if (isDrawerRoot) Icons.Outlined.Menu else Icons.AutoMirrored.Outlined.ArrowBack,
                        navigationDescription = stringResource(
                            if (isDrawerRoot) R.string.cd_menu else R.string.cd_back,
                        ),
                        onNavigationClick = {
                            if (isDrawerRoot) {
                                scope.launch { drawerState.open() }
                            } else {
                                navController.popBackStack()
                            }
                        },
                        search = search,
                        actions = {
                            if (showsViewToggle) {
                                ViewModeToggle(
                                    viewMode = viewMode,
                                    onToggle = {
                                        scope.launch {
                                            ServiceLocator.settings.setViewMode(viewMode.toggled())
                                        }
                                    },
                                )
                            }
                        },
                    )
                }
                CompositionLocalProvider(LocalTopBarSearch provides search) {
                    MainNavHost(
                        navController = navController,
                        viewMode = viewMode,
                        reduceMotion = appSettings.reduceMotion,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (showExitDialog) {
        AppDialog(
            title = stringResource(R.string.exit_confirm_title),
            message = stringResource(R.string.exit_confirm_message),
            confirmLabel = stringResource(R.string.action_exit),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = {
                showExitDialog = false
                activity?.finish()
            },
            onDismiss = { showExitDialog = false },
        )
    }
}

@Composable
private fun topBarTitle(route: String?): String = when (route) {
    Routes.NOTIFICATIONS -> stringResource(R.string.notifications_title)
    Routes.PROFILE -> stringResource(R.string.profile_screen_title)
    Routes.DEVICES -> stringResource(R.string.devices_title)
    Routes.PRIVACY -> stringResource(R.string.about_privacy)
    Routes.TERMS -> stringResource(R.string.about_terms)
    else -> SettingsSection.fromRoute(route)?.let { stringResource(it.titleRes) }
        ?: DrawerDestination.fromRoute(route)?.let { stringResource(it.labelRes) }.orEmpty()
}

@Composable
private fun MainNavHost(
    navController: NavHostController,
    viewMode: MangaViewMode,
    reduceMotion: Boolean,
    modifier: Modifier,
) {
    val navScope = rememberCoroutineScope()
    // One duration for forward and back, taken from the shared motion scale. The slide is a
    // sixteenth of the screen: enough to show the direction, short enough to never feel laggy.
    val enterMillis = MangaMotion.duration(MangaMotion.Standard, reduceMotion)
    val exitMillis = MangaMotion.duration(MangaMotion.Fast, reduceMotion)
    androidx.navigation.compose.NavHost(
        navController = navController,
        startDestination = DrawerDestination.startRoute,
        modifier = modifier,
        enterTransition = {
            fadeIn(androidx.compose.animation.core.tween(enterMillis, easing = MangaMotion.Easing)) +
                slideInHorizontally(
                    animationSpec = androidx.compose.animation.core.tween(enterMillis, easing = MangaMotion.Easing),
                ) { it / 16 }
        },
        exitTransition = { fadeOut(androidx.compose.animation.core.tween(exitMillis)) },
        popEnterTransition = {
            fadeIn(androidx.compose.animation.core.tween(enterMillis, easing = MangaMotion.Easing)) +
                slideInHorizontally(
                    animationSpec = androidx.compose.animation.core.tween(enterMillis, easing = MangaMotion.Easing),
                ) { -it / 16 }
        },
        popExitTransition = { fadeOut(androidx.compose.animation.core.tween(exitMillis)) },
    ) {
        composable(DrawerDestination.LATEST.route) {
            com.mangaos.app.presentation.latest.LatestScreen(
                viewMode = viewMode,
                onMangaClick = { navController.navigate(Routes.mangaDetail(it.sourceId, it.id)) },
                onOpenSources = { navController.navigate(DrawerDestination.SOURCES.route) },
            )
        }
        composable(DrawerDestination.MANGA.route) {
            com.mangaos.app.presentation.manga.MangaListScreen(
                viewMode = viewMode,
                onMangaClick = { navController.navigate(Routes.mangaDetail(it.sourceId, it.id)) },
                onOpenSources = { navController.navigate(DrawerDestination.SOURCES.route) },
            )
        }
        composable(DrawerDestination.LIBRARY.route) {
            com.mangaos.app.presentation.library.LibraryScreen(
                viewMode = viewMode,
                onMangaClick = { navController.navigate(Routes.mangaDetail(it.sourceId, it.id)) },
                onBrowse = {
                    navController.navigate(DrawerDestination.MANGA.route) {
                        popUpTo(DrawerDestination.startRoute) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        composable(DrawerDestination.SOURCES.route) {
            com.mangaos.app.presentation.sources.SourcesScreen(
                onOpenSource = { source ->
                    navScope.launch { ServiceLocator.settings.setLatestSourceId(source.id) }
                    navController.navigate(DrawerDestination.LATEST.route) {
                        popUpTo(DrawerDestination.startRoute) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        composable(DrawerDestination.DOWNLOADS.route) {
            com.mangaos.app.presentation.downloads.DownloadsScreen(
                onOpenWork = { sourceId, mangaId ->
                    navController.navigate(Routes.localDetail(sourceId, mangaId)) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(DrawerDestination.STORAGE.route) {
            com.mangaos.app.presentation.storage.LocalStorageScreen(
                viewMode = viewMode,
                onOpenWork = { manga ->
                    navController.navigate(Routes.localDetail(manga.sourceId, manga.id)) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(DrawerDestination.SETTINGS.route) {
            com.mangaos.app.presentation.settings.SettingsScreen(
                onOpenSection = { section -> navController.navigate(section.route) },
            )
        }
        SettingsSection.entries.forEach { section ->
            composable(section.route) {
                com.mangaos.app.presentation.settings.SettingsDetailScreen(
                    section = section,
                    onOpenDownloads = {
                        navController.navigate(DrawerDestination.DOWNLOADS.route) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }
        composable(DrawerDestination.ABOUT.route) {
            com.mangaos.app.presentation.about.AboutScreen(
                onPrivacy = { navController.navigate(Routes.PRIVACY) },
                onTerms = { navController.navigate(Routes.TERMS) },
            )
        }
        composable(Routes.NOTIFICATIONS) {
            com.mangaos.app.presentation.notifications.NotificationsScreen(
                onOpenWork = { notification ->
                    val sourceId = notification.sourceId
                    val mangaId = notification.mangaId
                    if (sourceId != null && mangaId != null) {
                        navController.navigate(Routes.mangaDetail(sourceId, mangaId)) {
                            launchSingleTop = true
                        }
                    }
                },
            )
        }
        composable(Routes.PROFILE) {
            com.mangaos.app.presentation.profile.ProfileScreen(
                onOpenDevices = { navController.navigate(Routes.DEVICES) { launchSingleTop = true } },
            )
        }
        composable(Routes.DEVICES) {
            com.mangaos.app.presentation.devices.DevicesScreen()
        }
        composable(Routes.PRIVACY) {
            com.mangaos.app.presentation.about.LegalPlaceholderScreen()
        }
        composable(Routes.TERMS) {
            com.mangaos.app.presentation.about.LegalPlaceholderScreen()
        }
        composable(
            route = Routes.READER,
            arguments = listOf(
                navArgument(Routes.ARG_SOURCE_ID) { type = NavType.StringType },
                navArgument(Routes.ARG_MANGA_ID) { type = NavType.StringType },
                navArgument(Routes.ARG_CHAPTER_ID) { type = NavType.StringType },
            ),
        ) { entry ->
            val sourceId = Uri.decode(entry.arguments?.getString(Routes.ARG_SOURCE_ID).orEmpty())
            val mangaId = Uri.decode(entry.arguments?.getString(Routes.ARG_MANGA_ID).orEmpty())
            val chapterId = Uri.decode(entry.arguments?.getString(Routes.ARG_CHAPTER_ID).orEmpty())
            com.mangaos.app.presentation.reader.ReaderScreen(
                sourceId = sourceId,
                mangaId = mangaId,
                chapterId = chapterId,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(Routes.READER_SETTINGS) },
            )
        }
        composable(Routes.READER_SETTINGS) {
            com.mangaos.app.presentation.reader.ReaderSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.LOCAL_DETAIL,
            arguments = listOf(
                navArgument(Routes.ARG_SOURCE_ID) { type = NavType.StringType },
                navArgument(Routes.ARG_MANGA_ID) { type = NavType.StringType },
            ),
        ) { entry ->
            val sourceId = Uri.decode(entry.arguments?.getString(Routes.ARG_SOURCE_ID).orEmpty())
            val mangaId = Uri.decode(entry.arguments?.getString(Routes.ARG_MANGA_ID).orEmpty())
            com.mangaos.app.presentation.storage.LocalWorkDetailScreen(
                sourceId = sourceId,
                mangaId = mangaId,
                onBack = { navController.popBackStack() },
                onOpenChapter = { chapter ->
                    navController.navigate(Routes.reader(sourceId, mangaId, chapter.id))
                },
            )
        }
        composable(
            route = Routes.MANGA_DETAIL,
            arguments = listOf(
                navArgument(Routes.ARG_SOURCE_ID) { type = NavType.StringType },
                navArgument(Routes.ARG_MANGA_ID) { type = NavType.StringType },
            ),
        ) { entry ->
            val sourceId = Uri.decode(entry.arguments?.getString(Routes.ARG_SOURCE_ID).orEmpty())
            val mangaId = Uri.decode(entry.arguments?.getString(Routes.ARG_MANGA_ID).orEmpty())
            com.mangaos.app.presentation.detail.MangaDetailScreen(
                sourceId = sourceId,
                mangaId = mangaId,
                onBack = { navController.popBackStack() },
                onOpenSources = { navController.navigate(DrawerDestination.SOURCES.route) },
                onOpenChapter = { chapter ->
                    navController.navigate(Routes.reader(sourceId, mangaId, chapter.id))
                },
            )
        }
    }
}
