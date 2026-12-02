package com.mangaos.app.presentation.update

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.components.AppDialog
import com.mangaos.app.core.designsystem.glassPanelBorder
import com.mangaos.app.core.designsystem.glassPanelFill

/**
 * Hosts the updater for the whole app.
 *
 * The check happens once per launch (and at most every few hours). The dialog is the only entry
 * point: version, what changed, and the two honest choices — update now, or later. Downloading,
 * installing and the Android permission for unknown sources all happen from here, and the
 * confirmation screen is always Android's own installer, never a silent install.
 */
@Composable
fun UpdateHost() {
    val viewModel: UpdateViewModel = viewModel()
    val context = LocalContext.current

    LaunchedEffect(Unit) { viewModel.autoCheck() }

    val state = viewModel.state
    val visible = state is UpdateState.Available ||
        state is UpdateState.Downloading ||
        state is UpdateState.Ready ||
        state is UpdateState.Failed
    if (!visible) return

    when (val current = state) {
        is UpdateState.Available -> UpdateCard(
            version = current.release.version,
            notes = current.release.notes,
            progress = null,
            failed = false,
            installing = false,
            onPrimary = viewModel::download,
            onLater = viewModel::postpone,
        )
        is UpdateState.Downloading -> UpdateCard(
            version = current.release.version,
            notes = current.release.notes,
            progress = current.progress,
            failed = false,
            installing = false,
            onPrimary = {},
            onLater = null,
        )
        is UpdateState.Ready -> UpdateCard(
            version = current.release.version,
            notes = current.release.notes,
            progress = 1f,
            failed = false,
            installing = true,
            onPrimary = {
                val intent: Intent? = viewModel.installIntent()
                if (intent != null) runCatching { context.startActivity(intent) }
            },
            onLater = viewModel::dismissReady,
        )
        is UpdateState.Failed -> UpdateCard(
            version = current.release?.version.orEmpty(),
            notes = current.release?.notes.orEmpty(),
            progress = null,
            failed = true,
            installing = false,
            onPrimary = viewModel::download,
            onLater = viewModel::dismissFailure,
        )
        else -> Unit
    }
}

/**
 * One floating card for every stage. The buttons change with the stage, but the version and the
 * release notes stay in place, so the reader never loses what they are installing.
 */
@Composable
private fun UpdateCard(
    version: String,
    notes: String,
    progress: Float?,
    failed: Boolean,
    installing: Boolean,
    onPrimary: () -> Unit,
    onLater: (() -> Unit)?,
) {
    val notesText = remember(notes) { notes.lineSequence().joinToString("\n") { it.trimEnd() }.trim() }
    AppDialog(
        title = stringResource(R.string.update_title, version.ifBlank { "—" }),
        message = if (installing) {
            stringResource(R.string.update_ready_message)
        } else if (failed) {
            stringResource(R.string.update_failed_message)
        } else {
            stringResource(R.string.update_message)
        },
        confirmLabel = when {
            installing -> stringResource(R.string.update_install)
            failed -> stringResource(R.string.update_retry)
            progress != null -> stringResource(R.string.update_downloading)
            else -> stringResource(R.string.update_now)
        },
        dismissLabel = if (onLater == null) null else stringResource(R.string.update_later),
        onConfirm = { if (progress == null || installing || failed) onPrimary() },
        onDismiss = { onLater?.invoke() },
        icon = Icons.Outlined.SystemUpdate,
        content = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = glassPanelFill(),
                border = glassPanelBorder(),
            ) {
                Column(modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.update_changes_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = notesText.ifBlank { stringResource(R.string.update_no_notes) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 12,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }

            if (progress != null && !installing && !failed) {
                val percent = (progress.coerceIn(0f, 1f) * 100f).toInt()
                Spacer(Modifier.height(Spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.update_progress_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }

            if (installing) {
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    text = stringResource(R.string.update_permission_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
