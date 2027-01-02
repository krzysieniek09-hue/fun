package com.testradar.app

import com.testradar.app.data.model.StudyCheckItem
import com.testradar.app.data.model.StudyChecklistCodec
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestPriority
import com.testradar.app.data.model.TestType
import com.testradar.app.notifications.ReminderCalculator
import com.testradar.app.util.ClassChatFormatter
import com.testradar.app.util.ScheduleBackupCodec
import com.testradar.app.util.StudyStatsCalculator
import com.testradar.app.widget.WidgetActionReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class V180FeaturesTest {

    @Test
    fun backupCodec_roundTripPreservesPriorityCustomRemindersAndChecklist() {
        val items = listOf(
            TestItem(
                id = 1L,
                subject = "Matematyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-15",
                topic = "Funkcje kwadratowe",
                isStudied = true,
                studiedAt = 1_767_225_600_000L,
                priority = TestPriority.HIGH,
                customReminderOffsetsCsv = "7,1,0",
                checklistJson = StudyChecklistCodec.encode(
                    listOf(
                        StudyCheckItem(id = "1", text = "Wzory Viète'a", done = true),
                        StudyCheckItem(id = "2", text = "Wykres", done = false)
                    )
                )
            ),
            TestItem(
                id = 2L,
                subject = "Historia",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-18",
                priority = TestPriority.LOW
            )
        )

        val encoded = ScheduleBackupCodec.encode(items, exportedAtMillis = 1_767_225_600_000L)
        val decoded = ScheduleBackupCodec.decode(encoded).getOrThrow()

        assertEquals(2, decoded.size)
        assertEquals("Matematyka", decoded[0].subject)
        assertEquals(TestPriority.HIGH, decoded[0].priority)
        assertEquals("7,1,0", decoded[0].customReminderOffsetsCsv)
        assertEquals(true, decoded[0].isStudied)
        assertEquals(1_767_225_600_000L, decoded[0].studiedAt)
        assertEquals(2, decoded[0].checklist().size)
        assertEquals(TestPriority.LOW, decoded[1].priority)
    }

    @Test
    fun backupCodec_rejectsEmptyOrMalformedJson() {
        assertTrue(ScheduleBackupCodec.decode("").isFailure)
        assertTrue(ScheduleBackupCodec.decode("{not valid json").isFailure)
        assertTrue(ScheduleBackupCodec.decode("{}").isFailure)
        assertTrue(ScheduleBackupCodec.decode("""{"foo":"bar"}""").isFailure)
        assertTrue(ScheduleBackupCodec.decode("[]").isFailure)
    }

    @Test
    fun classChatFormatter_formatsBilingualScheduleWithHighPriorityFlame() {
        val today = LocalDate.of(2027, 1, 10)
        val tests = listOf(
            TestItem(
                subject = "Fizyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-12",
                topic = "Dynamika",
                priority = TestPriority.HIGH
            ),
            TestItem(
                subject = "Biologia",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-14",
                isStudied = true
            )
        )

        val plText = ClassChatFormatter.formatUpcomingSchedule(tests, today = today, isPolish = true)
        assertTrue(plText.contains("Nadchodzące sprawdziany (1)"))
        assertTrue(plText.contains("🔥 Fizyka"))
        assertTrue(plText.contains("Dynamika"))
        assertTrue(!plText.contains("Biologia"))

        val enEmpty = ClassChatFormatter.formatUpcomingSchedule(emptyList(), today = today, isPolish = false)
        assertTrue(enEmpty.contains("No upcoming tests"))
    }

    @Test
    fun studyStatsCalculator_computesStreakBusiestWeekAndChecklistRate() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2027, 1, 10)
        fun epochOf(date: LocalDate): Long =
            date.atTime(15, 0).atZone(zone).toInstant().toEpochMilli()

        val tests = listOf(
            TestItem(
                subject = "Matematyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-08",
                isStudied = true,
                studiedAt = epochOf(today),
                checklistJson = StudyChecklistCodec.encode(
                    listOf(
                        StudyCheckItem(id = "a", text = "A", done = true),
                        StudyCheckItem(id = "b", text = "B", done = true)
                    )
                )
            ),
            TestItem(
                subject = "Matematyka",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-09",
                isStudied = true,
                studiedAt = epochOf(today.minusDays(1))
            ),
            TestItem(
                subject = "Fizyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-12",
                isStudied = false,
                checklistJson = StudyChecklistCodec.encode(
                    listOf(
                        StudyCheckItem(id = "c", text = "C", done = false),
                        StudyCheckItem(id = "d", text = "D", done = false)
                    )
                )
            ),
            TestItem(
                subject = "Chemia",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-14",
                isStudied = false
            )
        )

        val stats = StudyStatsCalculator.calculate(tests, today = today, zoneId = zone)
        assertEquals(4, stats.totalTests)
        assertEquals(2, stats.studiedTests)
        assertEquals(50, stats.completionPercent)
        assertEquals(50, stats.checklistPercent)
        assertEquals(2, stats.currentStreakDays)
        assertNotNull(stats.busiestUpcomingWeek)
        assertEquals(2, stats.busiestUpcomingWeek?.count)
        assertEquals("Matematyka", stats.subjectBreakdown.first().subject)
    }

    @Test
    fun studyStatsCalculator_streakPersistsFromYesterdayAndResetsAfterGap() {
        val today = LocalDate.of(2027, 1, 10)
        assertEquals(
            2,
            StudyStatsCalculator.computeStreakDays(
                setOf(today.minusDays(1), today.minusDays(2)),
                today
            )
        )
        assertEquals(
            0,
            StudyStatsCalculator.computeStreakDays(
                setOf(today.minusDays(2), today.minusDays(3)),
                today
            )
        )
    }

    @Test
    fun reminderCalculator_respectsPerTestCustomOffsets() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2027, 1, 1, 10, 0, 0, 0, zone)
        val customTest = TestItem(
            id = 42L,
            subject = "Chemia",
            type = TestType.SPRAWDZIAN,
            dateIso = "2027-01-10",
            customReminderOffsetsCsv = "7,0"
        )
        val triggers = ReminderCalculator.computeTriggers(
            test = customTest,
            offsetsDays = listOf(3, 1),
            hour = 18,
            minute = 0,
            now = now
        )
        assertEquals(setOf(7, 0), triggers.map { it.offsetDays }.toSet())
    }

    @Test
    fun reminderCalculator_morningBriefingSummaryAndNextTriggerTime() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2027, 1, 10)
        val tests = listOf(
            TestItem(subject = "Matematyka", type = TestType.SPRAWDZIAN, dateIso = "2027-01-10", isStudied = false),
            TestItem(subject = "Fizyka", type = TestType.KARTKOWKA, dateIso = "2027-01-11", isStudied = false),
            TestItem(subject = "Historia", type = TestType.SPRAWDZIAN, dateIso = "2027-01-15", isStudied = false)
        )

        val summaryEn = ReminderCalculator.buildMorningBriefingSummary(tests, today, isPolish = false)
        assertNotNull(summaryEn)
        assertTrue(summaryEn!!.second.contains("Today: Matematyka"))
        assertTrue(summaryEn.second.contains("Tomorrow: Fizyka"))

        val quietSummary = ReminderCalculator.buildMorningBriefingSummary(
            listOf(TestItem(subject = "Historia", type = TestType.SPRAWDZIAN, dateIso = "2027-01-15")),
            today,
            isPolish = true
        )
        assertNull(quietSummary)

        val morningBefore = ZonedDateTime.of(2027, 1, 10, 7, 0, 0, 0, zone)
        val nextSameDay = ReminderCalculator.computeNextMorningBriefingMillis(7, 30, morningBefore)
        assertEquals(
            ZonedDateTime.of(2027, 1, 10, 7, 30, 0, 0, zone).toInstant().toEpochMilli(),
            nextSameDay
        )

        val forcedTomorrow = ReminderCalculator.computeNextMorningBriefingMillis(
            hour = 7,
            minute = 30,
            now = morningBefore,
            forceTomorrow = true
        )
        assertEquals(
            ZonedDateTime.of(2027, 1, 11, 7, 30, 0, 0, zone).toInstant().toEpochMilli(),
            forcedTomorrow
        )

        val morningAfter = ZonedDateTime.of(2027, 1, 10, 8, 0, 0, 0, zone)
        val nextTomorrow = ReminderCalculator.computeNextMorningBriefingMillis(7, 30, morningAfter)
        assertEquals(
            ZonedDateTime.of(2027, 1, 11, 7, 30, 0, 0, zone).toInstant().toEpochMilli(),
            nextTomorrow
        )
    }

    @Test
    fun widgetActionReceiver_wrapIndexHandlesForwardBackwardAndEmpty() {
        assertEquals(0, WidgetActionReceiver.wrapIndex(0, 1, 0))
        assertEquals(1, WidgetActionReceiver.wrapIndex(0, 1, 3))
        assertEquals(0, WidgetActionReceiver.wrapIndex(2, 1, 3))
        assertEquals(2, WidgetActionReceiver.wrapIndex(0, -1, 3))
        assertEquals(1, WidgetActionReceiver.wrapIndex(2, -1, 3))
    }
}
