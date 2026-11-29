package com.mangaos.app.sources.core

import com.mangaos.app.domain.model.MangaStatus
import com.mangaos.app.domain.model.SourceFailure

/**
 * One work as returned by a native source. [id] is the source's own stable identifier: a
 * MangaDex UUID, an Asura slug or a MangaClub slug. It is only unique together with the
 * source id, which is why the app always keys a work as `sourceId/id`.
 */
data class SourceManga(
    val id: String,
    val title: String,
    val coverUrl: String? = null,
    val url: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val status: MangaStatus = MangaStatus.UNKNOWN,
    val rating: Double? = null,
    val author: String? = null,
    val artist: String? = null,
    val latestChapter: String? = null,
    val latestChapterId: String? = null,
    val updatedAt: Long? = null,
)

data class SourceChapter(
    val id: String,
    val number: String,
    val title: String? = null,
    val publishedAt: Long? = null,
)

data class SourcePage(val url: String)

/**
 * What a browse request can narrow by. Every field is optional; a source that cannot narrow by
 * one ignores it, and an empty value means "no narrowing", never "no results".
 */
data class SourceFilters(
    val sort: String? = null,
    val status: String? = null,
    val tags: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = sort == null && status == null && tags.isEmpty()
}

/** What the active source can really narrow by, so the UI only offers choices it can honour. */
data class SourceFilterOptions(
    val tags: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = tags.isEmpty()
}

/** Which browse operations a source really implements. Never claim one it cannot do. */
enum class SourceCapability { LATEST, POPULAR, SEARCH }

/**
 * The single contract every bundled source implements.
 *
 * It only unifies how the app talks to a source. Each implementation keeps its own site
 * structure, request shape, pagination and parser: nothing forces the sites to look alike.
 */
interface MangaSource {
    val id: String
    val name: String
    val lang: String
    val baseUrl: String
    val capabilities: Set<SourceCapability>

    /** Site listing used by the catalogue tab. */
    suspend fun popular(page: Int): List<SourceManga>

    /** Newest chapters/works, used by the Latest tab. */
    suspend fun latest(page: Int): List<SourceManga>

    suspend fun search(query: String, page: Int): List<SourceManga>

    /**
     * Search narrowed by [filters]. Sources that cannot narrow keep the plain search, so callers
     * never need to know which ones can.
     */
    suspend fun search(query: String, page: Int, filters: SourceFilters): List<SourceManga> =
        search(query, page)

    /** The narrowing this source supports; empty when it supports none. */
    suspend fun filterOptions(): SourceFilterOptions = SourceFilterOptions()

    suspend fun details(mangaId: String): SourceManga?

    suspend fun chapters(mangaId: String): List<SourceChapter>

    suspend fun pages(mangaId: String, chapterId: String): List<SourcePage>

    /** Headers the site needs for its own images (Referer/User-Agent). */
    fun imageHeaders(): Map<String, String> = emptyMap()

    /** Human-readable page for one work, when the source has a public URL. */
    fun webUrl(mangaId: String): String? = null
}

/** A failure owned by the source; screens translate it into their own state. */
class SourceException(
    val failure: SourceFailure,
    message: String? = null,
    cause: Throwable? = null,
) : Exception(message ?: failure.name, cause)
