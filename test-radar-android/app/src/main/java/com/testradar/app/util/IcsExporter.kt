package com.testradar.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.testradar.app.data.model.AppLanguage
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object IcsExporter {

    private val basicDateFormatter = DateTimeFormatter.BASIC_ISO_DATE
    private val utcStampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
    private const val MAX_LINE_OCTETS = 75

    fun buildIcs(
        tests: List<TestItem>,
        settings: AppSettings,
        nowUtc: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC)
    ): String {
        val isPolish = settings.language == AppLanguage.PL
        val dtStamp = nowUtc.format(utcStampFormatter)
        val sb = StringBuilder()

        fun line(text: String) {
            sb.append(foldRfc5545Line(text)).append("\r\n")
        }

        val calName = if (isPolish) "TestRadar — Sprawdziany" else "TestRadar — Upcoming Tests"

        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//TestRadar//Vulcan Schedule Exporter//${if (isPolish) "PL" else "EN"}")
        line("CALSCALE:GREGORIAN")
        line("METHOD:PUBLISH")
        line("X-WR-CALNAME:$calName")

        for (item in tests) {
            val date = runCatching { LocalDate.parse(item.dateIso) }.getOrNull() ?: continue
            val startStr = date.format(basicDateFormatter)
            val endStr = date.plusDays(1).format(basicDateFormatter)
            val typeLabel = item.type.label(isPolish)
            val summary = escapeText("$typeLabel: ${item.subject}")
            val descriptionParts = buildList {
                if (item.topic.isNotBlank()) {
                    add(if (isPolish) "Zakres: ${item.topic.trim()}" else "Topic: ${item.topic.trim()}")
                }
                add(if (isPolish) "Typ: $typeLabel" else "Type: $typeLabel")
                if (item.isStudied) {
                    add(if (isPolish) "Status: Nauczone" else "Status: Studied")
                }
            }
            val description = escapeText(descriptionParts.joinToString("\n"))
            val uid = "testradar-${item.id}-${item.dateIso}@testradar.app"

            line("BEGIN:VEVENT")
            line("UID:$uid")
            line("DTSTAMP:$dtStamp")
            line("DTSTART;VALUE=DATE:$startStr")
            line("DTEND;VALUE=DATE:$endStr")
            line("SUMMARY:$summary")
            if (description.isNotBlank()) {
                line("DESCRIPTION:$description")
            }

            val offsets = settings.reminderOffsetsDays.ifEmpty { listOf(1) }
            for (offsetDays in offsets) {
                line("BEGIN:VALARM")
                line("ACTION:DISPLAY")
                line("DESCRIPTION:$summary")
                if (offsetDays <= 0) {
                    line("TRIGGER:-PT1H")
                } else {
                    line("TRIGGER:-P${offsetDays}D")
                }
                line("END:VALARM")
            }

            line("END:VEVENT")
        }

        line("END:VCALENDAR")
        return sb.toString()
    }

    /**
     * Writes the .ics file to app cache on [Dispatchers.IO] and returns a FileProvider [Uri].
     */
    suspend fun writeIcsToCacheUri(
        context: Context,
        tests: List<TestItem>,
        settings: AppSettings,
        fileName: String = "testradar_schedule.ics"
    ): Uri? = withContext(Dispatchers.IO) {
        if (tests.isEmpty()) return@withContext null
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            exportDir.listFiles()?.forEach { existing ->
                if (existing.isFile && existing.extension.equals("ics", ignoreCase = true)) {
                    existing.delete()
                }
            }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".ics", ignoreCase = true)) it else "$it.ics" }
            val file = File(exportDir, safeName)
            file.writeText(buildIcs(tests, settings), Charsets.UTF_8)

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }.getOrNull()
    }

    fun launchShareChooser(context: Context, uri: Uri, isPolish: Boolean): Boolean {
        return runCatching {
            val subject = if (isPolish) "TestRadar — Sprawdziany" else "TestRadar — Upcoming Tests"
            val chooserTitle = if (isPolish) "Eksportuj do kalendarza (.ics)" else "Export to Calendar (.ics)"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/calendar"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                clipData = ClipData.newRawUri(subject, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    /**
     * Folds a content line at 75 UTF-8 octets per RFC 5545 Section 3.1 without splitting
     * multi-byte UTF-8 characters.
     */
    internal fun foldRfc5545Line(line: String): String {
        if (line.toByteArray(Charsets.UTF_8).size <= MAX_LINE_OCTETS) return line
        val out = StringBuilder(line.length + 16)
        var currentOctets = 0
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val charCount = Character.charCount(cp)
            val chunk = line.substring(i, i + charCount)
            val chunkBytes = chunk.toByteArray(Charsets.UTF_8).size
            if (currentOctets + chunkBytes > MAX_LINE_OCTETS && currentOctets > 0) {
                out.append("\r\n ")
                currentOctets = 1 // leading space
            }
            out.append(chunk)
            currentOctets += chunkBytes
            i += charCount
        }
        return out.toString()
    }

    internal fun sanitizeControlChars(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val code = ch.code
            val allowed = ch == '\n' || ch == '\r' || ch == '\t' || (code >= 0x20 && code != 0x7F)
            if (allowed) sb.append(ch)
        }
        return sb.toString()
    }

    private fun escapeText(raw: String): String {
        return sanitizeControlChars(raw)
            .replace("\\", "\\\\")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")
    }
}
