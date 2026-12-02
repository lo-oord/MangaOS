package com.mangaos.app.presentation.devices

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mangaos.app.data.firebase.AuthFailure
import com.mangaos.app.data.firebase.AuthReason
import com.mangaos.app.data.firebase.DeviceSession
import com.mangaos.app.data.firebase.DeviceRegistry
import com.mangaos.app.data.firebase.FirebaseAuthManager
import com.mangaos.app.di.ServiceLocator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The devices screen's only state: the account's sessions and the outcome of the last action.
 *
 * Every write is a Firestore write; the list follows the snapshot listener, so another device's
 * rename or revocation lands here without a manual refresh.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DevicesViewModel : ViewModel() {

    private val registry: DeviceRegistry = ServiceLocator.devices
    private val accounts = ServiceLocator.accounts

    /** The session of this installation, so the list can mark it and never revoke it blindly. */
    val currentId: String = registry.sessionId

    val sessions: StateFlow<List<DeviceSession>> = ServiceLocator.account.state
        // A refresh can briefly report no uid; that must never empty a list on screen, and a
        // real sign-out closes this screen anyway.
        .mapNotNull { it.uid }
        .distinctUntilChanged()
        .flatMapLatest { uid -> registry.sessions(uid) }
        // A dropped listener (a token refresh, a flaky network, a rules read that briefly fails)
        // retries instead of clearing a list the reader is looking at.
        .retryWhen { _, attempt ->
            delay(1_500L * (attempt + 1))
            attempt < 5
        }
        .catch { }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var busyAction by mutableStateOf<String?>(null)
        private set
    var failure by mutableStateOf(false)
        private set

    fun clearFailure() {
        failure = false
    }

    fun rename(id: String, name: String, done: () -> Unit) = run("rename-$id", done) {
        val uid = FirebaseAuthManager.uid ?: return@run
        registry.rename(uid, id, name)
    }

    /** A password account proves itself with its password before another session is ended. */
    fun revoke(id: String, password: String, done: () -> Unit) = run("revoke-$id", done) {
        val uid = FirebaseAuthManager.uid ?: return@run
        if (password.isBlank()) throw AuthFailure(AuthReason.GENERIC)
        FirebaseAuthManager.reauthenticate(password)
        registry.revoke(uid, id)
    }

    /** A Google-only account proves itself with a fresh Google credential instead. */
    fun revokeWithGoogle(id: String, idToken: String, done: () -> Unit) = run("revoke-$id", done) {
        val uid = FirebaseAuthManager.uid ?: return@run
        FirebaseAuthManager.reauthenticateWithGoogle(idToken)
        registry.revoke(uid, id)
    }

    fun revokeOthers(password: String, done: () -> Unit) = run("revoke-others", done) {
        val uid = FirebaseAuthManager.uid ?: return@run
        if (password.isBlank()) throw AuthFailure(AuthReason.GENERIC)
        FirebaseAuthManager.reauthenticate(password)
        registry.revokeOthers(uid)
    }

    fun revokeOthersWithGoogle(idToken: String, done: () -> Unit) = run("revoke-others", done) {
        val uid = FirebaseAuthManager.uid ?: return@run
        FirebaseAuthManager.reauthenticateWithGoogle(idToken)
        registry.revokeOthers(uid)
    }

    private fun run(key: String, done: () -> Unit, block: suspend () -> Unit) {
        if (busyAction != null) return
        busyAction = key
        failure = false
        viewModelScope.launch {
            try {
                block()
                done()
            } catch (_: AuthFailure) {
                failure = true
            } catch (_: Exception) {
                failure = true
            } finally {
                busyAction = null
            }
        }
    }
}
