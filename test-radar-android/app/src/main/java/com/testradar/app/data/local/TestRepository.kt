package com.testradar.app.data.local

import androidx.room.withTransaction
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.StudyCheckItem
import com.testradar.app.data.model.StudyChecklistCodec
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.parser.DeduplicationEngine
import kotlinx.coroutines.flow.Flow

class TestRepository(
    private val dao: TestDao,
    private val database: TestRadarDatabase? = null
) {

    fun observeTests(): Flow<List<TestItem>> = dao.observeAll()

    suspend fun getAllTests(): List<TestItem> = dao.getAll()

    suspend fun getById(id: Long): TestItem? = dao.getById(id)

    suspend fun saveDraftsWithDedupe(drafts: List<ParsedTestDraft>): Int {
        val block: suspend () -> Int = {
            val existing = dao.getAll()
            val existingById = existing.associateBy { it.id }.toMutableMap()
            val existingByKey = existing
                .associateBy { DeduplicationEngine.normalizeKey(it.subject, it.dateIso) }
                .toMutableMap()
            var savedCount = 0

            for (draft in drafts) {
                val subject = draft.subject.trim()
                val dateIso = draft.dateIso.trim()
                if (subject.isBlank() || dateIso.isBlank()) continue

                val key = DeduplicationEngine.normalizeKey(subject, dateIso)
                val match = draft.matchesExistingId?.let { id -> existingById[id] }
                    ?: existingByKey[key]

                if (match != null) {
                    val updatedTopic = when {
                        draft.topic.trim().length >= match.topic.trim().length && draft.topic.isNotBlank() ->
                            draft.topic.trim()
                        else -> match.topic
                    }
                    val updated = match.copy(
                        subject = subject,
                        type = draft.type,
                        dateIso = dateIso,
                        topic = updatedTopic,
                        priority = draft.priority
                    )
                    dao.update(updated)
                    existingById[updated.id] = updated
                    existingByKey[key] = updated
                } else {
                    val insertedItem = TestItem(
                        subject = subject,
                        type = draft.type,
                        dateIso = dateIso,
                        topic = draft.topic.trim(),
                        priority = draft.priority
                    )
                    val newId = dao.insert(insertedItem)
                    val persisted = insertedItem.copy(id = newId)
                    existingById[newId] = persisted
                    existingByKey[key] = persisted
                }
                savedCount++
            }
            savedCount
        }
        return if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    suspend fun importBackupTests(items: List<TestItem>): Int {
        val block: suspend () -> Int = {
            val existing = dao.getAll()
            val existingByKey = existing
                .associateBy { DeduplicationEngine.normalizeKey(it.subject, it.dateIso) }
                .toMutableMap()
            var imported = 0
            for (item in items) {
                val subject = item.subject.trim()
                val dateIso = item.dateIso.trim()
                if (subject.isBlank() || dateIso.isBlank()) continue
                val key = DeduplicationEngine.normalizeKey(subject, dateIso)
                val match = existingByKey[key]
                if (match != null) {
                    val merged = match.copy(
                        type = item.type,
                        topic = if (item.topic.length >= match.topic.length) item.topic else match.topic,
                        isStudied = item.isStudied || match.isStudied,
                        studiedAt = item.studiedAt ?: match.studiedAt,
                        checklistJson = if (item.checklist().isNotEmpty()) item.checklistJson else match.checklistJson,
                        priority = item.priority,
                        customReminderOffsetsCsv = item.customReminderOffsetsCsv ?: match.customReminderOffsetsCsv
                    )
                    dao.update(merged)
                    existingByKey[key] = merged
                } else {
                    val clean = item.copy(id = 0L, subject = subject, dateIso = dateIso)
                    val newId = dao.insert(clean)
                    existingByKey[key] = clean.copy(id = newId)
                }
                imported++
            }
            imported
        }
        return if (database != null) {
            database.withTransaction { block() }
        } else {
            block()
        }
    }

    suspend fun addManualTest(item: TestItem): Long = dao.insert(item)

    suspend fun updateTest(item: TestItem) = dao.update(item)

    suspend fun setStudied(id: Long, studied: Boolean) {
        dao.setStudied(id, studied, if (studied) System.currentTimeMillis() else null)
    }

    suspend fun updateChecklist(id: Long, items: List<StudyCheckItem>) {
        dao.updateChecklist(id, StudyChecklistCodec.encode(items))
    }

    suspend fun deleteTest(id: Long) = dao.deleteById(id)

    suspend fun clearPastTests(todayIso: String): Int = dao.deletePastTests(todayIso)

    suspend fun deleteAll() = dao.deleteAll()
}
