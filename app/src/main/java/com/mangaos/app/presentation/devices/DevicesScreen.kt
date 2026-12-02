package com.mangaos.app.presentation.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.TabletMac
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.designsystem.glassPanelBorder
import com.mangaos.app.core.designsystem.glassPanelFill
import com.mangaos.app.core.ui.components.AppDialog
import com.mangaos.app.core.ui.components.EmptyState
import com.mangaos.app.core.util.relativeTimeCompact
import com.mangaos.app.data.firebase.DeviceSession
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.presentation.auth.rememberGoogleSignIn

/**
 * Every session of the signed-in account.
 *
 * The list is a live Firestore snapshot, the rename and the revocation are real writes, and the
 * session of this installation is marked and can never be revoked from here — the reader closes
 * it by signing out.
 */
@Composable
fun DevicesScreen(modifier: Modifier = Modifier) {
    val viewModel: DevicesViewModel = viewModel()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val account by ServiceLocator.account.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var renameTarget by remember { mutableStateOf<DeviceSession?>(null) }
    var revokeTarget by remember { mutableStateOf<DeviceSession?>(null) }
    var confirmAll by remember { mutableStateOf(false) }
    var pendingGoogleTarget by remember { mutableStateOf<DeviceSession?>(null) }
    var googleForAll by remember { mutableStateOf(false) }

    val launchGoogle = rememberGoogleSignIn { result ->
        val token = result.getOrNull()
        val target = pendingGoogleTarget
        when {
            token == null -> Unit
            googleForAll -> viewModel.revokeOthersWithGoogle(token) { }
            target != null -> viewModel.revokeWithGoogle(target.id, token) { }
        }
        pendingGoogleTarget = null
        googleForAll = false
    }

    fun closeDialogs() {
        renameTarget = null
        revokeTarget = null
        confirmAll = false
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (sessions.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Devices,
                title = stringResource(R.string.devices_empty),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = Spacing.screen,
                    end = Spacing.screen,
                    top = Spacing.sm,
                    bottom = Spacing.md,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(items = sessions, key = { it.id }) { session ->
                    DeviceCard(
                        session = session,
                        current = session.id == viewModel.currentId,
                        busy = viewModel.busyAction != null,
                        onRename = { renameTarget = session },
                        onRevoke = { revokeTarget = session },
                    )
                }
                if (sessions.any { it.id != viewModel.currentId }) {
                    item {
                        Spacer(Modifier.size(Spacing.xs))
                        OutlinedButton(
                            onClick = { confirmAll = true },
                            enabled = viewModel.busyAction == null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(stringResource(R.string.devices_sign_out_all))
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.title) }
        AppDialog(
            title = stringResource(R.string.devices_rename_title),
            confirmLabel = stringResource(R.string.action_done),
            onConfirm = {
                viewModel.rename(target.id, name) { }
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
            icon = Icons.Outlined.Edit,
            content = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.devices_rename_title)) },
                )
            },
        )
    }

    revokeTarget?.let { target ->
        var password by remember(target.id) { mutableStateOf("") }
        AppDialog(
            title = stringResource(R.string.devices_sign_out_title),
            message = stringResource(R.string.devices_sign_out_message),
            confirmLabel = stringResource(R.string.devices_sign_out),
            dismissLabel = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                viewModel.revoke(target.id, password) { closeDialogs() }
            },
            onDismiss = { revokeTarget = null },
            icon = Icons.Outlined.Logout,
            content = {
                if (account.hasPassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.devices_password_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (account.hasGoogle) {
                    TextButton(onClick = {
                        pendingGoogleTarget = target
                        googleForAll = false
                        launchGoogle()
                    }) {
                        Text(stringResource(R.string.devices_confirm_google))
                    }
                }
            },
        )
    }

    if (confirmAll) {
        var password by remember { mutableStateOf("") }
        AppDialog(
            title = stringResource(R.string.devices_sign_out_all_title),
            message = stringResource(R.string.devices_sign_out_all_message),
            confirmLabel = stringResource(R.string.devices_sign_out_all),
            dismissLabel = stringResource(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                viewModel.revokeOthers(password) { closeDialogs() }
            },
            onDismiss = { confirmAll = false },
            icon = Icons.Outlined.Logout,
            content = {
                if (account.hasPassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.devices_password_hint)) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (account.hasGoogle) {
                    TextButton(onClick = {
                        pendingGoogleTarget = null
                        googleForAll = true
                        launchGoogle()
                    }) {
                        Text(stringResource(R.string.devices_confirm_google))
                    }
                }
            },
        )
    }

    if (viewModel.failure) {
        AppDialog(
            title = stringResource(R.string.devices_action_failed),
            confirmLabel = stringResource(R.string.action_done),
            onConfirm = viewModel::clearFailure,
            onDismiss = viewModel::clearFailure,
            icon = Icons.Outlined.Devices,
        )
    }
}

@Composable
private fun DeviceCard(
    session: DeviceSession,
    current: Boolean,
    busy: Boolean,
    onRename: () -> Unit,
    onRevoke: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = glassPanelFill(),
        border = glassPanelBorder(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(scheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (session.isTablet) Icons.Outlined.TabletMac
                    else Icons.Outlined.PhoneAndroid,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(Spacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (current) {
                        Spacer(Modifier.width(Spacing.xs))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = scheme.primary.copy(alpha = 0.16f),
                            contentColor = scheme.primary,
                        ) {
                            Text(
                                text = stringResource(R.string.devices_this_device),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = session.osVersion,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.devices_last_active,
                        relativeTimeCompact(context, session.lastActiveAt),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onRename, enabled = !busy) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.devices_rename),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (!current) {
                IconButton(onClick = onRevoke, enabled = !busy) {
                    Icon(
                        imageVector = Icons.Outlined.Logout,
                        contentDescription = stringResource(R.string.devices_sign_out),
                        tint = scheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
