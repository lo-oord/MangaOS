package com.mangaos.app.data.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mangaos.app.MainActivity
import com.mangaos.app.R
import com.mangaos.app.core.designsystem.BrandColors
import com.mangaos.app.core.util.LocaleManager
import com.mangaos.app.core.util.appString
import com.mangaos.app.domain.model.Chapter
import com.mangaos.app.domain.model.Manga
import com.mangaos.app.domain.model.AppSettings

/**
 * New-chapter alerts: one aggregated notification per work, so five new chapters do not mean
 * five notifications. Tapping it opens the work itself through source + manga ids.
 */
class NewChapterNotifications(private val context: Context) {

    fun notify(
        manga: Manga,
        chapters: List<Chapter>,
        appNotificationId: String?,
        thumbnailPath: String?,
        settings: AppSettings,
    ) {
        if (!settings.notificationsEnabled || !settings.newChapterNotifications) return
        if (chapters.isEmpty()) return
        // A worker does not run inside an Activity, so its plain context would resolve the device
        // language instead of the language chosen in Settings. Everything posted from here — the
        // channel names, the title's sub-text and the chapter lines — is read through the
        // app-language context, so the alert is Arabic for an Arabic app, not English.
        val strings = LocaleManager.applyTo(context)
        NotificationChannels.ensure(strings, settings.notificationSound, settings.notificationVibration)

        val style = NotificationCompat.InboxStyle()
        chapters.take(MAX_LINES).forEach { chapter ->
            style.addLine(
                strings.appString(R.string.notif_new_chapter_line, chapter.number),
            )
        }
        if (chapters.size > MAX_LINES) {
            style.setSummaryText(
                strings.appString(R.string.notif_new_chapter_more, chapters.size - MAX_LINES),
            )
        }

        val builder = NotificationCompat.Builder(context, NotificationIntents.CHANNEL_NEW_CHAPTERS)
            .setSmallIcon(R.mipmap.ic_stat_mangaos)
            .setColor(BrandColors.Primary.toArgb())
            .setContentTitle(manga.title)
            .setSubText(strings.appString(R.string.notif_new_chapter_available))
            .setContentText(
                strings.appString(R.string.notif_new_chapter_line, chapters.first().number),
            )
            .setStyle(style)
            .setAutoCancel(true)
            .setGroup(NotificationIntents.GROUP_NEW_CHAPTERS)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setOnlyAlertOnce(false)
            .setContentIntent(openManga(manga, appNotificationId))

        // A real cover when one could be cached, the app mark otherwise: the notification never
        // arrives with an empty icon slot, and the fallback is a bitmap, never a blank space.
        // The bitmap is sampled down to a thumbnail, never decoded at full cover size.
        val cover = thumbnail(thumbnailPath) ?: fallbackIcon()
        if (cover != null) builder.setLargeIcon(cover)

        runCatching {
            val manager = NotificationManagerCompat.from(context)
            manager.notify(
                NotificationIntents.chapterNotificationId(manga.key),
                builder.build(),
            )
            // On Android 12+ a grouped alert is shown as its summary, so the summary carries the
            // same small cover; otherwise the shade shows the grouped entry with no artwork at
            // all, which read as "the cover never appears".
            val summary = NotificationCompat.Builder(strings, NotificationIntents.CHANNEL_NEW_CHAPTERS)
                .setSmallIcon(R.mipmap.ic_stat_mangaos)
                .setColor(BrandColors.Primary.toArgb())
                .setContentTitle(manga.title)
                .setSubText(strings.appString(R.string.notif_new_chapter_available))
                .setContentText(strings.appString(R.string.notif_new_chapter_group_text))
                .setGroup(NotificationIntents.GROUP_NEW_CHAPTERS)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
            if (cover != null) summary.setLargeIcon(cover)
            manager.notify(
                NotificationIntents.SUMMARY_NOTIFICATION_ID,
                summary.build(),
            )
        }
    }

    fun cancel(mangaKey: String) {
        runCatching {
            NotificationManagerCompat.from(context)
                .cancel(NotificationIntents.chapterNotificationId(mangaKey))
        }
    }

    private fun openManga(manga: Manga, appNotificationId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationIntents.EXTRA_SOURCE_ID, manga.sourceId)
            putExtra(NotificationIntents.EXTRA_MANGA_ID, manga.id)
            putExtra(NotificationIntents.EXTRA_LOCAL, false)
            appNotificationId?.let {
                putExtra(NotificationIntents.EXTRA_NOTIFICATION_ID, it)
            }
        }
        return PendingIntent.getActivity(
            context,
            NotificationIntents.chapterNotificationId(manga.key),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * Decodes the cached cover for the large icon.
     *
     * [CoverStore] stores an absolute path and reports it as a `file:` URI, which is `file:/data/…`
     * for a local file. Stripping only a literal `file://` left that single-slash form in place,
     * `File("file:/data/…")` did not exist, and the icon was silently dropped — the reason the
     * artwork never appeared. Both forms are normalised here, and the bitmap is sampled down so a
     * very large cover can never be decoded at full size inside the notification binder.
     */
    private fun thumbnail(path: String?): Bitmap? {
        val file = notificationCoverFile(path) ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (bounds.outWidth / sample > ICON_MAX_SIZE ||
                bounds.outHeight / sample > ICON_MAX_SIZE
            ) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.RGB_565
                },
            )
        }.getOrNull()
    }

    /** The app's logo, used when no cover could be cached, so the icon slot is never empty. */
    private fun fallbackIcon(): Bitmap? = runCatching {
        BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher_foreground)
    }.getOrNull() ?: runCatching {
        BitmapFactory.decodeResource(context.resources, R.mipmap.ic_stat_mangaos)
    }.getOrNull()

    private companion object {
        const val MAX_LINES = 6
        const val ICON_MAX_SIZE = 256
    }
}
