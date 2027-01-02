package com.testradar.app.data.parser

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object PolishDateParser {

    private val isoRegex = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")
    private val fullDottedRegex = Regex("""\b(\d{1,2})[./-](\d{1,2})[./-](\d{4})\b""")
    private val shortNumericRegex = Regex("""\b(\d{1,2})[./](\d{1,2})\b""")
    private val dayMonthWordRegex = Regex("""\b(\d{1,2})\s+([a-z]+)\.?(?:\s+(\d{4}))?\b""")

    private val monthPrefixes = listOf(
        "sty" to 1,
        "lut" to 2,
        "mar" to 3,
        "kwi" to 4,
        "maj" to 5,
        "cze" to 6,
        "lip" to 7,
        "sie" to 8,
        "wrz" to 9,
        "paz" to 10,
        "lis" to 11,
        "gru" to 12
    )

    private val relativePojutrzeRegex = Regex("""\bpojutrze\b""")
    private val relativeJutroRegex = Regex("""\bjutro\b""")
    private val relativeDzisRegex = Regex("""\bdzis(?:iaj)?\b""")
    private val nonDatePrefixRegex = Regex("""\b(?:rozdz(?:ial)?|zad(?:anie)?|str(?:ona)?|pkt|lekcj[aei]|cw(?:iczenie)?|nr|temat|dzial|punkt)\.?\s*$""")

    fun parseToIso(raw: String, referenceDate: LocalDate = LocalDate.now()): String? {
        if (raw.isBlank()) return null
        val cleaned = stripDiacritics(raw).lowercase().trim()

        // Relative Polish date labels (word-bounded)
        when {
            relativePojutrzeRegex.containsMatchIn(cleaned) -> return referenceDate.plusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE)
            relativeJutroRegex.containsMatchIn(cleaned) -> return referenceDate.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
            relativeDzisRegex.containsMatchIn(cleaned) -> return referenceDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        }

        // ISO YYYY-MM-DD
        isoRegex.find(cleaned)?.let { match ->
            val y = match.groupValues[1].toInt()
            val m = match.groupValues[2].toInt()
            val d = match.groupValues[3].toInt()
            return validDateOrNull(y, m, d)?.format(DateTimeFormatter.ISO_LOCAL_DATE)
        }

        // DD.MM.YYYY or DD/MM/YYYY or DD-MM-YYYY
        fullDottedRegex.find(cleaned)?.let { match ->
            val d = match.groupValues[1].toInt()
            val m = match.groupValues[2].toInt()
            val y = match.groupValues[3].toInt()
            return validDateOrNull(y, m, d)?.format(DateTimeFormatter.ISO_LOCAL_DATE)
        }

        // Day + Polish month name/abbreviation (e.g., "czw., 14 sty", "19 marca", "2 kwietnia 2027")
        for (match in dayMonthWordRegex.findAll(cleaned)) {
            val d = match.groupValues[1].toIntOrNull() ?: continue
            val monthToken = match.groupValues[2]
            val explicitYear = match.groupValues[3].toIntOrNull()
            val m = resolvePolishMonth(monthToken) ?: continue
            val resolved = if (explicitYear != null) {
                validDateOrNull(explicitYear, m, d)
            } else {
                resolveYearForDayMonth(d, m, referenceDate)
            }
            if (resolved != null) {
                return resolved.format(DateTimeFormatter.ISO_LOCAL_DATE)
            }
        }

        // DD.MM or DD/MM without year (guard against textbook/exercise numbers like "Rozdział 3.4" or "Zad. 1.2")
        for (match in shortNumericRegex.findAll(cleaned)) {
            val prefix = cleaned.substring(0, match.range.first).trimEnd()
            if (nonDatePrefixRegex.containsMatchIn(prefix)) continue
            val d = match.groupValues[1].toInt()
            val m = match.groupValues[2].toInt()
            val resolved = resolveYearForDayMonth(d, m, referenceDate)
            if (resolved != null) {
                return resolved.format(DateTimeFormatter.ISO_LOCAL_DATE)
            }
        }

        return null
    }

    private fun resolvePolishMonth(token: String): Int? {
        if (token.length < 3) return null
        return monthPrefixes.firstOrNull { (prefix, _) -> token.startsWith(prefix) }?.second
    }

    private fun resolveYearForDayMonth(day: Int, month: Int, referenceDate: LocalDate): LocalDate? {
        val thisYear = validDateOrNull(referenceDate.year, month, day)
        // If date in current year is more than 60 days in the past, assume next calendar year
        if (thisYear != null && !thisYear.isBefore(referenceDate.minusDays(60))) {
            return thisYear
        }
        return validDateOrNull(referenceDate.year + 1, month, day)
    }

    private fun validDateOrNull(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    internal fun stripDiacritics(input: String): String {
        val replaced = input
            .replace('ł', 'l')
            .replace('Ł', 'L')
        val normalized = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
