package com.testradar.app.util

import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import com.testradar.app.data.parser.GeminiVisionParser
import com.testradar.app.notifications.ReminderReceiver
import com.testradar.app.notifications.ReminderScheduler
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningTest {

    @Test
    fun `reminder cancel and schedule actions match so alarms never ghost`() {
        assertEquals(ReminderReceiver.ACTION_FIRE_REMINDER, ReminderScheduler.SCHEDULE_ACTION)
        assertEquals(ReminderScheduler.SCHEDULE_ACTION, ReminderScheduler.CANCEL_ACTION)
    }

    @Test
    fun `Gemini model ID validation blocks path traversal and query injection`() {
        assertTrue(GeminiVisionParser.isValidModelId("gemini-helium"))
        assertTrue(GeminiVisionParser.isValidModelId("gemini-3.8-flash"))
        assertTrue(GeminiVisionParser.isValidModelId("gemini-3.5-flash-lite"))
        assertTrue(GeminiVisionParser.isValidModelId("gemini-4-hydrogen"))

        assertFalse(GeminiVisionParser.isValidModelId(""))
        assertFalse(GeminiVisionParser.isValidModelId("../v1/models"))
        assertFalse(GeminiVisionParser.isValidModelId("gemini-helium/evil"))
        assertFalse(GeminiVisionParser.isValidModelId("gemini-helium?key=abc"))
        assertFalse(GeminiVisionParser.isValidModelId("gemini helium"))
        assertFalse(GeminiVisionParser.isValidModelId("a".repeat(65)))
    }

    @Test
    fun `readBoundedBody caps response reads to maxBytes`() {
        val large = "x".repeat(5_000).toResponseBody("application/json".toMediaType())
        val truncated = GeminiVisionParser.readBoundedBody(large, maxBytes = 1024L)
        assertEquals(1024, truncated.length)
    }

    @Test
    fun `IcsExporter strips ASCII control characters while preserving Polish diacritics`() {
        val dirty = "Równania\u0000 kwadratowe\u0007\u001B[31m — dział 3\u007F"
        val clean = IcsExporter.sanitizeControlChars(dirty)
        assertEquals("Równania kwadratowe[31m — dział 3", clean)

        val item = TestItem(
            id = 42L,
            subject = "Matematyka\u0000",
            type = TestType.SPRAWDZIAN,
            dateIso = "2027-01-14",
            topic = "Funkcje\u0007\u0008"
        )
        val ics = IcsExporter.buildIcs(
            listOf(item),
            AppSettings(language = com.testradar.app.data.model.AppLanguage.PL)
        )
        assertFalse(ics.contains('\u0000'))
        assertFalse(ics.contains('\u0007'))
        assertFalse(ics.contains('\u0008'))
        assertTrue(ics.replace("\r\n ", "").contains("SUMMARY:Sprawdzian: Matematyka"))
    }
}
