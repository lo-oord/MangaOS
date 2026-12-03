package com.mangaos.app.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Dimens
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.Haptics
import com.mangaos.app.core.ui.LocalReduceMotion
import com.mangaos.app.core.ui.LocalTouchEffects
import com.mangaos.app.core.util.appString
import com.mangaos.app.core.util.displayGenres
import com.mangaos.app.core.util.relativeTimeCompact
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.MangaStatus
import com.mangaos.app.domain.model.MangaViewMode

/*
 * The manga card system.
 *
 * One data model feeds two layouts. A screen decides which facts it actually has — the Latest feed
 * is the only one that supplies a chapter number and its publication date — and every card draws
 * them the same way, so there is no per-screen variation hidden in shared components.
 *
 * The artwork is a poster of its own: every corner rounded, lifted by a soft shadow, and never
 * joined to the text by a shared container. Title, facts and genres sit below it on the page in
 * the theme's own colours, which is what keeps a card readable in all eight themes and in AMOLED.
 *
 * The fact line is always reserved, so a card with a chapter number, a card with only a status and
 * a card with neither still line up with their neighbours. No badge ever covers the cover.
 */

/** Every measurement the cards use, so no screen introduces a near-miss value of its own. */
object MangaCards {
    /** The single cover proportion of the app, shared with skeletons and thumbnails. */
    val CoverAspect = Dimens.coverAspect

    /** Corner of the artwork itself: all four corners, as a poster rather than a fused card. */
    val radius = 14.dp

    /** Corner of the list thumbnail, a little tighter because it is smaller. */
    val innerRadius = 10.dp

    val gridGap = 12.dp
    val rowGap = 16.dp

    /** The vertical gap the list keeps between rows; the same rhythm as the grid. */
    val listGap = 12.dp

    /** Distance between the artwork and its text; zero would join them back together. */
    val coverGap = 8.dp

    /** The text block breathes inside the cover's edges instead of hugging them. */
    val textPadding = 2.dp

    /** Two title lines are always reserved, so one-line names do not shorten cards. */
    const val GridTitleLines = 2
    const val ListTitleLines = 2
    const val GenreItems = 2

    /** Reserved height of the fact line and of the genre line, so rows stay level. */
    val factLineHeight = 16.dp
    val genreLineHeight = 16.dp
    val factIconSize = 12.dp
    val factGap = 5.dp

    val listCoverWidth = 68.dp
    val listSpacing = 12.dp
    val listMinHeight = 92.dp

    val markSize = 22.dp
    val markInset = 6.dp
    val pressScale = 0.98f

    /** Phones show three covers across; wider screens step up in whole columns. */
    const val PhoneColumns = 3
    const val MediumColumns = 4
    const val ExpandedColumns = 5
}

/** The newest chapter of a work, only ever supplied by the Latest feed. */
data class ChapterBadge(
    val number: String?,
    val publishedAt: Long?,
) {
    val label: String? get() = number?.takeIf { it.isNotBlank() }?.let(::compactChapter)
    val hasDate: Boolean get() = publishedAt != null && publishedAt > 0L
}

/** Everything one card draws. A screen fills in only the facts it really has. */
data class MangaCardItem(
    val manga: Manga,
    val inLibrary: Boolean = false,
    val chapter: ChapterBadge? = null,
)

/* --------------------------------------------------------------------------------------- */
/* Grid card                                                                               */
/* --------------------------------------------------------------------------------------- */

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaGridCard(
    item: MangaCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressScale by cardPressScale(interaction)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { this.selected = selected }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(MangaCards.radius))
            .then(clickModifier(onClick, onLongClick, interaction)),
    ) {
        Cover(
            item = item,
            selected = selected,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(MangaCards.CoverAspect),
        )
        Spacer(Modifier.height(MangaCards.coverGap))
        Column(
            modifier = Modifier.padding(
                start = MangaCards.textPadding,
                end = MangaCards.textPadding,
                bottom = MangaCards.textPadding,
            ),
        ) {
            Title(item.manga.title, MangaCards.GridTitleLines)
            FactLine(item)
            Genres(item.manga)
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* List card                                                                               */
/* --------------------------------------------------------------------------------------- */

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaListCard(
    item: MangaCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressScale by cardPressScale(interaction)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { this.selected = selected }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(MangaCards.radius))
            .then(clickModifier(onClick, onLongClick, interaction))
            .heightIn(min = MangaCards.listMinHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(
            item = item,
            selected = selected,
            compact = true,
            modifier = Modifier
                .width(MangaCards.listCoverWidth)
                .aspectRatio(MangaCards.CoverAspect),
        )

        Spacer(Modifier.width(MangaCards.listSpacing))

        Column(modifier = Modifier.weight(1f)) {
            Title(item.manga.title, MangaCards.ListTitleLines)
            FactLine(item)
            Genres(item.manga)
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* Cover                                                                                   */
/* --------------------------------------------------------------------------------------- */

@Composable
private fun Cover(
    item: MangaCardItem,
    selected: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (compact) MangaCards.innerRadius else MangaCards.radius)

    Box(
        modifier = modifier
            .shadow(elevation = 3.dp, shape = shape)
            .clip(shape)
            .background(scheme.surfaceContainerHigh),
    ) {
        MangaCoverArt(manga = item.manga, modifier = Modifier.fillMaxSize())

        AnimatedVisibility(
            visible = item.inLibrary,
            enter = fadeIn(tween(MangaMotion.Fast)) +
                scaleIn(tween(MangaMotion.Fast), initialScale = 0.7f),
            exit = fadeOut(tween(MangaMotion.Fast)) +
                scaleOut(tween(MangaMotion.Fast), targetScale = 0.7f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(MangaCards.markInset),
        ) {
            LibraryMark(size = MangaCards.markSize)
        }

        if (selected) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.dp, scheme.primary, shape),
            )
            SelectionBubble(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(MangaCards.markInset),
            )
        }
    }
}

/** The library mark: one small bookmark, always in the same place and size. */
@Composable
private fun LibraryMark(size: Dp, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.5f),
        contentColor = Color.White,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Bookmark,
                contentDescription = stringResource(R.string.cd_library_mark),
                modifier = Modifier.size(size * 0.58f),
            )
        }
    }
}

