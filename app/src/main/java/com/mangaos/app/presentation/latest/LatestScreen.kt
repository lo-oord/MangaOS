package com.mangaos.app.presentation.latest

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.components.ChapterBadge
import com.mangaos.app.core.ui.components.EmptyState
import com.mangaos.app.core.ui.components.ErrorState
import com.mangaos.app.core.ui.components.HeroCarousel
import com.mangaos.app.core.ui.components.MangaCardItem
import com.mangaos.app.core.ui.components.MangaCollection
import com.mangaos.app.core.ui.components.MangaGridCard
import com.mangaos.app.core.ui.components.MangaGridSkeleton
import com.mangaos.app.core.ui.components.MangaListSkeleton
import com.mangaos.app.core.ui.components.SectionHeader
import com.mangaos.app.core.ui.components.TopBarSearchConnection
import com.mangaos.app.core.ui.components.mangaGridColumns
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.domain.model.AppSettings
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.MangaViewMode
import com.mangaos.app.domain.model.SourceFailure
import kotlinx.coroutines.flow.distinctUntilChanged

/** The five quick orders offered above the home feed. */
private enum class HomeFilter(@StringRes val labelRes: Int) {
    ALL(R.string.home_filter_all),
    POPULAR(R.string.home_filter_popular),
    TOP_RATED(R.string.home_filter_top_rated),
    NEWEST(R.string.home_filter_newest),
    UPDATED(R.string.home_filter_updated),
}

