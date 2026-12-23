package ru.sfedu.syntara.domain.validation

/**
 * Outcome of validating user input before persistence or AI deck generation.
 */
sealed interface ValidationResult {
    /** Indicates that the validated input satisfies all constraints. */
    data object Valid : ValidationResult
    /** Indicates validation failure with a user-facing Russian error message. */
    data class Invalid(val messageRu: String) : ValidationResult
}

/**
 * Validates user-submitted decks and flashcards before persisting to Room.
 */
object CardValidator {
    private const val MAX_DECK_TITLE = 48
    private const val MAX_DECK_DESCRIPTION = 160
    private const val MAX_WORD_LENGTH = 60
    private const val MAX_TRANSLATION_LENGTH = 80
    private const val MAX_EXAMPLE_LENGTH = 180
    private const val MIN_AI_TOPIC_LENGTH = 2
    private const val MAX_AI_TOPIC_LENGTH = 100

    /**
     * Validates a deck's [title] and [description] for required characters and length bounds.
     */
    fun validateDeck(title: String, description: String): ValidationResult {
        val trimmedTitle = title.trim()
        val trimmedDesc = description.trim()
        return when {
            trimmedTitle.isEmpty() -> ValidationResult.Invalid("Введите название колоды")
            trimmedTitle.length < 2 -> ValidationResult.Invalid("Название колоды слишком короткое")
            !trimmedTitle.any { it.isLetterOrDigit() } ->
                ValidationResult.Invalid("Название колоды должно содержать буквы или цифры")
            trimmedTitle.length > MAX_DECK_TITLE -> ValidationResult.Invalid("Название не должно превышать $MAX_DECK_TITLE символов")
            trimmedDesc.length > MAX_DECK_DESCRIPTION -> ValidationResult.Invalid("Описание не должно превышать $MAX_DECK_DESCRIPTION символов")
            else -> ValidationResult.Valid
        }
    }

    /**
     * Validates flashcard text fields for script constraints, presence, and maximum lengths.
     */
    fun validateCard(
        english: String,
        russian: String,
        transcription: String = "",
        exampleEn: String = "",
        exampleRu: String = ""
    ): ValidationResult {
        val cleanEn = english.trim()
        val cleanRu = russian.trim()
        return when {
            cleanEn.isEmpty() -> ValidationResult.Invalid("Введите слово или фразу на английском")
            cleanEn.any { it in '\u0400'..'\u04FF' } ->
                ValidationResult.Invalid("Английское слово не должно содержать кириллицу")
            !cleanEn.any { it in 'a'..'z' || it in 'A'..'Z' } ->
                ValidationResult.Invalid("Английское слово должно содержать латинские буквы")
            cleanEn.length > MAX_WORD_LENGTH ->
                ValidationResult.Invalid("Английское слово не длиннее $MAX_WORD_LENGTH символов")
            cleanRu.isEmpty() -> ValidationResult.Invalid("Введите перевод на русский язык")
            !cleanRu.any { it.isLetter() } ->
                ValidationResult.Invalid("Перевод должен содержать буквы")
            cleanRu.length > MAX_TRANSLATION_LENGTH ->
                ValidationResult.Invalid("Перевод не длиннее $MAX_TRANSLATION_LENGTH символов")
            transcription.trim().length > MAX_WORD_LENGTH ->
                ValidationResult.Invalid("Транскрипция слишком длинная")
            exampleEn.trim().length > MAX_EXAMPLE_LENGTH || exampleRu.trim().length > MAX_EXAMPLE_LENGTH ->
                ValidationResult.Invalid("Пример использования слишком длинный")
            else -> ValidationResult.Valid
        }
    }

    /**
     * Validates a user-entered AI deck generation [topic] for length, letters, and control chars.
     */
    fun validateAiTopic(topic: String): ValidationResult {
        val cleanTopic = topic.trim()
        return when {
            cleanTopic.length < MIN_AI_TOPIC_LENGTH ->
                ValidationResult.Invalid("Введите тему колоды (минимум $MIN_AI_TOPIC_LENGTH символа)")
            cleanTopic.length > MAX_AI_TOPIC_LENGTH ->
                ValidationResult.Invalid("Тема колоды не должна превышать $MAX_AI_TOPIC_LENGTH символов")
            !cleanTopic.any { it.isLetter() } ->
                ValidationResult.Invalid("Тема колоды должна содержать буквы")
            cleanTopic.any { it.isISOControl() } ->
                ValidationResult.Invalid("Тема колоды содержит недопустимые управляющие символы")
            else -> ValidationResult.Valid
        }
    }

    /**
     * Normalizes a typed English answer by trimming, lowercasing, and stripping extra punctuation.
     */
    fun normalizeAnswer(input: String): String =
        input.trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .replace(Regex("[^a-z0-9'\\- ]"), "")
}
