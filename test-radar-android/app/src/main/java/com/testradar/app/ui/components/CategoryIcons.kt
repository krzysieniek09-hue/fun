package com.testradar.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.ui.graphics.vector.ImageVector
import com.testradar.app.data.model.TestType
import com.testradar.app.data.parser.PolishDateParser

enum class SubjectCategory {
    MATH,
    PHYSICS,
    CHEMISTRY,
    BIOLOGY,
    GEOGRAPHY,
    HISTORY,
    POLISH,
    FOREIGN_LANGUAGE,
    COMPUTER_SCIENCE,
    CIVICS_BUSINESS,
    MUSIC,
    ART,
    PE,
    TECH,
    RELIGION_ETHICS,
    SAFETY,
    GENERAL
}

object CategoryIcons {

    fun classifySubject(subject: String): SubjectCategory {
        val norm = PolishDateParser.stripDiacritics(subject).lowercase().trim()
        return when {
            norm.contains("matematyk") || norm.startsWith("matm") -> SubjectCategory.MATH
            norm.contains("fizyk") -> SubjectCategory.PHYSICS
            norm.contains("chemi") -> SubjectCategory.CHEMISTRY
            norm.contains("biolog") || norm.contains("przyrod") -> SubjectCategory.BIOLOGY
            norm.contains("geograf") -> SubjectCategory.GEOGRAPHY
            norm.contains("histori") || norm == "hit" || norm.contains("terazniejszosc") -> SubjectCategory.HISTORY
            norm.contains("polski") -> SubjectCategory.POLISH
            norm.contains("angielsk") || norm.contains("niemieck") || norm.contains("hiszpansk") ||
                norm.contains("francusk") || norm.contains("rosyjsk") || norm.contains("wlosk") ||
                norm.contains("lacinsk") || norm.contains("jezyk obcy") -> SubjectCategory.FOREIGN_LANGUAGE
            norm.contains("informatyk") || norm.contains("programow") -> SubjectCategory.COMPUTER_SCIENCE
            norm == "wos" || norm.contains("spoleczenstw") || norm.contains("biznes") ||
                norm.contains("przedsiebiorcz") || norm.contains("ekonomi") -> SubjectCategory.CIVICS_BUSINESS
            norm.contains("muzyk") -> SubjectCategory.MUSIC
            norm.contains("plastyk") || norm.contains("sztuk") -> SubjectCategory.ART
            norm == "wf" || norm.contains("wychowanie fizyczn") || norm.contains("sport") -> SubjectCategory.PE
            norm.contains("technik") -> SubjectCategory.TECH
            norm.contains("religi") || norm.contains("etyk") || norm.contains("filozofi") -> SubjectCategory.RELIGION_ETHICS
            norm == "edb" || norm.contains("bezpieczenstw") -> SubjectCategory.SAFETY
            else -> SubjectCategory.GENERAL
        }
    }

    fun iconForSubject(subject: String): ImageVector = when (classifySubject(subject)) {
        SubjectCategory.MATH -> Icons.Rounded.Calculate
        SubjectCategory.PHYSICS -> Icons.Rounded.Bolt
        SubjectCategory.CHEMISTRY -> Icons.Rounded.Science
        SubjectCategory.BIOLOGY -> Icons.Rounded.Eco
        SubjectCategory.GEOGRAPHY -> Icons.Rounded.Public
        SubjectCategory.HISTORY -> Icons.Rounded.AccountBalance
        SubjectCategory.POLISH -> Icons.AutoMirrored.Rounded.MenuBook
        SubjectCategory.FOREIGN_LANGUAGE -> Icons.Rounded.Translate
        SubjectCategory.COMPUTER_SCIENCE -> Icons.Rounded.Terminal
        SubjectCategory.CIVICS_BUSINESS -> Icons.Rounded.Groups
        SubjectCategory.MUSIC -> Icons.Rounded.MusicNote
        SubjectCategory.ART -> Icons.Rounded.Palette
        SubjectCategory.PE -> Icons.Rounded.FitnessCenter
        SubjectCategory.TECH -> Icons.Rounded.Build
        SubjectCategory.RELIGION_ETHICS -> Icons.Rounded.AutoStories
        SubjectCategory.SAFETY -> Icons.Rounded.HealthAndSafety
        SubjectCategory.GENERAL -> Icons.Rounded.School
    }

    fun iconForTestType(type: TestType): ImageVector = when (type) {
        TestType.SPRAWDZIAN -> Icons.AutoMirrored.Rounded.Assignment
        TestType.KARTKOWKA -> Icons.Rounded.EditNote
        TestType.PRACA_KLASOWA -> Icons.Rounded.Description
        TestType.ZADANIE_DOMOWE -> Icons.Rounded.HomeWork
        TestType.INNE -> Icons.Rounded.Bookmark
    }
}
