package com.testradar.app.data.parser

import com.testradar.app.data.model.TestType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class OfflineOcrParserTest {

    private val refDate = LocalDate.of(2026, 12, 31)

    @Test
    fun extractsMultipleVulcanScheduleEntriesFromPolishOcrText() {
        val sampleVulcanOcr = """
            Sprawdziany
            czw., 14 sty
            Matematyka
            Sprawdzian
            Funkcja kwadratowa i wielomiany
            wt., 19 sty
            Język angielski
            Kartkówka
            Unit 5 vocabulary & grammar
            25.01.2027
            Historia
            Praca klasowa
            II wojna światowa
        """.trimIndent()

        val drafts = OfflineOcrParser.parseRawText(sampleVulcanOcr, refDate)
        assertEquals(3, drafts.size)

        assertEquals("Matematyka", drafts[0].subject)
        assertEquals(TestType.SPRAWDZIAN, drafts[0].type)
        assertEquals("2027-01-14", drafts[0].dateIso)
        assertEquals("Funkcja kwadratowa i wielomiany", drafts[0].topic)

        assertEquals("Język angielski", drafts[1].subject)
        assertEquals(TestType.KARTKOWKA, drafts[1].type)
        assertEquals("2027-01-19", drafts[1].dateIso)

        assertEquals("Historia", drafts[2].subject)
        assertEquals(TestType.PRACA_KLASOWA, drafts[2].type)
        assertEquals("2027-01-25", drafts[2].dateIso)
    }

    @Test
    fun handlesSingleLineSubjectAndTypeFormat() {
        val ocr = """
            15.01.2027
            Fizyka - Sprawdzian
            Zasady dynamiki Newtona
        """.trimIndent()

        val drafts = OfflineOcrParser.parseRawText(ocr, refDate)
        assertEquals(1, drafts.size)
        assertEquals("Fizyka", drafts[0].subject)
        assertEquals(TestType.SPRAWDZIAN, drafts[0].type)
        assertEquals("2027-01-15", drafts[0].dateIso)
        assertEquals("Zasady dynamiki Newtona", drafts[0].topic)
    }
}
