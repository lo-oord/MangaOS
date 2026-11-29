package com.mangaos.app.sources.implementations

import com.mangaos.app.domain.model.MangaStatus
import com.mangaos.app.domain.model.SourceFailure
import com.mangaos.app.sources.core.MangaSource
import com.mangaos.app.sources.core.SourceCapability
import com.mangaos.app.sources.core.SourceChapter
import com.mangaos.app.sources.core.SourceException
import com.mangaos.app.sources.core.SourceFilterOptions
import com.mangaos.app.sources.core.SourceFilters
import com.mangaos.app.sources.core.SourceManga
import com.mangaos.app.sources.core.SourcePage
import com.mangaos.app.sources.implementations.mangatek.MangaTekCrypto
import com.mangaos.app.sources.implementations.mangatek.MangaTekFingerprint
import com.mangaos.app.sources.implementations.mangatek.MangaTekOverlay
import com.mangaos.app.sources.implementations.mangatek.MangaTekSeeds
import com.mangaos.app.sources.implementations.mangatek.PageOverlay
import com.mangaos.app.sources.network.SourceHttp
import com.mangaos.app.sources.network.array
import com.mangaos.app.sources.network.coverImage
import com.mangaos.app.sources.network.int
import com.mangaos.app.sources.network.long
import com.mangaos.app.sources.network.obj
import com.mangaos.app.sources.network.raw
import com.mangaos.app.sources.network.string
import com.mangaos.app.sources.network.toInstantMillis
import java.net.URLEncoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.nodes.Document

/**
 * MangaTek (mangatek.com), an Astro site: the listing is HTML, while a series page and the
 * reader embed their data in `props` attributes.
 *
 * A chapter is completed in three steps, in this order, because the site only reveals the next
 * one when it is needed:
 *  1. the reader page carries `imageUrls`, the pages already published;
 *  2. a page marked `pending` means the list is incomplete, and the reader's own endpoint
 *     (`/api/reader/pages`) returns the whole chapter. It needs a proof derived from two rotating
 *     seeds that live in the reader script, hence [MangaTekSeeds];
 *  3. the translated text either arrives as an encrypted `overlayBlob` beside the page list, or
 *     only from `/api/reader/unlock` after that same proof.
 *
 * Both endpoints also expect the device fingerprint of [MangaTekFingerprint]. Nothing is
 * guessed: a missing proof is reported as a failure instead of showing a half-empty chapter.
 */
class MangaTekSource : MangaSource {

    override val id: String = "mangatek"
    override val name: String = "السيرفر الرئيسي"
    override val lang: String = "ar"
    override val baseUrl: String = "https://mangatek.com"
    override val capabilities: Set<SourceCapability> = setOf(
        SourceCapability.LATEST,
        SourceCapability.POPULAR,
        SourceCapability.SEARCH,
    )

    private val http = SourceHttp(SourceHttp.ANDROID_USER_AGENT)
    private val fingerprint by lazy { MangaTekFingerprint(SourceHttp.ANDROID_USER_AGENT) }

    /** The reader script's seeds, kept until the site publishes a new bundle. */
    @Volatile
    private var cachedSeeds: Pair<String, MangaTekSeeds.Seeds>? = null

    /**
     * The series page answers details and chapters from the same document. It is kept for a few
     * seconds so opening a work costs one request instead of three (details, chapters and the
     * latest-chapter lookup all read it), without ever serving a stale listing much later.
     */
    @Volatile
    private var cachedSeries: Triple<String, Long, Document>? = null

    /** The site's genre list, kept for the session; it changes far too slowly to re-fetch. */
    @Volatile
    private var cachedTags: Pair<Long, List<String>>? = null

    override suspend fun popular(page: Int): List<SourceManga> =
        listing("$baseUrl/manga-list?sort=views&page=$page")

    override suspend fun latest(page: Int): List<SourceManga> =
        listing("$baseUrl/manga-list?page=$page")

    override suspend fun search(query: String, page: Int): List<SourceManga> =
        search(query, page, SourceFilters())

