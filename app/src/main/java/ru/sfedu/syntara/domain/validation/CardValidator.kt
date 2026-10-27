package ru.sfedu.syntara.domain.validation

sealed interface ValidationResult {
    data object Valid : ValidationResult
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

    fun validateDeck(title: String, description: String): ValidationResult {
        val trimmedTitle = title.trim()
        val trimmedDesc = description.trim()
        return when {
            trimmedTitle.isEmpty() -> ValidationResult.Invalid("Введите название колоды")
            trimmedTitle.length < 2 -> ValidationResult.Invalid("Название колоды слишком короткое")
            trimmedTitle.length > MAX_DECK_TITLE -> ValidationResult.Invalid("Название не должно превышать $MAX_DECK_TITLE символов")
            trimmedDesc.length > MAX_DECK_DESCRIPTION -> ValidationResult.Invalid("Описание не должно превышать $MAX_DECK_DESCRIPTION символов")
            else -> ValidationResult.Valid
        }
    }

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
            !cleanEn.any { it in 'a'..'z' || it in 'A'..'Z' } ->
                ValidationResult.Invalid("Английское слово должно содержать латинские буквы")
            cleanEn.length > MAX_WORD_LENGTH ->
                ValidationResult.Invalid("Английское слово не длиннее $MAX_WORD_LENGTH символов")
            cleanRu.isEmpty() -> ValidationResult.Invalid("Введите перевод на русский язык")
            cleanRu.length > MAX_TRANSLATION_LENGTH ->
                ValidationResult.Invalid("Перевод не длиннее $MAX_TRANSLATION_LENGTH символов")
            transcription.trim().length > MAX_WORD_LENGTH ->
                ValidationResult.Invalid("Транскрипция слишком длинная")
            exampleEn.trim().length > MAX_EXAMPLE_LENGTH || exampleRu.trim().length > MAX_EXAMPLE_LENGTH ->
                ValidationResult.Invalid("Пример использования слишком длинный")
            else -> ValidationResult.Valid
        }
    }

    fun normalizeAnswer(input: String): String =
        input.trim()
            .lowercase()
            .replace(Regex("\\s+"), " ")
            .replace(Regex("[^a-z0-9'\\- ]"), "")
}
