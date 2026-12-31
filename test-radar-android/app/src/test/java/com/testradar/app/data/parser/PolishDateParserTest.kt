package com.testradar.app.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PolishDateParserTest {

    private val refDec31 = LocalDate.of(2026, 12, 31)
    private val refMar10 = LocalDate.of(2027, 3, 10)

    @Test
    fun parsesIsoDateDirectly() {
        assertEquals("2027-01-14", PolishDateParser.parseToIso("2027-01-14", refDec31))
    }

    @Test
    fun parsesDottedPolishFullDate() {
        assertEquals("2027-01-14", PolishDateParser.parseToIso("14.01.2027", refDec31))
        assertEquals("2027-02-05", PolishDateParser.parseToIso("5.2.2027", refDec31))
        assertEquals("2027-01-14", PolishDateParser.parseToIso("czw., 14.01.2027", refDec31))
    }

    @Test
    fun parsesShortMonthWithYearRolloverAcrossNewYear() {
        // Review Focus #1: Dec 31 parsing "czw., 14 sty" must roll over to Jan 2027, not Jan 2026
        assertEquals("2027-01-14", PolishDateParser.parseToIso("czw., 14 sty", refDec31))
        assertEquals("2027-01-14", PolishDateParser.parseToIso("14 sty.", refDec31))
    }

    @Test
    fun parsesFullInflectedPolishMonths() {
        assertEquals("2027-03-19", PolishDateParser.parseToIso("piątek, 19 marca", refMar10))
        assertEquals("2027-04-02", PolishDateParser.parseToIso("2 kwietnia 2027", refMar10))
        assertEquals("2027-05-12", PolishDateParser.parseToIso("śr., 12 maja", refMar10))
        assertEquals("2027-10-08", PolishDateParser.parseToIso("8 paź", refMar10))
        assertEquals("2027-10-08", PolishDateParser.parseToIso("8 pazdziernika", refMar10))
    }

    @Test
    fun parsesShortNumericDayMonthWithoutYear() {
        assertEquals("2027-01-14", PolishDateParser.parseToIso("14.01", refDec31))
        assertEquals("2027-03-22", PolishDateParser.parseToIso("22/03", refMar10))
    }

    @Test
    fun parsesRelativePolishWords() {
        assertEquals("2026-12-31", PolishDateParser.parseToIso("Dzisiaj", refDec31))
        assertEquals("2027-01-01", PolishDateParser.parseToIso("jutro", refDec31))
        assertEquals("2027-01-02", PolishDateParser.parseToIso("Pojutrze", refDec31))
    }

    @Test
    fun returnsNullForInvalidDate() {
        assertNull(PolishDateParser.parseToIso("", refDec31))
        assertNull(PolishDateParser.parseToIso("Brak terminu", refDec31))
        assertNull(PolishDateParser.parseToIso("31.02.2027", refDec31))
    }
}
