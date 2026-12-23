package ru.sfedu.syntara.domain.model

import androidx.compose.runtime.Immutable

/**
 * CEFR proficiency levels used for onboarding placement, word badges, and adaptive difficulty.
 */
enum class CefrLevel(val code: String, val titleRu: String, val order: Int) {
    A1("A1", "Начальный", 1),
    A2("A2", "Элементарный", 2),
    B1("B1", "Средний", 3),
    B2("B2", "Выше среднего", 4),
    C1("C1", "Продвинутый", 5);

    companion object {
        /**
         * Resolves a CEFR level from its string code, defaulting to [A1] if unrecognized.
         */
        fun fromCode(raw: String?): CefrLevel =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: A1
    }
}

/**
 * Mastery status of a vocabulary flashcard as specified in the technical specification.
 */
enum class LearningStatus(val titleRu: String) {
    NEW("Новое"),
    LEARNING("На изучении"),
    LEARNED("Выучено")
}

/**
 * Supported AI deck generation providers. FREE_AUTO works without any API key.
 */
enum class AiProvider(
    val code: String,
    val titleRu: String,
    val subtitleRu: String,
    val requiresKey: Boolean,
    val keyHint: String
) {
    FREE_AUTO(
        code = "free_auto",
        titleRu = "Бесплатно (без ключа)",
        subtitleRu = "Pollinations AI + открытые словари",
        requiresKey = false,
        keyHint = ""
    ),
    OPENROUTER_FREE(
        code = "openrouter",
        titleRu = "OpenRouter (DeepSeek / Qwen)",
        subtitleRu = "Бесплатный тир DeepSeek и Qwen (:free)",
        requiresKey = true,
        keyHint = "sk-or-v1-..."
    ),
    GROQ_FREE(
        code = "groq",
        titleRu = "Groq (Qwen / Llama)",
        subtitleRu = "Быстрый бесплатный тир Qwen3 / Llama",
        requiresKey = true,
        keyHint = "gsk_..."
    ),
    DEEPSEEK(
        code = "deepseek",
        titleRu = "DeepSeek API",
        subtitleRu = "Официальный API DeepSeek",
        requiresKey = true,
        keyHint = "sk-..."
    ),
    QWEN(
        code = "qwen",
        titleRu = "Qwen (DashScope)",
        subtitleRu = "Alibaba Cloud Qwen API",
        requiresKey = true,
        keyHint = "sk-..."
    );

    companion object {
        /**
         * Resolves an [AiProvider] from its serialized code, defaulting to [FREE_AUTO] if unknown.
         */
        fun fromCode(raw: String?): AiProvider =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: FREE_AUTO
    }
}

/**
 * Preferred English pronunciation accent for Text-to-Speech.
 */
enum class SpeechAccent(val code: String, val labelRu: String, val badge: String) {
    US("US", "Американский (US)", "US"),
    UK("UK", "Британский (UK)", "UK");

    companion object {
        /**
         * Resolves a [SpeechAccent] from its code, defaulting to [US] if unrecognized.
         */
        fun fromCode(raw: String?): SpeechAccent =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: US
    }
}

/**
 * Supported interactive training and assessment modes.
 */
enum class TrainingMode(val titleRu: String, val subtitleRu: String) {
    FLASHCARDS("Флэш-карточки", "3D-переворот и оценка знания"),
    MULTIPLE_CHOICE("Выбор перевода", "Выбери верный вариант из 4"),
    WORD_BUILDER("Сбор слова", "Составь английское слово из букв"),
    MATCH_PAIRS("Сопоставление пар", "Соедини слова с переводами"),
    LISTENING("Аудирование", "Слушай слово и выбирай или вводи ответ"),
    CONTROL_TEST("Контрольный тест", "Итоговая проверка и оценка")
}

/**
 * Application color theme preference.
 */
enum class ThemePreference(val titleRu: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

/**
 * Domain model representing a vocabulary deck and its visual metadata.
 */
@Immutable
data class Deck(
    val id: Long = 0L,
    val title: String,
    val description: String,
    val levelTag: String,
    val iconKey: String,
    val accentHex: Long,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Pairs a [Deck] with aggregated card counts across learning statuses and due reviews.
 */
@Immutable
data class DeckWithStats(
    val deck: Deck,
    val totalCards: Int,
    val learnedCards: Int,
    val learningCards: Int,
    val newCards: Int,
    val dueCards: Int
) {
    val progress: Float
        get() = if (totalCards == 0) 0f else learnedCards.toFloat() / totalCards.toFloat()
}

/**
 * Vocabulary flashcard storing lexical details alongside SM-2 spaced-repetition state.
 */
@Immutable
data class WordCard(
    val id: Long = 0L,
    val deckId: Long,
    val english: String,
    val transcription: String,
    val russian: String,
    val exampleEn: String,
    val exampleRu: String,
    val partOfSpeech: String,
    val cefrLevel: String = "A1",
    val status: LearningStatus = LearningStatus.NEW,
    val repetitions: Int = 0,
    val easeFactor: Float = 2.5f,
    val intervalDays: Int = 0,
    val nextReviewAt: Long = 0L,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Record of a completed training or assessment session with accuracy and duration metrics.
 */
@Immutable
data class TrainingSession(
    val id: Long = 0L,
    val deckId: Long?,
    val deckTitle: String,
    val mode: TrainingMode,
    val totalQuestions: Int,
    val correctAnswers: Int,
    val durationSeconds: Int,
    val completedAt: Long = System.currentTimeMillis()
) {
    val accuracyPercent: Int
        get() = if (totalQuestions == 0) 0 else ((correctAnswers * 100f) / totalQuestions).toInt()
}

/**
 * Aggregated study activity metrics for a single calendar day (`yyyy-MM-dd`).
 */
@Immutable
data class DailyActivity(
    val dateKey: String, // yyyy-MM-dd
    val wordsReviewed: Int,
    val sessionsCount: Int,
    val correctAnswers: Int,
    val totalAnswers: Int
)

/**
 * Bilingual example sentence pair illustrating a grammar rule.
 */
@Immutable
data class GrammarExample(
    val english: String,
    val russian: String
)

/**
 * Structured grammar reference article with rules, formula, examples, and bookmark state.
 */
@Immutable
data class GrammarTopic(
    val id: String,
    val category: String,
    val level: String,
    val title: String,
    val summary: String,
    val formula: String,
    val explanation: String,
    val keyRules: List<String>,
    val examples: List<GrammarExample>,
    val commonMistake: String? = null,
    val isBookmarked: Boolean = false
)

/**
 * Snapshot of overall learning progress, review backlog, accuracy, and daily streak metrics.
 */
@Immutable
data class ProgressOverview(
    val totalWords: Int = 0,
    val learnedWords: Int = 0,
    val learningWords: Int = 0,
    val newWords: Int = 0,
    val dueForReviewCount: Int = 0,
    val totalSessions: Int = 0,
    val overallAccuracyPercent: Int = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val todayReviewedWords: Int = 0,
    val dailyGoalWords: Int = 15
)
