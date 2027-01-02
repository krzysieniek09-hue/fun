package com.testradar.app.data.parser

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.LocalDate

object OfflineOcrParser {

    private val ignoredHeaders = setOf(
        "sprawdziany", "terminarz", "zadania domowe", "oceny", "plan lekcji",
        "eduvulcan", "vulcan", "uonet+", "dzisiaj", "nadchodzace", "wszystkie",
        "kalendarz", "lista", "filtruj", "szukaj"
    )

    private val knownSubjectPrefixes = listOf(
        "matematyk", "fizyk", "chemi", "biologi", "geografi", "histori",
        "jezyk polski", "j. polski", "j.polski", "polski",
        "jezyk angielski", "j. angielski", "j.angielski", "angielski",
        "jezyk niemiecki", "j. niemiecki", "niemiecki",
        "jezyk hiszpanski", "hiszpanski", "jezyk francuski", "francuski",
        "informatyk", "wos", "wiedza o spoleczenstwie", "hit", "historia i terazniejszosc",
        "edb", "edukacja dla bezpieczenstwa", "religi", "etyk", "muzyk", "plastyk",
        "technik", "wf", "wychowanie fizyczne", "przyrod", "przedsiebiorczosc", "biznes"
    )

    private val typeKeywords = listOf(
        "praca klasowa", "sprawdzian", "kartkowka", "kartkow",
        "zadanie domowe", "praca domowa", "test", "odpowiedz ustna"
    )

    suspend fun parseImages(
        context: Context,
        uris: List<Uri>,
        referenceDate: LocalDate = LocalDate.now()
    ): ParseResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) {
            return@withContext ParseResult.Error("No screenshots provided.")
        }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val allDrafts = mutableListOf<ParsedTestDraft>()
            for (uri in uris) {
                val bitmap = ScreenshotParserCoordinator.decodeSafeBitmap(context, uri, maxDim = 2048)
                    ?: continue
                try {
                    val image = InputImage.fromBitmap(bitmap, 0)
                    val visionText = recognizer.process(image).await()
                    allDrafts += parseRawText(visionText.text, referenceDate)
                } finally {
                    bitmap.recycle()
                }
            }
            ParseResult.Success(drafts = allDrafts, engineUsed = ParserEngine.OFFLINE_OCR)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ParseResult.Error("Offline OCR failed: ${e.localizedMessage ?: "Unable to read image."}")
        } finally {
            recognizer.close()
        }
    }

    fun parseRawText(
        ocrText: String,
        referenceDate: LocalDate = LocalDate.now()
    ): List<ParsedTestDraft> {
        val lines = ocrText
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.isEmpty()) return emptyList()

        val results = mutableListOf<ParsedTestDraft>()
        var currentDateIso: String? = null
        var pendingSubject: String? = null
        var pendingType: TestType? = null
        val pendingTopicLines = mutableListOf<String>()

        fun flushPending() {
            val date = currentDateIso
            val subject = pendingSubject
            if (date != null && !subject.isNullOrBlank()) {
                results += ParsedTestDraft(
                    subject = subject,
                    type = pendingType ?: TestType.SPRAWDZIAN,
                    dateIso = date,
                    topic = pendingTopicLines.joinToString(" ").trim()
                )
            }
            pendingSubject = null
            pendingType = null
            pendingTopicLines.clear()
        }

        for (line in lines) {
            val norm = PolishDateParser.stripDiacritics(line).lowercase().trim()

            // Skip generic Vulcan UI navigation/header chrome
            if (norm in ignoredHeaders && currentDateIso == null) continue

            // Check if the line is primarily a date header
            val parsedDate = PolishDateParser.parseToIso(line, referenceDate)
            if (parsedDate != null && line.length <= 32) {
                flushPending()
                currentDateIso = parsedDate
                continue
            }

            if (currentDateIso == null) continue

            // Check "Subject - Type" or "Subject: Type" single-line format
            val splitMatch = Regex("""^(.+?)\s*[-–:|]\s*(.+)$""").find(line)
            if (splitMatch != null) {
                val left = splitMatch.groupValues[1].trim()
                val right = splitMatch.groupValues[2].trim()
                if (looksLikeType(right)) {
                    flushPending()
                    pendingSubject = left
                    pendingType = TestType.fromRaw(right)
                    continue
                }
            }

            // Standalone test type badge line
            if (looksLikeType(line) && line.length <= 28) {
                if (pendingSubject != null && pendingType == null) {
                    pendingType = TestType.fromRaw(line)
                    continue
                }
            }

            // New subject line when we already started an entry or have none yet
            if (pendingSubject == null) {
                if (norm !in ignoredHeaders) {
                    pendingSubject = line
                }
            } else if (looksLikeSubject(norm) && (pendingType != null || pendingTopicLines.isNotEmpty())) {
                flushPending()
                pendingSubject = line
            } else {
                pendingTopicLines += line
            }
        }

        flushPending()
        return results
    }

    private fun looksLikeType(raw: String): Boolean {
        val norm = PolishDateParser.stripDiacritics(raw).lowercase().trim()
        return typeKeywords.any { norm.contains(it) }
    }

    private fun looksLikeSubject(normalizedLine: String): Boolean {
        return knownSubjectPrefixes.any { normalizedLine.startsWith(it) }
    }
}
