package ru.sfedu.syntara.domain.engine

import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Recall outcomes that drive SM-2 interval scheduling and card mastery transitions.
 */
enum class ReviewOutcome {
    /** User did not recall the word; resets repetitions and schedules immediate review. */
    AGAIN,
    /** Standard correct recall during interactive practice; promotes to LEARNED after 2 successful reviews. */
    GOOD,
    /** Confirmed mastery (e.g., passed Control Test or explicitly marked as known); promotes to LEARNED immediately. */
    MASTERED
}

/**
 * SM-2 inspired spaced repetition scheduler determining next review timestamps and mastery status.
 */
object SpacedRepetitionEngine {
    private const val MIN_EASE_FACTOR = 1.3f
    private const val MAX_EASE_FACTOR = 3.0f
    private const val TEN_MINUTES_MS = 10L * 60L * 1000L
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    /**
     * Applies a spaced-repetition [outcome] to [card] at [nowMillis] and returns the updated card.
     */
    fun applyReview(
        card: WordCard,
        outcome: ReviewOutcome,
        nowMillis: Long = System.currentTimeMillis()
    ): WordCard {
        return when (outcome) {
            ReviewOutcome.AGAIN -> {
                val nextEase = max(MIN_EASE_FACTOR, card.easeFactor - 0.2f)
                card.copy(
                    status = LearningStatus.LEARNING,
                    repetitions = 0,
                    easeFactor = nextEase,
                    intervalDays = 0,
                    nextReviewAt = nowMillis + TEN_MINUTES_MS,
                    wrongCount = card.wrongCount + 1
                )
            }

            ReviewOutcome.GOOD -> {
                val nextReps = card.repetitions + 1
                val nextEase = min(MAX_EASE_FACTOR, card.easeFactor + 0.08f)
                val nextIntervalDays = when (nextReps) {
                    1 -> 1
                    2 -> 4
                    else -> max(5, (max(2, card.intervalDays) * nextEase).roundToInt())
                }
                val nextStatus = if (nextReps >= 2) LearningStatus.LEARNED else LearningStatus.LEARNING
                card.copy(
                    status = nextStatus,
                    repetitions = nextReps,
                    easeFactor = nextEase,
                    intervalDays = nextIntervalDays,
                    nextReviewAt = nowMillis + nextIntervalDays * ONE_DAY_MS,
                    correctCount = card.correctCount + 1
                )
            }

            ReviewOutcome.MASTERED -> {
                val nextReps = max(card.repetitions + 1, 3)
                val nextEase = min(MAX_EASE_FACTOR, card.easeFactor + 0.12f)
                val nextIntervalDays = max(4, (max(2, card.intervalDays) * nextEase).roundToInt())
                card.copy(
                    status = LearningStatus.LEARNED,
                    repetitions = nextReps,
                    easeFactor = nextEase,
                    intervalDays = nextIntervalDays,
                    nextReviewAt = nowMillis + nextIntervalDays * ONE_DAY_MS,
                    correctCount = card.correctCount + 1
                )
            }
        }
    }

    /**
     * Prioritizes due learning cards first, then new cards, then earliest-due learned cards.
     */
    fun prioritizeForSession(
        cards: List<WordCard>,
        maxCount: Int = 12,
        nowMillis: Long = System.currentTimeMillis()
    ): List<WordCard> {
        if (cards.isEmpty()) return emptyList()
        return cards
            .sortedWith(
                compareBy<WordCard>(
                    { cardPriorityBucket(it, nowMillis) },
                    { it.nextReviewAt },
                    { it.repetitions }
                )
            )
            .take(maxCount.coerceAtLeast(1))
    }

    private fun cardPriorityBucket(card: WordCard, nowMillis: Long): Int = when {
        card.status == LearningStatus.LEARNING && card.nextReviewAt <= nowMillis -> 0
        card.status == LearningStatus.NEW -> 1
        card.status == LearningStatus.LEARNING -> 2
        card.nextReviewAt <= nowMillis -> 3
        else -> 4
    }
}
