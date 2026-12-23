package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult
import java.time.LocalDate

class CardValidatorTest {

    @Test
    fun `valid deck passes validation`() {
        val result = CardValidator.validateDeck("Путешествия", "Фразы для поездок")
        assertTrue(result is ValidationResult.Valid)
    }

    @Test
    fun `empty deck title is rejected`() {
        val result = CardValidator.validateDeck("   ", "Описание")
        assertTrue(result is ValidationResult.Invalid)
    }

    @Test
    fun `valid card passes validation`() {
        val result = CardValidator.validateCard(
            english = "persistent",
            russian = "настойчивый",
            transcription = "/pəˈsɪs.tənt/",
            exampleEn = "Be persistent in practice.",
            exampleRu = "Будь настойчивым в практике."
        )
        assertTrue(result is ValidationResult.Valid)
    }

    @Test
    fun `english field without latin characters is rejected`() {
        val result = CardValidator.validateCard(english = "привет", russian = "привет")
        assertTrue(result is ValidationResult.Invalid)
    }

    @Test
    fun `normalizeAnswer trims case and extra whitespace`() {
        assertEquals("figure out", CardValidator.normalizeAnswer("  Figure   Out! "))
    }

    @Test
    fun `calculateStreaks computes current and best consecutive days`() {
        val today = LocalDate.of(2026, 11, 29)
        val dates = setOf(
            "2026-11-10", "2026-11-11", "2026-11-12", "2026-11-13", // 4-day historical best
            "2026-11-27", "2026-11-28", "2026-11-29" // 3-day current streak
        )
        val (current, best) = SyntaraRepository.calculateStreaks(dates, today)
        assertEquals(3, current)
        assertEquals(4, best)
    }

    @Test
    fun `validateDeck rejects too short title overly long title and overly long description`() {
        assertTrue(CardValidator.validateDeck("A", "desc") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateDeck("A".repeat(49), "desc") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateDeck("Valid", "D".repeat(161)) is ValidationResult.Invalid)
    }

    @Test
    fun `validateCard rejects empty and boundary-exceeding fields`() {
        assertTrue(CardValidator.validateCard(english = "", russian = "слово") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateCard(english = "a".repeat(61), russian = "слово") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateCard(english = "word", russian = "   ") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateCard(english = "word", russian = "я".repeat(81)) is ValidationResult.Invalid)
        assertTrue(
            CardValidator.validateCard(english = "word", russian = "слово", transcription = "t".repeat(61))
                is ValidationResult.Invalid
        )
        assertTrue(
            CardValidator.validateCard(english = "word", russian = "слово", exampleEn = "e".repeat(181))
                is ValidationResult.Invalid
        )
        assertTrue(
            CardValidator.validateCard(english = "word", russian = "слово", exampleRu = "п".repeat(181))
                is ValidationResult.Invalid
        )
    }

    @Test
    fun `calculateStreaks handles empty broken and yesterday-anchored histories`() {
        val today = LocalDate.of(2026, 12, 20)
        assertEquals(0 to 0, SyntaraRepository.calculateStreaks(emptySet(), today))

        val broken = setOf("2026-12-01", "2026-12-02", "2026-12-10")
        assertEquals(0 to 2, SyntaraRepository.calculateStreaks(broken, today))

        val yesterdayAnchored = setOf("2026-12-17", "2026-12-18", "2026-12-19")
        assertEquals(3 to 3, SyntaraRepository.calculateStreaks(yesterdayAnchored, today))
    }

    @Test
    fun `validateDeck rejects punctuation-only titles`() {
        assertTrue(CardValidator.validateDeck("---", "desc") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateDeck("...", "") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateDeck("A1", "") is ValidationResult.Valid)
    }

    @Test
    fun `validateCard rejects cyrillic in english and symbol-only russian translation`() {
        assertTrue(CardValidator.validateCard(english = "привет a", russian = "слово") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateCard(english = "word", russian = "12345") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateCard(english = "word", russian = "????") is ValidationResult.Invalid)
    }

    @Test
    fun `validateAiTopic enforces min max bounds and letter presence`() {
        assertTrue(CardValidator.validateAiTopic("a") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateAiTopic("IT") is ValidationResult.Valid)
        assertTrue(CardValidator.validateAiTopic("a".repeat(100)) is ValidationResult.Valid)
        assertTrue(CardValidator.validateAiTopic("a".repeat(101)) is ValidationResult.Invalid)
        assertTrue(CardValidator.validateAiTopic("12345!!!") is ValidationResult.Invalid)
        assertTrue(CardValidator.validateAiTopic("Space\nInjection") is ValidationResult.Invalid)
    }
}
