package com.mangaos.app.data.notifications

import java.io.File

/**
 * Resolves the cached cover path that [com.mangaos.app.data.local.CoverStore] reports into a
 * readable file.
 *
 * `CoverStore` stores an absolute path and returns `File.toURI().toString()`, which for a local
 * file is `file:/data/…` (one slash), not `file:///data/…`. Stripping only a literal `file://`
 * left that single-slash URI in place, `File("file:/data/…")` did not exist, and the notification
 * silently lost its large icon — the reason covers never appeared. Both URI forms are accepted
 * here, and anything that is not a local file path is rejected rather than guessed at.
 */
fun notificationCoverFile(path: String?): File? {
    val raw = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val plain = when {
        raw.startsWith("file://") -> raw.removePrefix("file://")
        raw.startsWith("file:") -> raw.removePrefix("file:")
        // A content:// or http(s):// value is not a cached file; do not treat it as a path.
        raw.contains("://") -> return null
        else -> raw
    }
    return File(plain).takeIf { it.isFile && it.length() > 0L }
}