    /**
     * The listing narrows by the same query parameters the site's own filters use: `sort`,
     * `status` and one `tags` per genre. An empty value is left out, because the site reads a
     * blank value as a filter on nothing.
     */
    override suspend fun search(
        query: String,
        page: Int,
        filters: SourceFilters,
    ): List<SourceManga> {
        if (query.isBlank() && filters.isEmpty) return emptyList()
        val builder = "$baseUrl/manga-list".toHttpUrl().newBuilder()
        if (query.isNotBlank()) builder.addQueryParameter("search", query.trim())
        filters.sort?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("sort", it) }
        filters.status?.takeIf { it.isNotBlank() }?.let { builder.addQueryParameter("status", it) }
        filters.tags.forEach { tag -> builder.addQueryParameter("tags", tag) }
        builder.addQueryParameter("page", page.toString())
        return listing(builder.build().toString())
    }

    /** The genre list comes from the site's own tags endpoint, not from a local copy. */
    override suspend fun filterOptions(): SourceFilterOptions {
        val now = System.currentTimeMillis()
        cachedTags?.let { (cachedAt, tags) -> if (now - cachedAt < TAGS_CACHE_MS) return SourceFilterOptions(tags) }
        val payload = runCatching { http.text("$API_BASE/api/tags?limit=500") }.getOrNull()
            ?: return SourceFilterOptions()
        val data = runCatching { http.parseJson(payload, "$API_BASE/api/tags").obj()?.get("data") as? JsonArray }
            .getOrNull() ?: return SourceFilterOptions()
        val tags = data.mapNotNull { element ->
            val tag = element.obj() ?: return@mapNotNull null
            val count = tag.int("counter") ?: 0
            tag.string("name")?.takeIf { count > 0 }
        }.distinct().sorted()
        cachedTags = now to tags
        return SourceFilterOptions(tags)
    }

    private suspend fun listing(url: String): List<SourceManga> {
        val document = http.document(url)
        return document.select(".flex-grow .grid a").mapNotNull { element ->
            val title = element.selectFirst("h3")?.attr("title")?.trim()
                ?: element.selectFirst("h3")?.text()?.trim()
                ?: return@mapNotNull null
            val href = element.absUrl("href").ifBlank { element.attr("href") }
            val slug = href.trim('/').substringAfterLast("/")
            if (slug.isBlank()) return@mapNotNull null
            SourceManga(
                id = slug,
                title = title,
                coverUrl = element.selectFirst("img")?.coverImage(),
                url = "$baseUrl/manga/$slug",
                genres = cardGenres(element),
                status = cardStatus(element),
                // The listing prints the newest chapter on the card. It is read so the Latest
                // feed can order works whose card carries no date, instead of inventing one.
                latestChapter = cardChapterNumber(element.text()),
            )
        }.distinctBy { it.id }
    }

    /** Card chips, when the listing prints them: genre links and the state badge. */
    private fun cardGenres(element: org.jsoup.nodes.Element): List<String> =
        element.select("a[href*=genre], a[href*=tag], .genre, .badge")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() && it.length <= 24 && statusOf(it) == MangaStatus.UNKNOWN }
            .distinct()

    private fun cardStatus(element: org.jsoup.nodes.Element): MangaStatus {
        val badge = statusOf(element.select(".badge, .status").text().trim())
        if (badge != MangaStatus.UNKNOWN) return badge
        val text = element.text()
        val label = listOf("مستمر", "مكتمل", "متوقف", "ملغي").firstOrNull { text.contains(it) }
        return statusOf(label.orEmpty())
    }

    /** "الفصل 12.5" / "Chapter 12" as the card prints it; nothing is returned when absent. */
    private fun cardChapterNumber(text: String): String? =
        CHAPTER_PATTERN.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    private fun statusOf(value: String): MangaStatus = when (value.trim().lowercase()) {
        "مستمر", "ongoing" -> MangaStatus.ONGOING
        "مكتمل", "completed" -> MangaStatus.COMPLETED
        "متوقف", "hiatus" -> MangaStatus.HIATUS
        "ملغي", "cancelled", "dropped" -> MangaStatus.CANCELLED
        else -> MangaStatus.UNKNOWN
    }

    override suspend fun details(mangaId: String): SourceManga? {
        val slug = slugOf(mangaId)
        val series = seriesDocument(slug).let { astroProp(it, "manga")?.obj("manga") } ?: return null
        return series.toManga(slug)
    }

    override suspend fun chapters(mangaId: String): List<SourceChapter> {
        val slug = slugOf(mangaId)
        val series = seriesDocument(slug).let { astroProp(it, "manga")?.obj("manga") }
            ?: throw SourceException(SourceFailure.PARSING, "The series data is missing")
        val chapters = series.array("MangaChapters").orEmpty().mapNotNull { element ->
            val chapter = element.obj() ?: return@mapNotNull null
            val number = chapter.raw("chapter_number") ?: return@mapNotNull null
            val title = chapter.string("title")
            val isMachineTranslated = chapter.int("isAI") == 1
            val createdAt = (chapter.string("created_at") ?: chapter.string("createdAt")).orEmpty()
            // The same chapter number can appear more than once (the original and the machine
            // translated release), and both open the same reader URL. The creation time keeps
            // the two rows distinct so the list key never repeats, while the reader address
            // still comes from the chapter number alone.
            SourceChapter(
                id = if (createdAt.isBlank()) number else "$number@$createdAt",
                number = number,
                title = buildString {
                    append(title?.takeIf { it.isNotBlank() && it != "Chapter $number" } ?: "Chapter $number")
                    if (isMachineTranslated) append(" (مترجم)")
                },
                publishedAt = createdAt.toInstantMillis(),
            )
        }
        if (chapters.isEmpty()) throw SourceException(SourceFailure.EMPTY, "This series has no chapters")
        return chapters
    }

    override suspend fun pages(mangaId: String, chapterId: String): List<SourcePage> {
        val slug = slugOf(mangaId)
        // The id carries the release's creation time (see [chapters]); the reader URL only
        // needs the chapter number.
        val number = chapterId.substringBefore("@")
        val document = http.document("$baseUrl/reader/$slug/$number")
        val props = astroProp(document, "imageUrls")
            ?: throw SourceException(SourceFailure.PARSING, "The reader data is missing")

        val embedded = props.array("imageUrls").orEmpty().map { it.toReaderImage() }
        // A `pending` entry marks a page the site publishes only to its reader: the embedded
        // list is then incomplete, and using it would drop pages (or show placeholder images).
        val images = if (embedded.any { it.pending }) fetchReaderImages(document, props) else embedded

        // A decoy page (the site's trap) is dropped: it is never shown to a reader.
        val imageUrls = images
            .filterNot { it.trap }
            .map { resolveUrl(it.url) }
            .filter { it.isNotBlank() }
            .distinct()
        if (imageUrls.isEmpty()) throw SourceException(SourceFailure.EMPTY, "This chapter has no pages")

        val overlays = overlaysFor(document, props)
        val offset = props.int("overlayPageOffset") ?: 0
        val byPage = overlays.associate { (offset + it.pageNumber - 1) to it.bubbles }

        return imageUrls.mapIndexed { index, imageUrl ->
            val bubbles = byPage[index]
            if (bubbles.isNullOrEmpty()) {
                SourcePage(imageUrl)
            } else {
                val json = MangaTekOverlay.encodeBubbles(bubbles)
                val encoded = URLEncoder.encode(json, "UTF-8")
                SourcePage("$imageUrl#${MangaTekOverlay.FRAGMENT_PREFIX}$encoded")
            }
        }
    }

    /** The whole chapter, from the endpoint the site's own reader calls for pending pages. */
    private suspend fun fetchReaderImages(document: Document, props: JsonObject): List<ReaderImage> {
        val chapterId = props.long("chapterId")
            ?: throw SourceException(SourceFailure.PARSING, "The reader did not publish a chapter id")
        val token = props.string("unlockToken")
            ?: throw SourceException(SourceFailure.PARSING, "The reader did not publish an unlock token")
        val seeds = readerSeeds(document)
        val body = buildJsonObject {
            put("chapterId", chapterId)
            put("mangaSlug", props.string("mangaSlug").orEmpty())
            put("chapterNumber", props.string("chapterRef").orEmpty())
            put("token", token)
            put("proof", MangaTekCrypto.proof(seeds.proofSalt, token, chapterId))
        }
        val payload = http.post(PAGES_API, body.toString(), headers = fingerprint.headers)
        val data = http.parseJson(payload, PAGES_API).obj()?.get("data") as? JsonArray
            ?: throw SourceException(SourceFailure.PARSING, "The chapter pages are missing")
        val images = data.map { it.toReaderImage() }
        if (images.isEmpty()) throw SourceException(SourceFailure.EMPTY, "This chapter has no pages")
        return images
    }

    /** The page's translated bubbles: an embedded blob, or the reader's unlock answer. */
    private suspend fun overlaysFor(document: Document, props: JsonObject): List<PageOverlay> {
        props.string("overlayBlob")?.let { blob ->
            val pages = runCatching { MangaTekOverlay.parsePages(MangaTekCrypto.decryptEmbedded(blob)) }
                .getOrNull()
            if (!pages.isNullOrEmpty()) return pages
        }
        if (props.string("textMode") != "overlay") return emptyList()

        val chapterId = props.long("chapterId") ?: return emptyList()
        val token = props.string("unlockToken") ?: return emptyList()
        return runCatching { unlock(document, props, chapterId, token) }.getOrDefault(emptyList())
    }

    /**
     * Asks the reader's unlock endpoint for the text layer. A challenge is answered with the
     * proof-of-work it asks for; a Turnstile challenge cannot be answered outside a browser, so
     * such a chapter is shown as published (its artwork) instead of with an invented layer.
     */
    private suspend fun unlock(
        document: Document,
        props: JsonObject,
        chapterId: Long,
        token: String,
    ): List<PageOverlay> {
        val seeds = readerSeeds(document)
        val request = buildJsonObject {
            put("chapterId", chapterId)
            put("token", token)
            put("proof", MangaTekCrypto.proof(seeds.proofSalt, token, chapterId))
            put("esid", MangaTekCrypto.esid(seeds.readerSeed))
            put("fpc", fingerprint.fpc)
        }
        var response = http.parseJson(
            http.post(UNLOCK_API, request.toString(), headers = fingerprint.headers),
            UNLOCK_API,
        ).obj() ?: return emptyList()

        if (response.flag("needs_challenge")) {
            val nonce = response.string("nonce")
            val pow = nonce?.let { MangaTekCrypto.pow(it, response.int("pow_bits") ?: 0) }
            if (response.flag("turnstile_required")) return emptyList()
            val retry = buildJsonObject {
                put("chapterId", chapterId)
                put("token", token)
                put("proof", MangaTekCrypto.proof(seeds.proofSalt, token, chapterId))
                put("esid", MangaTekCrypto.esid(seeds.readerSeed))
                put("fpc", fingerprint.fpc)
                put("nonce", nonce)
                put("pow", pow)
            }
            response = http.parseJson(
                http.post(UNLOCK_API, retry.toString(), headers = fingerprint.headers),
                UNLOCK_API,
            ).obj() ?: return emptyList()
        }

        if (response.flag("denied")) return emptyList()
        val overlay = response.string("overlay") ?: return emptyList()
        val plain = MangaTekCrypto.decryptOverlay(
            readerSeed = seeds.readerSeed,
            overlay = overlay,
            ks = response.string("ks"),
            key = response.string("key"),
            token = token,
            chapterId = chapterId,
        ) ?: return emptyList()
        return MangaTekOverlay.parsePages(plain)
    }

    /**
     * The reader's seeds rotate with each build of its bundle, so they are re-read only when the
     * bundle address changes.
     */
    private suspend fun readerSeeds(document: Document): MangaTekSeeds.Seeds {
        val bundleUrl = document.selectFirst("astro-island[component-url*=ChapterImageViewer]")
            ?.absUrl("component-url")
            ?.takeIf { it.isNotBlank() }
            ?: throw SourceException(SourceFailure.PARSING, "The reader script is missing")
        cachedSeeds?.takeIf { it.first == bundleUrl }?.let { return it.second }
        val script = http.text(bundleUrl)
        val seeds = MangaTekSeeds.extract(script)
        cachedSeeds = bundleUrl to seeds
        return seeds
    }

    /** The series page, reused for a few seconds across details, chapters and the latest lookup. */
    private suspend fun seriesDocument(slug: String): Document {
        val now = System.currentTimeMillis()
        cachedSeries?.let { (cachedSlug, cachedAt, document) ->
            if (cachedSlug == slug && now - cachedAt < SERIES_CACHE_MS) return document
        }
        val document = http.document("$baseUrl/manga/$slug")
        cachedSeries = Triple(slug, now, document)
        return document
    }

    private fun JsonElement.toReaderImage(): ReaderImage = when (this) {
        is JsonPrimitive -> ReaderImage(url = content, pending = false, trap = false)
        is JsonObject -> ReaderImage(
            url = string("url").orEmpty(),
            pending = (this["pending"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false,
            trap = (this["isTrap"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false,
        )
        else -> ReaderImage("", pending = false, trap = false)
    }

    private fun JsonObject.flag(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() == true

    private fun slugOf(mangaId: String): String = mangaId.trim('/').substringAfterLast("/")

    override fun imageHeaders(): Map<String, String> = mapOf(
        "Referer" to "$baseUrl/",
        "Origin" to baseUrl,
        "Accept" to "image/avif,image/webp,image/*,*/*;q=0.8",
    )

    /** Pages come as absolute URLs, but a leading `/` or a protocol-relative host is resolved. */
    private fun resolveUrl(url: String): String = when {
        url.isBlank() -> ""
        url.startsWith("http://") || url.startsWith("https://") -> url
        url.startsWith("//") -> "https:$url"
        url.startsWith("/") -> "$baseUrl$url"
        else -> "$baseUrl/$url"
    }

    override fun webUrl(mangaId: String): String = "$baseUrl/manga/${slugOf(mangaId)}"

    /**
     * Astro serialises props as two-element wrappers per value; the reader's props are unwrapped
     * the same way the site's own reader does it.
     */
    private fun astroProp(document: Document, key: String): JsonObject? {
        val raw = document.selectFirst("[props*=$key]")?.attr("props") ?: return null
        val element = runCatching { SourceHttp.JSON.parseToJsonElement(raw) }.getOrNull() ?: return null
        return unwrap(element) as? JsonObject
    }

    private fun unwrap(element: JsonElement): JsonElement = when (element) {
        is JsonArray -> {
            if (element.size == 2 && element[0] is JsonPrimitive) {
                unwrap(element[1])
            } else {
                JsonArray(element.map { unwrap(it) })
            }
        }
        is JsonObject -> JsonObject(element.mapValues { unwrap(it.value) })
        else -> element
    }

    private fun JsonObject.toManga(slug: String): SourceManga? {
        val title = string("title") ?: return null
        val tags = array("Tags").orEmpty().mapNotNull { element -> element.obj()?.string("name") }
        val author = string("author")?.takeUnless { it.equals("unknown", true) }
        return SourceManga(
            id = slug,
            title = title,
            coverUrl = string("cover_image"),
            url = "$baseUrl/manga/$slug",
            description = string("description"),
            genres = tags,
            status = when (string("status")?.lowercase()) {
                "ongoing" -> MangaStatus.ONGOING
                "completed" -> MangaStatus.COMPLETED
                "hiatus" -> MangaStatus.HIATUS
                "cancelled", "dropped" -> MangaStatus.CANCELLED
                else -> MangaStatus.UNKNOWN
            },
            author = author,
            updatedAt = string("updated_at").toInstantMillis(),
        )
    }

    private data class ReaderImage(val url: String, val pending: Boolean, val trap: Boolean)

    private companion object {
        const val API_BASE = "https://api.mangatek.com"
        const val PAGES_API = "$API_BASE/api/reader/pages"
        const val UNLOCK_API = "$API_BASE/api/reader/unlock"
        const val SERIES_CACHE_MS = 15_000L
        const val TAGS_CACHE_MS = 3_600_000L

        val CHAPTER_PATTERN = Regex(
            """(?:الفصل|فصل|Chapter|chapter|CH\.?|ch\.?)\s*#?\s*(\d+(?:\.\d+)?)""",
        )
    }
}
