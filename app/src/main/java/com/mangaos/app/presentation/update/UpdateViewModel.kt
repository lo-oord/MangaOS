package com.mangaos.app.presentation.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mangaos.app.data.update.UpdateChecker
import com.mangaos.app.data.update.UpdateRelease
import com.mangaos.app.di.ServiceLocator
import java.io.File
import kotlinx.coroutines.launch

/** What the update dialog is showing right now. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(val release: UpdateRelease) : UpdateState
    data class Downloading(val release: UpdateRelease, val progress: Float) : UpdateState
    data class Ready(val release: UpdateRelease, val file: File) : UpdateState
    data class Failed(val release: UpdateRelease?, val downloading: Boolean) : UpdateState
}

/**
 * The updater's only state holder.
 *
 * The check runs once when the app opens, at most every few hours, and never for a version the
 * reader already postponed. The download continues in this view model, so rotating the phone or
 * opening another screen does not restart it.
 */
class UpdateViewModel : ViewModel() {

    private val context: Context = ServiceLocator.appContext
    private val checker = UpdateChecker(context)
    private var skippedTag: String? = null
    private var checkedThisLaunch = false

    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    val currentVersion: String get() = checker.currentVersion

    /** Called when the app opens; a throttled check, and never a second one in the same launch. */
    fun autoCheck() {
        if (checkedThisLaunch) return
        checkedThisLaunch = true
        if (!shouldCheckNow()) return
        check(manual = false)
    }

    fun checkNow() {
        check(manual = true)
    }

    private fun check(manual: Boolean) {
        if (state is UpdateState.Checking || state is UpdateState.Downloading) return
        viewModelScope.launch {
            state = UpdateState.Checking
            val release = runCatching { checker.latest() }.getOrNull()
            // Even "no update" counts as a check, so the hourly window is not refetched.
            if (release != null) markChecked()
            state = when {
                release == null -> UpdateState.Idle
                !checker.isNewer(release) -> UpdateState.Idle
                !manual && release.tag == skippedTag -> UpdateState.Idle
                else -> UpdateState.Available(release)
            }
        }
    }

    /** "Later" hides this version until the next launch, and never hides a newer one. */
    fun postpone() {
        val release = (state as? UpdateState.Available)?.release ?: return
        skippedTag = release.tag
        state = UpdateState.Idle
    }

    fun download() {
        val release = when (val current = state) {
            is UpdateState.Available -> current.release
            is UpdateState.Failed -> current.release
            else -> null
        } ?: return
        state = UpdateState.Downloading(release, 0f)
        viewModelScope.launch {
            runCatching {
                checker.download(release) { progress ->
                    // A pure state write; the dialog reads it directly.
                    val active = state
                    if (active is UpdateState.Downloading) {
                        state = UpdateState.Downloading(active.release, progress)
                    }
                }
            }.onSuccess { file ->
                state = UpdateState.Ready(release, file)
            }.onFailure {
                state = UpdateState.Failed(release, downloading = true)
            }
        }
    }

    /**
     * The intent to launch: the system's "install unknown apps" page while the permission is off,
     * otherwise the installer for the downloaded file. Launching it may still throw on a device
     * with no installer, which the caller handles.
     */
    fun installIntent(): android.content.Intent? {
        val ready = state as? UpdateState.Ready ?: return null
        return if (checker.canInstall()) checker.installIntent(ready.file)
        else checker.installPermissionIntent()
    }

    fun dismissFailure() {
        state = UpdateState.Idle
    }

    fun dismissReady() {
        state = UpdateState.Idle
    }

    private fun shouldCheckNow(): Boolean {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = preferences.getLong(KEY_LAST_CHECK, 0L)
        return System.currentTimeMillis() - last >= CHECK_INTERVAL_MS
    }

    private fun markChecked() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            .apply()
    }

    private companion object {
        const val PREFS = "mangaos_update"
        const val KEY_LAST_CHECK = "last_check"
        const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }
}
