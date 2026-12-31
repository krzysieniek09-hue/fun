package com.testradar.app.data.parser

import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeduplicationEngineTest {

    @Test
    fun normalizesCaseDiacriticsAndWhitespace() {
        val k1 = DeduplicationEngine.normalizeKey("Język angielski", "2027-01-14")
        val k2 = DeduplicationEngine.normalizeKey("  jezyk   ANGIELSKI ", "2027-01-14")
        assertEquals(k1, k2)
    }

    @Test
    fun deduplicatesIncomingBatchKeepingRicherTopic() {
        val incoming = listOf(
            ParsedTestDraft(
                subject = "Język angielski",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-14",
                topic = "Unit 4"
            ),
            ParsedTestDraft(
                subject = "jezyk angielski",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-14",
                topic = "Unit 4: Present Perfect & Vocabulary"
            )
        )

        val merged = DeduplicationEngine.mergeDrafts(existing = emptyList(), incoming = incoming)
        assertEquals(1, merged.size)
        assertEquals("Unit 4: Present Perfect & Vocabulary", merged.first().topic)
        assertNull(merged.first().matchesExistingId)
    }

    @Test
    fun linksDraftToExistingRecordOnSubjectAndDateMatch() {
        val existing = listOf(
            TestItem(
                id = 42L,
                subject = "Matematyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-20",
                topic = "Funkcja kwadratowa"
            )
        )
        val incoming = listOf(
            ParsedTestDraft(
                subject = "matematyka",
                type = TestType.PRACA_KLASOWA,
                dateIso = "2027-01-20",
                topic = ""
            ),
            ParsedTestDraft(
                subject = "Fizyka",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-21",
                topic = "Kinematyka"
            )
        )

        val merged = DeduplicationEngine.mergeDrafts(existing = existing, incoming = incoming)
        assertEquals(2, merged.size)

        val math = merged.first { it.subject.equals("matematyka", ignoreCase = true) }
        assertEquals(42L, math.matchesExistingId)
        // Preserves existing non-empty topic when incoming topic is blank
        assertEquals("Funkcja kwadratowa", math.topic)

        val physics = merged.first { it.subject == "Fizyka" }
        assertNull(physics.matchesExistingId)
    }
}
