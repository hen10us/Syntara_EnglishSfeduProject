package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult
import java.io.File

class ContentPackManagerTest {

    private fun readAssetFile(relativePath: String): String {
        val candidates = listOf(
            File("src/main/assets/$relativePath"),
            File("app/src/main/assets/$relativePath")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Asset file not found: $relativePath")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun `vocabulary_packs asset contains 10 decks and 160+ validated cards across A1 to C1`() {
        val json = readAssetFile("content/vocabulary_packs.json")
        val pack = ContentPackManager.parsePack(json, markDecksBuiltIn = true)

        assertEquals(10, pack.decks.size)
        val allCards = pack.decks.flatMap { it.cards }
        assertTrue("Expected >= 160 cards, found ${allCards.size}", allCards.size >= 160)

        val levelsFound = allCards.map { it.cefrLevel }.toSet()
        CefrLevel.entries.forEach { lvl ->
            assertTrue("Missing CEFR level ${lvl.code}", lvl.code in levelsFound)
        }

        allCards.forEach { card ->
            val validation = CardValidator.validateCard(
                english = card.english,
                russian = card.russian,
                transcription = card.transcription,
                exampleEn = card.exampleEn,
                exampleRu = card.exampleRu
            )
            assertTrue("Invalid card ${card.english}: $validation", validation is ValidationResult.Valid)
        }
    }

    @Test
    fun `grammar_topics asset contains 18 unique topics covering A1 to C1`() {
        val json = readAssetFile("content/grammar_topics.json")
        val pack = ContentPackManager.parsePack(json)

        assertEquals(18, pack.grammarTopics.size)
        assertEquals(18, pack.grammarTopics.map { it.id }.distinct().size)

        val levelsFound = pack.grammarTopics.map { it.level }.toSet()
        assertTrue("A1" in levelsFound)
        assertTrue("B1" in levelsFound)
        assertTrue("C1" in levelsFound)
    }

    @Test
    fun `exportDeckToJson round-trips cleanly through parsePack`() {
        val deck = Deck(
            id = 42L,
            title = "Custom Tech Pack",
            description = "Export test deck",
            levelTag = "B2",
            iconKey = "tech",
            accentHex = 0xFF0369A1L
        )
        val cards = listOf(
            WordCard(
                id = 1L,
                deckId = 42L,
                english = "resilient",
                transcription = "/rɪˈzɪl.jənt/",
                russian = "устойчивый",
                exampleEn = "Offline apps stay resilient.",
                exampleRu = "Офлайн-приложения остаются устойчивыми.",
                partOfSpeech = "adj",
                cefrLevel = "C1"
            )
        )

        val exportedJson = ContentPackManager.exportDeckToJson(deck, cards)
        val parsed = ContentPackManager.parsePack(exportedJson, markDecksBuiltIn = false)

        assertEquals(1, parsed.decks.size)
        assertEquals("Custom Tech Pack", parsed.decks.first().deck.title)
        assertEquals(1, parsed.decks.first().cards.size)
        assertEquals("C1", parsed.decks.first().cards.first().cefrLevel)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `downloadJsonOverHttps rejects non-HTTPS URLs`() {
        ContentPackManager.downloadJsonOverHttps("http://insecure.example.com/pack.json")
    }
}
