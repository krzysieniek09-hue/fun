package com.testradar.app.data.local

import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.parser.DeduplicationEngine
import kotlinx.coroutines.flow.Flow

class TestRepository(private val dao: TestDao) {

    fun observeTests(): Flow<List<TestItem>> = dao.observeAll()

    suspend fun getAllTests(): List<TestItem> = dao.getAll()

    suspend fun saveDraftsWithDedupe(drafts: List<ParsedTestDraft>): Int {
        val existing = dao.getAll()
        val existingByKey = existing.associateBy { DeduplicationEngine.normalizeKey(it.subject, it.dateIso) }
        var savedCount = 0

        for (draft in drafts) {
            val subject = draft.subject.trim()
            val dateIso = draft.dateIso.trim()
            if (subject.isBlank() || dateIso.isBlank()) continue

            val key = DeduplicationEngine.normalizeKey(subject, dateIso)
            val match = draft.matchesExistingId?.let { id -> existing.firstOrNull { it.id == id } }
                ?: existingByKey[key]

            if (match != null) {
                val updatedTopic = when {
                    draft.topic.trim().length >= match.topic.trim().length && draft.topic.isNotBlank() ->
                        draft.topic.trim()
                    else -> match.topic
                }
                dao.update(
                    match.copy(
                        subject = subject,
                        type = draft.type,
                        dateIso = dateIso,
                        topic = updatedTopic
                    )
                )
            } else {
                dao.insert(
                    TestItem(
                        subject = subject,
                        type = draft.type,
                        dateIso = dateIso,
                        topic = draft.topic.trim()
                    )
                )
            }
            savedCount++
        }
        return savedCount
    }

    suspend fun addManualTest(item: TestItem): Long = dao.insert(item)

    suspend fun updateTest(item: TestItem) = dao.update(item)

    suspend fun setStudied(id: Long, studied: Boolean) = dao.setStudied(id, studied)

    suspend fun updateChecklist(id: Long, items: List<com.testradar.app.data.model.StudyCheckItem>) {
        dao.updateChecklist(id, com.testradar.app.data.model.StudyChecklistCodec.encode(items))
    }

    suspend fun deleteTest(id: Long) = dao.deleteById(id)

    suspend fun deleteAll() = dao.deleteAll()
}
