package com.mangaos.app.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing

/**
 * One motion scale for the whole app.
 *
 * Every navigation transition, cross-fade, sheet and press acknowledgement takes its duration
 * from here, so screens cannot drift into their own timings. The values are short on purpose:
 * a transition exists to explain where the new screen came from, not to be watched. Callers
 * read `LocalReduceMotion` and pass 0 instead of these values when motion is reduced.
 */
object MangaMotion {
    /** Press acknowledgement and small state changes. */
    const val Fast = 120

    /** The default: page transitions, layout switches, sheet content. */
    const val Standard = 180

    /** Only for the palette reveal, which covers a full-screen change. */
    const val Slow = 260

    val Easing = FastOutSlowInEasing
}
