package com.testradar.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyChecklistCodecTest {

    @Test
    fun roundTripsChecklistItemsPreservingPolishDiacritics() {
        val items = listOf(
            StudyCheckItem(id = "1", text = "Funkcja kwadratowa", done = true),
            StudyCheckItem(id = "2", text = "Równania i nierówności", done = false)
        )
        val encoded = StudyChecklistCodec.encode(items)
        val decoded = StudyChecklistCodec.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals("Funkcja kwadratowa", decoded[0].text)
        assertTrue(decoded[0].done)
        assertEquals("Równania i nierówności", decoded[1].text)
        assertFalse(decoded[1].done)
    }

    @Test
    fun handlesEmptyAndCorruptJsonGracefully() {
        assertEquals(emptyList<StudyCheckItem>(), StudyChecklistCodec.decode(""))
        assertEquals(emptyList<StudyCheckItem>(), StudyChecklistCodec.decode("corrupt"))
    }

    @Test
    fun suggestsChecklistItemsFromCommaAndSemicolonTopic() {
        val suggested = StudyChecklistCodec.suggestFromTopic("Funkcja kwadratowa, postać kanoniczna; równania")
        assertEquals(listOf("Funkcja kwadratowa", "postać kanoniczna", "równania"), suggested.map { it.text })
    }
}
