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

        return offsetsDays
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
}
