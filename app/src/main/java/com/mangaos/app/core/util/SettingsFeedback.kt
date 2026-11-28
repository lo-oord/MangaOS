package com.mangaos.app.core.util

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * One channel for "a preference could not be saved". The repositories report a failure here
 * after logging it, and the app shell shows a single message instead of letting the write
 * error crash the process or disappear silently. Nothing else is retried automatically: the
 * stored value is still the old one, which is a state the user can act on.
 */
object SettingsFeedback {

    private val _failures = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val failures: SharedFlow<Unit> = _failures.asSharedFlow()

    fun reportFailure() {
        _failures.tryEmit(Unit)
    }
}
