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
        WordCard(1, 1, "deploy", "/dɪˈplɔɪ/", "развёртывать", "", "", "verb", "B1"),
        WordCard(2, 1, "habit", "/ˈhæb.ɪt/", "привычка", "", "", "noun", "A1"),
        WordCard(3, 1, "reliable", "/rɪˈlaɪ.ə.bəl/", "надёжный", "", "", "adj", "A2"),
        WordCard(4, 1, "schedule", "/ˈʃed.juːl/", "расписание", "", "", "noun", "A1"),
        WordCard(5, 1, "outcome", "/ˈaʊt.kʌm/", "результат", "", "", "noun", "B1")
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
    fun `evaluateTest promotes every correctly answered word to LEARNED and demotes wrong ones to LEARNING`() {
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

        assertEquals(LearningStatus.LEARNING, summary.updatedCards.first().status)
        assertEquals(3, summary.updatedCards.count { it.status == LearningStatus.LEARNED })
    }

    @Test
    fun `passing all 5 questions marks all 5 cards as LEARNED`() {
        val cards = sampleDeck()
        val questions = ControlTestEngine.generateQuestions(cards, cards, maxQuestions = 5)
        val allRight = questions.associate { it.id to it.expectedAnswer }
        val summary = ControlTestEngine.evaluateTest(questions, allRight)

        assertEquals(5, summary.correctAnswers)
        assertEquals(5, summary.updatedCards.count { it.status == LearningStatus.LEARNED })
    }

    @Test
    fun `gradeForPercent maps thresholds to Russian 5-point scale`() {
        assertEquals(5, ControlTestEngine.gradeForPercent(92).first)
        assertEquals(4, ControlTestEngine.gradeForPercent(75).first)
        assertEquals(3, ControlTestEngine.gradeForPercent(55).first)
        assertEquals(2, ControlTestEngine.gradeForPercent(30).first)
    }

    @Test
    fun `isAnswerCorrect normalizes typed answers and ignores case for choice items`() {
        val card = sampleDeck().first()
        val choiceQuestion = ru.sfedu.syntara.domain.engine.ControlTestQuestion(
            id = 0,
            card = card,
            type = TestQuestionType.CHOICE_EN_TO_RU,
            prompt = card.english,
            subtitle = card.transcription,
            expectedAnswer = "Развёртывать",
            options = listOf("Развёртывать", "привычка", "расписание", "результат")
        )
        assertTrue(ControlTestEngine.isAnswerCorrect(choiceQuestion, "  развёртывать "))
        assertFalse(ControlTestEngine.isAnswerCorrect(choiceQuestion, "привычка"))

        val typedQuestion = ru.sfedu.syntara.domain.engine.ControlTestQuestion(
            id = 1,
            card = card,
            type = TestQuestionType.TYPED_RU_TO_EN,
            prompt = card.russian,
            subtitle = "Введите слово",
            expectedAnswer = "figure out"
        )
        assertTrue(ControlTestEngine.isAnswerCorrect(typedQuestion, "  Figure   Out! "))
        assertFalse(ControlTestEngine.isAnswerCorrect(typedQuestion, "figure in"))
    }

    @Test
    fun `evaluateTest handles empty question list and missing answers safely`() {
        val emptySummary = ControlTestEngine.evaluateTest(emptyList(), emptyMap())
        assertEquals(0, emptySummary.totalQuestions)
        assertEquals(0, emptySummary.correctAnswers)
        assertEquals(0, emptySummary.scorePercent)
        assertEquals(2, emptySummary.gradeNumeric)

        val questions = ControlTestEngine.generateQuestions(sampleDeck(), sampleDeck(), maxQuestions = 2)
        val summary = ControlTestEngine.evaluateTest(questions, emptyMap())
        assertEquals(2, summary.totalQuestions)
        assertEquals(0, summary.correctAnswers)
        assertTrue(summary.reviews.all { it.userAnswer == "Нет ответа" && !it.isCorrect })
        assertTrue(summary.updatedCards.all { it.status == LearningStatus.LEARNING })
    }
}
