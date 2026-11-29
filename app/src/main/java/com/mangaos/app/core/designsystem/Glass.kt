package com.mangaos.app.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The surface system.
 *
 * One source of truth for every raised surface in MangaOS: cards, the top bar, the reader's
 * controls, bottom sheets, dialogs and menus. Nothing here hard-codes a colour — the tokens are
 * derived from the active [MaterialTheme] colour scheme, so all eight themes and the AMOLED mode
 * stay consistent, and a theme change recolours every surface on the next frame.
 *
 * The surfaces are deliberately quiet: a single translucent fill and one neutral hairline. There
 * is no blur pass, no coloured glow and no per-element accent border, which keeps large lists at
 * full frame rate and keeps the pages from looking busy.
 */
object MangaGlass {

    /** Corner radius shared by every glass container. */
    val corner = 16.dp

    /** Tighter radius for dialogs and menus, which sit inside a scrim. */
    val dialogCorner = 20.dp

    /** Hairline border width; a single value so no surface looks heavier than another. */
    val borderWidth = 1.dp
}

/** Resolved surface values for the palette that is currently applied. */
@Immutable
data class GlassTokens(
    /** Translucent fill drawn over whatever is behind the surface. */
    val background: Color,
    /** Hairline outline that separates the surface from the background. */
    val border: Color,
    /** Kept for callers that used to draw a sheen; no longer painted by the system. */
    val highlight: Color,
    /** Scrim used behind dialogs and sheets. */
    val scrim: Color,
    /** Drop shadow; zero in the dark palette where a shadow would only smear the edge. */
    val shadow: Dp,
    /** True when the active palette is dark, for the few callers that need a contrast nudge. */
    val dark: Boolean,
)

@Composable
fun glassTokens(): GlassTokens {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) {
        // The surface is the theme's own surface, not an arbitrary grey: in the light palette it
        // is a bright pane that never disappears into the background, in the dark one it is a
        // lifted pane that never turns into a halo.
        val dark = scheme.background.luminance() < 0.5f
        GlassTokens(
            background = if (dark) {
                scheme.surfaceContainerHigh
            } else {
                scheme.surface
            },
            // A neutral hairline, never the theme accent: an accent line on every panel is what
            // made the interface look striped.
            border = scheme.outlineVariant,
            highlight = Color.Transparent,
            scrim = scheme.scrim.copy(alpha = if (dark) 0.62f else 0.42f),
            shadow = if (dark) 0.dp else 2.dp,
            dark = dark,
        )
    }
}

/**
 * The fill of a panel. Screens use this instead of an opaque container colour so every card, row
 * and sheet is the same pane over the page.
 */
@Composable
fun glassPanelFill(): Color = glassTokens().background

/** The hairline that outlines a panel. */
@Composable
fun glassPanelBorder(): BorderStroke = BorderStroke(MangaGlass.borderWidth, glassTokens().border)

/**
 * The page background every screen sits on: the theme's canvas with one very soft accent wash
 * behind the header. It is what the translucent panels are made of — without a wash behind them,
 * the surfaces would read as flat grey — and it is a single static gradient, drawn once: no
 * animation, no blur pass, no extra layer.
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val dark = glassTokens().dark
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            scheme.primary.copy(alpha = if (dark) 0.10f else 0.06f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.18f, -size.height * 0.05f),
                        radius = size.width * 1.05f,
                    ),
                )
            },
        content = content,
    )
}

/**
 * The toolbar used by top bars: the same fill as every other surface plus one hairline along its
 * bottom edge, which is what separates a floating bar from the page content.
 */
@Composable
fun Modifier.glassBar(): Modifier {
    val tokens = glassTokens()
    return this
        .shadow(tokens.shadow, clip = false)
        .background(tokens.background)
        .drawBehind {
            drawLine(
                color = tokens.border,
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = MangaGlass.borderWidth.toPx(),
            )
        }
}

/**
 * A raised container: a hairline neutral border, a quiet shadow in light palettes and the shared
 * fill. Every popup, card and floating control is built on this one composable.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(MangaGlass.corner),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    bordered: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val tokens = glassTokens()
    Box(
        modifier = modifier
            .shadow(tokens.shadow, shape, clip = false)
            .clip(shape)
            .background(tokens.background)
            .then(
                if (bordered) {
                    Modifier.border(MangaGlass.borderWidth, tokens.border, shape)
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        content = content,
    )
}
