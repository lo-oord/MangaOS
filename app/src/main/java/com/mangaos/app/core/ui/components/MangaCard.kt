package com.mangaos.app.core.ui.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Dimens
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.MangaTheme
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.designsystem.glassTokens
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
 * One card identity, two layouts. Both are panes of the same glass as the rest of the app: a
 * translucent themed fill, a soft top sheen, a hairline in the active theme's accent and a
 * quiet shadow. Nothing here hard-codes a palette, so every MangaOS theme — light, dark or
 * AMOLED — recolours the cards on the next frame.
 *
 * The surface only chooses a [MangaCardContext], which decides whether the newest-chapter
 * facts belong on the card. Shape, spacing, type and colours are owned here.
 */

/**
 * Every size the cards use, so no screen can introduce a near-miss value of its own.
 *
 * The measurements are deliberately compact: a little less cover height, padding and gap than
 * before, which fits noticeably more works on a screen while keeping the title, rating and
 * status legible.
 */
object MangaCardMetrics {
    /** One cover proportion for card, list row and skeleton; covers are cropped, never squashed. */
    val CoverAspect = 0.75f

    /** Title lines reserved in a grid card, so a short name never produces a shorter card. */
    const val TitleLines = 2

    /** A list row has more width, so a long name still gets two lines before it ellipsises. */
    const val ListTitleLines = 2

    val corner = 16.dp
    val innerCorner = 12.dp
    val contentPadding = 10.dp
    val hairline = 1.dp

    val titleMetaGap = 4.dp
    val metaFooterGap = 6.dp
    val listGap = 10.dp
    val listPadding = 8.dp
    val listCoverWidth = 78.dp

    val badgeHeight = 20.dp
    val badgeHorizontalPadding = 7.dp
    val badgeVerticalPadding = 2.dp
    val badgeIconSize = 11.dp
    val statusDotSize = 6.dp
    val badgeGap = 4.dp
    val badgeInset = 6.dp
    val listBadgeInset = 5.dp

    val factIconSize = 12.dp
    val genreHeight = 20.dp
    val genreHorizontalPadding = 8.dp

    val gridMinWidth = 142.dp
    val gridGap = 8.dp
    val gridVerticalGap = 8.dp
    val pressScale = 0.98f

    /** Three cards per row in landscape; portrait stays adaptive to the screen width. */
    const val LandscapeColumns = 3
}

/**
 * What a card is being shown for. The layout and every measurement stay identical; the context
 * only decides whether the newest-chapter number and its publication date belong on this surface.
 */
enum class MangaCardContext {
    /** The "Latest" feed: newest-chapter badge on the cover plus the real publication time. */
    LATEST,

    /** Every other surface (catalogue, library, downloads): cover, title, rating, genre. */
    CATALOG,

    /**
     * Search results: the facts needed to recognise a work before opening it — rating, state and
     * up to two genres. Nothing is invented: a missing fact simply drops out of the card.
     */
    SEARCH,
}

/** How the two cover badges are arranged when both are present. */
private enum class BadgeLayout { ROW, STACK }

/** The single grid card used by every catalogue screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaCard(
    manga: Manga,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    context: MangaCardContext = MangaCardContext.CATALOG,
) {
    val shape = RoundedCornerShape(MangaCardMetrics.corner)
    val interaction = remember { MutableInteractionSource() }
    val pressScale by cardPressScale(interaction)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .cardGlass(shape)
            .then(clickModifier(onClick, onLongClick, interaction)),
    ) {
        Column {
            MangaCardCover(
                manga = manga,
                context = context,
                layout = BadgeLayout.ROW,
                badgeInset = MangaCardMetrics.badgeInset,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(MangaCardMetrics.CoverAspect),
            )
            Column(modifier = Modifier.padding(MangaCardMetrics.contentPadding)) {
                Text(
                    text = manga.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = MangaCardMetrics.TitleLines,
                    maxLines = MangaCardMetrics.TitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                latestDateLabel(manga, context)?.let { date ->
                    Spacer(Modifier.height(MangaCardMetrics.titleMetaGap))
                    CardDate(label = date)
                }
                CardFooter(manga = manga, context = context)
            }
        }
    }
}

/** Horizontal list row: the same identity and the same facts, laid out for scanning. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaListRow(
    manga: Manga,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    context: MangaCardContext = MangaCardContext.CATALOG,
) {
    val shape = RoundedCornerShape(MangaCardMetrics.corner)
    val interaction = remember { MutableInteractionSource() }
    val pressScale by cardPressScale(interaction)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .cardGlass(shape)
            .then(clickModifier(onClick, onLongClick, interaction))
            .padding(MangaCardMetrics.listPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The cover is a fixed width and keeps its proportion, so a row is never stretched by a
        // long title and the two layouts read as one system.
        MangaCardCover(
            manga = manga,
            context = context,
            layout = BadgeLayout.STACK,
            badgeInset = MangaCardMetrics.listBadgeInset,
            modifier = Modifier
                .width(MangaCardMetrics.listCoverWidth)
                .aspectRatio(MangaCardMetrics.CoverAspect),
        )

        Spacer(Modifier.width(MangaCardMetrics.listGap))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = manga.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = MangaCardMetrics.ListTitleLines,
                overflow = TextOverflow.Ellipsis,
            )
            latestDateLabel(manga, context)?.let { date ->
                Spacer(Modifier.height(MangaCardMetrics.titleMetaGap))
                CardDate(label = date)
            }
            CardFooter(manga = manga, context = context)
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* Glass frame                                                                             */
/* --------------------------------------------------------------------------------------- */

