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
                        topic = updatedTopic
                    )
                    dao.update(updated)
                    existingById[updated.id] = updated
                    existingByKey[key] = updated
                } else {
                    val insertedItem = TestItem(
                        subject = subject,
                        type = draft.type,
                        dateIso = dateIso,
                        topic = draft.topic.trim()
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

    suspend fun addManualTest(item: TestItem): Long = dao.insert(item)

    suspend fun updateTest(item: TestItem) = dao.update(item)

    suspend fun setStudied(id: Long, studied: Boolean) = dao.setStudied(id, studied)

    suspend fun updateChecklist(id: Long, items: List<StudyCheckItem>) {
        dao.updateChecklist(id, StudyChecklistCodec.encode(items))
    }

    suspend fun deleteTest(id: Long) = dao.deleteById(id)

    suspend fun clearPastTests(todayIso: String): Int = dao.deletePastTests(todayIso)

    suspend fun deleteAll() = dao.deleteAll()
}
