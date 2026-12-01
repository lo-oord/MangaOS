package com.mangaos.app.presentation.downloads

import androidx.lifecycle.ViewModel
import com.mangaos.app.di.ServiceLocator
import com.mangaos.app.domain.model.Download
import com.mangaos.app.domain.model.DownloadChapterState
import com.mangaos.app.domain.model.DownloadState
import kotlinx.coroutines.flow.StateFlow

/** The states a reader actually looks for, in the order the filter row shows them. */
enum class DownloadFilter { ALL, ACTIVE, COMPLETED, FAILED }

/** True while the scheduler may still need to run the task. */
val Download.isActive: Boolean
    get() = state == DownloadState.QUEUED ||
        state == DownloadState.DOWNLOADING ||
        state == DownloadState.PAUSED

/** True when at least one chapter is fully on the device, whatever the task is doing now. */
val Download.hasLocalFiles: Boolean
    get() = chapters.any { it.state == DownloadChapterState.COMPLETED }

val Download.canPause: Boolean
    get() = state == DownloadState.QUEUED || state == DownloadState.DOWNLOADING

val Download.canResume: Boolean
    get() = state == DownloadState.PAUSED

val Download.canRetry: Boolean
    get() = state == DownloadState.FAILED ||
        state == DownloadState.PARTIAL ||
        state == DownloadState.CANCELLED

val Download.canCancel: Boolean
    get() = isActive

fun Download.matches(choice: DownloadFilter): Boolean = when (choice) {
    DownloadFilter.ALL -> true
    DownloadFilter.ACTIVE -> isActive
    DownloadFilter.COMPLETED -> state == DownloadState.COMPLETED
    DownloadFilter.FAILED -> canRetry
}

fun List<Download>.matching(choice: DownloadFilter): List<Download> =
    if (choice == DownloadFilter.ALL) this else filter { it.matches(choice) }

/** One flat downloads list behind the filter row; every bulk action delegates to one task API. */
class DownloadsViewModel : ViewModel() {

    private val repository = ServiceLocator.downloads
    val downloads: StateFlow<List<Download>> = repository.downloads

    fun pause(id: String) = repository.pause(id)
    fun resume(id: String) = repository.resume(id)
    fun retry(id: String) = repository.retry(id)
    fun cancel(id: String) = repository.cancel(id)

    fun pause(ids: Collection<String>) = ids.forEach(repository::pause)
    fun resume(ids: Collection<String>) = ids.forEach(repository::resume)
    fun retry(ids: Collection<String>) = ids.forEach(repository::retry)
    fun cancel(ids: Collection<String>) = ids.forEach(repository::cancel)

    /** Record only: downloaded chapters stay in the local library. */
    fun removeRecord(id: String) = repository.removeRecord(id)

    fun removeRecords(ids: Collection<String>) = ids.forEach(repository::removeRecord)

    /** Explicit deletion of the downloaded chapter files and their local records. */
    fun deleteLocal(id: String) = repository.deleteLocal(id)

    fun deleteLocal(ids: Collection<String>) = ids.forEach(repository::deleteLocal)

    fun deleteChapter(mangaKey: String, chapterId: String) =
        repository.deleteLocalChapter(mangaKey, chapterId)
}
