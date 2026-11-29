package com.mangaos.app.core.designsystem

import androidx.compose.ui.graphics.Color

/**
 * The few brand colours that are genuinely used. The logo's cyan-to-navy range was carried
 * around as unused constants; only the accent that paints the app and the three semantic
 * status colours remain, so the palette cannot drift into extra hues.
 */
object BrandColors {
    val Primary = Color(0xFF0B6BE0)
    val PrimaryDark = Color(0xFF6FB0FF)

    /** Rating star: the one warm accent, kept below full saturation so it never shouts. */
    val Rating = Color(0xFFD9A03C)

    /** Status colours, muted on purpose; they are labels, not decoration. */
    val Ongoing = Color(0xFF2E7D5B)
    val OngoingDark = Color(0xFF74B996)
    val Hiatus = Color(0xFFB0812F)
    val HiatusDark = Color(0xFFD9BA7D)
}

/**
 * The visual identities offered in Settings → Appearance. Order is the order shown to the
 * user: the calm default first, then the themed accents. Every entry is a complete,
 * balanced palette — never a single accent applied over everything.
 */
enum class AppTheme(val storageKey: String) {
    DEFAULT("default"),
    SAKURA("sakura"),
    SHANA("shana"),
    MIKU("miku"),
    NEON("neon"),
    SKY("sky"),
    FOREST("forest"),
    COFFEE("coffee");

    companion object {
        fun fromStorage(value: String?): AppTheme =
            entries.firstOrNull { it.storageKey == value } ?: DEFAULT
    }
}

/**
 * Light / dark / AMOLED choice, independent of [AppTheme] so any theme can be combined with
 * any mode. Stored under the legacy `dark_mode` key, whose old values ("light"/"dark")
 * already map onto the new entries, so upgrades keep the previous selection.
 */
enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    AMOLED("amoled");

    fun resolveDark(systemDark: Boolean): Boolean = when (this) {
        LIGHT -> false
        DARK, AMOLED -> true
        SYSTEM -> systemDark
    }

    val isAmoled: Boolean get() = this == AMOLED

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == value } ?: SYSTEM
    }
}
