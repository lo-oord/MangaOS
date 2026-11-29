package com.mangaos.app.data.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mangaos.app.MainActivity
import com.mangaos.app.R
import com.mangaos.app.core.util.LocaleManager
import com.mangaos.app.core.util.appString
import com.mangaos.app.domain.model.Download
import com.mangaos.app.domain.model.DownloadChapterState
import com.mangaos.app.domain.model.DownloadState
import com.mangaos.app.domain.model.AppSettings
import java.io.File
import kotlin.math.roundToInt

/**
 * Android notifications for download tasks. One stable notification id per task means progress
 * updates replace the existing notification instead of flooding the shade; a missing cover only
 * removes the thumbnail and never blocks the download.
 */
class DownloadNotifications(private val context: Context) {

    // Notifications are posted from workers, whose plain context resolves the device language;
    // this one follows the language chosen in Settings.
    private val strings: Context get() = LocaleManager.applyTo(context)

    private val coverCache = object : android.util.LruCache<String, Bitmap>(6) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    fun ensureChannels(settings: AppSettings) {
        NotificationChannels.ensure(context, settings.notificationSound, settings.notificationVibration)
    }

    fun isEnabled(settings: AppSettings): Boolean = settings.notificationEnabled()

    /**
     * A finished task gets its own notification id. The task's own id belongs to the foreground
     * service the download worker runs, and the system removes that notification when the work
     * ends — which is why a completed or failed download used to vanish from the shade. Posting
     * the final state under another id leaves it there until the reader dismisses it.
     */
    fun notifyFinished(task: Download, settings: AppSettings) {
        if (!isEnabled(settings)) return
        if (task.state != DownloadState.COMPLETED &&
            task.state != DownloadState.FAILED &&
            task.state != DownloadState.PARTIAL
        ) {
            return
        }
        ensureChannels(settings)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                NotificationIntents.finishedNotificationId(task.id),
                build(task, finished = true),
            )
        }
    }

    fun build(task: Download, finished: Boolean = false): Notification {
        val state = task.state
        val text = contentText(task)
        val cover = thumbnail(task)
        val builder = NotificationCompat.Builder(context, NotificationIntents.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.mipmap.ic_stat_mangaos)
            .setColor(0xFF018AFE.toInt())
            .setContentTitle(task.mangaTitle)
            .setContentText(text)
            .setSubText(subText(task))
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setWhen(if (task.createdAt > 0L) task.createdAt else System.currentTimeMillis())
            .setShowWhen(false)
            .setContentIntent(openTask(task))
            .setOngoing(state == DownloadState.DOWNLOADING || state == DownloadState.QUEUED)

        // The real cover of the work, taken from the app-private copy the manager cached, so
        // the notification never waits on the network and never shows another work's cover.
        // The large icon is the cover in both the collapsed and the expanded notification;
        // BigTextStyle keeps the state line visible while BigPictureStyle used to replace it.
        if (cover != null) {
            builder.setLargeIcon(cover)
        }
        builder.setStyle(NotificationCompat.BigTextStyle().bigText(text))

        if (state == DownloadState.COMPLETED) {
            builder.setProgress(0, 0, false)
        }

        when (state) {
            DownloadState.QUEUED -> builder.setProgress(0, 0, true)
            DownloadState.DOWNLOADING -> builder.setProgress(
                100,
                (task.progress * 100f).roundToInt().coerceIn(0, 100),
                false,
            )
            DownloadState.PAUSED -> builder.setProgress(
                100,
                (task.progress * 100f).roundToInt().coerceIn(0, 100),
                false,
            )
            // The permanent copy is dismissible by a tap; the transient progress one is not.
            DownloadState.COMPLETED -> builder.setAutoCancel(finished)
            DownloadState.FAILED, DownloadState.PARTIAL -> builder.setAutoCancel(finished)
            DownloadState.CANCELLED -> builder.setAutoCancel(true)
        }

        when (state) {
            DownloadState.QUEUED, DownloadState.DOWNLOADING -> {
                builder.addAction(
                    R.mipmap.ic_stat_mangaos,
                    strings.appString(R.string.notif_action_pause),
                    action(task.id, NotificationIntents.ACTION_PAUSE, 1),
                )
                builder.addAction(
                    R.mipmap.ic_stat_mangaos,
                    strings.appString(R.string.notif_action_cancel),
                    action(task.id, NotificationIntents.ACTION_CANCEL, 2),
                )
            }
            DownloadState.PAUSED -> {
                builder.addAction(
                    R.mipmap.ic_stat_mangaos,
                    strings.appString(R.string.notif_action_resume),
                    action(task.id, NotificationIntents.ACTION_RESUME, 3),
                )
                builder.addAction(
                    R.mipmap.ic_stat_mangaos,
                    strings.appString(R.string.notif_action_cancel),
                    action(task.id, NotificationIntents.ACTION_CANCEL, 4),
                )
            }
            DownloadState.FAILED, DownloadState.PARTIAL -> {
                builder.addAction(
                    R.mipmap.ic_stat_mangaos,
                    strings.appString(R.string.notif_action_retry),
                    action(task.id, NotificationIntents.ACTION_RETRY, 5),
                )
                builder.addAction(
                    R.mipmap.ic_stat_mangaos,
                    strings.appString(R.string.notif_action_cancel),
                    action(task.id, NotificationIntents.ACTION_CANCEL, 6),
                )
            }
            DownloadState.COMPLETED, DownloadState.CANCELLED -> Unit
        }

        // A finished notification states the outcome only: no progress bar, no dead spinner.
        if (finished) {
            builder.setProgress(0, 0, false)
            builder.setOnlyAlertOnce(false)
        }

        return builder.build()
    }

    fun notify(task: Download, settings: AppSettings) {
        if (!isEnabled(settings)) return
        ensureChannels(settings)
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(NotificationIntents.downloadNotificationId(task.id), build(task))
        }
    }

    fun cancel(taskId: String) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel(NotificationIntents.downloadNotificationId(taskId))
            manager.cancel(NotificationIntents.finishedNotificationId(taskId))
        }
    }

    private fun contentText(task: Download): String {
        val stateLabel = strings.appString(stateLabel(task.state))
        val percent = (task.progress * 100f).roundToInt().coerceIn(0, 100)
        return when {
            task.totalChapters <= 1 -> {
                val chapter = task.chapters.firstOrNull()?.number.orEmpty()
                when (task.state) {
                    DownloadState.DOWNLOADING -> strings.appString(
                        R.string.notif_download_progress_single,
                        chapter,
                        percent,
                    )
                    DownloadState.COMPLETED -> strings.appString(
                        R.string.notif_download_completed_single,
                        chapter,
                    )
                    else -> strings.appString(R.string.notif_download_chapter_state, chapter, stateLabel)
                }
            }
            else -> when (task.state) {
                DownloadState.DOWNLOADING, DownloadState.PAUSED -> strings.appString(
                    R.string.notif_download_progress_multi,
                    task.completedChapters,
                    task.totalChapters,
                    percent,
                )
                DownloadState.COMPLETED -> strings.appString(
                    R.string.notif_download_completed_multi,
                    task.totalChapters,
                )
                else -> strings.appString(
                    R.string.notif_download_task_state,
                    task.completedChapters,
                    task.totalChapters,
                    stateLabel,
                )
            }
        }
    }

    /** Second line: the chapter, plus the real page counter while it is downloading. */
    private fun subText(task: Download): String? {
        if (task.totalChapters != 1) return null
        val chapter = task.chapters.firstOrNull() ?: return null
        val chapterLabel = strings.appString(R.string.chapter_number, chapter.number)
        val pages = if (
            chapter.state == DownloadChapterState.DOWNLOADING && chapter.pageCount > 0
        ) {
            strings.appString(
                R.string.notif_pages_progress,
                chapter.downloadedPages,
                chapter.pageCount,
            )
        } else {
            null
        }
        return listOfNotNull(chapterLabel, pages)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .takeIf { it.isNotBlank() }
    }

    private fun stateLabel(state: DownloadState): Int = when (state) {
        DownloadState.QUEUED -> R.string.download_status_queued
        DownloadState.DOWNLOADING -> R.string.download_status_downloading
        DownloadState.PAUSED -> R.string.download_status_paused
        DownloadState.PARTIAL -> R.string.download_status_partial
        DownloadState.COMPLETED -> R.string.download_status_completed
        DownloadState.FAILED -> R.string.download_status_failed
        DownloadState.CANCELLED -> R.string.download_status_cancelled
    }

    private fun openTask(task: Download): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationIntents.EXTRA_SOURCE_ID, task.manga.sourceId)
            putExtra(NotificationIntents.EXTRA_MANGA_ID, task.manga.id)
            putExtra(NotificationIntents.EXTRA_LOCAL, true)
        }
        return PendingIntent.getActivity(
            context,
            NotificationIntents.downloadNotificationId(task.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun action(taskId: String, actionName: String, offset: Int): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = actionName
            putExtra(NotificationIntents.EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            NotificationIntents.downloadNotificationId(taskId) * 10 + offset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun thumbnail(task: Download): Bitmap? {
        val path = task.localCoverPath?.let { uri ->
            // Covers are stored as a file URI; File.toURI() writes "file:/path" with a single
            // slash, so the path is decoded instead of being string-stripped.
            when {
                uri.startsWith("file:") -> android.net.Uri.parse(uri).path ?: uri.removePrefix("file:")
                else -> uri
            }
        } ?: return null
        coverCache.get(path)?.let { return it }
        return runCatching {
            if (!File(path).exists()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, options)?.also { coverCache.put(path, it) }
        }.getOrNull()
    }

    private fun AppSettings.notificationEnabled(): Boolean =
        notificationsEnabled && downloadNotifications
}
