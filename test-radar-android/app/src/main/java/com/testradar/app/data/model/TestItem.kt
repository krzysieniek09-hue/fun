package com.testradar.app.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class TestType(val labelPl: String, val labelEn: String) {
    SPRAWDZIAN("Sprawdzian", "Exam"),
    KARTKOWKA("Kartkówka", "Quiz"),
    PRACA_KLASOWA("Praca klasowa", "Major Test"),
    ZADANIE_DOMOWE("Zadanie domowe", "Homework"),
    INNE("Inne", "Other");

    fun label(isPolish: Boolean): String = if (isPolish) labelPl else labelEn

    companion object {
        fun fromRaw(raw: String?): TestType {
            if (raw.isNullOrBlank()) return SPRAWDZIAN
            val normalized = raw.trim().lowercase()
            return when {
                normalized.contains("kartk") || normalized.contains("quiz") -> KARTKOWKA
                normalized.contains("klasow") || normalized.contains("major") -> PRACA_KLASOWA
                normalized.contains("zadan") || normalized.contains("domow") || normalized.contains("praca domowa") || normalized.contains("homework") -> ZADANIE_DOMOWE
                normalized.contains("sprawdz") || normalized.contains("test") || normalized.contains("egzamin") || normalized.contains("exam") -> SPRAWDZIAN
                else -> INNE
            }
        }
    }
}

enum class TestPriority(val labelPl: String, val labelEn: String, val rank: Int) {
    LOW("Łatwy", "Easy", 1),
    MEDIUM("Średni", "Medium", 2),
    HIGH("Trudny", "Hard", 3);

    fun label(isPolish: Boolean): String = if (isPolish) labelPl else labelEn
}

@Serializable
data class StudyCheckItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val done: Boolean = false
)

object StudyChecklistCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun decode(raw: String?): List<StudyCheckItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(StudyCheckItem.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun encode(items: List<StudyCheckItem>): String {
        return json.encodeToString(ListSerializer(StudyCheckItem.serializer()), items)
    }

    /**
     * Splits a Vulcan topic string like "Funkcja kwadratowa, wielomiany; równania" into
     * individual study checklist items if the user wants to auto-generate a checklist.
     */
    fun suggestFromTopic(topic: String): List<StudyCheckItem> {
        if (topic.isBlank()) return emptyList()
        return topic
            .split(Regex("[,;\n•]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(8)
            .map { StudyCheckItem(text = it) }
    }
}

@Entity(
    tableName = "tests",
    indices = [Index(value = ["dateIso"])]
)
data class TestItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val subject: String,
    val type: TestType,
    val dateIso: String,
    val topic: String = "",
    val isStudied: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'[]'")
    val checklistJson: String = "[]",
    @ColumnInfo(defaultValue = "'MEDIUM'")
    val priority: TestPriority = TestPriority.MEDIUM,
    val customReminderOffsetsCsv: String? = null,
    val studiedAt: Long? = null
) {
    fun localDate(): LocalDate? = runCatching { LocalDate.parse(dateIso) }.getOrNull()

    fun daysUntil(today: LocalDate = LocalDate.now()): Long {
        val target = localDate() ?: return Long.MAX_VALUE
        return ChronoUnit.DAYS.between(today, target)
    }

    fun checklist(): List<StudyCheckItem> = StudyChecklistCodec.decode(checklistJson)

    fun customReminderOffsets(): List<Int>? {
        val raw = customReminderOffsetsCsv ?: return null
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it >= 0 }
            .distinct()
            .sortedDescending()
    }

    fun effectiveReminderOffsets(globalOffsets: List<Int>): List<Int> {
        return customReminderOffsets() ?: globalOffsets
    }
}

data class ParsedTestDraft(
    val id: String = java.util.UUID.randomUUID().toString(),
    val subject: String,
    val type: TestType,
    val dateIso: String,
    val topic: String = "",
    val priority: TestPriority = TestPriority.MEDIUM,
    val matchesExistingId: Long? = null
)
