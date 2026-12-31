package com.testradar.app.data.parser

import com.testradar.app.data.model.TestType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GeminiResponseParserTest {

    private val refDate = LocalDate.of(2026, 12, 31)

    @Test
    fun parsesStrictJsonPayload() {
        val body = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "{\"tests\":[{\"subject\":\"Matematyka\",\"type\":\"Sprawdzian\",\"date\":\"14.01.2027\",\"topic\":\"Funkcja kwadratowa\"},{\"subject\":\"Fizyka\",\"type\":\"Kartkówka\",\"date\":\"czw., 21 sty\",\"topic\":\"Dynamika Newtona\"}]}"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = GeminiResponseParser.parseApiResponse(body, refDate)
        assertTrue(result is ParseResult.Success)
        val drafts = (result as ParseResult.Success).drafts
        assertEquals(2, drafts.size)

        assertEquals("Matematyka", drafts[0].subject)
        assertEquals(TestType.SPRAWDZIAN, drafts[0].type)
        assertEquals("2027-01-14", drafts[0].dateIso)
        assertEquals("Funkcja kwadratowa", drafts[0].topic)

        assertEquals("Fizyka", drafts[1].subject)
        assertEquals(TestType.KARTKOWKA, drafts[1].type)
        assertEquals("2027-01-21", drafts[1].dateIso)
    }

    @Test
    fun stripsMarkdownCodeFencesWhenPresent() {
        val body = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "```json\n[{\"subject\":\"Chemia\",\"type\":\"Praca klasowa\",\"date\":\"2027-02-04\",\"topic\":\"Węglowodory\"}]\n```"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = GeminiResponseParser.parseApiResponse(body, refDate)
        assertTrue(result is ParseResult.Success)
        val drafts = (result as ParseResult.Success).drafts
        assertEquals(1, drafts.size)
        assertEquals("Chemia", drafts[0].subject)
        assertEquals(TestType.PRACA_KLASOWA, drafts[0].type)
        assertEquals("2027-02-04", drafts[0].dateIso)
    }

    @Test
    fun returnsEmptySuccessForNoTestsFound() {
        val body = """
            {"candidates":[{"content":{"parts":[{"text":"{\"tests\":[]}"}]}}]}
        """.trimIndent()

        val result = GeminiResponseParser.parseApiResponse(body, refDate)
        assertTrue(result is ParseResult.Success)
        assertEquals(0, (result as ParseResult.Success).drafts.size)
    }

    @Test
    fun mapsHttpErrorsToFriendlyMessages() {
        val authErr = GeminiResponseParser.mapHttpError(401, "API key not valid")
        assertTrue(authErr.message.contains("API key", ignoreCase = true))

        val rateErr = GeminiResponseParser.mapHttpError(429, "Resource exhausted")
        assertTrue(rateErr.message.contains("limit", ignoreCase = true))
    }

    @Test
    fun handlesMalformedJsonGracefully() {
        val result = GeminiResponseParser.parseApiResponse("not json at all", refDate)
        assertTrue(result is ParseResult.Error)
    }

    @Test
    fun picksBestAvailableModelFromGoogleModelsResponse() {
        val modelsJson = """
            {
              "models": [
                {"name": "models/embedding-001", "supportedGenerationMethods": ["embedContent"]},
                {"name": "models/gemini-3.5-flash-lite", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-helium", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()
        assertEquals("gemini-helium", GeminiResponseParser.pickBestAvailableModel(modelsJson))
    }
}
