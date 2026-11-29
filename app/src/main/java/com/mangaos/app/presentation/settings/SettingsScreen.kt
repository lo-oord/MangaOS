package com.mangaos.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.ui.components.SettingsRow
import com.mangaos.app.core.ui.components.SettingsSection as SettingsGroup

/**
 * The settings hub. It lists one row per section and nothing else: every option lives on the
 * section's own screen, so a control appears in exactly one place and the two copies that
 * could drift apart are gone. [SettingsSection] is the single list both screens share.
 */
@Composable
fun SettingsScreen(
    onOpenSection: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.screen,
            end = Spacing.screen,
            top = Spacing.xs,
            bottom = Spacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            SettingsGroup {
                SettingsSection.entries.forEachIndexed { index, section ->
                    SettingsRow(
                        icon = section.icon,
                        title = stringResource(section.titleRes),
                        subtitle = stringResource(section.descriptionRes),
                        showDivider = index != SettingsSection.entries.lastIndex,
                        onClick = { onOpenSection(section) },
                    )
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.settings_hub_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.xs),
            )
        }
        item { Spacer(Modifier.height(Spacing.xl)) }
    }
}
