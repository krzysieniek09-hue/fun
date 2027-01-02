package com.testradar.app.util

import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestPriority
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Formats upcoming school tests into a clean, readable plain-text digest ready to paste
 * into class chats (Messenger, WhatsApp, Discord).
 */
object ClassChatFormatter {

    fun formatUpcomingSchedule(
        tests: List<TestItem>,
        today: LocalDate = LocalDate.now(),
        isPolish: Boolean = true,
        daysAhead: Long = 14L
    ): String {
        val locale = if (isPolish) Locale.forLanguageTag("pl-PL") else Locale.ENGLISH
        val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM", locale)

        val upcoming = tests
            .filter { !it.isStudied && it.daysUntil(today) in 0L..daysAhead }
            .sortedWith(compareBy<TestItem> { it.dateIso }.thenByDescending { it.priority.rank }.thenBy { it.subject })

        if (upcoming.isEmpty()) {
            return if (isPolish) {
                "📅 Brak nadchodzących sprawdzianów w najbliższych dniach!"
            } else {
                "📅 No upcoming tests in the next two weeks!"
            }
        }

        val header = if (isPolish) {
            "📅 Nadchodzące sprawdziany (${upcoming.size}):"
        } else {
            "📅 Upcoming school tests (${upcoming.size}):"
        }

        val lines = upcoming.map { item ->
            val dateStr = item.localDate()?.format(dateFmt) ?: item.dateIso
            val priorityTag = when (item.priority) {
                TestPriority.HIGH -> "🔥 "
                TestPriority.LOW -> ""
                TestPriority.MEDIUM -> ""
            }
            val typeLabel = item.type.label(isPolish)
            buildString {
                append("• ")
                append(priorityTag)
                append(item.subject)
                append(" — ")
                append(typeLabel)
                append(" (")
                append(dateStr)
                append(")")
                if (item.topic.isNotBlank()) {
                    append(": ")
                    append(item.topic.trim())
                }
            }
        }

        return (listOf(header) + lines).joinToString("\n")
    }
}
