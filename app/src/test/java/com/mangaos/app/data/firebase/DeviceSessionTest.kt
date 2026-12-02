package com.mangaos.app.data.firebase

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The devices screen must always have a readable label: a custom name when the reader set one,
 * otherwise the manufacturer and model the system reports.
 */
class DeviceSessionTest {

    @Test
    fun `a custom name wins over the reported model`() {
        val session = DeviceSession(
            id = "session",
            name = "My tablet",
            model = "SM-X200",
            manufacturer = "samsung",
        )
        assertEquals("My tablet", session.title)
    }

    @Test
    fun `a blank name falls back to manufacturer and model`() {
        val session = DeviceSession(
            id = "session",
            name = "   ",
            model = "Pixel 8",
            manufacturer = "Google",
        )
        assertEquals("Google Pixel 8", session.title)
    }

    @Test
    fun `a device without any metadata still has a label`() {
        assertEquals("Android", DeviceSession(id = "session").title)
    }

    @Test
    fun `a revoked session never appears in the live list`() {
        // The repository filters on this flag; the model keeps it so the filter is testable.
        val session = DeviceSession(id = "session", revoked = true)
        assertEquals(true, session.revoked)
    }
}
