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
        cefrLevel = "A1",
        status = status,
        repetitions = reps,
        nextReviewAt = nextReviewAt
    )

    @Test
    fun `two consecutive GOOD reviews promote card to LEARNED`() {
        val now = 1_700_000_000_000L
        val after1 = SpacedRepetitionEngine.applyReview(sampleCard(), ReviewOutcome.GOOD, now)
        assertEquals(LearningStatus.LEARNING, after1.status)
        assertEquals(1, after1.intervalDays)

        val after2 = SpacedRepetitionEngine.applyReview(after1, ReviewOutcome.GOOD, now)
        assertEquals(LearningStatus.LEARNED, after2.status)
        assertTrue(after2.intervalDays >= 4)
        assertEquals(2, after2.correctCount)
    }

    @Test
    fun `MASTERED outcome immediately promotes NEW card to LEARNED`() {
        val now = 1_700_000_000_000L
        val mastered = SpacedRepetitionEngine.applyReview(sampleCard(), ReviewOutcome.MASTERED, now)
        assertEquals(LearningStatus.LEARNED, mastered.status)
        assertTrue(mastered.intervalDays >= 4)
        assertEquals(1, mastered.correctCount)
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

    @Test
    fun `third and subsequent GOOD reviews grow interval exponentially`() {
        val now = 1_700_000_000_000L
        val r1 = SpacedRepetitionEngine.applyReview(sampleCard(), ReviewOutcome.GOOD, now)
        val r2 = SpacedRepetitionEngine.applyReview(r1, ReviewOutcome.GOOD, now)
        val r3 = SpacedRepetitionEngine.applyReview(r2, ReviewOutcome.GOOD, now)
        assertEquals(3, r3.repetitions)
        assertEquals(LearningStatus.LEARNED, r3.status)
        assertTrue("Expected interval > ${r2.intervalDays}, got ${r3.intervalDays}", r3.intervalDays > r2.intervalDays)
    }

    @Test
    fun `easeFactor is clamped within configured min and max bounds`() {
        val now = 1_700_000_000_000L
        var hardCard = sampleCard()
        repeat(20) {
            hardCard = SpacedRepetitionEngine.applyReview(hardCard, ReviewOutcome.AGAIN, now)
        }
        assertEquals(1.3f, hardCard.easeFactor, 0.001f)

        var easyCard = sampleCard()
        repeat(20) {
            easyCard = SpacedRepetitionEngine.applyReview(easyCard, ReviewOutcome.MASTERED, now)
        }
        assertEquals(3.0f, easyCard.easeFactor, 0.001f)
    }

    @Test
    fun `prioritizeForSession handles empty list maxCount limit and all five priority buckets`() {
        assertTrue(SpacedRepetitionEngine.prioritizeForSession(emptyList()).isEmpty())

        val now = 1_700_000_000_000L
        val futureLearned = sampleCard(id = 5, status = LearningStatus.LEARNED, reps = 3, nextReviewAt = now + 100_000L)
        val dueLearned = sampleCard(id = 4, status = LearningStatus.LEARNED, reps = 2, nextReviewAt = now - 5_000L)
        val futureLearning = sampleCard(id = 3, status = LearningStatus.LEARNING, reps = 1, nextReviewAt = now + 50_000L)
        val newCard = sampleCard(id = 2, status = LearningStatus.NEW, reps = 0, nextReviewAt = 0L)
        val dueLearning = sampleCard(id = 1, status = LearningStatus.LEARNING, reps = 1, nextReviewAt = now - 10_000L)

        val orderedAll = SpacedRepetitionEngine.prioritizeForSession(
            cards = listOf(futureLearned, dueLearned, futureLearning, newCard, dueLearning),
            maxCount = 5,
            nowMillis = now
        )
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), orderedAll.map { it.id })

        val topTwo = SpacedRepetitionEngine.prioritizeForSession(
            cards = listOf(futureLearned, dueLearned, futureLearning, newCard, dueLearning),
            maxCount = 2,
            nowMillis = now
        )
        assertEquals(listOf(1L, 2L), topTwo.map { it.id })
    }
}
