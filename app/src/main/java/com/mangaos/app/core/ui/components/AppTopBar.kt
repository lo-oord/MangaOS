package com.mangaos.app.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mangaos.app.core.designsystem.Dimens
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.designsystem.glassBar
import com.mangaos.app.core.ui.LocalReduceMotion

/**
 * The single header used by every main screen: same height, same alignment,
 * same icon treatment, so no page looks like it was designed separately.
 *
 * When a screen registers a search through [TopBarSearchConnection], the bar shows one search
 * icon. Tapping it swaps the title for the field inside the same row — the page below keeps its
 * state, its scroll position and its composition.
 */
@Composable
fun AppTopBar(
    title: String,
    navigationIcon: ImageVector,
    navigationDescription: String,
    onNavigationClick: () -> Unit,
    modifier: Modifier = Modifier,
    search: TopBarSearchController? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val binding = search?.binding
    val searching = binding != null && search?.expanded == true
    val reduceMotion = LocalReduceMotion.current
    val duration = if (reduceMotion) 0 else MangaMotion.Standard

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.topBarHeight)
            .glassBar()
            .padding(start = Spacing.sm, end = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = searching,
                transitionSpec = {
                    // A short slide in the direction of the swap keeps the eye anchored to the
                    // same spot; nothing outside the title area moves.
                    val enter = fadeIn(tween(duration)) +
                        slideInHorizontally(tween(duration)) { width ->
                            if (searching) width / 8 else -width / 8
                        }
                    val exit = fadeOut(tween(if (reduceMotion) 0 else MangaMotion.Fast)) +
                        slideOutHorizontally(tween(duration)) { width ->
                            if (searching) -width / 8 else width / 8
                        }
                    enter togetherWith exit
                },
                contentAlignment = Alignment.CenterStart,
                label = "topBarSearch",
            ) { open ->
                val current = binding
                if (open && current != null) {
                    TopBarSearchField(
                        binding = current,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconButton(
                            icon = navigationIcon,
                            contentDescription = navigationDescription,
                            onClick = onNavigationClick,
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        // The page's own controls fade out while typing instead of shifting the field sideways.
        AnimatedVisibility(
            visible = !searching,
            enter = fadeIn(tween(duration)),
            exit = fadeOut(tween(if (reduceMotion) 0 else MangaMotion.Fast)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
        // The icon exists only where a screen actually searches; other pages show none.
        val controller = search
        if (controller != null && binding != null) {
            TopBarSearchToggle(controller = controller)
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        trailing?.invoke()
    }
}

/** A screen title block used only where the header title is not repeated. */
@Composable
fun ScreenHeading(text: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
