package com.mangaos.app.core.ui.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
 * is the only one that supplies a chapter number and its publication date — and every card draws the
 * same way, so there is no per-screen layout variation hidden in shared components.
 *
 * The cover is always the artwork: rounded, cropped, never squashed, and never covered by a large
 * label. Status, the chapter number, the library mark and the selection mark each take a small,
 * separate spot on it so two facts can never overlap.
 */

/** Every measurement the cards use, so no screen introduces a near-miss value of its own. */
object MangaCards {
    /** The single cover proportion of the app, shared with skeletons and thumbnails. */
    val CoverAspect = Dimens.coverAspect

    val radius = 14.dp
    val innerRadius = 10.dp
    val gridMinWidth = 108.dp
    val gridGap = 10.dp
    val rowGap = 14.dp
    val cardPadding = 8.dp
    val titleGap = 6.dp

    /** Two title lines are always reserved in the grid, so one-line names do not shorten cards. */
    const val GridTitleLines = 2
    const val ListTitleLines = 2
    const val GenreItems = 2

    val listCoverWidth = 62.dp
    val listPadding = 8.dp
    val listSpacing = 12.dp
    val listMinHeight = 88.dp

    val badgeHeight = 18.dp
    val badgeInset = 6.dp
    val markSize = 22.dp
    val factIconSize = 12.dp
    val pressScale = 0.98f

