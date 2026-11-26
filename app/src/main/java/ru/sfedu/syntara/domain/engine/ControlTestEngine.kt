package ru.sfedu.syntara.domain.engine

import androidx.compose.runtime.Immutable
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator

enum class TestQuestionType(val titleRu: String) {
    CHOICE_EN_TO_RU("Выбор перевода"),
    TYPED_RU_TO_EN("Письменный ввод")
}

@Immutable
data class ControlTestQuestion(
    val id: Int,
    val card: WordCard,
    val type: TestQuestionType,
    val prompt: String,
    val subtitle: String,
    val expectedAnswer: String,
    val options: List<String> = emptyList()
)

@Immutable
data class TestAnswerReview(
    val question: ControlTestQuestion,
    val userAnswer: String,
    val isCorrect: Boolean
)

@Immutable
data class TestEvaluationSummary(
    val totalQuestions: Int,
    val correctAnswers: Int,
    val scorePercent: Int,
    val gradeNumeric: Int,
    val gradeLabelRu: String,
    val reviews: List<TestAnswerReview>,
    val updatedCards: List<WordCard>
)

object ControlTestEngine {

    fun generateQuestions(
        sourceCards: List<WordCard>,
        allDictionaryCards: List<WordCard>,
        maxQuestions: Int = 10
    ): List<ControlTestQuestion> {
        val selected = SpacedRepetitionEngine.prioritizeForSession(sourceCards, maxCount = maxQuestions)
        val russianPool = allDictionaryCards.map { it.russian }.distinct()

        return selected.mapIndexed { index, card ->
            val useTyped = index % 3 == 2
            if (useTyped) {
                ControlTestQuestion(
                    id = index,
                    card = card,
                    type = TestQuestionType.TYPED_RU_TO_EN,
                    prompt = card.russian,
                    subtitle = "Введите слово на английском (${card.partOfSpeech})",
                    expectedAnswer = card.english
                )
            } else {
                val distractors = russianPool
                    .filter { !it.equals(card.russian, ignoreCase = true) }
                    .shuffled()
                    .take(3)
                val options = (distractors + card.russian).shuffled()
                ControlTestQuestion(
                    id = index,
                    card = card,
                    type = TestQuestionType.CHOICE_EN_TO_RU,
                    prompt = card.english,
                    subtitle = card.transcription.ifBlank { card.partOfSpeech },
                    expectedAnswer = card.russian,
                    options = options
                )
            }
        }
    }

    fun isAnswerCorrect(question: ControlTestQuestion, rawAnswer: String): Boolean {
        return when (question.type) {
            TestQuestionType.CHOICE_EN_TO_RU ->
                rawAnswer.trim().equals(question.expectedAnswer.trim(), ignoreCase = true)
            TestQuestionType.TYPED_RU_TO_EN ->
                CardValidator.normalizeAnswer(rawAnswer) == CardValidator.normalizeAnswer(question.expectedAnswer)
        }
    }

    fun evaluateTest(
        questions: List<ControlTestQuestion>,
        answersByQuestionId: Map<Int, String>,
        nowMillis: Long = System.currentTimeMillis()
    ): TestEvaluationSummary {
        val reviews = questions.map { question ->
            val userAnswer = answersByQuestionId[question.id].orEmpty().trim()
            val correct = userAnswer.isNotEmpty() && isAnswerCorrect(question, userAnswer)
            TestAnswerReview(
                question = question,
                userAnswer = userAnswer.ifEmpty { "Нет ответа" },
                isCorrect = correct
            )
        }

        val total = reviews.size
        val correct = reviews.count { it.isCorrect }
        val percent = if (total == 0) 0 else ((correct * 100f) / total).toInt()
        val (gradeNum, gradeLabel) = gradeForPercent(percent)

        val updatedCards = reviews.map { review ->
            val outcome = if (review.isCorrect) ReviewOutcome.MASTERED else ReviewOutcome.AGAIN
            SpacedRepetitionEngine.applyReview(review.question.card, outcome, nowMillis)
        }

        return TestEvaluationSummary(
            totalQuestions = total,
            correctAnswers = correct,
            scorePercent = percent,
            gradeNumeric = gradeNum,
            gradeLabelRu = gradeLabel,
            reviews = reviews,
            updatedCards = updatedCards
        )
    }

    fun gradeForPercent(percent: Int): Pair<Int, String> = when {
        percent >= 85 -> 5 to "Отлично"
        percent >= 70 -> 4 to "Хорошо"
        percent >= 50 -> 3 to "Удовлетворительно"
        else -> 2 to "Требуется повторение"
    }
}