/** The selection mark, shared by the border and its one check bubble. */
@Composable
private fun SelectionBubble(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(MangaCards.markSize),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* Information                                                                             */
/* --------------------------------------------------------------------------------------- */

/** The title, always on the same number of lines so grid cards keep one height. */
@Composable
private fun Title(text: String, lines: Int) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        minLines = lines,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * One reserved line of facts under the title.
 *
 * The Latest feed supplies a chapter number and a date, so that pair is drawn there. Every other
 * screen has neither, so the work's state takes the line instead. The height is held either way,
 * which is why cards with and without a chapter still line up. The colours come from the theme,
 * never from a fixed overlay, so the line is readable on every palette.
 */
@Composable
private fun FactLine(item: MangaCardItem, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val number = item.chapter?.label
    val timestamp = item.chapter?.takeIf { it.hasDate }?.publishedAt
    val current = LocalContext.current
    val date = timestamp?.let { remember(it, current) { relativeTimeCompact(current, it) } }
    val status = item.manga.status.takeIf { it != MangaStatus.UNKNOWN }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MangaCards.factLineHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null || date != null) {
            number?.let { label ->
                Text(
                    text = "#$label",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                )
            }
            if (number != null && date != null) {
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = MangaCards.factGap),
                )
            }
            date?.let { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (status != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(mangaStatusColor(status), CircleShape),
            )
            Spacer(Modifier.width(MangaCards.factGap))
            Text(
                text = appString(mangaStatusLabel(status)),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Up to two genres on one quiet line, smaller than the title. The line keeps its height even when
 * a work has no genres, so the reserved fact line above it lines up across the row.
 */
@Composable
private fun Genres(manga: Manga) {
    val genres = remember(manga.genres) { displayGenres(manga.genres, MangaCards.GenreItems) }
    Spacer(Modifier.height(Spacing.xxs))
    if (genres.isEmpty()) {
        Spacer(Modifier.height(MangaCards.genreLineHeight))
        return
    }
    Text(
        text = genres.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.heightIn(min = MangaCards.genreLineHeight),
    )
}

/** A release key such as `12@2024-05-01` is reduced to its chapter number. */
private fun compactChapter(raw: String): String =
    Regex("""\d+(?:\.\d+)?""").find(raw)?.value ?: raw.take(8)

/* --------------------------------------------------------------------------------------- */
/* Frame and interaction                                                                   */
/* --------------------------------------------------------------------------------------- */

/** One tiny press scale is the whole acknowledgement: no neighbour moves, the grid never reflows. */
@Composable
private fun cardPressScale(interaction: MutableInteractionSource): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    // \"Touch effects\" owns the press animation; reduce motion always wins over it.
    val touchEffects = LocalTouchEffects.current
    val view = LocalView.current
    LaunchedEffect(pressed) {
        if (pressed) Haptics.tap(view)
    }
    return animateFloatAsState(
        targetValue = if (pressed && !reduceMotion && touchEffects) MangaCards.pressScale else 1f,
        animationSpec = tween(durationMillis = MangaMotion.Fast),
        label = "cardPress",
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun clickModifier(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    interaction: MutableInteractionSource? = null,
): Modifier = if (onLongClick != null) {
    if (interaction != null) {
        Modifier.combinedClickable(
            interactionSource = interaction,
            indication = LocalIndication.current,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    }
} else if (interaction != null) {
    Modifier.clickable(
        interactionSource = interaction,
        indication = LocalIndication.current,
        onClick = onClick,
    )
} else {
    Modifier.clickable(onClick = onClick)
}

/* --------------------------------------------------------------------------------------- */
/* Containers                                                                              */
/* --------------------------------------------------------------------------------------- */

/**
 * The column count every manga grid uses, measured from the available width rather than the
 * orientation: a phone always shows three covers across (portrait or landscape), a small tablet
 * four and a large one five. It is fixed, so the grid never silently drops to two columns on a
 * narrow device and every row has the same rhythm.
 */
@Composable
fun mangaGridColumns(): GridCells {
    val width = LocalConfiguration.current.screenWidthDp
    return when {
        width < 600 -> GridCells.Fixed(MangaCards.PhoneColumns)
        width < 840 -> GridCells.Fixed(MangaCards.MediumColumns)
        else -> GridCells.Fixed(MangaCards.ExpandedColumns)
    }
}

@Composable
fun MangaGrid(
    items: List<MangaCardItem>,
    onMangaClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    onMangaLongClick: ((Manga) -> Unit)? = null,
    selectedIds: Set<String> = emptySet(),
    footer: (@Composable () -> Unit)? = null,
    caption: (@Composable (Manga) -> Unit)? = null,
) {
    LazyVerticalGrid(
        columns = mangaGridColumns(),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.screen,
            end = Spacing.screen,
            top = Spacing.sm,
            bottom = Spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(MangaCards.rowGap),
        horizontalArrangement = Arrangement.spacedBy(MangaCards.gridGap),
    ) {
        items(items = items, key = { it.manga.key }) { item ->
            Column {
                MangaGridCard(
                    item = item,
                    onClick = { onMangaClick(item.manga) },
                    onLongClick = onMangaLongClick?.let { callback -> { callback(item.manga) } },
                    selected = item.manga.key in selectedIds,
                )
                caption?.let { slot ->
                    Spacer(Modifier.height(Spacing.xxs))
                    slot(item.manga)
                }
            }
        }
        if (footer != null) {
            item(span = { GridItemSpan(maxLineSpan) }) { footer() }
        }
    }
}

@Composable
fun MangaList(
    items: List<MangaCardItem>,
    onMangaClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onMangaLongClick: ((Manga) -> Unit)? = null,
    selectedIds: Set<String> = emptySet(),
    footer: (@Composable () -> Unit)? = null,
    caption: (@Composable (Manga) -> Unit)? = null,
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.screen,
            end = Spacing.screen,
            top = Spacing.sm,
            bottom = Spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(MangaCards.listGap),
    ) {
        items(items = items, key = { it.manga.key }) { item ->
            Column {
                MangaListCard(
                    item = item,
                    onClick = { onMangaClick(item.manga) },
                    onLongClick = onMangaLongClick?.let { callback -> { callback(item.manga) } },
                    selected = item.manga.key in selectedIds,
                )
                caption?.let { slot ->
                    Spacer(Modifier.height(Spacing.xxs))
                    slot(item.manga)
                }
            }
        }
        if (footer != null) {
            item { footer() }
        }
    }
}

/**
 * The one place that switches a list of works between the two layouts.
 *
 * Both layouts read the same list, keep their own scroll state and cross-fade into each other, and the
 * work the reader was looking at is scrolled back into view in the new layout.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MangaCollection(
    items: List<MangaCardItem>,
    viewMode: MangaViewMode,
    onMangaClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    onMangaLongClick: ((Manga) -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    listState: LazyListState = rememberLazyListState(),
    selectedIds: Set<String> = emptySet(),
    footer: (@Composable () -> Unit)? = null,
    caption: (@Composable (Manga) -> Unit)? = null,
) {
    val reduceMotion = LocalReduceMotion.current
    var previousMode by remember { mutableStateOf(viewMode) }

    LaunchedEffect(viewMode) {
        if (previousMode == viewMode) return@LaunchedEffect
        val anchor = if (previousMode == MangaViewMode.GRID) {
            gridState.firstVisibleItemIndex
        } else {
            listState.firstVisibleItemIndex
        }
        previousMode = viewMode
        if (anchor > 0) {
            // The new layout is measured on the next frame; only then can it be positioned.
            withFrameNanos { }
            if (viewMode == MangaViewMode.GRID) {
                gridState.scrollToItem(anchor)
            } else {
                listState.scrollToItem(anchor)
            }
        }
    }

    AnimatedContent(
        targetState = viewMode,
        transitionSpec = {
            fadeIn(tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion))) togetherWith
                fadeOut(tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion)))
        },
        label = "mangaCollectionMode",
    ) { mode ->
        if (mode == MangaViewMode.GRID) {
            MangaGrid(
                items = items,
                onMangaClick = onMangaClick,
                modifier = modifier,
                gridState = gridState,
                onMangaLongClick = onMangaLongClick,
                selectedIds = selectedIds,
                footer = footer,
                caption = caption,
            )
        } else {
            MangaList(
                items = items,
                onMangaClick = onMangaClick,
                modifier = modifier,
                listState = listState,
                onMangaLongClick = onMangaLongClick,
                selectedIds = selectedIds,
                footer = footer,
                caption = caption,
            )
        }
    }
}
