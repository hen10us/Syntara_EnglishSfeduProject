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
}
