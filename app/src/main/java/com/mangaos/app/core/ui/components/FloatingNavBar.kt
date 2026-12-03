package com.mangaos.app.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.MangaTheme
import com.mangaos.app.core.ui.Haptics
import com.mangaos.app.core.ui.LocalReduceMotion

/** One primary destination in the floating bar. */
data class NavBarItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badge: Int = 0,
)

/**
 * The primary navigation: a compact floating capsule with exactly three destinations.
 *
 * It sits above the content instead of reserving a strip of the screen, so every page can end
 * with its own background. The selected destination is painted with the blue gradient and the
 * others stay quiet; labels are always visible so the bar never depends on icon recognition.
 * Everything is a plain coloured surface — no blur — which keeps it cheap on low-memory phones.
 */
@Composable
fun FloatingNavBar(
    items: List<NavBarItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val selectedIndex = items.indexOfFirst { it.route == selectedRoute }

    Surface(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.30f),
                spotColor = Color.Black.copy(alpha = 0.35f),
            )
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), shape),
        shape = shape,
        color = scheme.surfaceContainerHigh.copy(alpha = 0.98f),
        contentColor = scheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .height(58.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEachIndexed { index, item ->
                NavBarTab(
                    item = item,
                    selected = index == selectedIndex,
                    onClick = { onSelect(item.route) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun NavBarTab(
    item: NavBarItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val tokens = MangaTheme.tokens
    val reduceMotion = LocalReduceMotion.current
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    val shape = RoundedCornerShape(50)
    val pill by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion)),
        label = "navPill",
    )
    val contentColor = if (selected) scheme.onPrimary else scheme.onSurfaceVariant

    Box(
        modifier = modifier
            .semantics {
                this.selected = selected
                role = Role.Tab
            }
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null) {
                Haptics.tap(view)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (pill > 0f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(scheme.primary.copy(alpha = pill), tokens.progress.copy(alpha = pill)),
                        ),
                    ),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            Box {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(21.dp),
                )
                if (item.badge > 0) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(start = 10.dp),
                        shape = CircleShape,
                        color = scheme.error,
                        contentColor = scheme.onError,
                    ) {
                        Text(
                            text = if (item.badge > 9) "9+" else item.badge.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
