package com.testradar.app.widget

import com.testradar.app.data.model.TestItem
import java.time.LocalDate

enum class WidgetUrgency {
    URGENT,
    SOON,
    NORMAL
}

data class WidgetSnapshot(
    val upcomingUnstudied: List<TestItem>,
    val nextUp: TestItem?,
    val completedTests: Int,
    val totalTests: Int,
    val completedChecklistItems: Int,
    val totalChecklistItems: Int,
    val progressPercent: Int
)

/**
 * Pure Kotlin calculator for TestRadar home screen widgets so completion counts,
 * progress percentages, urgency tiers, and bilingual countdown badges are unit-tested.
 */
object WidgetStatsCalculator {

    fun compute(tests: List<TestItem>, today: LocalDate = LocalDate.now()): WidgetSnapshot {
        val upcomingUnstudied = tests
            .filter { !it.isStudied && it.daysUntil(today) >= 0L }
            .sortedBy { it.dateIso }

        val completedTests = tests.count { it.isStudied }
        val totalTests = tests.size

        var completedTasks = 0
        var totalTasks = 0
        for (test in tests) {
            val items = test.checklist()
            totalTasks += items.size
            completedTasks += items.count { it.done }
        }

        val progressPercent = if (totalTests == 0) {
            0
        } else {
            ((completedTests * 100) / totalTests).coerceIn(0, 100)
        }

        return WidgetSnapshot(
            upcomingUnstudied = upcomingUnstudied,
            nextUp = upcomingUnstudied.firstOrNull(),
            completedTests = completedTests,
            totalTests = totalTests,
            completedChecklistItems = completedTasks,
            totalChecklistItems = totalTasks,
            progressPercent = progressPercent
        )
    }

    fun formatCountdownBadge(daysUntil: Long, isPolish: Boolean): String {
        return when {
            daysUntil <= 0L -> if (isPolish) "DZIŚ" else "TODAY"
            daysUntil == 1L -> "1d"
            else -> "${daysUntil}d"
        }
    }

    fun urgencyFor(daysUntil: Long): WidgetUrgency {
        return when {
            daysUntil <= 2L -> WidgetUrgency.URGENT
            daysUntil in 3L..5L -> WidgetUrgency.SOON
            else -> WidgetUrgency.NORMAL
        }
    }

    fun formatCompletedPill(snapshot: WidgetSnapshot): String {
        return "${snapshot.completedTests}/${snapshot.totalTests} ✓"
    }

    fun formatProgressSubtitle(snapshot: WidgetSnapshot, isPolish: Boolean): String {
        val remaining = snapshot.upcomingUnstudied.size
        if (snapshot.totalTests == 0) {
            return if (isPolish) "Brak sprawdzianów" else "No tests yet"
        }
        val taskPart = if (snapshot.totalChecklistItems > 0) {
            if (isPolish) {
                " • ${snapshot.completedChecklistItems}/${snapshot.totalChecklistItems} zadań"
            } else {
                " • ${snapshot.completedChecklistItems}/${snapshot.totalChecklistItems} tasks"
            }
        } else {
            ""
        }
        return if (remaining == 0) {
            if (isPolish) "Wszystko opanowane!$taskPart" else "All caught up!$taskPart"
        } else {
            if (isPolish) "ukończono • zostało $remaining$taskPart" else "completed • $remaining left$taskPart"
        }
    }
}
