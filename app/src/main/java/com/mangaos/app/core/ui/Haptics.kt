package com.mangaos.app.core.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * One place that answers "should this touch buzz?". The preference is pushed here once, from
 * the root composable, so a control deep in a screen never has to read settings itself.
 */
object Haptics {

    @Volatile
    var enabled: Boolean = true

    fun tap(view: View?) {
        if (!enabled || view == null) return
        // A device without a vibrator, or a view that already left the window, must never
        // turn a tap into a crash.
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
    }
}

/** False when the reader turned touch effects off, so controls stop animating on press. */
val LocalTouchEffects = staticCompositionLocalOf { true }
