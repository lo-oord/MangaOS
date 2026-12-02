package com.mangaos.app.presentation.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.LocalSnackbarHostState
import com.mangaos.app.core.ui.components.AppDialog
import com.mangaos.app.core.ui.components.EmptyState
import com.mangaos.app.core.ui.components.MangaCardItem
import com.mangaos.app.core.ui.components.MangaCollection
import com.mangaos.app.core.ui.components.SelectionActionButton
import com.mangaos.app.core.ui.components.SelectionBar
import com.mangaos.app.core.ui.components.TopBarSearchConnection
import com.mangaos.app.core.ui.selection.rememberSelectionState
import com.mangaos.app.core.util.appString
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.MangaViewMode
import com.mangaos.app.presentation.auth.AuthMode
import com.mangaos.app.presentation.common.GuestAccountCard
import com.mangaos.app.presentation.common.LocalGuestGate
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    viewMode: MangaViewMode,
    onMangaClick: (Manga) -> Unit,
    onBrowse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LibraryViewModel = viewModel()
    val works by viewModel.works.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val selection = rememberSelectionState()
    var confirmRemove by remember { mutableStateOf(false) }

    val snackbarHostState = LocalSnackbarHostState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guestGate = LocalGuestGate.current

    // A guest has nothing to list here, and the screen says why instead of showing an empty
    // library that looks like a bug.
    if (guestGate.isGuest) {
        GuestLibraryPanel(
            onCreate = { guestGate.start(AuthMode.SIGN_UP) },
            onSignIn = { guestGate.start(AuthMode.SIGN_IN) },
            modifier = modifier,
        )
        return
    }

    val visible = viewModel.visible(works, viewModel.query, progress, settings)
    val visibleIds = visible.map { it.key }

    // A search or filter change can hide selected works; the selection follows what is on screen
    // so a bulk action never reaches an item the reader can no longer see.
    LaunchedEffect(visibleIds) { selection.retain(visibleIds) }

    // The library filters in place from the top bar, so the shelves keep their exact scroll
    // position while the reader types.
    TopBarSearchConnection(
        placeholder = stringResource(R.string.search_library_placeholder),
        query = { viewModel.query },
        onQueryChange = viewModel::onQueryChange,
    )

    Column(modifier = modifier.fillMaxSize()) {
        when {
            works.isEmpty() -> EmptyState(
                icon = Icons.Outlined.CollectionsBookmark,
                title = stringResource(R.string.library_empty_title),
                actionLabel = stringResource(R.string.library_empty_action),
                onAction = onBrowse,
            )
            visible.isEmpty() -> EmptyState(
                icon = Icons.Outlined.SearchOff,
                title = stringResource(R.string.search_no_results),
            )
            else -> {
                Box(modifier = Modifier.weight(1f)) {
                    MangaCollection(
                        items = visible.map { manga -> MangaCardItem(manga, inLibrary = true) },
                        viewMode = viewMode,
                        onMangaClick = { manga ->
                            if (selection.active) selection.toggle(manga.key) else onMangaClick(manga)
                        },
                        onMangaLongClick = { manga ->
                            if (selection.active) selection.toggle(manga.key) else selection.start(manga.key)
                        },
                        gridState = gridState,
                        listState = listState,
                        selectedIds = selection.ids,
                    )
                }
                if (selection.active) {
                    SelectionBar(
                        selectedCount = selection.count,
                        allSelected = selection.allSelected(visibleIds),
                        onToggleSelectAll = {
                            if (selection.allSelected(visibleIds)) {
                                selection.clear()
                            } else {
                                selection.selectAll(visibleIds)
                            }
                        },
                        onClear = { selection.clear() },
                    ) {
                        SelectionActionButton(
                            icon = Icons.Outlined.BookmarkRemove,
                            labelRes = R.string.action_remove_from_library,
                            enabled = selection.count > 0,
                            onClick = { confirmRemove = true },
                        )
                    }
                }
            }
        }
    }

    if (confirmRemove) {
        val count = selection.count
        AppDialog(
            title = stringResource(R.string.library_remove_selected_title),
            message = appString(R.string.library_remove_selected_message, count),
            confirmLabel = stringResource(R.string.action_remove_from_library),
            dismissLabel = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                selection.targets(visibleIds).forEach(viewModel::remove)
                selection.clear()
                confirmRemove = false
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.library_removed))
                }
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

/**
 * The guest library: one glass card that explains the account requirement and offers the two
 * ways to satisfy it, in the same order as every other account prompt in the app.
 */
@Composable
private fun GuestLibraryPanel(
    onCreate: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.screen),
        verticalArrangement = Arrangement.Center,
    ) {
        GuestAccountCard(
            titleRes = R.string.guest_library_title,
            messageRes = R.string.guest_library_message,
            onCreate = onCreate,
            onSignIn = onSignIn,
        )
    }
}
