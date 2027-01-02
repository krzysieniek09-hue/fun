package com.testradar.app.notifications

import com.testradar.app.data.model.TestItem
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

data class ReminderTrigger(
    val testId: Long,
    val offsetDays: Int,
    val triggerAtMillis: Long,
    val requestCode: Int
)

object ReminderCalculator {

    fun computeTriggers(
        test: TestItem,
        offsetsDays: List<Int>,
        hour: Int,
        minute: Int,
        now: ZonedDateTime = ZonedDateTime.now()
    ): List<ReminderTrigger> {
        if (test.isStudied) return emptyList()
        val testDate = runCatching { LocalDate.parse(test.dateIso) }.getOrNull() ?: return emptyList()
        val reminderTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        val effectiveOffsets = test.effectiveReminderOffsets(offsetsDays)

        return effectiveOffsets
            .filter { it >= 0 }
            .distinct()
            .sortedDescending()
            .mapNotNull { offset ->
                val targetDate = testDate.minusDays(offset.toLong())
                val triggerZdt = ZonedDateTime.of(targetDate, reminderTime, now.zone)
                if (!triggerZdt.isAfter(now)) return@mapNotNull null

                ReminderTrigger(
                    testId = test.id,
                    offsetDays = offset,
                    triggerAtMillis = triggerZdt.toInstant().toEpochMilli(),
                    requestCode = requestCodeFor(test.id, offset)
                )
            }
    }

    fun requestCodeFor(testId: Long, offsetDays: Int): Int {
        return ((testId * 31L) + offsetDays.toLong()).toInt()
    }

    fun computeNextMorningBriefingMillis(
        hour: Int,
        minute: Int,
        now: ZonedDateTime = ZonedDateTime.now(),
        forceTomorrow: Boolean = false
    ): Long {
        val targetTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        val todayTrigger = ZonedDateTime.of(now.toLocalDate(), targetTime, now.zone)
        val next = if (!forceTomorrow && todayTrigger.isAfter(now)) todayTrigger else todayTrigger.plusDays(1)
        return next.toInstant().toEpochMilli()
    }

    /**
     * Builds a concise morning briefing `(title, body)` if any unstudied tests are due today
     * or tomorrow. Returns `null` on quiet mornings so the user is never spammed.
     */
    fun buildMorningBriefingSummary(
        tests: List<TestItem>,
        today: LocalDate,
        isPolish: Boolean
    ): Pair<String, String>? {
        val dueToday = tests.filter { !it.isStudied && it.daysUntil(today) == 0L }
        val dueTomorrow = tests.filter { !it.isStudied && it.daysUntil(today) == 1L }
        if (dueToday.isEmpty() && dueTomorrow.isEmpty()) return null

        val title = if (isPolish) "Poranny raport TestRadar" else "TestRadar Morning Briefing"
        val parts = buildList {
            if (dueToday.isNotEmpty()) {
                val list = dueToday.joinToString(", ") { "${it.subject} (${it.type.label(isPolish)})" }
                add(if (isPolish) "Dzisiaj: $list" else "Today: $list")
            }
            if (dueTomorrow.isNotEmpty()) {
                val list = dueTomorrow.joinToString(", ") { "${it.subject} (${it.type.label(isPolish)})" }
                add(if (isPolish) "Jutro: $list" else "Tomorrow: $list")
            }
        }
        return title to parts.joinToString(" • ")
    }
}
