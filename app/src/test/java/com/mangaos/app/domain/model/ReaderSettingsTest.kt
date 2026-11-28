package com.mangaos.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Settings are the one part of the app that is written by old builds and read by new ones, so
 * these tests pin the two guarantees the reader relies on: an unknown stored value never
 * throws, and a value outside the range the UI can render is clamped instead of being used.
 */
class ReaderSettingsTest {

    @Test
    fun `unknown reader modes fall back instead of throwing`() {
        assertEquals(ReaderMode.VERTICAL, ReaderMode.fromStorage(null))
        assertEquals(ReaderMode.VERTICAL, ReaderMode.fromStorage(""))
        assertEquals(ReaderMode.VERTICAL, ReaderMode.fromStorage("GALLERY"))
        assertEquals(ReaderMode.HORIZONTAL_RTL, ReaderMode.fromStorage("rtl"))
        assertEquals(ReaderMode.HORIZONTAL_LTR, ReaderMode.fromStorage("LTR"))
        assertEquals(ReaderMode.DOUBLE_PAGE, ReaderMode.fromStorage("DOUBLE"))
        assertEquals(ReaderMode.SINGLE_PAGE, ReaderMode.fromStorage("single"))
        assertEquals(ReaderMode.WEBTOON, ReaderMode.fromStorage("STRIP"))
    }

    @Test
    fun `unknown image fits and backgrounds fall back instead of throwing`() {
        assertEquals(ImageFit.FIT_WIDTH, ImageFit.fromStorage("WEIRD"))
        assertEquals(ImageFit.FIT_WIDTH, ImageFit.fromStorage(null))
        assertEquals(ImageFit.ORIGINAL, ImageFit.fromStorage("original"))
        assertEquals(ImageFit.FIT_SCREEN, ImageFit.fromStorage("CONTAIN"))

        assertEquals(ReaderBackground.BLACK, ReaderBackground.fromStorage("PURPLE"))
        assertEquals(ReaderBackground.BLACK, ReaderBackground.fromStorage(null))
        assertEquals(ReaderBackground.GRAY, ReaderBackground.fromStorage("grey"))
        assertEquals(ReaderBackground.WHITE, ReaderBackground.fromStorage("light"))
    }

    @Test
    fun `sanitizing clamps values that would break the reader`() {
        val broken = ReaderSettings(
            marginsDp = -12,
            imageSpacingDp = -4,
            brightness = Float.NaN,
            contrast = 0f,
            saturation = Float.POSITIVE_INFINITY,
            hue = Float.NaN,
            autoScrollSpeed = -3f,
            preloadImages = -5,
            preloadChapters = 99,
            cacheSizeMb = 0,
            autoHideDelayMs = -1L,
            screenOrientation = 7,
        )

        val safe = broken.sanitized()

        // A negative dp value in a padding/size modifier is an immediate crash.
        assertEquals(0, safe.marginsDp)
        assertEquals(0, safe.imageSpacingDp)
        // NaN and infinity break the colour matrix and the reserved page height.
        assertEquals(1f, safe.brightness, 0f)
        assertEquals(ReaderSettings.MIN_FILTER, safe.contrast, 0f)
        assertEquals(ReaderSettings.MAX_FILTER, safe.saturation, 0f)
        assertEquals(0f, safe.hue, 0f)
        assertEquals(0.1f, safe.autoScrollSpeed, 0f)
        assertEquals(0, safe.preloadImages)
        assertEquals(ReaderSettings.MAX_PRELOAD_CHAPTERS, safe.preloadChapters)
        assertEquals(ReaderSettings.MIN_CACHE_MB, safe.cacheSizeMb)
        assertEquals(ReaderSettings.MIN_AUTO_HIDE_MS, safe.autoHideDelayMs)
        // Only 0..2 map onto a window orientation flag.
        assertEquals(0, safe.screenOrientation)
    }

    @Test
    fun `sanitizing leaves valid settings untouched`() {
        val valid = ReaderSettings(
            readingMode = ReaderMode.DOUBLE_PAGE,
            imageFit = ImageFit.FIT_SCREEN,
            marginsDp = 8,
            imageSpacingDp = 6,
            brightness = 1.4f,
            contrast = 0.9f,
            saturation = 1.2f,
            autoScrollSpeed = 2f,
            preloadImages = 5,
            preloadChapters = 2,
            screenOrientation = 2,
        )

        assertEquals(valid, valid.sanitized())
        assertEquals(ReaderSettings(), ReaderSettings().sanitized())
    }

    @Test
    fun `unknown library sort and filter fall back to their defaults`() {
        assertEquals(LibrarySort.LAST_UPDATED, LibrarySort.fromStorage(null))
        assertEquals(LibrarySort.LAST_UPDATED, LibrarySort.fromStorage("random"))
        assertEquals(LibrarySort.TITLE, LibrarySort.fromStorage("title"))

        assertEquals(LibraryFilter.ALL, LibraryFilter.fromStorage(null))
        assertEquals(LibraryFilter.ALL, LibraryFilter.fromStorage("finished"))
        assertEquals(LibraryFilter.READING, LibraryFilter.fromStorage("reading"))
    }
}
