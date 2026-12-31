package com.testradar.app.widget

import com.testradar.app.data.model.StudyCheckItem
import com.testradar.app.data.model.StudyChecklistCodec
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WidgetStatsCalculatorTest {

    private val today = LocalDate.of(2027, 1, 10)

    @Test
    fun `empty schedule yields zero progress and null nextUp`() {
        val snap = WidgetStatsCalculator.compute(emptyList(), today)
        assertEquals(0, snap.completedTests)
        assertEquals(0, snap.totalTests)
        assertEquals(0, snap.progressPercent)
        assertNull(snap.nextUp)
        assertEquals("0/0 ✓", WidgetStatsCalculator.formatCompletedPill(snap))
        assertEquals("No tests yet", WidgetStatsCalculator.formatProgressSubtitle(snap, isPolish = false))
        assertEquals("Brak sprawdzianów", WidgetStatsCalculator.formatProgressSubtitle(snap, isPolish = true))
    }

    @Test
    fun `computes completed counts, checklist progress, and closest upcoming unstudied test`() {
        val tests = listOf(
            // Past unstudied test — should NOT be selected as nextUp
            TestItem(
                id = 1,
                subject = "Biologia",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-08",
                isStudied = false
            ),
            // Closest upcoming but already studied — should NOT be selected as nextUp
            TestItem(
                id = 2,
                subject = "Historia",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-11",
                isStudied = true,
                checklistJson = StudyChecklistCodec.encode(
                    listOf(
                        StudyCheckItem(text = "Rozdział 1", done = true),
                        StudyCheckItem(text = "Rozdział 2", done = true)
                    )
                )
            ),
            // Further upcoming unstudied
            TestItem(
                id = 3,
                subject = "Fizyka",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-15",
                isStudied = false
            ),
            // Closest upcoming unstudied — MUST be nextUp
            TestItem(
                id = 4,
                subject = "Matematyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-12",
                isStudied = false,
                checklistJson = StudyChecklistCodec.encode(
                    listOf(
                        StudyCheckItem(text = "Funkcje", done = true),
                        StudyCheckItem(text = "Równania", done = false)
                    )
                )
            )
        )

        val snap = WidgetStatsCalculator.compute(tests, today)

        assertEquals(1, snap.completedTests)
        assertEquals(4, snap.totalTests)
        assertEquals(25, snap.progressPercent)
        assertEquals(3, snap.completedChecklistItems)
        assertEquals(4, snap.totalChecklistItems)
        assertEquals("Matematyka", snap.nextUp?.subject)
        assertEquals(2, snap.upcomingUnstudied.size)
        assertEquals("1/4 ✓", WidgetStatsCalculator.formatCompletedPill(snap))
        assertEquals(
            "completed • 2 left • 3/4 tasks",
            WidgetStatsCalculator.formatProgressSubtitle(snap, isPolish = false)
        )
        assertEquals(
            "ukończono • zostało 2 • 3/4 zadań",
            WidgetStatsCalculator.formatProgressSubtitle(snap, isPolish = true)
        )
    }

    @Test
    fun `countdown badges and urgency levels format accurately in EN and PL`() {
        assertEquals("TODAY", WidgetStatsCalculator.formatCountdownBadge(0, isPolish = false))
        assertEquals("DZIŚ", WidgetStatsCalculator.formatCountdownBadge(0, isPolish = true))
        assertEquals("1d", WidgetStatsCalculator.formatCountdownBadge(1, isPolish = false))
        assertEquals("4d", WidgetStatsCalculator.formatCountdownBadge(4, isPolish = true))

        assertEquals(WidgetUrgency.URGENT, WidgetStatsCalculator.urgencyFor(0))
        assertEquals(WidgetUrgency.URGENT, WidgetStatsCalculator.urgencyFor(2))
        assertEquals(WidgetUrgency.SOON, WidgetStatsCalculator.urgencyFor(3))
        assertEquals(WidgetUrgency.SOON, WidgetStatsCalculator.urgencyFor(5))
        assertEquals(WidgetUrgency.NORMAL, WidgetStatsCalculator.urgencyFor(6))
    }
}
