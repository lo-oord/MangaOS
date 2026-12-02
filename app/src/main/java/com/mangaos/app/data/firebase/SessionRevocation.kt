package com.mangaos.app.data.firebase

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The one signal a revoked session raises.
 *
 * [AccountSession] flips it when this install's own session document becomes revoked, and the
 * root of the app answers it with the forced sign-out notice. It is a value, not a message: the
 * dialog stays until the reader acknowledges it, so it cannot be missed by a recomposition.
 */
object SessionRevocation {

    private val _forced = MutableStateFlow(false)
    val forced: StateFlow<Boolean> = _forced.asStateFlow()

    fun raise() {
        _forced.value = true
    }

    fun acknowledge() {
        _forced.value = false
    }
}
