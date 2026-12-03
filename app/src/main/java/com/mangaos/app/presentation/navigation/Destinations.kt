package com.mangaos.app.presentation.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.mangaos.app.R

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val AUTH = "auth"
    const val MAIN = "main"
    /** Completing the account a new sign-up still lacks; it is not part of the main graph. */
    const val ACCOUNT_SETUP = "account-setup"

    const val NOTIFICATIONS = "notifications"
    const val PROFILE = "profile"
    const val DEVICES = "devices"
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
    const val SOURCES = "sources"
    const val MANGA_DETAIL = "detail/{sourceId}/{mangaId}"
    const val LOCAL_DETAIL = "local/{sourceId}/{mangaId}"
    const val READER = "reader/{sourceId}/{mangaId}/{chapterId}"
    const val READER_SETTINGS = "reader/settings"
    const val ARG_SOURCE_ID = "sourceId"
    const val ARG_MANGA_ID = "mangaId"
    const val ARG_CHAPTER_ID = "chapterId"

    /** Manga ids are often source-relative URLs, so both parts are percent-encoded. */
    fun mangaDetail(sourceId: String, mangaId: String): String =
        "detail/${Uri.encode(sourceId)}/${Uri.encode(mangaId)}"

    fun reader(sourceId: String, mangaId: String, chapterId: String): String =
        "reader/${Uri.encode(sourceId)}/${Uri.encode(mangaId)}/${Uri.encode(chapterId)}"

    fun localDetail(sourceId: String, mangaId: String): String =
        "local/${Uri.encode(sourceId)}/${Uri.encode(mangaId)}"
}

/**
 * The three primary destinations of the floating navigation bar. Everything else — the library,
 * downloads, sources, storage, settings and about — lives inside the profile tab, so the bar can
 * stay three items wide on every screen size.
 */
enum class PrimaryDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    LATEST("latest", R.string.nav_latest, Icons.Outlined.NewReleases),
    EXPLORE("manga", R.string.nav_explore, Icons.Outlined.Explore),
    PROFILE(Routes.PROFILE, R.string.nav_profile, Icons.Outlined.Person);

    companion object {
        /** The tab that owns a route, used to keep the bar lit on nested screens. */
        fun forRoute(route: String?): PrimaryDestination? = when {
            route == null -> null
            route == LATEST.route -> LATEST
            route == EXPLORE.route -> EXPLORE
            route == PROFILE.route -> PROFILE
            else -> null
        }
    }
}

/** Secondary destinations, reachable from the profile tab. */
enum class DrawerDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    LATEST("latest", R.string.nav_latest, Icons.Outlined.NewReleases),
    MANGA("manga", R.string.nav_manga, Icons.Outlined.MenuBook),
    LIBRARY("library", R.string.nav_library, Icons.Outlined.CollectionsBookmark),
    SOURCES(Routes.SOURCES, R.string.nav_sources, Icons.Outlined.Extension),
    DOWNLOADS("downloads", R.string.nav_downloads, Icons.Outlined.Download),
    STORAGE("storage", R.string.nav_storage, Icons.Outlined.SdStorage),
    SETTINGS("settings", R.string.nav_settings, Icons.Outlined.Settings),
    ABOUT("about", R.string.nav_about, Icons.Outlined.Info);

    companion object {
        val startRoute: String = LATEST.route
        fun fromRoute(route: String?): DrawerDestination? = entries.firstOrNull { it.route == route }
    }
}
