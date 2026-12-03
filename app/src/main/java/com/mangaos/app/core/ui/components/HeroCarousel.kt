package com.mangaos.app.core.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.MangaTheme
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.LocalReduceMotion
import com.mangaos.app.core.util.appString
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.MangaStatus
import kotlinx.coroutines.delay

/**
 * The featured carousel at the top of the home feed.
 *
 * It uses the real works of the current feed — title, cover, genres, status, rating and newest
 * chapter — and never invents a slide. Autoplay respects reduced motion and stops while the
 * reader is swiping, so the page never moves under a finger. The artwork is cropped by a fixed
 * gradient rather than a blur, which keeps a full-bleed image cheap on low-end devices.
 */
private const val AUTOPLAY_MS = 5_500L
private val HeroHeight = 372.dp

@Composable
fun HeroCarousel(
    mangas: List<Manga>,
    libraryIds: Set<String>,
    onOpen: (Manga) -> Unit,
    onToggleLibrary: (Manga) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mangas.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current
    val pagerState = rememberPagerState(pageCount = { mangas.size })

    LaunchedEffect(pagerState, mangas.size, reduceMotion) {
        if (reduceMotion || mangas.size <= 1) return@LaunchedEffect
        while (true) {
            delay(AUTOPLAY_MS)
            if (!pagerState.isScrollInProgress) {
                val next = (pagerState.currentPage + 1) % mangas.size
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = Spacing.md,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            HeroSlide(
                manga = mangas[page],
                inLibrary = mangas[page].key in libraryIds,
                onOpen = { onOpen(mangas[page]) },
                onToggleLibrary = { onToggleLibrary(mangas[page]) },
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(mangas.size) { index ->
                val selected = pagerState.currentPage == index
                val width by animateDpAsState(
                    targetValue = if (selected) 18.dp else 6.dp,
                    animationSpec = tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion)),
                    label = "heroDot",
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(6.dp)
                        .width(width)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                        ),
                )
            }
        }
    }
}

@Composable
private fun HeroSlide(
    manga: Manga,
    inLibrary: Boolean,
    onOpen: () -> Unit,
    onToggleLibrary: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(HeroHeight)
            .clip(shape),
    ) {
        MangaCoverArt(manga = manga, modifier = Modifier.fillMaxSize())

        // A single vertical scrim: the artwork stays legible and the text never sits on a busy
        // part of the cover. No blur is involved.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.35f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.88f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(Spacing.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                manga.status.takeIf { it != MangaStatus.UNKNOWN }?.let { status ->
                    StatusBadge(status = status)
                    Spacer(Modifier.width(Spacing.sm))
                }
                manga.rating?.takeIf { it > 0.0 }?.let { rating ->
                    Icon(
                        imageVector = Icons.Outlined.Star,
                        contentDescription = null,
                        tint = MangaTheme.tokens.rating,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f", rating),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                manga.latestChapter?.takeIf { it.isNotBlank() }?.let { chapter ->
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = stringResource(R.string.hero_chapter_format, chapter),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.82f),
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = manga.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (manga.genres.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = manga.genres.take(3).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(Spacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(
                    onClick = onOpen,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = Spacing.lg,
                        vertical = Spacing.xs,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.hero_details),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                OutlinedButton(
                    onClick = onToggleLibrary,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        Color.White.copy(alpha = 0.55f),
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = Spacing.md,
                        vertical = Spacing.xs,
                    ),
                ) {
                    Icon(
                        imageVector = if (inLibrary) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        text = stringResource(
                            if (inLibrary) R.string.hero_in_library else R.string.hero_add_library,
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** A small status pill drawn over artwork: dark enough for any cover, tinted by the status. */
@Composable
fun StatusBadge(status: MangaStatus, modifier: Modifier = Modifier) {
    val color = mangaStatusColor(status)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.45f),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color, CircleShape),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = appString(mangaStatusLabel(status)),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}
