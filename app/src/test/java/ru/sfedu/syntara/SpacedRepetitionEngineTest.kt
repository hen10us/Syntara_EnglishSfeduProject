package ru.sfedu.syntara

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sfedu.syntara.domain.engine.ReviewOutcome
import ru.sfedu.syntara.domain.engine.SpacedRepetitionEngine
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard

class SpacedRepetitionEngineTest {

    private fun sampleCard(
        id: Long = 1L,
        status: LearningStatus = LearningStatus.NEW,
        reps: Int = 0,
        nextReviewAt: Long = 0L
    ) = WordCard(
        id = id,
        deckId = 1L,
        english = "achieve",
        transcription = "/əˈtʃiːv/",
        russian = "достигать",
        exampleEn = "Achieve your goals.",
        exampleRu = "Достигай своих целей.",
        partOfSpeech = "verb",
        status = status,
        repetitions = reps,
        nextReviewAt = nextReviewAt
    )

    @Test
    fun `three consecutive GOOD reviews promote card to LEARNED`() {
        val now = 1_700_000_000_000L
        val after1 = SpacedRepetitionEngine.applyReview(sampleCard(), ReviewOutcome.GOOD, now)
        assertEquals(LearningStatus.LEARNING, after1.status)
        assertEquals(1, after1.intervalDays)

        val after2 = SpacedRepetitionEngine.applyReview(after1, ReviewOutcome.GOOD, now)
        assertEquals(LearningStatus.LEARNING, after2.status)
        assertEquals(3, after2.intervalDays)

        val after3 = SpacedRepetitionEngine.applyReview(after2, ReviewOutcome.GOOD, now)
        assertEquals(LearningStatus.LEARNED, after3.status)
        assertTrue(after3.intervalDays >= 4)
        assertEquals(3, after3.correctCount)
    }

    @Test
    fun `AGAIN resets repetitions and schedules short retry interval`() {
        val now = 1_700_000_000_000L
        val learned = sampleCard(status = LearningStatus.LEARNED, reps = 4)
        val afterAgain = SpacedRepetitionEngine.applyReview(learned, ReviewOutcome.AGAIN, now)

        assertEquals(LearningStatus.LEARNING, afterAgain.status)
        assertEquals(0, afterAgain.repetitions)
        assertEquals(0, afterAgain.intervalDays)
        assertEquals(1, afterAgain.wrongCount)
        assertTrue(afterAgain.easeFactor < learned.easeFactor)
    }

    @Test
    fun `prioritizeForSession places due learning cards before new and future learned cards`() {
        val now = 1_700_000_000_000L
        val futureLearned = sampleCard(id = 1, status = LearningStatus.LEARNED, reps = 3, nextReviewAt = now + 86_400_000L)
        val newCard = sampleCard(id = 2, status = LearningStatus.NEW, reps = 0, nextReviewAt = 0L)
        val dueLearning = sampleCard(id = 3, status = LearningStatus.LEARNING, reps = 1, nextReviewAt = now - 10_000L)

        val ordered = SpacedRepetitionEngine.prioritizeForSession(
            cards = listOf(futureLearned, newCard, dueLearning),
            maxCount = 3,
            nowMillis = now
        )
        assertEquals(listOf(3L, 2L, 1L), ordered.map { it.id })
    }
}