/**
 * The home feed: hero, quick orders, reading rail, ranked rails and the full catalogue.
 *
 * Every part is built from the feed already on screen — nothing here fetches a second time, so
 * opening the app costs exactly the requests it always did. The hero is the first element, the
 * rails reuse the same cards as the grid, and switching an order only re-sorts the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LatestScreen(
    viewMode: MangaViewMode,
    onMangaClick: (Manga) -> Unit,
    onOpenSources: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val viewModel: LatestViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val appSettings by ServiceLocator.settings.appSettings.collectAsStateWithLifecycle(
        initialValue = AppSettings(),
    )
    val libraryIds by ServiceLocator.library.ids.collectAsStateWithLifecycle()
    val libraryWorks by ServiceLocator.library.works.collectAsStateWithLifecycle()
    val readingProgress by ServiceLocator.library.progress.collectAsStateWithLifecycle()

    var filterIndex by rememberSaveable { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val filter = HomeFilter.entries[filterIndex]

    // The refresh spinner is owned here: it starts on the gesture and ends when the feed settles,
    // so a failed refresh never leaves a spinner on screen forever.
    LaunchedEffect(state) {
        if (state !is LatestUiState.Loading) refreshing = false
    }

    LaunchedEffect(Unit) {
        if (appSettings.autoRefreshOnOpen) viewModel.refreshIfStale()
    }

    val searchActive by remember { derivedStateOf { viewModel.query.isNotBlank() } }

    // Pagination only runs for the plain feed; search results page themselves.
    LaunchedEffect(viewMode) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }.distinctUntilChanged().collect { lastIndex ->
            if (searchActive) return@collect
            val current = viewModel.state.value as? LatestUiState.Content ?: return@collect
            if (lastIndex >= gridState.layoutInfo.totalItemsCount - 4) viewModel.loadMore()
        }
    }

    TopBarSearchConnection(
        placeholder = stringResource(R.string.search_latest),
        query = { viewModel.query },
        onQueryChange = viewModel::onQueryChange,
    )

    Box(modifier = modifier.fillMaxWidth()) {
        if (searchActive) {
            SearchBody(
                searchState = searchState,
                viewMode = viewMode,
                gridState = gridState,
                listState = listState,
                onMangaClick = onMangaClick,
                onRetry = viewModel::retry,
                onClearSearch = { viewModel.onQueryChange("") },
            )
        } else {
            when (val current = state) {
                LatestUiState.Loading -> if (viewMode == MangaViewMode.GRID) {
                    MangaGridSkeleton()
                } else {
                    MangaListSkeleton()
                }
                LatestUiState.NoSources -> EmptyState(
                    icon = Icons.Outlined.Extension,
                    title = stringResource(R.string.state_no_source_title),
                    actionLabel = stringResource(R.string.state_no_source_action),
                    onAction = onOpenSources,
                )
                LatestUiState.Empty -> EmptyState(
                    icon = Icons.Outlined.SearchOff,
                    title = stringResource(R.string.state_empty_title),
                    actionLabel = stringResource(R.string.state_error_retry),
                    onAction = viewModel::retry,
                )
                is LatestUiState.Error -> when (current.failure) {
                    SourceFailure.OFFLINE, SourceFailure.NETWORK -> ErrorState(
                        onRetry = viewModel::retry,
                        offline = current.failure == SourceFailure.OFFLINE,
                    )
                    else -> EmptyState(
                        icon = Icons.Outlined.CloudOff,
                        title = stringResource(R.string.state_source_unavailable),
                        actionLabel = stringResource(R.string.state_error_retry),
                        onAction = viewModel::retry,
                    )
                }
                is LatestUiState.Content -> {
                    if (viewMode == MangaViewMode.LIST) {
                        // The list layout keeps the classic vertical feed; the home sections are
                        // a grid experience and would break the rhythm of a row list.
                        MangaCollection(
                            items = current.mangas.map { manga -> cardFor(manga, libraryIds) },
                            viewMode = MangaViewMode.LIST,
                            onMangaClick = onMangaClick,
                            listState = listState,
                            footer = { FeedFooter(content = current, onRetry = viewModel::retryNextPage) },
                        )
                    } else {
                        PullToRefreshBox(
                            isRefreshing = refreshing,
                            onRefresh = {
                                refreshing = true
                                viewModel.retry()
                            },
                        ) {
                            HomeContent(
                                content = current,
                                filter = filter,
                                onFilterChange = { filterIndex = it.ordinal },
                                libraryIds = libraryIds,
                                libraryWorks = libraryWorks,
                                readingProgressKeys = readingProgress.keys,
                                onMangaClick = onMangaClick,
                                onToggleLibrary = { manga -> ServiceLocator.library.toggle(manga) },
                                gridState = gridState,
                                onLoadMore = viewModel::loadMore,
                                onRetryNextPage = viewModel::retryNextPage,
                                onOpenSources = onOpenSources,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeContent(
    content: LatestUiState.Content,
    filter: HomeFilter,
    onFilterChange: (HomeFilter) -> Unit,
    libraryIds: Set<String>,
    libraryWorks: List<Manga>,
    readingProgressKeys: Set<String>,
    onMangaClick: (Manga) -> Unit,
    onToggleLibrary: (Manga) -> Unit,
    gridState: LazyGridState,
    onLoadMore: () -> Unit,
    onRetryNextPage: () -> Unit,
    onOpenSources: () -> Unit,
) {
    val feed = content.mangas
    val ordered = remember(feed, filter) { feed.orderedBy(filter) }
    val hero = remember(ordered) { ordered.take(5) }
    val reading = remember(libraryWorks, readingProgressKeys) {
        libraryWorks.filter { it.key in readingProgressKeys }.take(12)
    }
    val updated = remember(feed) { feed.sortedByDescending { it.updatedAt ?: Long.MIN_VALUE }.take(12) }
    val rated = remember(feed) {
        feed.filter { (it.rating ?: 0.0) > 0.0 }.sortedByDescending { it.rating }.take(12)
    }
    val newest = remember(feed) { feed.reversed().take(12) }

    LazyVerticalGrid(
        columns = mangaGridColumns(),
        state = gridState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = Spacing.screen,
            end = Spacing.screen,
            top = Spacing.sm,
            bottom = Spacing.xxl,
        ),
        horizontalArrangement = Arrangement.spacedBy(com.mangaos.app.core.ui.components.MangaCards.gridGap),
        verticalArrangement = Arrangement.spacedBy(com.mangaos.app.core.ui.components.MangaCards.rowGap),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            HeroCarousel(
                mangas = hero,
                libraryIds = libraryIds,
                onOpen = onMangaClick,
                onToggleLibrary = onToggleLibrary,
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FilterRow(selected = filter, onSelect = onFilterChange)
        }

        if (reading.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                RailSection(
                    title = stringResource(R.string.home_section_continue),
                    mangas = reading,
                    onMangaClick = onMangaClick,
                )
            }
        }

        if (updated.size > 3) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                RailSection(
                    title = stringResource(R.string.home_section_updated),
                    mangas = updated,
                    onMangaClick = onMangaClick,
                    onSeeAll = { onFilterChange(HomeFilter.UPDATED) },
                )
            }
        }

        if (rated.size > 3) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                RailSection(
                    title = stringResource(R.string.home_section_rated),
                    mangas = rated,
                    onMangaClick = onMangaClick,
                    onSeeAll = { onFilterChange(HomeFilter.TOP_RATED) },
                )
            }
        }

        if (newest.size > 3) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                RailSection(
                    title = stringResource(R.string.home_section_new),
                    mangas = newest,
                    onMangaClick = onMangaClick,
                    onSeeAll = { onFilterChange(HomeFilter.NEWEST) },
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_section_all),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.home_works_count, ordered.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(items = ordered, key = { it.key }) { manga ->
            MangaGridCard(
                item = cardFor(manga, libraryIds),
                onClick = { onMangaClick(manga) },
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FeedFooter(content = content, onRetry = onRetryNextPage)
        }

        if (content.failedSources.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = onOpenSources) {
                    Icon(Icons.Outlined.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = stringResource(R.string.home_sources_note, content.failedSources.size),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        if (content.loadingMore) {
            LaunchedEffect(content.loadingMore) { onLoadMore() }
        }
    }
}

@Composable
private fun FilterRow(
    selected: HomeFilter,
    onSelect: (HomeFilter) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        contentPadding = PaddingValues(vertical = Spacing.xxs),
    ) {
        items(HomeFilter.entries, key = { it.name }) { option ->
            val active = option == selected
            FilterChip(
                selected = active,
                onClick = { onSelect(option) },
                shape = RoundedCornerShape(50),
                label = {
                    Text(
                        text = stringResource(option.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}

/** One horizontal rail with the same cards as the grid, so the app has a single card system. */
@Composable
private fun RailSection(
    title: String,
    mangas: List<Manga>,
    onMangaClick: (Manga) -> Unit,
    onSeeAll: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            trailing = onSeeAll?.let { seeAll ->
                {
                    TextButton(onClick = seeAll) {
                        Text(
                            text = stringResource(R.string.home_see_all),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(mangas, key = { it.key }) { manga ->
                MangaGridCard(
                    item = MangaCardItem(manga = manga),
                    onClick = { onMangaClick(manga) },
                    modifier = Modifier.width(108.dp),
                )
            }
        }
    }
}

private fun cardFor(manga: Manga, libraryIds: Set<String>): MangaCardItem = MangaCardItem(
    manga = manga,
    inLibrary = manga.key in libraryIds,
    chapter = ChapterBadge(manga.latestChapter, manga.updatedAt),
)

/** Client-side ordering only: no chip triggers another request. */
private fun List<Manga>.orderedBy(filter: HomeFilter): List<Manga> = when (filter) {
    HomeFilter.ALL -> this
    // "Popular" follows the source's own ranking — the order the feed arrived in.
    HomeFilter.POPULAR -> this
    HomeFilter.TOP_RATED -> sortedWith(
        compareByDescending<Manga> { it.rating ?: 0.0 }.thenByDescending { it.updatedAt ?: 0L },
    )
    HomeFilter.NEWEST -> reversed()
    HomeFilter.UPDATED -> sortedByDescending { it.updatedAt ?: 0L }
}

@Composable
private fun SearchBody(
    searchState: LatestSearchState,
    viewMode: MangaViewMode,
    gridState: LazyGridState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onMangaClick: (Manga) -> Unit,
    onRetry: () -> Unit,
    onClearSearch: () -> Unit,
) {
    when (searchState) {
        LatestSearchState.Idle, LatestSearchState.Loading -> if (viewMode == MangaViewMode.GRID) {
            MangaGridSkeleton()
        } else {
            MangaListSkeleton()
        }
        is LatestSearchState.Error -> ErrorState(onRetry = onRetry)
        is LatestSearchState.Content -> {
            if (searchState.mangas.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.SearchOff,
                    title = stringResource(R.string.search_no_results),
                    actionLabel = stringResource(R.string.search_clear),
                    onAction = onClearSearch,
                )
            } else {
                val footer: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Spacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (searchState.finishedSources < searchState.totalSources) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else if (searchState.failedSources.isNotEmpty()) {
                            Text(
                                text = stringResource(
                                    R.string.search_sources_failed,
                                    searchState.failedSources.size,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                MangaCollection(
                    items = searchState.mangas.map { manga -> MangaCardItem(manga) },
                    viewMode = viewMode,
                    onMangaClick = onMangaClick,
                    gridState = gridState,
                    listState = listState,
                    footer = footer,
                )
            }
        }
    }
}

@Composable
private fun FeedFooter(
    content: LatestUiState.Content,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            content.loadingMore -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
            content.appendError != null -> TextButton(onClick = onRetry) {
                Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(Spacing.xs))
                Text(stringResource(R.string.state_error_retry), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
