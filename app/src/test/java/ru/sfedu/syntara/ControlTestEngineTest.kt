package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.domain.engine.ControlTestEngine
import ru.sfedu.syntara.domain.engine.TestQuestionType
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard

class ControlTestEngineTest {

    private fun sampleDeck(): List<WordCard> = listOf(
        WordCard(1, 1, "deploy", "/dɪˈplɔɪ/", "развёртывать", "", "", "verb"),
        WordCard(2, 1, "habit", "/ˈhæb.ɪt/", "привычка", "", "", "noun"),
        WordCard(3, 1, "reliable", "/rɪˈlaɪ.ə.bəl/", "надёжный", "", "", "adj"),
        WordCard(4, 1, "schedule", "/ˈʃed.juːl/", "расписание", "", "", "noun"),
        WordCard(5, 1, "outcome", "/ˈaʊt.kʌm/", "результат", "", "", "noun")
    )

    @Test
    fun `generateQuestions produces mixed choice and typed items`() {
        val cards = sampleDeck()
        val questions = ControlTestEngine.generateQuestions(cards, cards, maxQuestions = 5)
        assertEquals(5, questions.size)
        assertTrue(questions.any { it.type == TestQuestionType.CHOICE_EN_TO_RU })
        assertTrue(questions.any { it.type == TestQuestionType.TYPED_RU_TO_EN })
        questions.filter { it.type == TestQuestionType.CHOICE_EN_TO_RU }.forEach { q ->
            assertTrue(q.expectedAnswer in q.options)
            assertEquals(4, q.options.size)
        }
    }

    @Test
    fun `evaluateTest scores answers accurately and updates card statuses`() {
        val cards = sampleDeck()
        val questions = ControlTestEngine.generateQuestions(cards, cards, maxQuestions = 4)
        val answers = questions.associate { q ->
            if (q.id == 0) q.id to "неверный ответ" else q.id to q.expectedAnswer
        }
        val summary = ControlTestEngine.evaluateTest(questions, answers)

        assertEquals(4, summary.totalQuestions)
        assertEquals(3, summary.correctAnswers)
        assertEquals(75, summary.scorePercent)
        assertEquals(4, summary.gradeNumeric)
        assertFalse(summary.reviews.first().isCorrect)
        assertTrue(summary.updatedCards.all { it.status == LearningStatus.LEARNING })
    }

    @Test
    fun `gradeForPercent maps thresholds to Russian 5-point scale`() {
        assertEquals(5, ControlTestEngine.gradeForPercent(92).first)
        assertEquals(4, ControlTestEngine.gradeForPercent(75).first)
        assertEquals(3, ControlTestEngine.gradeForPercent(55).first)
        assertEquals(2, ControlTestEngine.gradeForPercent(30).first)
    }
}
