package com.testradar.app

import com.testradar.app.data.local.TestDao
import com.testradar.app.data.local.TestRepository
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.ColorSeed
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestItem
import com.testradar.app.data.model.TestType
import com.testradar.app.data.parser.GeminiResponseParser
import com.testradar.app.data.parser.ParseResult
import com.testradar.app.data.parser.PolishDateParser
import com.testradar.app.ui.theme.EnglishStrings
import com.testradar.app.ui.theme.PolishStrings
import com.testradar.app.ui.theme.polishUpcomingTestsLabel
import com.testradar.app.ui.theme.stringsFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HardeningRegressionTest {

    private class FakeTestDao : TestDao {
        private val items = mutableListOf<TestItem>()
        private val flow = MutableStateFlow<List<TestItem>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<TestItem>> = flow
        override suspend fun getAll(): List<TestItem> = items.toList()
        override suspend fun getById(id: Long): TestItem? = items.firstOrNull { it.id == id }

        override suspend fun insert(item: TestItem): Long {
            val id = if (item.id > 0L) item.id else nextId++
            items.removeAll { it.id == id }
            items.add(item.copy(id = id))
            flow.value = items.toList()
            return id
        }

        override suspend fun update(item: TestItem) {
            val idx = items.indexOfFirst { it.id == item.id }
            if (idx >= 0) {
                items[idx] = item
                flow.value = items.toList()
            }
        }

        override suspend fun setStudied(id: Long, studied: Boolean, studiedAt: Long?) {
            getById(id)?.let { update(it.copy(isStudied = studied, studiedAt = studiedAt)) }
        }

        override suspend fun updateChecklist(id: Long, checklistJson: String) {
            getById(id)?.let { update(it.copy(checklistJson = checklistJson)) }
        }

        override suspend fun deleteById(id: Long) {
            items.removeAll { it.id == id }
            flow.value = items.toList()
        }

        override suspend fun deletePastTests(todayIso: String): Int {
            val before = items.size
            items.removeAll { it.dateIso < todayIso }
            flow.value = items.toList()
            return before - items.size
        }

        override suspend fun deleteAll() {
            items.clear()
            flow.value = emptyList()
        }
    }

    @Test
    fun `PolishDateParser ignores chapter and exercise numbers and requires word boundaries`() {
        val ref = LocalDate.of(2027, 1, 10)
        assertNull(PolishDateParser.parseToIso("Rozdział 3.4", ref))
        assertNull(PolishDateParser.parseToIso("Zad. 1.2", ref))
        assertNull(PolishDateParser.parseToIso("str. 12.05", ref))
        assertNull(PolishDateParser.parseToIso("rodzisz się", ref))
        assertEquals("2027-01-10", PolishDateParser.parseToIso("dzisiaj", ref))
        assertEquals("2027-01-11", PolishDateParser.parseToIso("Jutro", ref))
        assertEquals("2027-01-14", PolishDateParser.parseToIso("14.01", ref))
    }

    @Test
    fun `GeminiResponseParser handles null or malformed tests field without throwing`() {
        val nullTests = """{"candidates":[{"content":{"parts":[{"text":"{\"tests\": null}"}]}}]}"""
        val res1 = GeminiResponseParser.parseApiResponse(nullTests)
        assertTrue(res1 is ParseResult.Success && res1.drafts.isEmpty())

        val badTests = """{"candidates":[{"content":{"parts":[{"text":"{\"tests\": \"oops\"}"}]}}]}"""
        val res2 = GeminiResponseParser.parseApiResponse(badTests)
        assertTrue(res2 is ParseResult.Success && res2.drafts.isEmpty())

        val malformedModels = """{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":null}]}"""
        assertNull(GeminiResponseParser.pickBestAvailableModel(malformedModels))
    }

    @Test
    fun `AppStrings EN and PL parity and Polish 3-form pluralization`() {
        assertEquals(7, EnglishStrings.weekdaysShort.size)
        assertEquals(7, PolishStrings.weekdaysShort.size)
        assertEquals("en", stringsFor(AppLanguage.EN).locale.language)
        assertEquals("pl", stringsFor(AppLanguage.PL).locale.language)

        TestType.entries.forEach { t ->
            assertTrue(EnglishStrings.testTypeLabel(t).isNotBlank())
            assertTrue(PolishStrings.testTypeLabel(t).isNotBlank())
        }
        ColorSeed.entries.forEach { c ->
            assertTrue(EnglishStrings.colorSeedLabel(c).isNotBlank())
            assertTrue(PolishStrings.colorSeedLabel(c).isNotBlank())
        }

        assertEquals("sprawdzianów wkrótce", polishUpcomingTestsLabel(0))
        assertEquals("sprawdzian wkrótce", polishUpcomingTestsLabel(1))
        assertEquals("sprawdziany wkrótce", polishUpcomingTestsLabel(2))
        assertEquals("sprawdziany wkrótce", polishUpcomingTestsLabel(4))
        assertEquals("sprawdzianów wkrótce", polishUpcomingTestsLabel(5))
        assertEquals("sprawdzianów wkrótce", polishUpcomingTestsLabel(12))
        assertEquals("sprawdzianów wkrótce", polishUpcomingTestsLabel(14))
        assertEquals("sprawdziany wkrótce", polishUpcomingTestsLabel(22))
    }

    @Test
    fun `TestRepository deduplicates duplicate drafts within the same batch and clears past tests`() = runTest {
        val dao = FakeTestDao()
        val repo = TestRepository(dao)

        val drafts = listOf(
            ParsedTestDraft(subject = "Matematyka", type = TestType.SPRAWDZIAN, dateIso = "2027-01-20", topic = "Równania"),
            ParsedTestDraft(subject = "Matematyka", type = TestType.SPRAWDZIAN, dateIso = "2027-01-20", topic = "Równania kwadratowe i wielomiany"),
            ParsedTestDraft(subject = "Fizyka", type = TestType.KARTKOWKA, dateIso = "2027-01-01", topic = "Kinematyka")
        )
        repo.saveDraftsWithDedupe(drafts)

        val all = repo.getAllTests()
        assertEquals("In-batch duplicates must merge into a single row", 2, all.size)
        val math = all.first { it.subject == "Matematyka" }
        assertEquals("Równania kwadratowe i wielomiany", math.topic)

        val cleared = repo.clearPastTests("2027-01-10")
        assertEquals(1, cleared)
        assertEquals(1, repo.getAllTests().size)
    }

    @Test
    fun `TestRepository importBackupTests merges duplicates and preserves v1_8 metadata`() = runTest {
        val dao = FakeTestDao()
        val repo = TestRepository(dao)

        dao.insert(
            TestItem(
                subject = "Matematyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-20",
                topic = "Funkcje",
                isStudied = false
            )
        )

        val imported = listOf(
            TestItem(
                subject = "Matematyka",
                type = TestType.SPRAWDZIAN,
                dateIso = "2027-01-20",
                topic = "Funkcje kwadratowe i logarytmy",
                isStudied = true,
                studiedAt = 1_767_225_600_000L,
                priority = com.testradar.app.data.model.TestPriority.HIGH,
                customReminderOffsetsCsv = "7,1,0",
                checklistJson = """[{"id":"1","text":"Zadania","done":true}]"""
            ),
            TestItem(
                subject = "Biologia",
                type = TestType.KARTKOWKA,
                dateIso = "2027-01-22",
                priority = com.testradar.app.data.model.TestPriority.LOW
            )
        )

        val count = repo.importBackupTests(imported)
        assertEquals(2, count)

        val all = repo.getAllTests()
        assertEquals(2, all.size)
        val math = all.first { it.subject == "Matematyka" }
        assertEquals(true, math.isStudied)
        assertEquals(1_767_225_600_000L, math.studiedAt)
        assertEquals(com.testradar.app.data.model.TestPriority.HIGH, math.priority)
        assertEquals("7,1,0", math.customReminderOffsetsCsv)
        assertEquals(1, math.checklist().size)
    }
}