    /** Three cards per row in landscape; portrait stays adaptive to the screen width. */
    const val LandscapeColumns = 3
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
    val shape = RoundedCornerShape(MangaCards.radius)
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
            .frame(shape, selected)
            .then(clickModifier(onClick, onLongClick, interaction)),
    ) {
        Cover(
            item = item,
            selected = selected,
            inset = MangaCards.badgeInset,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(MangaCards.CoverAspect),
        )
        Column(
            modifier = Modifier.padding(
                start = MangaCards.cardPadding,
                end = MangaCards.cardPadding,
                top = MangaCards.cardPadding,
                bottom = MangaCards.cardPadding,
            ),
        ) {
            Title(item.manga.title, MangaCards.GridTitleLines)
            ChapterDate(item.chapter)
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
    val shape = RoundedCornerShape(MangaCards.radius)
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
            .frame(shape, selected)
            .then(clickModifier(onClick, onLongClick, interaction))
            .heightIn(min = MangaCards.listMinHeight)
            .padding(MangaCards.listPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(MangaCards.listCoverWidth)
                .aspectRatio(MangaCards.CoverAspect)
                .clip(RoundedCornerShape(MangaCards.innerRadius))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            MangaCoverArt(manga = item.manga, modifier = Modifier.fillMaxSize())
            if (selected) {
                SelectionBubble(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                )
            }
        }

        Spacer(Modifier.width(MangaCards.listSpacing))

        Column(modifier = Modifier.weight(1f)) {
            Title(item.manga.title, MangaCards.ListTitleLines)
            // In the list the chapter number and its date sit beside the text, never on the cover.
            ListFacts(item)
        }

        if (item.inLibrary) {
            Spacer(Modifier.width(Spacing.xs))
            LibraryMark(size = 20.dp)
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
    inset: Dp,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(
        topStart = MangaCards.radius,
        topEnd = MangaCards.radius,
        bottomStart = MangaCards.innerRadius,
        bottomEnd = MangaCards.innerRadius,
    )
    // A saved work keeps its full cover, just a shade quieter, so the shelf reads at a glance.
    val artAlpha by animateFloatAsState(
        targetValue = if (item.inLibrary) 0.88f else 1f,
        animationSpec = tween(MangaMotion.Standard),
        label = "coverLibraryAlpha",
    )
    val status = item.manga.status.takeIf { it != MangaStatus.UNKNOWN }

    Box(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerHigh),
    ) {
        MangaCoverArt(
            manga = item.manga,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = artAlpha },
        )

        status?.let { value ->
            StatusBadge(
                status = value,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(inset),
            )
        }

        item.chapter?.label?.let { label ->
            ChapterBubble(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(inset),
            ) {
                Text(
                    text = "#$label",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        AnimatedVisibility(
            visible = item.inLibrary,
            enter = fadeIn(tween(MangaMotion.Fast)) +
                scaleIn(tween(MangaMotion.Fast), initialScale = 0.7f),
            exit = fadeOut(tween(MangaMotion.Fast)) +
                scaleOut(tween(MangaMotion.Fast), targetScale = 0.7f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(inset),
        ) {
            LibraryMark(size = MangaCards.markSize)
        }

        if (selected) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(2.dp, scheme.primary, RoundedCornerShape(MangaCards.innerRadius)),
            )
            SelectionBubble(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(inset),
            )
        }
    }
}

/** The work's state as a small translucent badge; an unknown state is never drawn. */
@Composable
private fun StatusBadge(status: MangaStatus, modifier: Modifier = Modifier) {
    val color = mangaStatusColor(status)
    Surface(
        modifier = modifier.height(MangaCards.badgeHeight),
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.55f),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color, CircleShape),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = appString(mangaStatusLabel(status)),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** The newest chapter on the cover. It is dark in every theme because it sits on a picture. */
@Composable
private fun ChapterBubble(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Surface(
        modifier = modifier.height(MangaCards.badgeHeight),
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.55f),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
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
        modifier = modifier.size(22.dp),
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

/** The publication age of the newest chapter; grid only, and only when the source gave a date. */
@Composable
private fun ChapterDate(chapter: ChapterBadge?) {
    val timestamp = chapter?.takeIf { it.hasDate }?.publishedAt ?: return
    val current = LocalContext.current
    val label = remember(timestamp, current) { relativeTimeCompact(current, timestamp) }
    Spacer(Modifier.height(3.dp))
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The list's own line: the chapter number and its date beside the text, then the status. Nothing is
 * drawn when the work has neither a chapter nor a state, so a row is never padded with blanks.
 */
@Composable
private fun ListFacts(item: MangaCardItem) {
    val scheme = MaterialTheme.colorScheme
    val number = item.chapter?.label
    val timestamp = item.chapter?.takeIf { it.hasDate }?.publishedAt
    val current = LocalContext.current
    val date = timestamp?.let { remember(it, current) { relativeTimeCompact(current, it) } }
    val status = item.manga.status.takeIf { it != MangaStatus.UNKNOWN }

    if (number == null && date == null && status == null) {
        Genres(item.manga)
        return
    }

    Spacer(Modifier.height(2.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        status?.let { value ->
            val color = mangaStatusColor(value)
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color, CircleShape),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = appString(mangaStatusLabel(value)),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
        }
        number?.let { label ->
            Text(
                text = "#$label",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
        }
        date?.let { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Genres(item.manga)
}

/**
 * Up to two genres on one quiet line, smaller than the title. A work without genres simply has no
 * line, instead of a reserved strip that would leave a card looking half-empty.
 */
@Composable
private fun Genres(manga: Manga) {
    val genres = remember(manga.genres) { displayGenres(manga.genres, MangaCards.GenreItems) }
    if (genres.isEmpty()) return
    Spacer(Modifier.height(3.dp))
    Text(
        text = genres.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A release key such as `12@2024-05-01` is reduced to its chapter number. */
private fun compactChapter(raw: String): String =
    Regex("""\d+(?:\.\d+)?""").find(raw)?.value ?: raw.take(8)

/* --------------------------------------------------------------------------------------- */
/* Frame and interaction                                                                   */
/* --------------------------------------------------------------------------------------- */

@Composable
private fun Modifier.frame(shape: Shape, selected: Boolean): Modifier {
    val scheme = MaterialTheme.colorScheme
    // The same hairline as before: the cover supplies the colour, the frame only holds the text.
    return this
        .clip(shape)
        .background(scheme.surfaceContainerLow)
        .then(
            if (selected) {
                Modifier.border(2.dp, scheme.primary, shape)
            } else {
                Modifier
            },
        )
}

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
 * The column count every manga grid uses. Landscape is three across as a rule; portrait keeps
 * [MangaCards.gridMinWidth] as its minimum and adapts to the actual width.
 */
@Composable
fun mangaGridColumns(): GridCells {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    return if (landscape) {
        GridCells.Fixed(MangaCards.LandscapeColumns)
    } else {
        GridCells.Adaptive(minSize = MangaCards.gridMinWidth)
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
            top = Spacing.xs,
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
            top = Spacing.xs,
            bottom = Spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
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
            fadeIn(tween(if (reduceMotion) 0 else MangaMotion.Standard)) togetherWith
                fadeOut(tween(if (reduceMotion) 0 else MangaMotion.Fast))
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
