package com.testradar.app.util

import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsExporterTest {

    @Test
    fun buildsValidRfc5545CalendarWithPolishUtf8EscapingFoldingAndAlarms() {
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
            language = AppLanguage.PL,
            reminderOffsetsDays = listOf(3, 1),
            reminderHour = 18,
            reminderMinute = 0
        )

        val ics = IcsExporter.buildIcs(tests, settings)

        assertTrue("Must use CRLF line endings", ics.contains("\r\n"))
        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.trimEnd().endsWith("END:VCALENDAR"))

        // Verify RFC 5545 75-octet line folding
        val rawLines = ics.split("\r\n").filter { it.isNotEmpty() }
        assertTrue(
            "Every line must be <= 75 UTF-8 octets",
            rawLines.all { it.toByteArray(Charsets.UTF_8).size <= 75 }
        )

        // Unfold continuation lines per RFC 5545 Section 3.1 to assert full content
        val unfolded = ics.replace("\r\n ", "")
        assertTrue(unfolded.contains("SUMMARY:Sprawdzian: Język polski"))
        assertTrue(unfolded.contains("DTSTART;VALUE=DATE:20270114"))
        assertTrue(unfolded.contains("DTEND;VALUE=DATE:20270115"))
        assertTrue(unfolded.contains("Romantyzm\\, Dziady cz. III\\; analiza\\nLektury obowiązkowe"))
        assertTrue(unfolded.contains("BEGIN:VALARM"))
        assertTrue(unfolded.contains("TRIGGER:-P3D"))
        assertTrue(unfolded.contains("TRIGGER:-P1D"))
    }

    @Test
    fun buildsEnglishCalendarWhenEnglishLanguageSelected() {
        val tests = listOf(
            TestItem(
                id = 8L,
                subject = "Mathematics",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-14",
                topic = "Quadratic functions"
            )
        )
        val ics = IcsExporter.buildIcs(tests, AppSettings(language = AppLanguage.EN)).replace("\r\n ", "")
        assertTrue(ics.contains("X-WR-CALNAME:TestRadar — Upcoming Tests"))
        assertTrue(ics.contains("SUMMARY:Quiz: Mathematics"))
        assertTrue(ics.contains("Topic: Quadratic functions"))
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
