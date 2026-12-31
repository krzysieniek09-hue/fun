package com.testradar.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryIconsTest {

    @Test
    fun classifiesPolishSchoolSubjectsWithAndWithoutDiacritics() {
        assertEquals(SubjectCategory.MATH, CategoryIcons.classifySubject("Matematyka"))
        assertEquals(SubjectCategory.PHYSICS, CategoryIcons.classifySubject("Fizyka"))
        assertEquals(SubjectCategory.CHEMISTRY, CategoryIcons.classifySubject("Chemia"))
        assertEquals(SubjectCategory.BIOLOGY, CategoryIcons.classifySubject("Biologia"))
        assertEquals(SubjectCategory.GEOGRAPHY, CategoryIcons.classifySubject("Geografia"))
        assertEquals(SubjectCategory.HISTORY, CategoryIcons.classifySubject("Historia"))
        assertEquals(SubjectCategory.HISTORY, CategoryIcons.classifySubject("HiT"))
        assertEquals(SubjectCategory.POLISH, CategoryIcons.classifySubject("Język polski"))
        assertEquals(SubjectCategory.FOREIGN_LANGUAGE, CategoryIcons.classifySubject("Język angielski"))
        assertEquals(SubjectCategory.FOREIGN_LANGUAGE, CategoryIcons.classifySubject("Jezyk niemiecki"))
        assertEquals(SubjectCategory.COMPUTER_SCIENCE, CategoryIcons.classifySubject("Informatyka"))
        assertEquals(SubjectCategory.CIVICS_BUSINESS, CategoryIcons.classifySubject("WOS"))
        assertEquals(SubjectCategory.SAFETY, CategoryIcons.classifySubject("EDB"))
        assertEquals(SubjectCategory.PE, CategoryIcons.classifySubject("WF"))
        assertEquals(SubjectCategory.GENERAL, CategoryIcons.classifySubject("Godzina wychowawcza"))
    }
}
