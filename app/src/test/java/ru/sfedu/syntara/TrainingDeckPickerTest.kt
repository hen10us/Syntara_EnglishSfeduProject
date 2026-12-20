package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.ui.screens.training.TrainingDeckPickerViewModel

class TrainingDeckPickerTest {

    private fun makeDeck(id: Long, title: String, levelTag: String, totalCards: Int): DeckWithStats =
        DeckWithStats(
            deck = Deck(
                id = id,
                title = title,
                description = "",
                levelTag = levelTag,
                iconKey = "basics",
                accentHex = 0xFF0D7377L
            ),
            totalCards = totalCards,
            learnedCards = 0,
            learningCards = 0,
            newCards = totalCards,
            dueCards = totalCards
        )

    @Test
    fun `minRequiredCardsForMode enforces two cards for match pairs and one for other modes`() {
        assertEquals(2, TrainingDeckPickerViewModel.minRequiredCardsForMode(TrainingMode.MATCH_PAIRS))
        assertEquals(1, TrainingDeckPickerViewModel.minRequiredCardsForMode(TrainingMode.FLASHCARDS))
        assertEquals(1, TrainingDeckPickerViewModel.minRequiredCardsForMode(TrainingMode.MULTIPLE_CHOICE))
        assertEquals(1, TrainingDeckPickerViewModel.minRequiredCardsForMode(TrainingMode.WORD_BUILDER))
        assertEquals(1, TrainingDeckPickerViewModel.minRequiredCardsForMode(TrainingMode.LISTENING))
    }

    @Test
    fun `filterDecksByLevel filters case-insensitively and handles null filter`() {
        val decks = listOf(
            makeDeck(1L, "Basics", "A1", 10),
            makeDeck(2L, "Travel", "A2", 12),
            makeDeck(3L, "Academic", "B2", 8)
        )

        assertEquals(3, TrainingDeckPickerViewModel.filterDecksByLevel(decks, null).size)
        assertEquals(3, TrainingDeckPickerViewModel.filterDecksByLevel(decks, "  ").size)

        val a1Only = TrainingDeckPickerViewModel.filterDecksByLevel(decks, "a1")
        assertEquals(listOf(1L), a1Only.map { it.deck.id })

        val b2Only = TrainingDeckPickerViewModel.filterDecksByLevel(decks, "B2")
        assertEquals(listOf(3L), b2Only.map { it.deck.id })

        assertTrue(TrainingDeckPickerViewModel.filterDecksByLevel(decks, "C1").isEmpty())
    }

    @Test
    fun `resolveSelectedDeckId skips ineligible decks and resets when filter hides selection`() {
        val decks = listOf(
            makeDeck(1L, "Empty", "A1", 0),
            makeDeck(2L, "One card", "A1", 1),
            makeDeck(3L, "Full A2", "A2", 10),
            makeDeck(4L, "Full B1", "B1", 15)
        )

        // Flashcards skips 0-card deck and selects 1-card deck
        assertEquals(
            2L,
            TrainingDeckPickerViewModel.resolveSelectedDeckId(decks, null, TrainingMode.FLASHCARDS)
        )

        // Match pairs skips 0-card and 1-card decks and selects deck 3
        assertEquals(
            3L,
            TrainingDeckPickerViewModel.resolveSelectedDeckId(decks, null, TrainingMode.MATCH_PAIRS)
        )

        // Keeps eligible user choice
        assertEquals(
            4L,
            TrainingDeckPickerViewModel.resolveSelectedDeckId(decks, 4L, TrainingMode.FLASHCARDS)
        )

        // Does not keep ineligible user choice
        assertEquals(
            3L,
            TrainingDeckPickerViewModel.resolveSelectedDeckId(decks, 2L, TrainingMode.MATCH_PAIRS)
        )

        // Resets to first visible eligible deck when filter hides previously selected deck 4
        val a2Visible = TrainingDeckPickerViewModel.filterDecksByLevel(decks, "A2")
        assertEquals(
            3L,
            TrainingDeckPickerViewModel.resolveSelectedDeckId(a2Visible, 4L, TrainingMode.FLASHCARDS)
        )

        // Returns null when no visible deck is eligible
        val a1Visible = TrainingDeckPickerViewModel.filterDecksByLevel(decks, "A1")
        assertNull(
            TrainingDeckPickerViewModel.resolveSelectedDeckId(a1Visible, 2L, TrainingMode.MATCH_PAIRS)
        )
    }
}
