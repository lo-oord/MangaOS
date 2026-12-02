package com.mangaos.app.core.ui.components

import android.content.res.Configuration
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Schedule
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.MangaTheme
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.Haptics
import com.mangaos.app.core.ui.LocalReduceMotion
import com.mangaos.app.core.ui.LocalTouchEffects
import com.mangaos.app.core.util.appString
import com.mangaos.app.core.util.displayGenres
import com.mangaos.app.core.util.ratingLabel
import com.mangaos.app.core.util.relativeTimeCompact
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.MangaStatus
import com.mangaos.app.domain.model.MangaViewMode

/*
 * The manga card system.
 *
 * One cover-led card for every surface. The artwork is the card; the glass panel behind it is
 * only a hairline frame, so the work is what the eye lands on and the metadata stays quiet
 * underneath it.
 *
 * The only thing a surface changes is which facts the card carries:
 *  - Latest: chapter number on the cover's top corner, state on its bottom corner, the chapter's
 *    real publication age under the title, then the genre.
 *  - Catalogue and search: the same state bubble on the cover and the genre, with no chapter
 *    number and no date — those belong to the feed that actually tracks releases.
 * Every block reserves its height even when a source supplied nothing, so all cards in a grid are
 * exactly the same size and the rows never look ragged.
 */

/** Every measurement the cards use, so no screen introduces a near-miss value of its own. */
object MangaCardMetrics {
    /** One cover proportion for card, list row and skeleton; covers are cropped, never squashed. */
    val CoverAspect = 0.72f

    /** Title lines are always reserved, so one-line names do not produce shorter cards. */
    const val TitleLines = 2
    const val ListTitleLines = 2

    val corner = 14.dp
    val innerCorner = 10.dp
    val contentPadding = 8.dp
    val hairline = 1.dp

    val titleMetaGap = 4.dp
    val metaFooterGap = 6.dp
    val listGap = 12.dp
    val listPadding = 8.dp
    val listCoverWidth = 64.dp

    /** Fixed strips, reserved whether or not there is a fact to put in them. */
    val dateRowHeight = 16.dp
    val metaRowHeight = 18.dp

    val badgeHeight = 20.dp
    val badgeHorizontalPadding = 7.dp
    val badgeVerticalPadding = 2.dp
    val statusDotSize = 5.dp
    val badgeInset = 6.dp
    val listBadgeInset = 5.dp

    val factIconSize = 11.dp
    val genreHeight = 18.dp
    val genreHorizontalPadding = 7.dp

    val gridMinWidth = 104.dp
    val gridGap = 8.dp
    val gridVerticalGap = 12.dp
    val pressScale = 0.98f

    /** Three cards per row in landscape; portrait stays adaptive to the screen width. */
    const val LandscapeColumns = 3
}

/**
 * What a card is being shown for. Shape, spacing and type are identical everywhere; the context
 * only decides whether the newest-chapter facts belong on this surface.
 */
enum class MangaCardContext {
    /** The "Latest" feed: chapter badge on the cover plus the real publication time. */
    LATEST,

    /** The catalogue: cover, title, genre and the work's state. */
    CATALOG,

    /** Search results: the same facts as the catalogue. */
    SEARCH,
}

