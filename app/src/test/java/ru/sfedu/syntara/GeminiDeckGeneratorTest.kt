package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.ai.AiDeckRequest
import ru.sfedu.syntara.data.ai.GeminiDeckGenerator
import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.domain.model.CefrLevel

class GeminiDeckGeneratorTest {

    @Test
    fun `extractJsonFromModelResponse strips markdown code fences and parses into ContentPackManager`() {
        val modelOutput = """
            Вот готовая колода по вашей теме:
            ```json
            {
              "packVersion": 2,
              "decks": [
                {
                  "title": "Стартапы и продукт",
                  "description": "Базовая лексика для запуска IT-продукта.",
                  "levelTag": "B2",
                  "iconKey": "business",
                  "accentHex": "0xFF0D7377",
                  "cards": [
                    {
                      "english": "retention",
                      "transcription": "/rɪˈten.ʃən/",
                      "russian": "удержание пользователей",
                      "exampleEn": "Daily streaks boost user retention.",
                      "exampleRu": "Ежедневные серии повышают удержание пользователей.",
                      "partOfSpeech": "noun",
                      "cefrLevel": "B2"
                    }
                  ]
                }
              ],
              "grammarTopics": []
            }
            ```
        """.trimIndent()

        val extracted = GeminiDeckGenerator.extractJsonFromModelResponse(modelOutput)
        val parsed = ContentPackManager.parsePack(extracted, markDecksBuiltIn = false)

        assertEquals(1, parsed.decks.size)
        assertEquals("Стартапы и продукт", parsed.decks.first().deck.title)
        assertEquals(1, parsed.decks.first().cards.size)
        assertEquals("retention", parsed.decks.first().cards.first().english)
    }

    @Test
    fun `parseGeminiResponseText extracts candidate text cleanly`() {
        val apiJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "{\"packVersion\":2,\"decks\":[],\"grammarTopics\":[]}" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val text = GeminiDeckGenerator.parseGeminiResponseText(apiJson)
        assertTrue(text.contains("\"packVersion\":2"))
    }

    @Test(expected = IllegalStateException::class)
    fun `parseGeminiResponseText surfaces API error message`() {
        val errorJson = """
            {
              "error": {
                "code": 403,
                "message": "API key invalid"
              }
            }
        """.trimIndent()
        GeminiDeckGenerator.parseGeminiResponseText(errorJson)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `generateDeckPack fails fast when API key is blank`() {
        GeminiDeckGenerator.generateDeckPack(
            request = AiDeckRequest(topic = "Cinema", level = CefrLevel.B1, cardCount = 8),
            apiKey = "   "
        )
    }
}
