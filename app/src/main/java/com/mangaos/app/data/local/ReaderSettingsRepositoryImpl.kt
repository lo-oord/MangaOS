package com.mangaos.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import android.util.Log
import com.mangaos.app.core.util.SettingsFeedback
import com.mangaos.app.domain.model.ImageFit
import com.mangaos.app.domain.model.ReaderBackground
import com.mangaos.app.domain.model.ReaderMode
import com.mangaos.app.domain.model.ReaderSettings
import com.mangaos.app.domain.repository.ReaderSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Reader preferences, stored next to the rest of the app's settings.
 *
 * Two rules keep this safe:
 *  - reading never throws: every stored value is decoded leniently and then clamped into the
 *    range the UI can render, so a legacy or corrupt value cannot crash a screen;
 *  - writing is coalesced: dragging a slider produces one persisted update instead of one per
 *    frame, and an update that changes nothing is not written at all.
 */
class ReaderSettingsRepositoryImpl(
    private val dataStore: DataStore<Preferences>,
) : ReaderSettingsRepository {

    private object Keys {
        val mode = stringPreferencesKey("reader_mode")
        val autoWebtoon = booleanPreferencesKey("reader_auto_webtoon")
        val continuous = booleanPreferencesKey("reader_continuous")
        val keepScreen = booleanPreferencesKey("reader_keep_screen")
        val fullscreen = booleanPreferencesKey("reader_fullscreen")
        val hideStatus = booleanPreferencesKey("reader_hide_status")
        val imageFit = stringPreferencesKey("reader_image_fit")
        val zoom = booleanPreferencesKey("reader_zoom")
        val margins = intPreferencesKey("reader_margins")
        val spacing = intPreferencesKey("reader_spacing")
        val bg = stringPreferencesKey("reader_bg")
        val brightness = floatPreferencesKey("reader_brightness")
        val contrast = floatPreferencesKey("reader_contrast")
        val saturation = floatPreferencesKey("reader_saturation")
        val hue = floatPreferencesKey("reader_hue")
        val grayscale = booleanPreferencesKey("reader_grayscale")
        val invert = booleanPreferencesKey("reader_invert")
        val autoScroll = booleanPreferencesKey("reader_autoscroll")
        val autoScrollSpeed = floatPreferencesKey("reader_autoscroll_speed")
        val preloadImages = intPreferencesKey("reader_preload_images")
        val preloadChapters = intPreferencesKey("reader_preload_chapters")
        val cacheSize = intPreferencesKey("reader_cache_size")
        val showTop = booleanPreferencesKey("reader_show_top")
        val showBottom = booleanPreferencesKey("reader_show_bottom")
        val autoHide = booleanPreferencesKey("reader_auto_hide")
        val autoHideDelay = longPreferencesKey("reader_auto_hide_delay")
        val showProgress = booleanPreferencesKey("reader_show_progress")
        val orientation = intPreferencesKey("reader_orientation")

        /** Exactly the reader's own keys. Reset must never touch the user's library. */
        val all: List<Preferences.Key<*>> = listOf(
            mode, autoWebtoon, continuous, keepScreen, fullscreen, hideStatus, imageFit, zoom,
            margins, spacing, bg, brightness, contrast, saturation, hue, grayscale, invert,
            autoScroll, autoScrollSpeed, preloadImages, preloadChapters, cacheSize, showTop,
            showBottom, autoHide, autoHideDelay, showProgress, orientation,
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    /** The newest value the user asked for; it is the base of the next change. */
    private var latest: ReaderSettings? = null

    /** Bumped on every change so the writer below always persists the final value. */
    private val revisions = MutableStateFlow(0L)

    init {
        scope.launch {
            // Every burst of changes is collapsed into one write, 60 ms after the last one.
            revisions.drop(1).collectLatest {
                delay(WRITE_DEBOUNCE_MS)
                persist()
            }
        }
    }

    override val settings: Flow<ReaderSettings> = dataStore.safeData.map { it.toReaderSettings() }

    override suspend fun update(transform: (ReaderSettings) -> ReaderSettings) {
        mutex.withLock {
            val current = current()
            val next = transform(current).sanitized()
            // A slider that lands on the value it already had is not a change.
            if (next == current) return@withLock
            latest = next
            revisions.value += 1
        }
    }

    override suspend fun reset() {
        mutex.withLock { latest = ReaderSettings() }
        attempt("Could not reset the reader settings") {
            dataStore.edit { preferences -> Keys.all.forEach { preferences.remove(it) } }
        }
    }

    private suspend fun persist() {
        val snapshot = mutex.withLock { latest } ?: return
        attempt("Could not save the reader settings") {
            dataStore.edit { preferences ->
                if (preferences.toReaderSettings() != snapshot) preferences.write(snapshot)
            }
        }
    }

    private suspend fun current(): ReaderSettings {
        latest?.let { return it }
        val loaded = dataStore.safeData.first().toReaderSettings().sanitized()
        latest = loaded
        return loaded
    }

    private suspend inline fun attempt(message: String, block: () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // The stored value stays as it was, so the UI keeps showing what is really saved.
            Log.e(TAG, message, error)
            SettingsFeedback.reportFailure()
        }
    }

    private fun Preferences.toReaderSettings(): ReaderSettings = ReaderSettings(
        readingMode = ReaderMode.fromStorage(this[Keys.mode]),
        autoWebtoonDetection = this[Keys.autoWebtoon] ?: true,
        continuousReading = this[Keys.continuous] ?: true,
        keepScreenOn = this[Keys.keepScreen] ?: true,
        fullscreen = this[Keys.fullscreen] ?: false,
        hideStatusBar = this[Keys.hideStatus] ?: false,
        imageFit = ImageFit.fromStorage(this[Keys.imageFit]),
        zoomEnabled = this[Keys.zoom] ?: true,
        marginsDp = this[Keys.margins] ?: 0,
        imageSpacingDp = this[Keys.spacing] ?: 4,
        backgroundColor = ReaderBackground.fromStorage(this[Keys.bg]),
        brightness = this[Keys.brightness] ?: 1f,
        contrast = this[Keys.contrast] ?: 1f,
        saturation = this[Keys.saturation] ?: 1f,
        hue = this[Keys.hue] ?: 0f,
        grayscale = this[Keys.grayscale] ?: false,
        invertColors = this[Keys.invert] ?: false,
        autoScroll = this[Keys.autoScroll] ?: false,
        autoScrollSpeed = this[Keys.autoScrollSpeed] ?: 1f,
        preloadImages = this[Keys.preloadImages] ?: 3,
        preloadChapters = this[Keys.preloadChapters] ?: 1,
        cacheSizeMb = this[Keys.cacheSize] ?: 64,
        showTopBar = this[Keys.showTop] ?: true,
        showBottomBar = this[Keys.showBottom] ?: true,
        autoHideControls = this[Keys.autoHide] ?: true,
        autoHideDelayMs = this[Keys.autoHideDelay] ?: 3000L,
        showProgressPercent = this[Keys.showProgress] ?: true,
        screenOrientation = this[Keys.orientation] ?: 0,
    ).sanitized()

    private fun MutablePreferences.write(value: ReaderSettings) {
        this[Keys.mode] = value.readingMode.name
        this[Keys.autoWebtoon] = value.autoWebtoonDetection
        this[Keys.continuous] = value.continuousReading
        this[Keys.keepScreen] = value.keepScreenOn
        this[Keys.fullscreen] = value.fullscreen
        this[Keys.hideStatus] = value.hideStatusBar
        this[Keys.imageFit] = value.imageFit.name
        this[Keys.zoom] = value.zoomEnabled
        this[Keys.margins] = value.marginsDp
        this[Keys.spacing] = value.imageSpacingDp
        this[Keys.bg] = value.backgroundColor.name
        this[Keys.brightness] = value.brightness
        this[Keys.contrast] = value.contrast
        this[Keys.saturation] = value.saturation
        this[Keys.hue] = value.hue
        this[Keys.grayscale] = value.grayscale
        this[Keys.invert] = value.invertColors
        this[Keys.autoScroll] = value.autoScroll
        this[Keys.autoScrollSpeed] = value.autoScrollSpeed
        this[Keys.preloadImages] = value.preloadImages
        this[Keys.preloadChapters] = value.preloadChapters
        this[Keys.cacheSize] = value.cacheSizeMb
        this[Keys.showTop] = value.showTopBar
        this[Keys.showBottom] = value.showBottomBar
        this[Keys.autoHide] = value.autoHideControls
        this[Keys.autoHideDelay] = value.autoHideDelayMs
        this[Keys.showProgress] = value.showProgressPercent
        this[Keys.orientation] = value.screenOrientation
    }

    private companion object {
        const val TAG = "ReaderSettings"
        const val WRITE_DEBOUNCE_MS = 60L
    }
}
