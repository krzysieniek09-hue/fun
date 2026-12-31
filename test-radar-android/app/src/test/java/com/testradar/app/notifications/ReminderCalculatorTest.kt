package com.testradar.app.notifications

import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderCalculatorTest {

    private val zone = ZoneId.of("Europe/Warsaw")

    @Test
    fun skipsPastDueOffsetsAndSchedulesFutureOnes() {
        // Review Focus #4: Test is tomorrow (Jan 15), now is Jan 14 10:00.
        // Offset 3 days (Jan 12 18:00) is past -> skip; offset 1 day (Jan 14 18:00) is future -> schedule.
        val test = TestItem(
            id = 12L,
            subject = "Fizyka",
            type = TestType.SPRAWDZIAN,
            dateIso = "2027-01-15",
            topic = "Optyka"
        )
        val now = ZonedDateTime.of(2027, 1, 14, 10, 0, 0, 0, zone)

        val triggers = ReminderCalculator.computeTriggers(
            test = test,
            offsetsDays = listOf(3, 1),
            hour = 18,
            minute = 0,
            now = now
        )

        assertEquals(1, triggers.size)
        assertEquals(1, triggers.first().offsetDays)
        assertEquals(
            ZonedDateTime.of(2027, 1, 14, 18, 0, 0, 0, zone).toInstant().toEpochMilli(),
            triggers.first().triggerAtMillis
        )
    }

    @Test
    fun doesNotScheduleRemindersForStudiedTests() {
        val studiedTest = TestItem(
            id = 5L,
            subject = "Biologia",
            type = TestType.KARTKOWKA,
            dateIso = "2027-01-25",
            isStudied = true
        )
        val now = ZonedDateTime.of(2027, 1, 14, 10, 0, 0, 0, zone)

        val triggers = ReminderCalculator.computeTriggers(
            test = studiedTest,
            offsetsDays = listOf(3, 1),
            hour = 18,
            minute = 0,
            now = now
        )
        assertTrue(triggers.isEmpty())
    }

    @Test
    fun generatesUniqueDeterministicRequestCodesPerTestAndOffset() {
        val test = TestItem(id = 9L, subject = "Chemia", type = TestType.SPRAWDZIAN, dateIso = "2027-02-10")
        val now = ZonedDateTime.of(2027, 2, 1, 9, 0, 0, 0, zone)

        val triggers = ReminderCalculator.computeTriggers(
            test = test,
            offsetsDays = listOf(7, 3, 1),
            hour = 18,
            minute = 30,
            now = now
        )

        assertEquals(3, triggers.size)
        assertEquals(3, triggers.map { it.requestCode }.toSet().size)
    }
}
