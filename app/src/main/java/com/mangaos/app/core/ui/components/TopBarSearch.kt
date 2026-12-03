package com.mangaos.app.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.glassPanelFill
import com.mangaos.app.core.ui.LocalReduceMotion

/*
 * The animated search in the top app bar.
 *
 * The bar shows one search icon where the page can be searched. Tapping it turns that icon into
 * the field in place: the title gives way to the text box inside the same bar row, nothing below
 * the bar is recreated, and the page keeps its state and scroll position.
 *
 * The query itself stays owned by the screen's ViewModel — this component only renders the bar
 * and forwards keystrokes, so the debounce and request cancellation remain in one place.
 */

/**
 * A screen's search, bound to the bar. The callbacks are refreshed on every composition through
 * [TopBarSearchConnection] so a stale lambda can never hold an old ViewModel.
 */
class TopBarSearchBinding internal constructor() {
    internal var placeholder: String = ""
    internal var query: () -> String = { "" }
    internal var onQueryChange: (String) -> Unit = {}
}

/**
 * One controller per main shell. The bar is outside the navigation graph, so the screen that is
 * currently on top registers itself here and the bar follows it.
 */
class TopBarSearchController {
    internal var binding: TopBarSearchBinding? by mutableStateOf(null)
    internal var expanded: Boolean by mutableStateOf(false)

    fun close() {
        expanded = false
    }
}

val LocalTopBarSearch = staticCompositionLocalOf<TopBarSearchController?> { null }

/**
 * Registers the calling screen's search with the shell's bar. Call it unconditionally from a
 * searchable screen; leaving the screen removes the icon again.
 */
@Composable
fun TopBarSearchConnection(
    placeholder: String,
    query: () -> String,
    onQueryChange: (String) -> Unit,
) {
    val controller = LocalTopBarSearch.current ?: return
    val binding = remember(controller) { TopBarSearchBinding() }
    SideEffect {
        binding.placeholder = placeholder
        binding.query = query
        binding.onQueryChange = onQueryChange
    }
    DisposableEffect(controller, binding) {
        controller.binding = binding
        onDispose {
            if (controller.binding === binding) {
                controller.binding = null
                controller.expanded = false
            }
        }
    }
}

/** Whether the open field currently holds text, so the icon can show it is filtering. */
@Composable
internal fun isTopBarSearchActive(controller: TopBarSearchController): Boolean {
    val binding = controller.binding ?: return false
    return binding.query().isNotBlank()
}

/** The bar's search / close toggle. Its size never changes, so the bar never reflows. */
@Composable
internal fun TopBarSearchToggle(
    controller: TopBarSearchController,
    modifier: Modifier = Modifier,
) {
    val searching = controller.expanded
    val active = !searching && isTopBarSearchActive(controller)
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    AppIconButton(
        icon = if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
        contentDescription = stringResource(
            if (searching) R.string.cd_close_search else R.string.cd_search,
        ),
        onClick = {
            if (searching) {
                focusManager.clearFocus()
                keyboard?.hide()
                controller.close()
            } else {
                controller.expanded = true
            }
        },
        tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * The field that replaces the title.
 *
 * It is one quiet pane with a focus ring: the fill and the hairline animate to the accent while
 * the keyboard is up, the clear button scales in only when there is something to clear, and the
 * field requests focus on the first frame after it is composed so the keyboard opens against the
 * measured bar instead of bouncing the layout.
 */
@Composable
internal fun TopBarSearchField(
    binding: TopBarSearchBinding,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val reduceMotion = LocalReduceMotion.current
    val duration = MangaMotion.duration(MangaMotion.Standard, reduceMotion)
    val shape = RoundedCornerShape(14.dp)
    val value = binding.query()

    val fill by animateColorAsState(
        targetValue = if (focused) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            glassPanelFill()
        },
        animationSpec = tween(duration),
        label = "searchFieldFill",
    )
    val stroke by animateColorAsState(
        targetValue = if (focused) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(duration),
        label = "searchFieldStroke",
    )
    val iconTint by animateColorAsState(
        targetValue = if (focused) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(duration),
        label = "searchFieldIcon",
    )

    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusRequester.requestFocus()
        keyboard?.show()
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, stroke, shape)
            .padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = iconTint,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 9.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = binding.onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                singleLine = true,
                interactionSource = interaction,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    },
                ),
                decorationBox = { innerTextField ->
                    if (value.isEmpty()) {
                        Text(
                            text = binding.placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                },
            )
        }
        AnimatedVisibility(
            visible = value.isNotEmpty(),
            enter = fadeIn(tween(duration)) + scaleIn(tween(duration), initialScale = 0.7f),
            exit = fadeOut(tween(duration)) + scaleOut(tween(duration), targetScale = 0.7f),
        ) {
            IconButton(
                onClick = { binding.onQueryChange("") },
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.cd_clear_search),
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
