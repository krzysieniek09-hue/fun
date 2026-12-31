package com.testradar.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.testradar.app.data.model.AppSettings
import com.testradar.app.data.model.TestItem
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object IcsExporter {

    private val basicDateFormatter = DateTimeFormatter.BASIC_ISO_DATE
    private val utcStampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    fun buildIcs(
        tests: List<TestItem>,
        settings: AppSettings,
        nowUtc: ZonedDateTime = ZonedDateTime.now(ZoneOffset.UTC)
    ): String {
        val dtStamp = nowUtc.format(utcStampFormatter)
        val sb = StringBuilder()

        fun line(text: String) {
            sb.append(text).append("\r\n")
        }

        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//TestRadar//Vulcan Schedule Exporter//PL")
        line("CALSCALE:GREGORIAN")
        line("METHOD:PUBLISH")
        line("X-WR-CALNAME:TestRadar — Sprawdziany")

        for (item in tests) {
            val date = runCatching { LocalDate.parse(item.dateIso) }.getOrNull() ?: continue
            val startStr = date.format(basicDateFormatter)
            val endStr = date.plusDays(1).format(basicDateFormatter)
            val summary = escapeText("${item.type.labelPl}: ${item.subject}")
            val descriptionParts = buildList {
                if (item.topic.isNotBlank()) add("Zakres: ${item.topic.trim()}")
                add("Typ: ${item.type.labelPl}")
                if (item.isStudied) add("Status: Nauczone")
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

    fun shareIcs(
        context: Context,
        tests: List<TestItem>,
        settings: AppSettings,
        fileName: String = "testradar_schedule.ics"
    ): Boolean {
        if (tests.isEmpty()) return false
        return runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            // Remove stale exported .ics files so cacheDir doesn't grow unbounded
            exportDir.listFiles()?.forEach { existing ->
                if (existing.isFile && existing.extension.equals("ics", ignoreCase = true)) {
                    existing.delete()
                }
            }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".ics", ignoreCase = true)) it else "$it.ics" }
            val file = File(exportDir, safeName)
            file.writeText(buildIcs(tests, settings), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/calendar"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "TestRadar — Sprawdziany")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export to Calendar (.ics)").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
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
