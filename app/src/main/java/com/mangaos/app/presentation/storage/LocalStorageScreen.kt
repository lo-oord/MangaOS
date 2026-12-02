package com.mangaos.app.presentation.storage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.mangaos.app.core.ui.selection.rememberSelectionState
import com.mangaos.app.core.util.appString
import com.mangaos.app.core.util.formatBytes
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.MangaViewMode
import kotlinx.coroutines.launch

/**
 * The offline library: one card per work, however many chapters it holds. It draws the shared
 * manga collection, so its covers, facts, spacing and Grid/List behaviour match every catalogue.
 *
 * Its selection deletes local chapter files only: the work stays in the library, its reading
 * history stays intact, and nothing about the source is touched.
 */
@Composable
fun LocalStorageScreen(
    viewMode: MangaViewMode,
    onOpenWork: (Manga) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LocalStorageViewModel = viewModel()
    val works by viewModel.works.collectAsStateWithLifecycle()
    val libraryIds by ServiceLocator.library.ids.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val selection = rememberSelectionState()
    val snackbar = LocalSnackbarHostState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf(false) }

    // The stored cover and the downloaded chapter count are the only offline-only facts; the
    // cards themselves stay the same component used online.
    val mangas = remember(works) {
        works.map { work ->
            work.manga.copy(
                coverUrl = work.coverModel,
                latestChapter = work.latestChapterNumber,
            )
        }
    }
    val chapterCounts = remember(works) { works.associate { it.manga.key to it.chapters.size } }
    val visibleIds = remember(mangas) { mangas.map { it.key } }

    // A deleted work leaves the list; the selection follows what is still on the device.
    LaunchedEffect(visibleIds) { selection.retain(visibleIds) }

    if (works.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.SdStorage,
            title = stringResource(R.string.storage_empty_title),
            modifier = modifier,
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(
                    R.string.storage_summary,
                    works.size,
                    formatBytes(works.sumOf { it.sizeBytes }),
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            MangaCollection(
                items = mangas.map { manga ->
                    MangaCardItem(manga, inLibrary = manga.key in libraryIds)
                },
                viewMode = viewMode,
                onMangaClick = { manga ->
                    if (selection.active) selection.toggle(manga.key) else onOpenWork(manga)
                },
                onMangaLongClick = { manga ->
                    if (selection.active) selection.toggle(manga.key) else selection.start(manga.key)
                },
                gridState = gridState,
                listState = listState,
                selectedIds = selection.ids,
                caption = { manga ->
                    Text(
                        text = stringResource(
                            R.string.storage_chapter_count,
                            chapterCounts[manga.key] ?: 0,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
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
                    icon = Icons.Outlined.DeleteOutline,
                    labelRes = R.string.action_delete_selected,
                    enabled = selection.count > 0,
                    onClick = { pendingDelete = true },
                )
            }
        }
    }

    if (pendingDelete) {
        val count = selection.count
        val chosenKeys = selection.ids
        AppDialog(
            title = stringResource(R.string.storage_delete_selected_title),
            message = appString(R.string.storage_delete_selected_message, count),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                val deleted = viewModel.deleteWorks(chosenKeys)
                pendingDelete = false
                selection.clear()
                scope.launch {
                    snackbar.showSnackbar(
                        context.getString(
                            if (deleted) R.string.storage_deleted else R.string.storage_delete_blocked,
                        ),
                    )
                }
            },
            onDismiss = { pendingDelete = false },
        )
    }
}
