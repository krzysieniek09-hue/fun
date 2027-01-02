package com.testradar.app.data.parser

import com.testradar.app.data.model.ParsedTestDraft
import com.testradar.app.data.model.TestType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate

enum class ParserEngine(val displayLabel: String) {
    GEMINI("Gemini Vision"),
    OFFLINE_OCR("Offline OCR")
}

sealed interface ParseResult {
    data class Success(
        val drafts: List<ParsedTestDraft>,
        val engineUsed: ParserEngine
    ) : ParseResult

    data class Error(val message: String) : ParseResult
}

@Serializable
internal data class RawExtractedTest(
    val subject: String = "",
    val type: String = "",
    val date: String = "",
    val topic: String = ""
)

object GeminiResponseParser {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseApiResponse(
        responseBody: String,
        referenceDate: LocalDate = LocalDate.now()
    ): ParseResult {
        if (responseBody.isBlank()) {
            return ParseResult.Error("Empty response from Gemini.")
        }

        val root = runCatching { lenientJson.parseToJsonElement(responseBody).jsonObject }
            .getOrElse { return ParseResult.Error("Could not read Gemini response.") }

        root["error"]?.let { errElem ->
            val msg = runCatching {
                errElem.jsonObject["message"]?.jsonPrimitive?.contentOrNull
            }.getOrNull() ?: "Gemini returned an error."
            return ParseResult.Error(msg)
        }

        val text = runCatching {
            root["candidates"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray
                ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                ?.joinToString("\n")
        }.getOrNull()

        if (text.isNullOrBlank()) {
            return ParseResult.Error("No readable test entries were returned.")
        }

        val cleanedText = stripMarkdownFences(text)
        val payloadElem = runCatching { lenientJson.parseToJsonElement(cleanedText) }
            .getOrElse { return ParseResult.Error("Gemini output was not valid JSON.") }

        val arrayElem: JsonArray = when (payloadElem) {
            is JsonArray -> payloadElem
            is JsonObject -> payloadElem["tests"] as? JsonArray ?: JsonArray(emptyList())
            else -> return ParseResult.Error("Unexpected Gemini JSON format.")
        }

        val drafts = arrayElem.mapNotNull { itemElem ->
            val raw = runCatching {
                lenientJson.decodeFromJsonElement(RawExtractedTest.serializer(), itemElem)
            }.getOrNull() ?: return@mapNotNull null

            val subject = raw.subject.trim()
            val isoDate = PolishDateParser.parseToIso(raw.date, referenceDate)
            if (subject.isBlank() || isoDate == null) return@mapNotNull null

            ParsedTestDraft(
                subject = subject,
                type = TestType.fromRaw(raw.type),
                dateIso = isoDate,
                topic = raw.topic.trim()
            )
        }

        return ParseResult.Success(drafts = drafts, engineUsed = ParserEngine.GEMINI)
    }

    fun mapHttpError(statusCode: Int, responseBody: String): ParseResult.Error {
        val apiMessage = runCatching {
            lenientJson.parseToJsonElement(responseBody).jsonObject["error"]
                ?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull()

        val friendly = when (statusCode) {
            400 -> apiMessage ?: "Invalid request or unsupported image format."
            401, 403 -> "Invalid or unauthorized Gemini API key. Check your key in Settings."
            404 -> apiMessage?.let { "Model not available: $it" }
                ?: "Selected Gemini model was not found. Try switching the model in Settings."
            429 -> "Gemini free-tier rate limit reached. Wait a moment or switch to Offline OCR."
            in 500..599 -> "Gemini service is temporarily unavailable. Try again or use Offline OCR."
            else -> apiMessage ?: "Request failed (HTTP $statusCode)."
        }
        return ParseResult.Error(friendly)
    }

    fun pickBestAvailableModel(modelsListJson: String): String? {
        val root = runCatching { lenientJson.parseToJsonElement(modelsListJson) as? JsonObject }.getOrNull()
            ?: return null
        val models = root["models"] as? JsonArray ?: return null
        val supported = models.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val name = (obj["name"] as? kotlinx.serialization.json.JsonPrimitive)
                ?.contentOrNull?.removePrefix("models/") ?: return@mapNotNull null
            val methods = (obj["supportedGenerationMethods"] as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                .orEmpty()
            if ("generateContent" in methods) name else null
        }
        val preferredOrder = listOf(
            "gemini-helium",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-4-hydrogen",
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite"
        )
        return preferredOrder.firstOrNull { it in supported }
            ?: supported.firstOrNull { it.contains("flash", ignoreCase = true) || it.contains("helium", ignoreCase = true) }
            ?: supported.firstOrNull()
    }

    private fun stripMarkdownFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }
}
