package com.mangaos.app.presentation.notifications

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.designsystem.glassPanelBorder
import com.mangaos.app.core.designsystem.glassPanelFill
import com.mangaos.app.core.ui.components.AppDialog
import com.mangaos.app.core.ui.components.AppIconButton
import com.mangaos.app.core.ui.components.CoverImage
import com.mangaos.app.core.ui.components.EmptyState
import com.mangaos.app.core.ui.components.SelectionActionButton
import com.mangaos.app.core.ui.components.SelectionBar
import com.mangaos.app.core.ui.selection.rememberSelectionState
import com.mangaos.app.core.util.appString
import com.mangaos.app.core.util.relativeTime
import com.mangaos.app.domain.model.AppNotification
import com.mangaos.app.domain.model.NotificationType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onOpenWork: (AppNotification) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: NotificationsViewModel = viewModel()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var pendingBulkDelete by remember { mutableStateOf(false) }
    val selection = rememberSelectionState()

    val ids = notifications.map { it.id }
    val chosen = notifications.filter { selection.contains(it.id) }

    // Deleted or newly arrived notifications change the list; the selection follows it.
    LaunchedEffect(ids) { selection.retain(ids) }

    Column(modifier = modifier.fillMaxSize()) {
        if (!selection.active) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                AppIconButton(
                    icon = Icons.Outlined.DoneAll,
                    contentDescription = stringResource(R.string.action_mark_all_read),
                    onClick = viewModel::markAllRead,
                    enabled = notifications.any { !it.isRead },
                )
                AppIconButton(
                    icon = Icons.Outlined.DeleteSweep,
                    contentDescription = stringResource(R.string.action_delete_all),
                    onClick = { confirmDeleteAll = true },
                    enabled = notifications.isNotEmpty(),
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (notifications.isEmpty()) {
                EmptyState(
                    icon = Icons.Outlined.NotificationsNone,
                    title = stringResource(R.string.notifications_empty_title),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    items(items = notifications, key = { it.id }) { notification ->
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                if (value != SwipeToDismissBoxValue.Settled) {
                                    viewModel.delete(notification.id)
                                    true
                                } else {
                                    false
                                }
                            },
                        )
                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            // A swipe would delete an item that is also selected; the bar's
                            // delete action owns deletion while a selection is running.
                            enableDismissFromEndToStart = !selection.active,
                            backgroundContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(MaterialTheme.shapes.medium)
                                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteSweep,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier
                                            .padding(end = Spacing.lg)
                                            .size(20.dp),
                                    )
                                }
                            },
                        ) {
                            NotificationRow(
                                notification = notification,
                                selected = selection.contains(notification.id),
                                onClick = {
                                    if (selection.active) {
                                        selection.toggle(notification.id)
                                    } else {
                                        viewModel.markRead(notification.id)
                                        if (notification.sourceId != null && notification.mangaId != null) {
                                            onOpenWork(notification)
                                        }
                                    }
                                },
                                onLongClick = {
                                    if (selection.active) {
                                        selection.toggle(notification.id)
                                    } else {
                                        selection.start(notification.id)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        if (selection.active) {
            SelectionBar(
                selectedCount = selection.count,
                allSelected = selection.allSelected(ids),
                onToggleSelectAll = {
                    if (selection.allSelected(ids)) selection.clear()
                    else selection.selectAll(ids)
                },
                onClear = { selection.clear() },
            ) {
                SelectionActionButton(
                    icon = Icons.Outlined.DoneAll,
                    labelRes = R.string.action_mark_selected_read,
                    enabled = chosen.any { !it.isRead },
                    onClick = { viewModel.markRead(selection.ids) },
                )
                SelectionActionButton(
                    icon = Icons.Outlined.DeleteSweep,
                    labelRes = R.string.action_delete_selected,
                    enabled = chosen.isNotEmpty(),
                    onClick = { pendingBulkDelete = true },
                )
            }
        }
    }

    if (confirmDeleteAll) {
        AppDialog(
            title = stringResource(R.string.delete_all_notifications_title),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                viewModel.deleteAll()
                confirmDeleteAll = false
            },
            onDismiss = { confirmDeleteAll = false },
        )
    }

    if (pendingBulkDelete) {
        val deleteIds = selection.ids
        AppDialog(
            title = stringResource(R.string.notifications_delete_selected_title),
            message = appString(R.string.notifications_delete_selected_message, deleteIds.size),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                viewModel.delete(deleteIds)
                selection.clear()
                pendingBulkDelete = false
            },
            onDismiss = { pendingBulkDelete = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationRow(
    notification: AppNotification,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val accent = notificationAccent(notification.type)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            notification.isRead -> Color.Transparent
            else -> glassPanelFill()
        },
        border = when {
            selected -> androidx.compose.foundation.BorderStroke(
                2.dp,
                MaterialTheme.colorScheme.primary,
            )
            notification.isRead -> null
            else -> glassPanelBorder()
        },
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            if (notification.coverModel != null) {
                CoverImage(
                    title = notification.title,
                    coverUrl = notification.coverModel,
                    modifier = Modifier
                        .width(38.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(7.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = notificationIcon(notification.type),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notification.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (notification.isRead) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (notification.message.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = notification.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = relativeTime(androidx.compose.ui.platform.LocalContext.current, notification.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
            when {
                selected -> {
                    Spacer(Modifier.width(Spacing.sm))
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                !notification.isRead -> {
                    Spacer(Modifier.width(Spacing.sm))
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

private fun notificationIcon(type: NotificationType) = when (type) {
    NotificationType.NEW_CHAPTER -> Icons.Outlined.NewReleases
    NotificationType.SYSTEM -> Icons.Outlined.Info
}

@Composable
private fun notificationAccent(type: NotificationType): Color = when (type) {
    // The list has one accent — the theme's own — instead of a second green beside it.
    NotificationType.NEW_CHAPTER -> MaterialTheme.colorScheme.primary
    NotificationType.SYSTEM -> MaterialTheme.colorScheme.onSurfaceVariant
}