/**
 * The one frame behind every card: the active theme's surface, one neutral hairline and a small
 * shadow in the light palettes. No accent glow and no coloured border — the cover supplies the
 * colour, the card supplies the structure, and switching theme repaints it on the next frame.
 */
@Composable
private fun Modifier.cardGlass(shape: Shape): Modifier {
    val scheme = MaterialTheme.colorScheme
    val tokens = glassTokens()
    val fill = if (tokens.dark) scheme.surfaceContainerHigh else scheme.surface
    return this
        .shadow(tokens.shadow, shape, clip = false)
        .clip(shape)
        .background(fill)
        .border(MangaCardMetrics.hairline, scheme.outlineVariant, shape)
}

/* --------------------------------------------------------------------------------------- */
/* Cover                                                                                   */
/* --------------------------------------------------------------------------------------- */

/** The cover with its two badges and the hairline that follows the card's own shape. */
@Composable
private fun MangaCardCover(
    manga: Manga,
    context: MangaCardContext,
    layout: BadgeLayout,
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
    // Latest only, and only with real data: a missing chapter or date leaves no slot behind.
    val chapter = if (context == MangaCardContext.LATEST) {
        manga.latestChapter?.takeIf { it.isNotBlank() }?.let(::compactChapter)
    } else {
        null
    }
    // A search result states the work's state in its footer instead, so the cover stays clean
    // there; on every other surface the state is a quiet pill over the artwork.
    val status = manga.status.takeIf {
        it != MangaStatus.UNKNOWN && context == MangaCardContext.CATALOG
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerHigh),
    ) {
        MangaCoverArt(manga = manga, modifier = Modifier.fillMaxSize())

        if (chapter != null || status != null) {
            if (layout == BadgeLayout.ROW) {
                // Explicit corners instead of SpaceBetween: when only the state is present it
                // must still sit at the top end of the cover, not drift to the start.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(badgeInset),
                ) {
                    chapter?.let { value ->
                        ChapterBadge(
                            text = appString(R.string.chapter_number, value),
                            modifier = Modifier.align(Alignment.TopStart),
                        )
                    }
                    status?.let { value ->
                        StatusBadge(status = value, modifier = Modifier.align(Alignment.TopEnd))
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(badgeInset),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(MangaCardMetrics.badgeGap),
                ) {
                    chapter?.let { value ->
                        ChapterBadge(text = appString(R.string.chapter_number, value))
                    }
                    status?.let { StatusBadge(status = it) }
                }
            }
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* Information                                                                             */
/* --------------------------------------------------------------------------------------- */

/** The publication age of the newest chapter. Only the Latest surface ever computes it. */
@Composable
private fun latestDateLabel(manga: Manga, context: MangaCardContext): String? {
    if (context != MangaCardContext.LATEST) return null
    val timestamp = manga.updatedAt ?: return null
    val context0 = LocalContext.current
    return remember(timestamp, context0) { relativeTimeCompact(context0, timestamp) }
}

/** The small clock row under the title: real publication age, never a fixed label. */
@Composable
private fun CardDate(label: String) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.Schedule,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.85f),
            modifier = Modifier.size(MangaCardMetrics.factIconSize),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The facts a card can carry: rating, state and genre.
 *
 * Every one is optional and is dropped — not blanked — when the source did not supply it, so an
 * incomplete work never leaves a hole in the card. Catalogue cards keep one genre chip; search
 * results also state the work's status and list up to two genres on their own quiet line.
 */
@Composable
private fun CardFooter(manga: Manga, context: MangaCardContext) {
    val rating = ratingLabel(manga.rating)
    val status = manga.status.takeIf {
        it != MangaStatus.UNKNOWN && context == MangaCardContext.SEARCH
    }
    val genres = when (context) {
        MangaCardContext.SEARCH -> displayGenres(manga.genres, 2)
        else -> displayGenres(manga.genres, 1)
    }
    val chip = if (context == MangaCardContext.SEARCH) null else genres.firstOrNull()

    if (rating == null && status == null && chip == null && genres.isEmpty()) return

    Spacer(Modifier.height(MangaCardMetrics.metaFooterGap))
    if (rating != null || status != null || chip != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            rating?.let { label -> RatingFact(label) }
            if (rating != null && (status != null || chip != null)) Spacer(Modifier.weight(1f))
            status?.let { value -> StatusFact(value) }
            chip?.let { label -> GenreChip(label) }
        }
    }
    if (context == MangaCardContext.SEARCH && genres.isNotEmpty()) {
        Spacer(Modifier.height(2.dp))
        Text(
            text = genres.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The source's own rating beside one star. Nothing is shown when the source has no rating. */
@Composable
private fun RatingFact(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = MangaTheme.tokens.rating,
            modifier = Modifier.size(MangaCardMetrics.factIconSize + 1.dp),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/**
 * The work's state as a small coloured dot plus its label. The colour identifies the state; the
 * text stays in the body colour, so the card does not gain a saturated block.
 */
@Composable
private fun StatusFact(status: MangaStatus) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(MangaCardMetrics.statusDotSize)
                .clip(CircleShape)
                .background(mangaStatusColor(status)),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = appString(mangaStatusLabel(status)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * A genre on a neutral pill: the theme's secondary container, never a second accent colour. It
 * stays distinguishable from the card fill in light, dark and AMOLED palettes while keeping the
 * muted text contrast intact.
 */
@Composable
private fun GenreChip(label: String) {
    Surface(
        modifier = Modifier.height(MangaCardMetrics.genreHeight),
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

/* --------------------------------------------------------------------------------------- */
/* Badges                                                                                  */
/* --------------------------------------------------------------------------------------- */

/**
 * A compact glass pill carrying the chapter number. It is deliberately small: it names one fact
 * without covering the artwork that the card is about.
 */
@Composable
fun ChapterBadge(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tokens = glassTokens()
    Surface(
        modifier = modifier.height(MangaCardMetrics.badgeHeight),
        shape = RoundedCornerShape(50),
        color = scheme.surface.copy(alpha = if (tokens.dark) 0.86f else 0.92f),
        contentColor = scheme.onSurface,
    ) {
        Box(
            modifier = Modifier.padding(
                horizontal = MangaCardMetrics.badgeHorizontalPadding,
                vertical = MangaCardMetrics.badgeVerticalPadding,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The work's state over the artwork: a quiet surface pill with one coloured dot. The state is
 * still readable at a glance, but it no longer paints a saturated block on every cover.
 */
@Composable
private fun StatusBadge(status: MangaStatus, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tokens = glassTokens()
    Surface(
        modifier = modifier.height(MangaCardMetrics.badgeHeight),
        shape = RoundedCornerShape(50),
        color = scheme.surface.copy(alpha = if (tokens.dark) 0.86f else 0.92f),
        contentColor = scheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = MangaCardMetrics.badgeHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(MangaCardMetrics.statusDotSize)
                    .clip(CircleShape)
                    .background(mangaStatusColor(status)),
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
 * consequence of the width: a phone held sideways shows 3 cards, not 4 or 5 stretched ones.
 * Portrait keeps [MangaCardMetrics.gridMinWidth] as its minimum and adapts to the actual width,
 * so tablets and split-screen windows are handled without a device list.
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
    footer: (@Composable () -> Unit)? = null,
    caption: (@Composable (Manga) -> Unit)? = null,
) {
    LazyVerticalGrid(
        // Portrait stays adaptive, so a phone or a tablet picks the column count its width can
        // hold; landscape asks for three, not for whatever a fixed pixel width happens to give.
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
        verticalArrangement = Arrangement.spacedBy(Spacing.sm + Spacing.xxs),
    ) {
        items(items = mangas, key = { it.key }) { manga ->
            Column {
                MangaListRow(
                    manga = manga,
                    onClick = { onMangaClick(manga) },
                    onLongClick = onMangaLongClick?.let { callback -> { callback(manga) } },
                    context = context,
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
 * the work the reader was looking at is scrolled back into view in the new layout. Nothing is
 * re-fetched, re-ordered or re-selected by the switch.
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
                footer = footer,
                caption = caption,
            )
        }
    }
}
