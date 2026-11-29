package com.mangaos.app.data.notifications

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The notification cover regression: CoverStore reports `file:/data/…` (Java's single-slash file
 * URI), the notifier used to strip only `file://`, and the large icon was dropped without an
 * error. These tests pin every accepted form and every rejected one.
 */
class NotificationCoverFileTest {

    private val temp: File = Files.createTempFile("cover", ".img").toFile().apply {
        writeBytes(byteArrayOf(1, 2, 3))
    }

    @Test
    fun `java file uri with a single slash resolves`() {
        assertEquals(temp, notificationCoverFile(temp.toURI().toString()))
    }

    @Test
    fun `plain path resolves`() {
        assertEquals(temp, notificationCoverFile(temp.absolutePath))
    }

    @Test
    fun `double slash file uri resolves`() {
        assertEquals(temp, notificationCoverFile("file://${temp.absolutePath}"))
    }

    @Test
    fun `missing file resolves to null instead of a broken bitmap`() {
        assertNull(notificationCoverFile(File(temp.parentFile, "does-not-exist.img").absolutePath))
    }

    @Test
    fun `remote and content uris are not treated as local files`() {
        assertNull(notificationCoverFile("https://example.com/a.jpg"))
        assertNull(notificationCoverFile("content://media/external/images/1"))
    }

    @Test
    fun `blank and empty caches resolve to null`() {
        assertNull(notificationCoverFile(null))
        assertNull(notificationCoverFile("   "))
        val empty = Files.createTempFile("cover-empty", ".img").toFile().apply {
            writeBytes(ByteArray(0))
        }
        assertNull(notificationCoverFile(empty.absolutePath))
        empty.delete()
    }
}