/** The single grid card used by every catalogue screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaCard(
    manga: Manga,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    context: MangaCardContext = MangaCardContext.CATALOG,
    selected: Boolean = false,
    inLibrary: Boolean = false,
) {
    val shape = RoundedCornerShape(MangaCardMetrics.corner)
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
            .cardFrame(shape, selected)
            .then(clickModifier(onClick, onLongClick, interaction)),
    ) {
        MangaCardCover(
            manga = manga,
            context = context,
            selected = selected,
            inLibrary = inLibrary,
            badgeInset = MangaCardMetrics.badgeInset,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(MangaCardMetrics.CoverAspect),
        )
        Column(
            modifier = Modifier.padding(
                start = MangaCardMetrics.contentPadding,
                end = MangaCardMetrics.contentPadding,
                top = MangaCardMetrics.contentPadding,
                bottom = MangaCardMetrics.contentPadding,
            ),
        ) {
            Title(manga.title, MangaCardMetrics.TitleLines)
            DateStrip(manga, context)
            MetaStrip(manga)
        }
    }
}

/** Horizontal list row: the same identity, cover overlays and facts, laid out for scanning. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaListRow(
    manga: Manga,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    context: MangaCardContext = MangaCardContext.CATALOG,
    selected: Boolean = false,
    inLibrary: Boolean = false,
) {
    val shape = RoundedCornerShape(MangaCardMetrics.corner)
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
            .cardFrame(shape, selected)
            .then(clickModifier(onClick, onLongClick, interaction))
            .padding(MangaCardMetrics.listPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MangaCardCover(
            manga = manga,
            context = context,
            selected = selected,
            inLibrary = inLibrary,
            badgeInset = MangaCardMetrics.listBadgeInset,
            modifier = Modifier
                .width(MangaCardMetrics.listCoverWidth)
                .aspectRatio(MangaCardMetrics.CoverAspect),
        )

        Spacer(Modifier.width(MangaCardMetrics.listGap))

        Column(modifier = Modifier.weight(1f)) {
            Title(manga.title, MangaCardMetrics.ListTitleLines)
            DateStrip(manga, context)
            MetaStrip(manga)
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* Frame                                                                                   */
/* --------------------------------------------------------------------------------------- */

/**
 * The one frame behind every card: the active theme's surface and a hairline. The cover supplies
 * the colour, the frame only holds the metadata, and no palette is hard-coded here.
 */
@Composable
private fun Modifier.cardFrame(shape: Shape, selected: Boolean = false): Modifier {
    val scheme = MaterialTheme.colorScheme
    return this
        .clip(shape)
        .background(scheme.surfaceContainerLow)
        // A selected card gets one hairline of the theme accent: the size never changes, so the
        // grid does not reflow when a selection starts.
        .then(
            if (selected) {
                Modifier.border(2.dp, scheme.primary, shape)
            } else {
                Modifier
            },
        )
}

/* --------------------------------------------------------------------------------------- */
/* Cover                                                                                   */
/* --------------------------------------------------------------------------------------- */

