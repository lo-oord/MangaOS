package com.mangaos.app.presentation.downloads

import com.mangaos.app.domain.model.Download
import com.mangaos.app.domain.model.DownloadChapter
import com.mangaos.app.domain.model.DownloadChapterState
import com.mangaos.app.domain.model.Manga
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The download list rules: what each filter keeps and which bulk action is valid. */
class DownloadFiltersTest {

    private fun task(
        id: String,
        state: DownloadChapterState,
        bytes: Long = 0L,
    ): Download = Download(
        id = id,
        manga = Manga(id = id, sourceId = "mangatek", title = "Work $id"),
        chapters = listOf(
            DownloadChapter(
                chapterId = "$id-1",
                number = "1",
                state = state,
                pageCount = 20,
                downloadedPages = if (state == DownloadChapterState.COMPLETED) 20 else 0,
                bytes = bytes,
            ),
        ),
    )

    @Test
    fun theActiveFilterKeepsQueuedRunningAndPausedTasks() {
        val downloads = listOf(
            task("queued", DownloadChapterState.QUEUED),
            task("running", DownloadChapterState.DOWNLOADING),
            task("paused", DownloadChapterState.PAUSED),
            task("done", DownloadChapterState.COMPLETED),
            task("failed", DownloadChapterState.FAILED),
        )

        assertEquals(
            listOf("queued", "running", "paused"),
            downloads.matching(DownloadFilter.ACTIVE).map { it.id },
        )
    }

    @Test
    fun theCompletedFilterOnlyKeepsFinishedTasks() {
        val downloads = listOf(
            task("done", DownloadChapterState.COMPLETED, bytes = 100),
            task("failed", DownloadChapterState.FAILED),
        )

        assertEquals(listOf("done"), downloads.matching(DownloadFilter.COMPLETED).map { it.id })
        assertTrue(downloads.first().hasLocalFiles)
    }

    @Test
    fun theFailedFilterAlsoCatchesPartialAndCancelledTasks() {
        val downloads = listOf(
            task("failed", DownloadChapterState.FAILED),
            task("cancelled", DownloadChapterState.CANCELLED),
            task("done", DownloadChapterState.COMPLETED),
        )

        assertEquals(
            listOf("failed", "cancelled"),
            downloads.matching(DownloadFilter.FAILED).map { it.id },
        )
    }

    @Test
    fun theAllFilterKeepsTheOriginalOrder() {
        val downloads = listOf(
            task("a", DownloadChapterState.QUEUED),
            task("b", DownloadChapterState.COMPLETED),
        )

        assertEquals(listOf("a", "b"), downloads.matching(DownloadFilter.ALL).map { it.id })
    }

    @Test
    fun bulkActionsAreOnlyAllowedWhenTheyCanSucceed() {
        val queued = task("queued", DownloadChapterState.QUEUED)
        val paused = task("paused", DownloadChapterState.PAUSED)
        val failed = task("failed", DownloadChapterState.FAILED)
        val done = task("done", DownloadChapterState.COMPLETED)

        assertTrue(queued.canPause)
        assertFalse(queued.canResume)
        assertTrue(paused.canResume)
        assertTrue(failed.canRetry)
        assertFalse(done.isActive)
        assertFalse(done.canCancel)
        assertTrue(done.hasLocalFiles)
    }
}
