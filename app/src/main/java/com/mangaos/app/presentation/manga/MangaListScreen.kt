package com.mangaos.app.presentation.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.LocalReduceMotion
import com.mangaos.app.core.ui.LocalSnackbarHostState
import com.mangaos.app.core.ui.UiState
import com.mangaos.app.core.ui.components.AppBottomSheet
import com.mangaos.app.core.ui.components.EmptyState
import com.mangaos.app.core.ui.components.ErrorState
import com.mangaos.app.core.ui.components.MangaCardItem
import com.mangaos.app.core.ui.components.MangaCollection
import com.mangaos.app.core.ui.components.MangaGridSkeleton
import com.mangaos.app.core.ui.components.MangaListSkeleton
import com.mangaos.app.core.ui.components.SelectionActionButton
import com.mangaos.app.core.ui.components.SelectionBar
import com.mangaos.app.core.ui.components.TopBarSearchConnection
import com.mangaos.app.core.ui.selection.rememberSelectionState
import com.mangaos.app.core.util.SearchText
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.MangaViewMode
import com.mangaos.app.sources.core.SourceFilterOptions
import com.mangaos.app.sources.core.SourceFilters
import com.mangaos.app.presentation.common.GuestNeed
import com.mangaos.app.presentation.common.LocalGuestGate
import com.mangaos.app.presentation.common.SourcePickerSheet
import kotlinx.coroutines.launch

