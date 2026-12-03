package com.mangaos.app.presentation.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.AppIcon
import com.mangaos.app.core.designsystem.AppTheme
import com.mangaos.app.core.designsystem.GlassSurface
import com.mangaos.app.core.designsystem.IconRole
import com.mangaos.app.core.designsystem.MangaGlass
import com.mangaos.app.core.designsystem.MangaMotion
import com.mangaos.app.core.designsystem.MangaOsIcons
import com.mangaos.app.core.designsystem.Spacing
import com.mangaos.app.core.designsystem.glassPanelFill
import com.mangaos.app.core.designsystem.themeSwatches
import com.mangaos.app.core.ui.Haptics
import com.mangaos.app.core.ui.LocalReduceMotion
import com.mangaos.app.core.ui.components.AppLogo
import com.mangaos.app.core.ui.components.PrimaryButton
import com.mangaos.app.domain.model.OnboardingState
import com.mangaos.app.domain.model.StorageChoice

/**
 * The first-launch wizard. One fixed shell (header, progress, content, actions); only the
 * content of the current step changes, with a short cross-fade, so the screen never reloads and
 * every choice is applied in place.
 */
@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val viewModel: OnboardingViewModel = viewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val direction by viewModel.direction.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val storageError by viewModel.storageError.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let(viewModel::chooseCustomFolder) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.setNotificationsEnabled(granted) }

    fun enableNotifications(enabled: Boolean) {
        if (!enabled) {
            viewModel.setNotificationsEnabled(false)
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setNotificationsEnabled(true)
        }
    }

    if (!ready) {
        // The wizard reads its saved answers before it can draw a step; that moment gets the
        // brand and one quiet spinner instead of a bare progress circle on an empty page.
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AppLogo(size = 64.dp)
                Spacer(Modifier.height(Spacing.lg))
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        return
    }

    val step = state.step.coerceIn(0, OnboardingViewModel.STEP_COUNT - 1)
    val progressTarget = (step + 1).toFloat() / OnboardingViewModel.STEP_COUNT
    val progress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(MangaMotion.duration(260, reduceMotion)),
        label = "onboardingProgress",
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Spacing.lg),
        ) {
            Spacer(Modifier.height(Spacing.lg))
            // The same brand block the account screens open with, so the wizard and the auth
            // flow read as one product instead of two.
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppLogo(size = 60.dp)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.tagline_welcome),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Spacing.lg))

            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(MangaGlass.dialogCorner),
                contentPadding = PaddingValues(Spacing.lg),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.onboarding_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(
                                R.string.onboarding_step_of,
                                step + 1,
                                OnboardingViewModel.STEP_COUNT,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    // A two-layer bar: the reached share of the wizard, animated between steps.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                                RoundedCornerShape(50),
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(6.dp)
                                .background(
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(50),
                                ),
                        )
                    }

                    Spacer(Modifier.height(Spacing.md))
                    Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        // Forward and back move in opposite directions, so the wizard's motion
                        // matches the arrow the reader just pressed; the shift is a tenth of the
                        // width, a nudge rather than a page flip.
                        val duration = MangaMotion.duration(240, reduceMotion)
                        val forward = direction >= 0
                        val enter = fadeIn(tween(duration)) +
                            slideInHorizontally(tween(duration)) { width ->
                                if (forward) width / 10 else -width / 10
                            }
                        val exit = fadeOut(tween(MangaMotion.duration(160, reduceMotion))) +
                            slideOutHorizontally(tween(duration)) { width ->
                                if (forward) -width / 10 else width / 10
                            }
                        enter togetherWith exit
                    },
                    label = "onboardingStep",
                ) { current ->
                    when (current) {
                        OnboardingViewModel.STEP_LANGUAGE -> LanguageStep(
                            selected = state.language,
                            onSelect = viewModel::selectLanguage,
                        )
                        OnboardingViewModel.STEP_THEME -> ThemeStep(
                            selected = state.theme,
                            onSelect = viewModel::selectTheme,
                        )
                        OnboardingViewModel.STEP_STORAGE -> StorageStep(
                            state = state,
                            error = storageError,
                            onDefault = viewModel::chooseDefaultStorage,
                            onPickFolder = { folderPicker.launch(null) },
                        )
                        OnboardingViewModel.STEP_GENRES -> GenresStep(
                            selected = state.genres,
                            onToggle = viewModel::toggleGenre,
                        )
                        OnboardingViewModel.STEP_TYPES -> TypesStep(
                            selected = state.contentTypes,
                            onToggle = viewModel::toggleContentType,
                        )
                        else -> NotificationsStep(
                            enabled = state.notificationsEnabled,
                            onChange = ::enableNotifications,
                        )
                    }
                }
            }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        AnimatedVisibility(visible = step > 0) {
                            TextButton(onClick = { viewModel.back() }) {
                                Text(
                                    text = stringResource(R.string.onboarding_back),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (step == OnboardingViewModel.STEP_GENRES ||
                            step == OnboardingViewModel.STEP_TYPES
                        ) {
                            TextButton(onClick = viewModel::next) {
                                Text(
                                    text = stringResource(R.string.onboarding_skip),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        PrimaryButton(
                            text = if (step == OnboardingViewModel.STEP_COUNT - 1) {
                                stringResource(R.string.onboarding_finish)
                            } else {
                                stringResource(R.string.onboarding_continue)
                            },
                            onClick = {
                                if (step == OnboardingViewModel.STEP_COUNT - 1) {
                                    viewModel.finish(onFinished)
                                } else {
                                    viewModel.next()
                                }
                            },
                            icon = if (step == OnboardingViewModel.STEP_COUNT - 1) {
                                Icons.Outlined.Check
                            } else {
                                MangaOsIcons.next
                            },
                            modifier = Modifier.weight(1.1f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.md))
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* Steps                                                                                    */
/* --------------------------------------------------------------------------------------- */

@Composable
private fun StepScaffold(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        content()
        Spacer(Modifier.height(Spacing.md))
    }
}

@Composable
private fun StepHeader(@StringRes title: Int, @StringRes subtitle: Int, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // One accented tile per step: it gives the wizard a heading that is not just text and
        // tells the reader at a glance which part of the setup they are in.
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    RoundedCornerShape(13.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                icon = icon,
                contentDescription = null,
                role = IconRole.Primary,
                size = 21.dp,
            )
        }
        Spacer(Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(Spacing.lg))
}

@Composable
private fun LanguageStep(selected: String, onSelect: (String) -> Unit) {
    StepScaffold {
        StepHeader(
            R.string.onboarding_language_title,
            R.string.onboarding_language_subtitle,
            icon = MangaOsIcons.language,
        )
        languageOptions().forEach { option ->
            val active = option.code == selected
            SelectionSurface(active = active, onClick = { onSelect(option.code) }) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.nativeName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = option.sample,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SelectionMark(active = active)
                }
            }
            Spacer(Modifier.height(Spacing.xs))
        }
    }
}

@Composable
private fun ThemeStep(selected: AppTheme, onSelect: (AppTheme) -> Unit) {
    val dark = isSystemInDarkTheme()
    StepScaffold {
        StepHeader(
            R.string.onboarding_theme_title,
            R.string.onboarding_theme_subtitle,
            icon = MangaOsIcons.palette,
        )
        // Two equal cards per row, laid out explicitly: a row of weights inside a wrapping
        // FlowRow could leave a half-width card whenever the count changed.
        AppTheme.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                pair.forEach { theme ->
                    ThemePreviewCard(
                        theme = theme,
                        label = stringResource(themeTitle(theme)),
                        dark = dark,
                        active = theme == selected,
                        onClick = { onSelect(theme) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(Spacing.sm))
        }
    }
}

@Composable
private fun StorageStep(
    state: OnboardingState,
    error: Boolean,
    onDefault: () -> Unit,
    onPickFolder: () -> Unit,
) {
    StepScaffold {
        StepHeader(
            R.string.onboarding_storage_title,
            R.string.onboarding_storage_subtitle,
            icon = MangaOsIcons.storage,
        )

        SelectionSurface(
            active = state.storageChoice == StorageChoice.DEFAULT,
            onClick = onDefault,
        ) {
            Row(
                modifier = Modifier.padding(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    icon = MangaOsIcons.storage,
                    contentDescription = null,
                    role = IconRole.Muted,
                    active = state.storageChoice == StorageChoice.DEFAULT,
                    size = 22.dp,
                )
                Spacer(Modifier.width(Spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onboarding_storage_default),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_storage_default_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SelectionMark(active = state.storageChoice == StorageChoice.DEFAULT)
            }
        }

        Spacer(Modifier.height(Spacing.xs))

        SelectionSurface(
            active = state.storageChoice == StorageChoice.CUSTOM,
            onClick = onPickFolder,
        ) {
            Row(
                modifier = Modifier.padding(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    icon = MangaOsIcons.library,
                    contentDescription = null,
                    role = IconRole.Muted,
                    active = state.storageChoice == StorageChoice.CUSTOM,
                    size = 22.dp,
                )
                Spacer(Modifier.width(Spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.onboarding_storage_custom),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = state.folderName
                            ?.takeIf { state.storageChoice == StorageChoice.CUSTOM }
                            ?: stringResource(R.string.onboarding_storage_custom_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = stringResource(
                            if (state.folderUri == null) {
                                R.string.onboarding_storage_pick
                            } else {
                                R.string.onboarding_storage_change
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        AnimatedVisibility(visible = error) {
            Text(
                text = stringResource(R.string.onboarding_storage_denied),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenresStep(selected: Set<String>, onToggle: (String) -> Unit) {
    val view = LocalView.current
    val reduceMotion = LocalReduceMotion.current
    StepScaffold {
        StepHeader(
            R.string.onboarding_genres_title,
            R.string.onboarding_genres_subtitle,
            icon = MangaOsIcons.genreFantasy,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            modifier = Modifier.fillMaxWidth(),
        ) {
            genreOptions.forEach { option ->
                val active = option.id in selected
                // Every colour is animated, so tapping a chip tints it instead of swapping it
                // for a different-looking one. The content colour is the accent itself, which
                // stays readable on the tinted pane in every theme and in AMOLED.
                val fill by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        glassPanelFill()
                    },
                    animationSpec = tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion)),
                    label = "genreFill",
                )
                val stroke by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    animationSpec = tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion)),
                    label = "genreStroke",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    animationSpec = tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion)),
                    label = "genreContent",
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = fill,
                    border = BorderStroke(1.dp, stroke),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .semantics { this.selected = active }
                        .clickable(role = Role.Checkbox) {
                            Haptics.tap(view)
                            onToggle(option.id)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(
                            icon = option.icon,
                            contentDescription = null,
                            role = IconRole.Muted,
                            active = active,
                            size = 16.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(option.label),
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypesStep(selected: Set<String>, onToggle: (String) -> Unit) {
    val view = LocalView.current
    val reduceMotion = LocalReduceMotion.current
    StepScaffold {
        StepHeader(
            R.string.onboarding_types_title,
            R.string.onboarding_types_subtitle,
            icon = MangaOsIcons.library,
        )
        // Three tiles side by side: the whole choice fits on one line, which is what makes this
        // step feel immediate instead of like another list to scroll.
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            contentTypeOptions.forEach { option ->
                val active = option.id in selected
                val fill by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        glassPanelFill()
                    },
                    animationSpec = tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion)),
                    label = "typeFill",
                )
                val stroke by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    animationSpec = tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion)),
                    label = "typeStroke",
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = fill,
                    border = BorderStroke(1.dp, stroke),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 104.dp)
                        .semantics { this.selected = active }
                        .clickable(role = Role.Checkbox) {
                            Haptics.tap(view)
                            onToggle(option.id)
                        },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.sm, vertical = Spacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        AppIcon(
                            icon = option.icon,
                            contentDescription = null,
                            role = IconRole.Muted,
                            active = active,
                            size = 26.dp,
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            text = stringResource(option.label),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        SelectionMark(active = active)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationsStep(enabled: Boolean, onChange: (Boolean) -> Unit) {
    StepScaffold {
        StepHeader(
            R.string.onboarding_notifications_title,
            R.string.onboarding_notifications_desc,
            icon = MangaOsIcons.notification,
        )
        SelectionSurface(active = enabled, onClick = { onChange(!enabled) }) {
            Row(
                modifier = Modifier.padding(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    icon = MangaOsIcons.notification,
                    contentDescription = null,
                    role = IconRole.Muted,
                    active = enabled,
                    activeRole = IconRole.Primary,
                    size = 22.dp,
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.onboarding_notifications_toggle),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = enabled, onCheckedChange = onChange)
            }
        }
        if (!enabled) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.onboarding_notifications_denied),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/* --------------------------------------------------------------------------------------- */
/* Shared pieces                                                                            */
/* --------------------------------------------------------------------------------------- */

@Composable
private fun SelectionSurface(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val reduceMotion = LocalReduceMotion.current
    // Every option is the same glass pane as the card it sits on; the selected one is tinted
    // with the accent instead of switching to an opaque container. Fill and hairline animate,
    // so a tap reads as a state change rather than a redraw.
    val fill by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            glassPanelFill()
        },
        animationSpec = tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion)),
        label = "selectionFill",
    )
    val stroke by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(MangaMotion.duration(MangaMotion.Standard, reduceMotion)),
        label = "selectionStroke",
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = active }
            .clickable(role = Role.RadioButton) {
                Haptics.tap(view)
                onClick()
            },
        shape = RoundedCornerShape(16.dp),
        color = fill,
        border = BorderStroke(1.dp, stroke),
        content = content,
    )
}

/** The single selection mark used by every step; it scales in instead of redrawing the row. */
@Composable
private fun SelectionMark(active: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        modifier = Modifier.size(22.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedVisibility(
                visible = active,
                enter = scaleIn(tween(160)) + fadeIn(tween(140)),
                exit = fadeOut(tween(90)),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    theme: AppTheme,
    label: String,
    dark: Boolean,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val reduceMotion = LocalReduceMotion.current
    val swatches = remember(theme, dark) { themeSwatches(theme, dark) }
    // The label sits on this theme's own preview background, so its colour is derived from that
    // background's luminance — not from whether the system is dark. A light theme previewed while
    // the phone is dark used to get white text on a near-white card and disappear.
    val onPreview = remember(swatches.background) {
        if (swatches.background.luminance() < 0.5f) Color.White else Color.Black
    }
    val strokeWidth by animateDpAsState(
        targetValue = if (active) 2.dp else 1.dp,
        animationSpec = tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion)),
        label = "themeStrokeWidth",
    )
    val strokeColor by animateColorAsState(
        targetValue = if (active) swatches.accent else swatches.surface.copy(alpha = 0.85f),
        animationSpec = tween(MangaMotion.duration(MangaMotion.Fast, reduceMotion)),
        label = "themeStroke",
    )
    Surface(
        modifier = modifier
            .semantics { this.selected = active }
            .clickable(role = Role.RadioButton) {
                Haptics.tap(view)
                onClick()
            },
        shape = RoundedCornerShape(16.dp),
        color = swatches.background,
        border = BorderStroke(strokeWidth, strokeColor),
    ) {
        Column(modifier = Modifier.padding(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(swatches.accent, CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(swatches.surface, CircleShape),
                )
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(visible = active) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = swatches.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            // A miniature page: one accent bar and one quiet line, so the palette is read as a
            // screen rather than as two dots.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(swatches.surface, RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 8.dp),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(4.dp)
                            .background(swatches.accent.copy(alpha = 0.9f), RoundedCornerShape(2.dp)),
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.35f)
                            .height(3.dp)
                            .background(onPreview.copy(alpha = 0.35f), RoundedCornerShape(2.dp)),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = onPreview.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
            )
        }
    }
}

private data class LanguageOption(val code: String, val nativeName: String, val sample: String)

private fun languageOptions(): List<LanguageOption> = listOf(
    LanguageOption("ar", "العربية", "قراءة المانجا والمانهوا"),
    LanguageOption("en", "English", "Read manga and manhwa"),
    LanguageOption("ja", "日本語", "マンガとマンファを読む"),
)
