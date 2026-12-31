package com.testradar.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthlyCalendarGridTest {

    @Test
    fun buildsMondayFirstGridForJanuary2027() {
        // Jan 1, 2027 is a Friday (index 4 in Monday-first 0..6)
        val weeks = MonthlyCalendarGrid.weeksFor(YearMonth.of(2027, 1))
        assertEquals(5, weeks.size)
        assertTrueAllRowsHaveSevenSlots(weeks)

        val firstWeek = weeks.first()
        assertNull(firstWeek[0])
        assertNull(firstWeek[1])
        assertNull(firstWeek[2])
        assertNull(firstWeek[3])
        assertEquals(LocalDate.of(2027, 1, 1), firstWeek[4])
        assertEquals(LocalDate.of(2027, 1, 3), firstWeek[6])

        val lastWeek = weeks.last()
        assertEquals(LocalDate.of(2027, 1, 31), lastWeek[6])
    }

    @Test
    fun handlesFebruaryWithoutTrailingBlankWeek() {
        // Feb 2027 starts on Monday (Feb 1) and has 28 days -> exact 4 rows!
        val weeks = MonthlyCalendarGrid.weeksFor(YearMonth.of(2027, 2))
        assertEquals(4, weeks.size)
        assertEquals(LocalDate.of(2027, 2, 1), weeks.first().first())
        assertEquals(LocalDate.of(2027, 2, 28), weeks.last().last())
    }

    private fun assertTrueAllRowsHaveSevenSlots(weeks: List<List<LocalDate?>>) {
        weeks.forEach { row -> assertEquals(7, row.size) }
    }
}