@Composable
fun MangaListScreen(
    viewMode: MangaViewMode,
    onMangaClick: (Manga) -> Unit,
    onOpenSources: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: MangaListViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val libraryIds by ServiceLocator.library.ids.collectAsStateWithLifecycle()
    val sources by ServiceLocator.sources.enabledSources.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()

    // Only the yes/no answer is read: typing recomposes the field, not every card in the results.
    val searchActive by remember { derivedStateOf { viewModel.query.isNotBlank() } }
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val filterOptions by viewModel.filterOptions.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current

    val selection = rememberSelectionState()
    val snackbarHostState = LocalSnackbarHostState.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guestGate = LocalGuestGate.current

    // Explore browses one source at a time when one is chosen from its selector; with no choice
    // it keeps showing the merged catalogue of every enabled source.
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    var showSourcePicker by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    val chosenSourceName = remember(sources, sourceFilter) {
        sources.firstOrNull { it.id == sourceFilter }?.name
    }
    val activeFilterCount = listOf(filters.sort, filters.status).count { it != null } + filters.tags.size

    val visibleMangas = when (val current = state) {
        is UiState.Content -> current.data
        else -> emptyList()
    }
    val visibleIds = visibleMangas.map { it.key }
    // A new query or source can replace the results; the selection follows the visible list.
    LaunchedEffect(visibleIds) { selection.retain(visibleIds) }

    fun save(chosen: List<Manga>, add: Boolean) {
        if (guestGate.isGuest) {
            // Saved works live on the account, so a guest is asked for one first.
            guestGate.require(GuestNeed.LIBRARY)
            return
        }
        chosen.forEach { manga ->
            val saved = manga.key in libraryIds
            if (add && !saved) ServiceLocator.library.add(manga)
            if (!add && saved) ServiceLocator.library.remove(manga.key)
        }
        selection.clear()
        scope.launch {
            snackbarHostState.showSnackbar(
                context.getString(if (add) R.string.library_added else R.string.library_removed),
            )
        }
    }

    // Searching this catalogue belongs to the top bar: the title turns into the field in place,
    // the results and their scroll position stay exactly as they were.
    TopBarSearchConnection(
        placeholder = stringResource(R.string.search_manga_placeholder),
        query = { viewModel.query },
        onQueryChange = viewModel::onQueryChange,
    )

    Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        // One permanent filter entry point, so filters are reachable without a search, followed
        // by the active chips that can be cleared one by one.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            AssistChip(
                onClick = { showFilters = true },
                label = {
                    Text(
                        text = if (activeFilterCount > 0) {
                            stringResource(R.string.explore_filter_count, activeFilterCount)
                        } else {
                            stringResource(R.string.explore_filter_button)
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
        val chipDuration = MangaMotion.duration(MangaMotion.Standard, reduceMotion)
        AnimatedVisibility(
            visible = searchActive && !filterOptions.isEmpty,
            enter = fadeIn(tween(chipDuration, easing = MangaMotion.Easing)) +
                expandVertically(tween<IntSize>(chipDuration, easing = MangaMotion.Easing)),
            exit = fadeOut(tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion))) +
                shrinkVertically(tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion))),
        ) {
            SearchFilterRow(
                filters = filters,
                options = filterOptions,
                onSortChange = viewModel::onSortChange,
                onStatusChange = viewModel::onStatusChange,
                onTagChange = viewModel::onTagChange,
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            when (val current = state) {
                UiState.Loading -> if (viewMode == MangaViewMode.GRID) {
                    MangaGridSkeleton()
                } else {
                    MangaListSkeleton()
                }
                UiState.Empty -> EmptyState(
                    icon = if (sources.isEmpty()) Icons.Outlined.Extension else Icons.Outlined.MenuBook,
                    title = stringResource(
                        if (sources.isEmpty()) R.string.state_no_source_title else R.string.state_empty_title,
                    ),
                    actionLabel = if (sources.isEmpty()) stringResource(R.string.state_no_source_action) else null,
                    onAction = if (sources.isEmpty()) onOpenSources else null,
                )
                is UiState.Error -> EmptyState(
                    icon = Icons.Outlined.MenuBook,
                    title = stringResource(R.string.state_source_unavailable),
                    actionLabel = stringResource(R.string.state_error_retry),
                    onAction = viewModel::load,
                )
                is UiState.Content -> {
                    val all = current.data
                    val visible = if (sourceFilter == null) all else all.filter { it.sourceId == sourceFilter }
                    if (visible.isEmpty()) {
                        EmptyState(
                            icon = Icons.Outlined.SearchOff,
                            title = stringResource(R.string.search_no_results),
                            actionLabel = stringResource(R.string.search_clear),
                            onAction = { viewModel.onQueryChange("") },
                        )
                    } else {
                        MangaCollection(
                            items = visible.map { manga ->
                                MangaCardItem(manga, inLibrary = manga.key in libraryIds)
                            },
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
                }
            }
        }

        if (selection.active) {
            val chosen = visibleMangas.filter { selection.contains(it.key) }
            SelectionBar(
                selectedCount = selection.count,
                allSelected = selection.allSelected(visibleIds),
                onToggleSelectAll = {
                    if (selection.allSelected(visibleIds)) selection.clear()
                    else selection.selectAll(visibleIds)
                },
                onClear = { selection.clear() },
            ) {
                SelectionActionButton(
                    icon = Icons.Outlined.BookmarkAdd,
                    labelRes = R.string.action_add_to_library,
                    enabled = chosen.any { it.key !in libraryIds },
                    onClick = { save(chosen, add = true) },
                )
                SelectionActionButton(
                    icon = Icons.Outlined.BookmarkRemove,
                    labelRes = R.string.action_remove_from_library,
                    enabled = chosen.any { it.key in libraryIds },
                    onClick = { save(chosen, add = false) },
                )
            }
        }
    }

        // A compact source pill in the lower reading corner: choosing a server opens a short
        // sheet over this page instead of a full screen, and it never crowds the search field.
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Spacing.screen, bottom = Spacing.md)
                .clickable { showSourcePicker = true },
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Extension,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(Spacing.xs))
                Text(
                    text = chosenSourceName ?: stringResource(R.string.explore_source_all),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp),
                )
                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = stringResource(R.string.explore_source_selector_cd),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    if (showSourcePicker) {
        SourcePickerSheet(
            sources = sources,
            selectedId = sourceFilter,
            onSelect = { id ->
                sourceFilter = id
                showSourcePicker = false
            },
            onSelectAll = {
                sourceFilter = null
                showSourcePicker = false
            },
            onManage = {
                showSourcePicker = false
                onOpenSources()
            },
            onDismiss = { showSourcePicker = false },
        )
    }

    if (showFilters) {
        ExploreFilterSheet(
            filters = filters,
            options = filterOptions,
            onSortChange = viewModel::onSortChange,
            onStatusChange = viewModel::onStatusChange,
            onTagChange = viewModel::onTagChange,
            onDismiss = { showFilters = false },
        )
    }
}