/** The cover with its glass bubbles: the chapter on top, the work's state on the bottom edge. */
@Composable
private fun MangaCardCover(
    manga: Manga,
    context: MangaCardContext,
    selected: Boolean,
    inLibrary: Boolean,
    badgeInset: Dp,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(
        topStart = MangaCardMetrics.corner,
        topEnd = MangaCardMetrics.corner,
        bottomStart = MangaCardMetrics.innerCorner,
        bottomEnd = MangaCardMetrics.innerCorner,
    )
    // Latest only, and only with real data: a missing chapter leaves no bubble behind.
    val chapter = if (context == MangaCardContext.LATEST) {
        manga.latestChapter?.takeIf { it.isNotBlank() }?.let(::compactChapter)
    } else {
        null
    }
    val status = manga.status.takeIf { it != MangaStatus.UNKNOWN }
    // A saved work keeps its full cover, just a shade quieter, so the shelf reads at a glance
    // without dimming the artwork enough to hurt anything.
    val artAlpha by animateFloatAsState(
        targetValue = if (inLibrary) 0.88f else 1f,
        animationSpec = tween(MangaMotion.Standard),
        label = "coverLibraryAlpha",
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerHigh),
    ) {
        MangaCoverArt(
            manga = manga,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = artAlpha },
        )

        chapter?.let { value ->
            CoverBubble(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(badgeInset),
            ) {
                Text(
                    text = "#$value",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        status?.let { value ->
            CoverBubble(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(badgeInset),
            ) {
                Box(
                    modifier = Modifier
                        .size(MangaCardMetrics.statusDotSize)
                        .clip(CircleShape)
                        .background(mangaStatusColor(value)),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = appString(mangaStatusLabel(value)),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        AnimatedVisibility(
            visible = inLibrary && !selected,
            enter = fadeIn(tween(MangaMotion.Fast)) +
                scaleIn(tween(MangaMotion.Fast), initialScale = 0.7f),
            exit = fadeOut(tween(MangaMotion.Fast)) +
                scaleOut(tween(MangaMotion.Fast), targetScale = 0.7f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(badgeInset),
        ) {
            Surface(
                modifier = Modifier.size(MangaCardMetrics.badgeHeight + 2.dp),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.5f),
                contentColor = Color.White,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Bookmark,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        if (selected) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(badgeInset)
                    .size(24.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

/**
 * A small translucent bubble over the artwork. It is dark in every theme on purpose: it sits on
 * a picture, not on the app surface, so a light theme's surface colour would vanish over a pale
 * cover. The white label keeps the fact readable whatever the picture is.
 */
@Composable
private fun CoverBubble(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Surface(
        modifier = modifier.height(MangaCardMetrics.badgeHeight),
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.58f),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MangaCardMetrics.badgeHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/* --------------------------------------------------------------------------------------- */
/* Information                                                                             */
/* --------------------------------------------------------------------------------------- */

/** The title, always on the same number of lines so every card is the same height. */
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
 * The publication age of the newest chapter. The strip exists on every card so the body has the
 * same height everywhere; only the Latest surface fills it. Catalogue and search leave it empty
 * rather than stating a date they were never given.
 */
@Composable
private fun DateStrip(manga: Manga, context: MangaCardContext) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(MangaCardMetrics.dateRowHeight),
    ) {
        val timestamp = manga.updatedAt
        if (context == MangaCardContext.LATEST && timestamp != null) {
            val current = LocalContext.current
            val label = remember(timestamp, current) { relativeTimeCompact(current, timestamp) }
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(MangaCardMetrics.factIconSize),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * The quiet line under the card: one genre on the start side and the source's own rating on the
 * end side. The strip keeps its height when either is missing, so cards stay uniform.
 */
@Composable
private fun MetaStrip(manga: Manga) {
    val genre = displayGenres(manga.genres, 1).firstOrNull()
    val rating = ratingLabel(manga.rating)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(MangaCardMetrics.metaRowHeight),
    ) {
        genre?.let { label ->
            GenreChip(
                label = label,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        }
        rating?.let { label ->
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = MangaTheme.tokens.rating,
                    modifier = Modifier.size(MangaCardMetrics.factIconSize + 1.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A genre on a neutral pill, never a second accent colour. */
@Composable
private fun GenreChip(label: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.height(MangaCardMetrics.genreHeight),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = MangaCardMetrics.genreHorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A release key such as `12@2024-05-01` is reduced to its chapter number. */
private fun compactChapter(raw: String): String =
    Regex("""\d+(?:\.\d+)?""").find(raw)?.value ?: raw.take(8)

/* --------------------------------------------------------------------------------------- */
/* Interaction                                                                             */
/* --------------------------------------------------------------------------------------- */

/** A tiny press scale is the whole acknowledgement: no neighbours move, the grid never reflows. */
@Composable
private fun cardPressScale(interaction: MutableInteractionSource): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    // "Touch effects" owns the press animation; reduce motion always wins over it.
    val touchEffects = LocalTouchEffects.current
    val view = LocalView.current
    LaunchedEffect(pressed) {
        if (pressed) Haptics.tap(view)
    }
    return animateFloatAsState(
        targetValue = if (pressed && !reduceMotion && touchEffects) MangaCardMetrics.pressScale else 1f,
        animationSpec = tween(durationMillis = MangaMotion.Fast),
        label = "cardPress",
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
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
/* Shared artwork                                                                          */
/* --------------------------------------------------------------------------------------- */

@Composable
fun MangaCoverArt(manga: Manga, modifier: Modifier = Modifier) {
    CoverImage(
        title = manga.title,
        coverUrl = manga.coverUrl,
        modifier = modifier,
    )
}

/**
 * Real cover or a quiet placeholder: a themed block while loading and a broken-image mark when
 * the source has no usable picture, so a failed image never looks like a broken layout.
 */
@Composable
fun CoverImage(
    title: String,
    coverUrl: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val description = appString(R.string.cd_cover, title)
    val context = LocalContext.current
    val model = remember(coverUrl) {
        coverUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .crossfade(180)
                .build()
        }
    }
    SubcomposeAsyncImage(
        model = model,
        contentDescription = description,
        contentScale = contentScale,
        modifier = modifier,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        },
        error = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        },
        success = { SubcomposeAsyncImageContent() },
    )
}

/* --------------------------------------------------------------------------------------- */
/* Containers                                                                              */
/* --------------------------------------------------------------------------------------- */

/**
 * The column count every manga grid uses. Landscape is three across, as a rule and not as a
 * consequence of the width; portrait keeps [MangaCardMetrics.gridMinWidth] as its minimum and
 * adapts to the actual width.
 */
@Composable
fun mangaGridColumns(): GridCells {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    return if (landscape) {
        GridCells.Fixed(MangaCardMetrics.LandscapeColumns)
    } else {
        GridCells.Adaptive(minSize = MangaCardMetrics.gridMinWidth)
    }
}

@Composable
fun MangaGrid(
    mangas: List<Manga>,
    onMangaClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    onMangaLongClick: ((Manga) -> Unit)? = null,
    context: MangaCardContext = MangaCardContext.CATALOG,
    selectedIds: Set<String> = emptySet(),
    inLibrary: (Manga) -> Boolean = { false },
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
        verticalArrangement = Arrangement.spacedBy(MangaCardMetrics.gridVerticalGap),
        horizontalArrangement = Arrangement.spacedBy(MangaCardMetrics.gridGap),
    ) {
        items(items = mangas, key = { it.key }) { manga ->
            Column {
                MangaCard(
                    manga = manga,
                    onClick = { onMangaClick(manga) },
                    onLongClick = onMangaLongClick?.let { callback -> { callback(manga) } },
                    context = context,
                    selected = manga.key in selectedIds,
                    inLibrary = inLibrary(manga),
                )
                caption?.let { slot ->
                    Spacer(Modifier.height(Spacing.xxs))
                    slot(manga)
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
    mangas: List<Manga>,
    onMangaClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onMangaLongClick: ((Manga) -> Unit)? = null,
    context: MangaCardContext = MangaCardContext.CATALOG,
    selectedIds: Set<String> = emptySet(),
    inLibrary: (Manga) -> Boolean = { false },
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
        items(items = mangas, key = { it.key }) { manga ->
            Column {
                MangaListRow(
                    manga = manga,
                    onClick = { onMangaClick(manga) },
                    onLongClick = onMangaLongClick?.let { callback -> { callback(manga) } },
                    context = context,
                    selected = manga.key in selectedIds,
                    inLibrary = inLibrary(manga),
                )
                caption?.let { slot ->
                    Spacer(Modifier.height(Spacing.xxs))
                    slot(manga)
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
 * Both layouts read the same list, keep their own scroll state and cross-fade into each other, and
 * the work the reader was looking at is scrolled back into view in the new layout.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MangaCollection(
    mangas: List<Manga>,
    viewMode: MangaViewMode,
    onMangaClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    context: MangaCardContext = MangaCardContext.CATALOG,
    onMangaLongClick: ((Manga) -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    listState: LazyListState = rememberLazyListState(),
    selectedIds: Set<String> = emptySet(),
    inLibrary: (Manga) -> Boolean = { false },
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
                mangas = mangas,
                onMangaClick = onMangaClick,
                modifier = modifier,
                gridState = gridState,
                onMangaLongClick = onMangaLongClick,
                context = context,
                selectedIds = selectedIds,
                inLibrary = inLibrary,
                footer = footer,
                caption = caption,
            )
        } else {
            MangaList(
                mangas = mangas,
                onMangaClick = onMangaClick,
                modifier = modifier,
                listState = listState,
                onMangaLongClick = onMangaLongClick,
                context = context,
                selectedIds = selectedIds,
                inLibrary = inLibrary,
                footer = footer,
                caption = caption,
            )
        }
    }
}
