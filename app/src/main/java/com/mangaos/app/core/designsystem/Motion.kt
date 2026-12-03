package com.mangaos.app.core.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing

/**
 * One motion scale for the whole app.
 *
 * Every navigation transition, cross-fade, sheet and press acknowledgement takes its duration
 * from here, so screens cannot drift into their own timings. The values are short on purpose:
 * a transition exists to explain where the new screen came from, not to be watched. Callers
 * read `LocalReduceMotion` and pass the result of [duration] instead of these values when motion
 * is reduced.
 */
object MangaMotion {
    /** Press acknowledgement and small state changes. */
    const val Fast = 120

    /** The default: page transitions, layout switches, sheet content. */
    const val Standard = 180

    /** Only for the palette reveal, which covers a full-screen change. */
    const val Slow = 260

    /**
     * The duration every transition falls back to when motion is reduced.
     *
     * It is deliberately not zero: a zero-length offset or slide animation has no progress
     * fraction, so Compose computes a NaN offset and then throws while rounding it to whole
     * pixels ("Cannot round NaN value"). One millisecond is at most a single frame, so the
     * change still reads as instant while the animation stays well-defined.
     */
    const val Reduced = 1

    /** A duration that is always safe to animate with, reduced motion included. */
    fun duration(baseMillis: Int, reduceMotion: Boolean): Int =
        if (reduceMotion) Reduced else baseMillis

    val Easing = FastOutSlowInEasing
}
