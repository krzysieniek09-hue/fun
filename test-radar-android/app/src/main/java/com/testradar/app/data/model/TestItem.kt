package com.testradar.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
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

@Entity(tableName = "tests")
data class TestItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val subject: String,
    val type: TestType,
    val dateIso: String,
    val topic: String = "",
    val isStudied: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun localDate(): LocalDate? = runCatching { LocalDate.parse(dateIso) }.getOrNull()

    fun daysUntil(today: LocalDate = LocalDate.now()): Long {
        val target = localDate() ?: return Long.MAX_VALUE
        return ChronoUnit.DAYS.between(today, target)
    }
}

data class ParsedTestDraft(
    val id: String = java.util.UUID.randomUUID().toString(),
    val subject: String,
    val type: TestType,
    val dateIso: String,
    val topic: String = "",
    val matchesExistingId: Long? = null
)
