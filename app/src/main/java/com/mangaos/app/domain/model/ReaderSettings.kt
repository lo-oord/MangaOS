package com.mangaos.app.domain.model

enum class ReaderMode {
    VERTICAL,
    HORIZONTAL_LTR,
    HORIZONTAL_RTL,
    SINGLE_PAGE,
    DOUBLE_PAGE,
    WEBTOON,
    ;

    companion object {
        /**
         * Never throws. A value written by an older build (or a hand-edited preferences file)
         * must not be able to take the reader down: an unknown mode simply falls back to the
         * vertical default, and the known legacy names still map onto their current entries.
         */
        fun fromStorage(value: String?): ReaderMode = when (value?.trim()?.uppercase()) {
            "VERTICAL", "VERTICAL_SCROLL", "SCROLL" -> VERTICAL
            "HORIZONTAL_LTR", "LTR", "HORIZONTAL", "LEFT_TO_RIGHT" -> HORIZONTAL_LTR
            "HORIZONTAL_RTL", "RTL", "RIGHT_TO_LEFT" -> HORIZONTAL_RTL
            "SINGLE_PAGE", "SINGLE", "PAGED", "ONE_PAGE" -> SINGLE_PAGE
            "DOUBLE_PAGE", "DOUBLE", "TWO_PAGE", "PAGED_DOUBLE" -> DOUBLE_PAGE
            "WEBTOON", "WEBTOON_MODE", "CONTINUOUS", "STRIP" -> WEBTOON
            else -> VERTICAL
        }
    }
}

enum class ImageFit {
    FIT_WIDTH,
    FIT_HEIGHT,
    FIT_SCREEN,
    ORIGINAL,
    ;

    companion object {
        fun fromStorage(value: String?): ImageFit = when (value?.trim()?.uppercase()) {
            "FIT_WIDTH", "WIDTH", "FILL_WIDTH" -> FIT_WIDTH
            "FIT_HEIGHT", "HEIGHT", "FILL_HEIGHT" -> FIT_HEIGHT
            "FIT_SCREEN", "SCREEN", "FIT", "CONTAIN" -> FIT_SCREEN
            "ORIGINAL", "NONE", "ORIGINAL_SIZE" -> ORIGINAL
            else -> FIT_WIDTH
        }
    }
}

enum class ReaderBackground {
    BLACK,
    WHITE,
    GRAY,
    CUSTOM,
    ;

    companion object {
        fun fromStorage(value: String?): ReaderBackground = when (value?.trim()?.uppercase()) {
            "BLACK", "DARK", "BG_BLACK" -> BLACK
            "WHITE", "LIGHT", "BG_WHITE" -> WHITE
            "GRAY", "GREY", "BG_GRAY" -> GRAY
            "CUSTOM", "BG_CUSTOM" -> CUSTOM
            else -> BLACK
        }
    }
}

data class ReaderSettings(
    val readingMode: ReaderMode = ReaderMode.VERTICAL,
    val autoWebtoonDetection: Boolean = true,
    val continuousReading: Boolean = true,
    val keepScreenOn: Boolean = true,
    val fullscreen: Boolean = false,
    val hideStatusBar: Boolean = false,
    val imageFit: ImageFit = ImageFit.FIT_WIDTH,
    val zoomEnabled: Boolean = true,
    val marginsDp: Int = 0,
    val imageSpacingDp: Int = 4,
    val backgroundColor: ReaderBackground = ReaderBackground.BLACK,
    val brightness: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val hue: Float = 0f,
    val grayscale: Boolean = false,
    val invertColors: Boolean = false,
    val autoScroll: Boolean = false,
    val autoScrollSpeed: Float = 1f,
    val preloadImages: Int = 3,
    val preloadChapters: Int = 1,
    val cacheSizeMb: Int = 64,
    val showTopBar: Boolean = true,
    val showBottomBar: Boolean = true,
    val autoHideControls: Boolean = true,
    val autoHideDelayMs: Long = 3000L,
    val showProgressPercent: Boolean = true,
    val screenOrientation: Int = 0, // 0 auto
) {

    /**
     * Brings every value back into the range the UI and the renderer can actually handle.
     *
     * This is the guard that keeps a stored value from crashing a screen: negative dp values
     * are illegal in Compose padding/size modifiers, NaN breaks the colour matrix and the
     * layout, and an orientation outside 0..2 has no matching window flag. Anything out of
     * range is clamped (not discarded), so the rest of the user's choices survive.
     */
    fun sanitized(): ReaderSettings = copy(
        marginsDp = marginsDp.coerceIn(0, MAX_MARGIN_DP),
        imageSpacingDp = imageSpacingDp.coerceIn(0, MAX_SPACING_DP),
        brightness = brightness.finiteIn(MIN_FILTER, MAX_FILTER, 1f),
        contrast = contrast.finiteIn(MIN_FILTER, MAX_FILTER, 1f),
        saturation = saturation.finiteIn(0f, MAX_FILTER, 1f),
        hue = hue.finiteIn(-180f, 180f, 0f),
        autoScrollSpeed = autoScrollSpeed.finiteIn(0.1f, 10f, 1f),
        preloadImages = preloadImages.coerceIn(0, MAX_PRELOAD_IMAGES),
        preloadChapters = preloadChapters.coerceIn(0, MAX_PRELOAD_CHAPTERS),
        cacheSizeMb = cacheSizeMb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB),
        autoHideDelayMs = autoHideDelayMs.coerceIn(MIN_AUTO_HIDE_MS, MAX_AUTO_HIDE_MS),
        // An orientation outside 0..2 has no matching flag; it means "auto", not the closest
        // lock, so a future value cannot silently pin the reader to landscape.
        screenOrientation = if (screenOrientation in 0..2) screenOrientation else 0,
    )

    companion object {
        const val MAX_MARGIN_DP = 64
        const val MAX_SPACING_DP = 64
        const val MAX_PRELOAD_IMAGES = 10
        const val MAX_PRELOAD_CHAPTERS = 3
        const val MIN_CACHE_MB = 8
        const val MAX_CACHE_MB = 2048
        const val MIN_AUTO_HIDE_MS = 500L
        const val MAX_AUTO_HIDE_MS = 60_000L
        const val MIN_FILTER = 0.2f
        const val MAX_FILTER = 3f
    }
}

/** NaN has no meaningful position on any scale, so it always resolves to the default. */
private fun Float.finiteIn(min: Float, max: Float, fallback: Float): Float =
    if (isNaN()) fallback else coerceIn(min, max)
