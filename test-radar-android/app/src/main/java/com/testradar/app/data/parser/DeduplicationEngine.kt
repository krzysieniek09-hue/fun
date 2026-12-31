package com.testradar.app.data.parser

import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem

object DeduplicationEngine {

    private val multiSpaceRegex = Regex("\\s+")

    fun normalizeKey(subject: String, dateIso: String): String {
        val cleanSubject = PolishDateParser
            .stripDiacritics(subject)
            .lowercase()
            .replace(multiSpaceRegex, " ")
            .trim()
        return "$cleanSubject|${dateIso.trim()}"
    }

    fun mergeDrafts(
        existing: List<TestItem>,
        incoming: List<ParsedTestDraft>
    ): List<ParsedTestDraft> {
        val existingByKey = existing.associateBy { normalizeKey(it.subject, it.dateIso) }
        val mergedByKey = LinkedHashMap<String, ParsedTestDraft>()

        for (rawDraft in incoming) {
            val subject = rawDraft.subject.trim()
            val dateIso = rawDraft.dateIso.trim()
            if (subject.isBlank() || dateIso.isBlank()) continue

            val key = normalizeKey(subject, dateIso)
            val existingMatch = existingByKey[key]
            val previousInBatch = mergedByKey[key]

            val bestTopic = pickRicherTopic(
                rawDraft.topic.trim(),
                previousInBatch?.topic?.trim().orEmpty(),
                existingMatch?.topic?.trim().orEmpty()
            )

            val bestSubject = when {
                existingMatch != null -> existingMatch.subject
                previousInBatch != null && hasDiacritics(previousInBatch.subject) && !hasDiacritics(subject) ->
                    previousInBatch.subject
                else -> subject
            }

            mergedByKey[key] = rawDraft.copy(
                id = previousInBatch?.id ?: rawDraft.id,
                subject = bestSubject,
                topic = bestTopic,
                matchesExistingId = existingMatch?.id
            )
        }

        return mergedByKey.values.sortedBy { it.dateIso }
    }

    private fun pickRicherTopic(vararg candidates: String): String {
        return candidates
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .maxByOrNull { it.length }
            .orEmpty()
    }

    private fun hasDiacritics(text: String): Boolean =
        PolishDateParser.stripDiacritics(text) != text
}
