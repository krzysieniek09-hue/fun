package com.testradar.app.data.parser

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class EncodedImage(
    val mimeType: String,
    val base64Data: String
)

sealed interface ApiKeyCheckResult {
    data class Success(val message: String, val resolvedModel: String) : ApiKeyCheckResult
    data class Error(val message: String) : ApiKeyCheckResult
}

class GeminiVisionParser(
    private val httpClient: OkHttpClient = sharedHttpClient
) {

    companion object {
        private val MODEL_ID_REGEX = Regex("^[a-zA-Z0-9._-]{1,64}$")
        internal const val MAX_RESPONSE_BYTES = 1_048_576L // 1 MB safety cap

        val sharedHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
        }

        fun isValidModelId(model: String): Boolean {
            return MODEL_ID_REGEX.matches(model) && !model.contains("..")
        }

        internal fun readBoundedBody(body: ResponseBody?, maxBytes: Long = MAX_RESPONSE_BYTES): String {
            if (body == null) return ""
            val source = body.source()
            source.request(maxBytes)
            val buffer = source.buffer
            val bytesToRead = minOf(buffer.size, maxBytes)
            return buffer.clone().readUtf8(bytesToRead)
        }
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    suspend fun testApiKey(
        apiKey: String,
        model: String
    ): ApiKeyCheckResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) {
            return@withContext ApiKeyCheckResult.Error("Enter an API key first.")
        }
        val safeModel = model.trim()
        if (!isValidModelId(safeModel)) {
            return@withContext ApiKeyCheckResult.Error("Invalid Gemini model identifier.")
        }

        val startMs = System.currentTimeMillis()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$safeModel"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", trimmedKey)
            .get()
            .build()

        try {
            httpClient.newCall(request).awaitResponse().use { response ->
                val body = readBoundedBody(response.body)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                if (response.isSuccessful) {
                    return@withContext ApiKeyCheckResult.Success(
                        message = "Connected to $safeModel (${elapsed} ms)",
                        resolvedModel = safeModel
                    )
                }
                if (response.code == 404) {
                    // Check available models on this key so user sees a working model immediately
                    val suggested = findWorkingModelOnKey(trimmedKey)
                    return@withContext if (suggested != null && isValidModelId(suggested)) {
                        ApiKeyCheckResult.Success(
                            message = "Key valid! Switched to available model: $suggested (${elapsed} ms)",
                            resolvedModel = suggested
                        )
                    } else {
                        ApiKeyCheckResult.Error(GeminiResponseParser.mapHttpError(404, body).message)
                    }
                }
                ApiKeyCheckResult.Error(GeminiResponseParser.mapHttpError(response.code, body).message)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiKeyCheckResult.Error(
                "Network error: ${e.localizedMessage ?: "Check your internet connection."}"
            )
        }
    }

    private suspend fun findWorkingModelOnKey(apiKey: String): String? {
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=50")
            .addHeader("x-goog-api-key", apiKey)
            .get()
            .build()
        return try {
            httpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return null
                val body = readBoundedBody(resp.body)
                GeminiResponseParser.pickBestAvailableModel(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun parse(
        images: List<EncodedImage>,
        apiKey: String,
        model: String,
        referenceDate: LocalDate = LocalDate.now()
    ): ParseResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ParseResult.Error(
                "Add a free Gemini API key in Settings, or turn on Offline OCR."
            )
        }
        if (images.isEmpty()) {
            return@withContext ParseResult.Error("No screenshots provided.")
        }

        val payload = buildRequestPayload(images, referenceDate).toString()
        val candidateModels = listOf(
            model.trim(),
            "gemini-helium",
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite"
        ).filter { isValidModelId(it) }.distinct()

        if (candidateModels.isEmpty()) {
            return@withContext ParseResult.Error("No valid Gemini model configured.")
        }

        var lastError: ParseResult.Error = ParseResult.Error("Unable to reach Gemini API.")

        for (candidate in candidateModels) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$candidate:generateContent"
            val request = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", apiKey.trim())
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            try {
                httpClient.newCall(request).awaitResponse().use { response ->
                    val body = readBoundedBody(response.body)
                    if (response.isSuccessful) {
                        return@withContext GeminiResponseParser.parseApiResponse(body, referenceDate)
                    }
                    lastError = GeminiResponseParser.mapHttpError(response.code, body)
                    // Only retry next fallback model on HTTP 404 (model unavailable for project)
                    if (response.code != 404) {
                        return@withContext lastError
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@withContext ParseResult.Error(
                    "Network error: ${e.localizedMessage ?: "Check your internet connection or use Offline OCR."}"
                )
            }
        }

        lastError
    }

    internal fun buildRequestPayload(
        images: List<EncodedImage>,
        referenceDate: LocalDate
    ): JsonObject {
        val todayIso = referenceDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val promptText = """
            You are extracting upcoming school tests from Polish Vulcan (UONET+ / eduVULCAN) schedule screenshots ("Sprawdziany" / "Terminarz").
            Today's date is $todayIso.

            Rules:
            1. Extract EVERY visible test, quiz, classwork, or homework entry across all screenshots.
            2. Convert every Polish date (e.g. "14.01.2027", "czw., 14 sty", "piątek, 5 lutego", "jutro") into strict ISO format YYYY-MM-DD.
               When a date has no year, infer the upcoming date relative to today ($todayIso) — e.g. in December, January dates belong to next year.
            3. Keep Polish subject names accurate with diacritics (e.g. "Matematyka", "Język polski", "Język angielski", "Fizyka", "Historia").
            4. Classify type as one of: "Sprawdzian", "Kartkówka", "Praca klasowa", "Zadanie domowe", or "Inne".
            5. Put the scope/description into "topic" (empty string "" if not visible).
            6. If the same test appears on multiple overlapping screenshots, include it once with the most complete topic.
            7. If no tests are visible, return {"tests": []}.
        """.trimIndent()

        val responseSchema = buildJsonObject {
            put("type", "OBJECT")
            put("properties", buildJsonObject {
                put("tests", buildJsonObject {
                    put("type", "ARRAY")
                    put("items", buildJsonObject {
                        put("type", "OBJECT")
                        put("properties", buildJsonObject {
                            put("subject", buildJsonObject { put("type", "STRING") })
                            put("type", buildJsonObject {
                                put("type", "STRING")
                                put("enum", JsonArray(listOf(
                                    JsonPrimitive("Sprawdzian"),
                                    JsonPrimitive("Kartkówka"),
                                    JsonPrimitive("Praca klasowa"),
                                    JsonPrimitive("Zadanie domowe"),
                                    JsonPrimitive("Inne")
                                )))
                            })
                            put("date", buildJsonObject { put("type", "STRING") })
                            put("topic", buildJsonObject { put("type", "STRING") })
                        })
                        put("required", JsonArray(listOf(
                            JsonPrimitive("subject"),
                            JsonPrimitive("type"),
                            JsonPrimitive("date"),
                            JsonPrimitive("topic")
                        )))
                    })
                })
            })
            put("required", JsonArray(listOf(JsonPrimitive("tests"))))
        }

        return buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", promptText) })
                        images.forEach { img ->
                            add(buildJsonObject {
                                put("inline_data", buildJsonObject {
                                    put("mime_type", img.mimeType)
                                    put("data", img.base64Data)
                                })
                            })
                        }
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
                put("responseSchema", responseSchema)
            })
        }
    }
}
