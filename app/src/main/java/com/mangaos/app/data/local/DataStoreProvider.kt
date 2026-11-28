package com.mangaos.app.data.local

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

private const val PREFS_NAME = "mangaos_settings"
private const val TAG = "MangaOsDataStore"

/**
 * A preferences file that cannot be parsed is replaced with defaults instead of throwing on
 * every read. Without this, one corrupt write leaves the app crashing at launch with no way
 * back except clearing its data.
 */
private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(
    name = PREFS_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { error ->
        Log.e(TAG, "Stored preferences were unreadable; falling back to defaults", error)
        emptyPreferences()
    },
)

val Context.mangaOsDataStore: DataStore<Preferences> get() = settingsStore

/**
 * Settings reads must never take the process down. A genuine I/O failure is logged and the
 * session continues on defaults, which is recoverable; the alternative is a crash loop that
 * the user cannot escape. Cancellation and programming errors are still propagated.
 */
val DataStore<Preferences>.safeData: Flow<Preferences>
    get() = data.catch { error ->
        if (error is IOException) {
            Log.e(TAG, "Could not read stored preferences; using defaults", error)
            emit(emptyPreferences())
        } else {
            throw error
        }
    }
