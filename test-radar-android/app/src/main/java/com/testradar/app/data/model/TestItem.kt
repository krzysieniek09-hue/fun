package com.testradar.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class TestType(val labelPl: String) {
    SPRAWDZIAN("Sprawdzian"),
    KARTKOWKA("Kartkówka"),
    PRACA_KLASOWA("Praca klasowa"),
    ZADANIE_DOMOWE("Zadanie domowe"),
    INNE("Inne");

    companion object {
        fun fromRaw(raw: String?): TestType {
            if (raw.isNullOrBlank()) return SPRAWDZIAN
            val normalized = raw.trim().lowercase()
            return when {
                normalized.contains("kartk") -> KARTKOWKA
                normalized.contains("klasow") -> PRACA_KLASOWA
                normalized.contains("zadan") || normalized.contains("domow") || normalized.contains("praca domowa") -> ZADANIE_DOMOWE
                normalized.contains("sprawdz") || normalized.contains("test") || normalized.contains("egzamin") -> SPRAWDZIAN
                else -> INNE
            }
        }
    }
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

@Entity(tableName = "tests")
data class TestItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val subject: String,
    val type: TestType,
    val dateIso: String,
    val topic: String = "",
    val isStudied: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val checklistJson: String = "[]"
) {
    fun localDate(): LocalDate? = runCatching { LocalDate.parse(dateIso) }.getOrNull()

    fun daysUntil(today: LocalDate = LocalDate.now()): Long {
        val target = localDate() ?: return Long.MAX_VALUE
        return ChronoUnit.DAYS.between(today, target)
    }

    fun checklist(): List<StudyCheckItem> = StudyChecklistCodec.decode(checklistJson)
}

data class ParsedTestDraft(
    val id: String = java.util.UUID.randomUUID().toString(),
    val subject: String,
    val type: TestType,
    val dateIso: String,
    val topic: String = "",
    val matchesExistingId: Long? = null
)
