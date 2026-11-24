package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.local.GrammarCatalog
import ru.sfedu.syntara.data.local.SeedData
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult

class SeedAndGrammarIntegrityTest {

    @Test
    fun `seed decks and all flashcards pass validation and have no duplicates`() {
        val bundles = SeedData.buildInitialDecks()
        assertEquals(6, bundles.size)

        val totalCards = bundles.sumOf { it.cards.size }
        assertTrue("Expected at least 60 seed cards, got $totalCards", totalCards >= 60)

        bundles.forEach { bundle ->
            assertTrue(
                "Invalid deck: ${bundle.deck.title}",
                CardValidator.validateDeck(bundle.deck.title, bundle.deck.description) is ValidationResult.Valid
            )
            assertTrue("Deck ${bundle.deck.title} has too few cards", bundle.cards.size >= 10)
            bundle.cards.forEach { card ->
                val validation = CardValidator.validateCard(
                    english = card.english,
                    russian = card.russian,
                    transcription = card.transcription,
                    exampleEn = card.exampleEn,
                    exampleRu = card.exampleRu
                )
                assertTrue("Invalid seed card ${card.english}: $validation", validation is ValidationResult.Valid)
            }
        }
    }

    @Test
    fun `grammar catalog has unique ids and complete examples`() {
        val topics = GrammarCatalog.topics
        assertTrue(topics.size >= 10)
        assertEquals(topics.size, topics.map { it.id }.distinct().size)
        topics.forEach { topic ->
            assertTrue(topic.category in GrammarCatalog.categories)
            assertTrue(topic.formula.isNotBlank())
            assertTrue(topic.keyRules.isNotEmpty())
            assertTrue(topic.examples.size >= 2)
        }
    }
}
