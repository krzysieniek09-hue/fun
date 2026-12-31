package com.testradar.app.util

import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsExporterTest {

    @Test
    fun buildsValidRfc5545CalendarWithPolishUtf8EscapingAndAlarms() {
        val tests = listOf(
            TestItem(
                id = 7L,
                subject = "Język polski",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-14",
                topic = "Romantyzm, Dziady cz. III; analiza\nLektury obowiązkowe"
            )
        )
        val settings = AppSettings(
            reminderOffsetsDays = listOf(3, 1),
            reminderHour = 18,
            reminderMinute = 0
        )

        val ics = IcsExporter.buildIcs(tests, settings)

        assertTrue("Must use CRLF line endings", ics.contains("\r\n"))
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.trimEnd().endsWith("END:VCALENDAR"))
        assertTrue(ics.contains("SUMMARY:Sprawdzian: Język polski"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270114"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270115"))
        // Escaped commas, semicolons, and newlines per RFC 5545
        assertTrue(ics.contains("Romantyzm\\, Dziady cz. III\\; analiza\\nLektury obowiązkowe"))
        // VALARM entries for configured reminder offsets
        assertTrue(ics.contains("BEGIN:VALARM"))
        assertTrue(ics.contains("TRIGGER:-P3D"))
        assertTrue(ics.contains("TRIGGER:-P1D"))
    }

    @Test
    fun skipsInvalidDatesWithoutCrashing() {
        val tests = listOf(
            TestItem(
                id = 1L,
                subject = "Matematyka",
                type = TestType.KARTKOWKA,
                dateIso = "not-a-date",
                topic = "Test"
            )
        )
        val ics = IcsExporter.buildIcs(tests, AppSettings())
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertFalse(ics.contains("BEGIN:VEVENT"))
    }
}
