package com.testradar.app.util

import com.testradar.app.data.model.StudyCheckItem
import com.testradar.app.data.model.StudyChecklistCodec
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestPriority
import com.testradar.app.data.model.TestType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Serializable
data class BackupTestEntry(
    val subject: String,
    val type: String = TestType.SPRAWDZIAN.name,
    val dateIso: String,
    val topic: String = "",
    val isStudied: Boolean = false,
    val studiedAt: Long? = null,
    val priority: String = TestPriority.MEDIUM.name,
    val customReminderOffsetsCsv: String? = null,
    val checklist: List<StudyCheckItem> = emptyList()
)

@Serializable
data class TestRadarBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val tests: List<BackupTestEntry> = emptyList()
)

/**
 * Pure-Kotlin JSON backup & restore codec for TestRadar schedules.
 * Preserves subjects, dates, priorities, custom reminders, studied status, and study checklists.
 */
object ScheduleBackupCodec {

    private const val MAX_IMPORT_ITEMS = 500

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    fun encode(
        tests: List<TestItem>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val entries = tests.map { item ->
            BackupTestEntry(
                subject = item.subject,
                type = item.type.name,
                dateIso = item.dateIso,
                topic = item.topic,
                isStudied = item.isStudied,
                studiedAt = item.studiedAt,
                priority = item.priority.name,
                customReminderOffsetsCsv = item.customReminderOffsetsCsv,
                checklist = item.checklist()
            )
        }
        return json.encodeToString(
            TestRadarBackupPayload.serializer(),
            TestRadarBackupPayload(
                schemaVersion = 1,
                exportedAtMillis = exportedAtMillis,
                tests = entries
            )
        )
    }

    fun decode(rawJson: String): Result<List<TestItem>> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("Empty backup file"))
        }
        return runCatching {
            val root = json.parseToJsonElement(rawJson)
            val rootObj = root as? kotlinx.serialization.json.JsonObject
                ?: throw IllegalArgumentException("Backup root must be a JSON object")
            if (rootObj["tests"] !is kotlinx.serialization.json.JsonArray) {
                throw IllegalArgumentException("Missing 'tests' array in backup file")
            }
            val payload = json.decodeFromString(TestRadarBackupPayload.serializer(), rawJson)
            payload.tests
                .take(MAX_IMPORT_ITEMS)
                .mapNotNull { entry ->
                    val subject = entry.subject.trim().take(120)
                    val dateIso = entry.dateIso.trim()
                    if (subject.isBlank() || runCatching { LocalDate.parse(dateIso) }.isFailure) {
                        return@mapNotNull null
                    }
                    val type = runCatching { TestType.valueOf(entry.type) }
                        .getOrElse { TestType.fromRaw(entry.type) }
                    val priority = runCatching { TestPriority.valueOf(entry.priority) }
                        .getOrDefault(TestPriority.MEDIUM)
                    val cleanChecklist = entry.checklist
                        .filter { it.text.isNotBlank() }
                        .take(30)
                        .map { it.copy(text = it.text.trim().take(200)) }
                    TestItem(
                        subject = subject,
                        type = type,
                        dateIso = dateIso,
                        topic = entry.topic.trim().take(500),
                        isStudied = entry.isStudied,
                        studiedAt = entry.studiedAt,
                        priority = priority,
                        customReminderOffsetsCsv = entry.customReminderOffsetsCsv?.trim()?.take(32),
                        checklistJson = StudyChecklistCodec.encode(cleanChecklist)
                    )
                }
        }
    }
}
