package ru.sfedu.syntara.domain.engine

import androidx.compose.runtime.Immutable
import ru.sfedu.syntara.domain.model.CefrLevel

/**
 * Single multiple-choice diagnostic question calibrated to a specific [CefrLevel].
 */
@Immutable
data class PlacementQuestion(
    val id: Int,
    val level: CefrLevel,
    val promptRu: String,
    val sentenceEn: String,
    val options: List<String>,
    val correctOption: String
)

/**
 * Outcome of the placement test, including the detected [CefrLevel] and raw/weighted scores.
 */
@Immutable
data class PlacementResult(
    val detectedLevel: CefrLevel,
    val correctCount: Int,
    val totalQuestions: Int,
    val weightedScore: Int,
    val maxWeightedScore: Int
)

/**
 * Adaptive 10-question CEFR placement test (A1–C1) used on first launch and re-assessment.
 */
object PlacementTestEngine {

    val questions: List<PlacementQuestion> = listOf(
        PlacementQuestion(
            id = 1,
            level = CefrLevel.A1,
            promptRu = "Выберите правильную форму глагола:",
            sentenceEn = "She ___ English every morning.",
            options = listOf("study", "studies", "studying", "studied"),
            correctOption = "studies"
        ),
        PlacementQuestion(
            id = 2,
            level = CefrLevel.A1,
            promptRu = "Выберите перевод слова «schedule»:",
            sentenceEn = "Let me check my schedule for Friday.",
            options = listOf("расписание", "решение", "привычка", "поездка"),
            correctOption = "расписание"
        ),
        PlacementQuestion(
            id = 3,
            level = CefrLevel.A2,
            promptRu = "Заполните пропуск правильным временем:",
            sentenceEn = "We ___ this mobile app yesterday.",
            options = listOf("have tested", "tested", "testing", "will test"),
            correctOption = "tested"
        ),
        PlacementQuestion(
            id = 4,
            level = CefrLevel.A2,
            promptRu = "Что означает фраза «figure out»?",
            sentenceEn = "I finally figured out how the algorithm works.",
            options = listOf("разобраться, понять", "отложить на потом", "отказаться от идеи", "забыть пароль"),
            correctOption = "разобраться, понять"
        ),
        PlacementQuestion(
            id = 5,
            level = CefrLevel.B1,
            promptRu = "Выберите верный вариант (First Conditional):",
            sentenceEn = "If you practice daily, your vocabulary ___ rapidly.",
            options = listOf("grew", "would grow", "will grow", "is growing"),
            correctOption = "will grow"
        ),
        PlacementQuestion(
            id = 6,
            level = CefrLevel.B1,
            promptRu = "Выберите точный перевод слова «reliable»:",
            sentenceEn = "Room provides reliable offline persistence.",
            options = listOf("устаревший", "надёжный", "случайный", "громоздкий"),
            correctOption = "надёжный"
        ),
        PlacementQuestion(
            id = 7,
            level = CefrLevel.B2,
            promptRu = "Выберите верный вариант (Second Conditional):",
            sentenceEn = "If I ___ more time, I would build an extra module.",
            options = listOf("have", "had", "will have", "would have"),
            correctOption = "had"
        ),
        PlacementQuestion(
            id = 8,
            level = CefrLevel.B2,
            promptRu = "Что означает слово «coherent»?",
            sentenceEn = "Her presentation had a clear and coherent structure.",
            options = listOf("противоречивый", "связный, логичный", "поверхностный", "затянутый"),
            correctOption = "связный, логичный"
        ),
        PlacementQuestion(
            id = 9,
            level = CefrLevel.C1,
            promptRu = "Выберите грамматически точную инверсию:",
            sentenceEn = "Not only ___ the tests, but the team also reduced latency.",
            options = listOf("they passed", "did they pass", "passed they", "have passed they"),
            correctOption = "did they pass"
        ),
        PlacementQuestion(
            id = 10,
            level = CefrLevel.C1,
            promptRu = "Выберите значение слова «ubiquitous»:",
            sentenceEn = "Smartphones have become ubiquitous in modern education.",
            options = listOf("вездесущий, повсеместный", "чрезмерно дорогой", "устаревший", "труднодоступный"),
            correctOption = "вездесущий, повсеместный"
        )
    )

    /**
     * Scores [answersById] weighted by CEFR difficulty and maps the total to a detected [CefrLevel].
     */
    fun evaluate(answersById: Map<Int, String>): PlacementResult {
        var correctCount = 0
        var weightedScore = 0
        val maxWeighted = questions.sumOf { it.level.order }

        questions.forEach { q ->
            val userAnswer = answersById[q.id]
            if (userAnswer != null && userAnswer == q.correctOption) {
                correctCount++
                weightedScore += q.level.order
            }
        }

        val detected = when {
            weightedScore >= 25 -> CefrLevel.C1
            weightedScore >= 19 -> CefrLevel.B2
            weightedScore >= 12 -> CefrLevel.B1
            weightedScore >= 6 -> CefrLevel.A2
            else -> CefrLevel.A1
        }

        return PlacementResult(
            detectedLevel = detected,
            correctCount = correctCount,
            totalQuestions = questions.size,
            weightedScore = weightedScore,
            maxWeightedScore = maxWeighted
        )
    }
}
