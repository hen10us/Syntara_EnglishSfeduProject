package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.ai.AiDeckGenerator
import ru.sfedu.syntara.data.ai.AiDeckRequest
import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.domain.model.AiProvider
import ru.sfedu.syntara.domain.model.CefrLevel

class AiDeckGeneratorTest {

    @Test
    fun `extractJsonFromModelResponse strips think blocks and markdown fences`() {
        val modelOutput = """
            <think>
            Planning 1 card about startups for level B2.
            </think>
            Вот готовая колода:
            ```json
            {
              "packVersion": 2,
              "decks": [
                {
                  "title": "Стартапы и продукт",
                  "description": "Лексика для запуска IT-продукта.",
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

        val extracted = AiDeckGenerator.extractJsonFromModelResponse(modelOutput)
        val parsed = ContentPackManager.parsePack(extracted, markDecksBuiltIn = false)

        assertEquals(1, parsed.decks.size)
        assertEquals("Стартапы и продукт", parsed.decks.first().deck.title)
        assertEquals("retention", parsed.decks.first().cards.first().english)
    }

    @Test
    fun `parseOpenAiResponseText extracts assistant content cleanly`() {
        val apiJson = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "{\"packVersion\":2,\"decks\":[],\"grammarTopics\":[]}"
                  }
                }
              ]
            }
        """.trimIndent()

        val text = AiDeckGenerator.parseOpenAiResponseText(apiJson)
        assertTrue(text.contains("\"packVersion\":2"))
    }

    @Test(expected = IllegalStateException::class)
    fun `parseOpenAiResponseText surfaces API error message`() {
        val errorJson = """
            {
              "error": {
                "message": "Invalid API key"
              }
            }
        """.trimIndent()
        AiDeckGenerator.parseOpenAiResponseText(errorJson)
    }

    @Test
    fun `parseDatamuseWords filters proper nouns and parses part of speech`() {
        val json = """
            [
              {
                "word": "diagnosis",
                "tags": ["n"],
                "defs": ["n\t(medicine) The identification of the nature of an illness."]
              },
              {
                "word": "london",
                "tags": ["n", "prop"],
                "defs": ["n\tCapital of England."]
              },
              {
                "word": "clinical",
                "tags": ["adj"],
                "defs": ["adj\tRelating to the observation and treatment of patients."]
              }
            ]
        """.trimIndent()

        val candidates = AiDeckGenerator.parseDatamuseWords(json)
        assertEquals(2, candidates.size)
        assertEquals("diagnosis", candidates[0].word)
        assertEquals("noun", candidates[0].partOfSpeech)
        assertEquals("clinical", candidates[1].word)
        assertEquals("adj", candidates[1].partOfSpeech)
    }

    @Test
    fun `parseFreeDictionaryEntry extracts IPA and example`() {
        val json = """
            [
              {
                "word": "espresso",
                "phonetic": "/ɛˈspɹɛsəʊ/",
                "meanings": [
                  {
                    "partOfSpeech": "noun",
                    "definitions": [
                      {
                        "definition": "A concentrated coffee beverage.",
                        "example": "She ordered a double espresso after lunch."
                      }
                    ]
                  }
                ]
              }
            ]
        """.trimIndent()

        val (ipa, example) = AiDeckGenerator.parseFreeDictionaryEntry(json)
        assertEquals("/ɛˈspɹɛsəʊ/", ipa)
        assertEquals("She ordered a double espresso after lunch.", example)
    }

    @Test
    fun `parseMyMemoryTranslation extracts text and ignores warnings`() {
        val ok = """{"responseData":{"translatedText":"кофе"}}"""
        val warn = """{"responseData":{"translatedText":"MYMEMORY WARNING: limit reached"}}"""
        assertEquals("кофе", AiDeckGenerator.parseMyMemoryTranslation(ok))
        assertEquals(null, AiDeckGenerator.parseMyMemoryTranslation(warn))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `generateDeckPack fails fast when DeepSeek key is blank`() {
        AiDeckGenerator.generateDeckPack(
            request = AiDeckRequest(
                topic = "Cinema",
                level = CefrLevel.B1,
                cardCount = 8,
                provider = AiProvider.DEEPSEEK
            ),
            apiKey = "   "
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `generateDeckPack fails fast when Qwen key is blank`() {
        AiDeckGenerator.generateDeckPack(
            request = AiDeckRequest(
                topic = "Cinema",
                level = CefrLevel.B1,
                cardCount = 8,
                provider = AiProvider.QWEN
            ),
            apiKey = ""
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `generateDeckPack fails fast when OpenRouter key is blank`() {
        AiDeckGenerator.generateDeckPack(
            request = AiDeckRequest(
                topic = "Cinema",
                level = CefrLevel.B1,
                cardCount = 8,
                provider = AiProvider.OPENROUTER_FREE
            ),
            apiKey = ""
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `generateDeckPack rejects oversized topic exceeding 100 chars`() {
        AiDeckGenerator.generateDeckPack(
            request = AiDeckRequest(
                topic = "Software ".repeat(20),
                level = CefrLevel.B2,
                cardCount = 8,
                provider = AiProvider.FREE_AUTO
            ),
            apiKey = ""
        )
    }
}
