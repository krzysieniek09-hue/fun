package com.testradar.app.util

import com.testradar.app.data.model.TestItem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class SubjectStat(
    val subject: String,
    val total: Int,
    val studied: Int
)

data class BusiestWeekStat(
    val weekStart: LocalDate,
    val count: Int
)

data class StudyStatsSnapshot(
    val totalTests: Int,
    val studiedTests: Int,
    val upcomingRemaining: Int,
    val completionPercent: Int,
    val totalChecklistItems: Int,
    val completedChecklistItems: Int,
    val checklistPercent: Int,
    val currentStreakDays: Int,
    val busiestUpcomingWeek: BusiestWeekStat?,
    val subjectBreakdown: List<SubjectStat>
)

/**
 * Pure-Kotlin analytics engine powering the Study Stats & Streak sheet.
 */
object StudyStatsCalculator {

    fun calculate(
        tests: List<TestItem>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): StudyStatsSnapshot {
        val total = tests.size
        val studied = tests.count { it.isStudied }
        val upcomingRemaining = tests.count { !it.isStudied && it.daysUntil(today) >= 0L }
        val completionPercent = if (total == 0) 0 else ((studied * 100f) / total).toInt().coerceIn(0, 100)

        var totalChecks = 0
        var doneChecks = 0
        for (t in tests) {
            val list = t.checklist()
            totalChecks += list.size
            doneChecks += list.count { it.done }
        }
        val checklistPercent = if (totalChecks == 0) 0 else ((doneChecks * 100f) / totalChecks).toInt().coerceIn(0, 100)

        val studyDates = tests
            .filter { it.isStudied }
            .mapNotNull { item ->
                item.studiedAt?.let { millis ->
                    Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
                }
            }
            .toSet()

        val streakDays = computeStreakDays(studyDates, today)

        val busiestWeek = tests
            .filter { !it.isStudied && it.daysUntil(today) >= 0L }
            .mapNotNull { it.localDate()?.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<LocalDate, Int>> { it.value }.thenBy { it.key })
            .firstOrNull()
            ?.let { BusiestWeekStat(weekStart = it.key, count = it.value) }

        val subjects = tests
            .groupBy { it.subject }
            .map { (subject, items) ->
                SubjectStat(
                    subject = subject,
                    total = items.size,
                    studied = items.count { it.isStudied }
                )
            }
            .sortedWith(compareByDescending<SubjectStat> { it.total }.thenBy { it.subject })

        return StudyStatsSnapshot(
            totalTests = total,
            studiedTests = studied,
            upcomingRemaining = upcomingRemaining,
            completionPercent = completionPercent,
            totalChecklistItems = totalChecks,
            completedChecklistItems = doneChecks,
            checklistPercent = checklistPercent,
            currentStreakDays = streakDays,
            busiestUpcomingWeek = busiestWeek,
            subjectBreakdown = subjects
        )
    }

    internal fun computeStreakDays(studyDates: Set<LocalDate>, today: LocalDate): Int {
        if (studyDates.isEmpty()) return 0
        // Streak counts if user studied today or yesterday (so morning doesn't reset yesterday's streak)
        var cursor = when {
            today in studyDates -> today
            today.minusDays(1) in studyDates -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (cursor in studyDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}