/**
 * The filter sheet: the same three narrowings the source understands, grouped and scrollable,
 * with one reset action and one apply action instead of a row of chips that runs off screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExploreFilterSheet(
    filters: SourceFilters,
    options: SourceFilterOptions,
    onSortChange: (String?) -> Unit,
    onStatusChange: (String?) -> Unit,
    onTagChange: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val all = stringResource(R.string.search_filter_all)
    AppBottomSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.explore_filter_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            FilterGroup(title = stringResource(R.string.search_filter_sort)) {
                FilterOption(label = all, selected = filters.sort == null) { onSortChange(null) }
                FilterOption(
                    label = stringResource(R.string.search_sort_views),
                    selected = filters.sort == "views",
                ) { onSortChange("views") }
                FilterOption(
                    label = stringResource(R.string.search_sort_latest),
                    selected = filters.sort == "latest",
                ) { onSortChange("latest") }
                FilterOption(
                    label = stringResource(R.string.search_sort_rating),
                    selected = filters.sort == "rating",
                ) { onSortChange("rating") }
                FilterOption(
                    label = stringResource(R.string.search_sort_added),
                    selected = filters.sort == "created_at",
                ) { onSortChange("created_at") }
            }
            FilterGroup(title = stringResource(R.string.search_filter_status)) {
                FilterOption(label = all, selected = filters.status == null) { onStatusChange(null) }
                FilterOption(
                    label = stringResource(R.string.status_ongoing),
                    selected = filters.status == "ongoing",
                ) { onStatusChange("ongoing") }
                FilterOption(
                    label = stringResource(R.string.status_completed),
                    selected = filters.status == "completed",
                ) { onStatusChange("completed") }
            }
            if (options.tags.isNotEmpty()) {
                FilterGroup(title = stringResource(R.string.search_filter_genre)) {
                    FilterOption(label = all, selected = filters.tags.isEmpty()) { onTagChange(null) }
                    options.tags.take(MangaFilters.MAX_TAGS).forEach { tag ->
                        FilterOption(
                            label = tag,
                            selected = tag in filters.tags,
                        ) { onTagChange(tag) }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = {
                        onSortChange(null)
                        onStatusChange(null)
                        onTagChange(null)
                    },
                ) {
                    Text(stringResource(R.string.explore_filter_reset))
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.explore_filter_apply),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.xs),
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        content()
    }
}

@Composable
private fun FilterOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(50),
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
    )
}

/**
 * The three narrowings the source itself understands: sort, state and one genre. Each chip shows
 * the active value, and picking the same value again clears it, so the row is never a dead end.
 */
@Composable
private fun SearchFilterRow(
    filters: SourceFilters,
    options: SourceFilterOptions,
    onSortChange: (String?) -> Unit,
    onStatusChange: (String?) -> Unit,
    onTagChange: (String?) -> Unit,
) {
    val all = stringResource(R.string.search_filter_all)
    val reduceMotion = LocalReduceMotion.current
    val hasFilter = filters.sort != null || filters.status != null || filters.tags.isNotEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterMenu(
            label = when (filters.sort) {
                "views" -> stringResource(R.string.search_sort_views)
                "latest" -> stringResource(R.string.search_sort_latest)
                "rating" -> stringResource(R.string.search_sort_rating)
                "created_at" -> stringResource(R.string.search_sort_added)
                else -> stringResource(R.string.search_filter_sort)
            },
            icon = Icons.Outlined.Sort,
            active = filters.sort != null,
            options = listOf<Pair<String?, String>>(
                null to all,
                "views" to stringResource(R.string.search_sort_views),
                "latest" to stringResource(R.string.search_sort_latest),
                "rating" to stringResource(R.string.search_sort_rating),
                "created_at" to stringResource(R.string.search_sort_added),
            ),
            onSelect = onSortChange,
        )
        FilterMenu(
            label = when (filters.status) {
                "ongoing" -> stringResource(R.string.status_ongoing)
                "completed" -> stringResource(R.string.status_completed)
                else -> stringResource(R.string.search_filter_status)
            },
            icon = Icons.Outlined.FilterList,
            active = filters.status != null,
            options = listOf<Pair<String?, String>>(
                null to all,
                "ongoing" to stringResource(R.string.status_ongoing),
                "completed" to stringResource(R.string.status_completed),
            ),
            onSelect = onStatusChange,
        )
        FilterMenu(
            label = filters.tags.firstOrNull() ?: stringResource(R.string.search_filter_genre),
            icon = Icons.Outlined.Category,
            active = filters.tags.isNotEmpty(),
            // The endpoint can return hundreds of tags; the menu stays usable by showing the
            // first screenful of them instead of a list nobody can scroll through.
            options = listOf<Pair<String?, String>>(null to all) +
                options.tags.take(MangaFilters.MAX_TAGS).map { it to it },
            onSelect = onTagChange,
        )
        // One tap back to the unfiltered results, and only while something is actually
        // filtering them; a permanently visible reset button would be a dead control.
        AnimatedVisibility(
            visible = hasFilter,
            enter = fadeIn(tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion))) +
                expandVertically(tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion))),
            exit = fadeOut(tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion))) +
                shrinkVertically(tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion))),
        ) {
            AssistChip(
                onClick = {
                    onSortChange(null)
                    onStatusChange(null)
                    onTagChange(null)
                },
                label = {
                    Text(
                        text = stringResource(R.string.search_filter_clear),
                        maxLines = 1,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun FilterMenu(
    label: String,
    icon: ImageVector,
    active: Boolean,
    options: List<Pair<String?, String>>,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = active,
            onClick = { expanded = true },
            leadingIcon = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Outlined.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            modifier = Modifier.animateContentSize(),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

private object MangaFilters {
    const val MAX_TAGS = 60
}

internal fun filterByQuery(mangas: List<Manga>, query: String): List<Manga> {
    if (SearchText.normalize(query).isEmpty()) return mangas
    return mangas.filter { manga ->
        SearchText.matches(manga.title, query) ||
            SearchText.matches(manga.altTitle, query) ||
            SearchText.matches(manga.author, query)
    }
}
