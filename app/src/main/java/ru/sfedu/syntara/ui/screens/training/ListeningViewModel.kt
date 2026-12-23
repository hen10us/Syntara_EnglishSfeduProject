package ru.sfedu.syntara.ui.screens.training

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.sfedu.syntara.data.audio.SpeechManager
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.engine.ReviewOutcome
import ru.sfedu.syntara.domain.engine.SpacedRepetitionEngine
import ru.sfedu.syntara.domain.model.SpeechAccent
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator

/** Supported answer interaction modes for the listening training exercise. */
enum class ListeningSubMode(val labelRu: String) {
    CHOICE("Выбор перевода"),
    DICTATION("Диктант")
}

/** Represents a single listening question with its target [WordCard] and shuffled translation [options]. */
@Immutable
data class ListeningQuestion(
    val card: WordCard,
    val options: List<String>,
    val correctTranslation: String
)

/** Immutable UI state for [ListeningScreen], tracking audio settings, active sub-mode, question progress, and answer feedback. */
@Immutable
data class ListeningUiState(
    val isLoading: Boolean = true,
    val deckTitle: String = "",
    val subMode: ListeningSubMode = ListeningSubMode.CHOICE,
    val accent: SpeechAccent = SpeechAccent.US,
    val questions: List<ListeningQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val selectedOption: String? = null,
    val dictationInput: String = "",
    val isAnswered: Boolean = false,
    val isLastAnswerCorrect: Boolean = false,
    val correctCount: Int = 0,
    val isCompleted: Boolean = false,
    val durationSeconds: Int = 0
) {
    val currentQuestion: ListeningQuestion? get() = questions.getOrNull(currentIndex)
    val progress: Float get() = if (questions.isEmpty()) 0f else currentIndex.toFloat() / questions.size.toFloat()
}

/** Orchestrates listening training sessions, TTS playback, answer evaluation, and spaced-repetition updates. */
class ListeningViewModel(
    private val deckId: Long,
    private val repository: SyntaraRepository,
    private val preferences: UserPreferencesStore,
    private val speechManager: SpeechManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ListeningUiState(accent = preferences.speechAccent.value))
    val uiState: StateFlow<ListeningUiState> = _uiState.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = speechManager.isSpeaking
    val ttsError: StateFlow<String?> = speechManager.lastError

    private val updatedCards = mutableListOf<WordCard>()
    private var startedAtMillis: Long = System.currentTimeMillis()

    init {
        loadSession()
    }

    /** Loads a prioritized set of listening questions and speaks the first word automatically. */
    fun loadSession() {
        viewModelScope.launch {
            _uiState.update {
                ListeningUiState(
                    isLoading = true,
                    subMode = it.subMode,
                    accent = preferences.speechAccent.value
                )
            }
            updatedCards.clear()
            startedAtMillis = System.currentTimeMillis()

            val deckTitle = if (deckId > 0L) {
                repository.getDeckById(deckId)?.title ?: "Колода"
            } else {
                "Слова на повторение"
            }
            val trainingCards = SpacedRepetitionEngine.prioritizeForSession(
                repository.getCardsForTraining(deckId),
                maxCount = 10
            )
            val distractorPool = repository.getAllCardsSnapshot().map { it.russian }.distinct()

            val questions = trainingCards.map { card ->
                val distractors = distractorPool
                    .filter { !it.equals(card.russian, ignoreCase = true) }
                    .shuffled()
                    .take(3)
                ListeningQuestion(
                    card = card,
                    options = (distractors + card.russian).shuffled(),
                    correctTranslation = card.russian
                )
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    deckTitle = deckTitle,
                    questions = questions,
                    currentIndex = 0,
                    selectedOption = null,
                    dictationInput = "",
                    isAnswered = false,
                    isLastAnswerCorrect = false,
                    correctCount = 0,
                    isCompleted = false,
                    durationSeconds = 0
                )
            }
            questions.firstOrNull()?.let { speakCurrentWord(slow = false) }
        }
    }

    /** Switches between translation choice and spelling dictation [mode], resetting current answer state. */
    fun setSubMode(mode: ListeningSubMode) {
        if (_uiState.value.subMode == mode) return
        _uiState.update {
            it.copy(
                subMode = mode,
                selectedOption = null,
                dictationInput = "",
                isAnswered = false,
                isLastAnswerCorrect = false
            )
        }
        speakCurrentWord(slow = false)
    }

    /** Persists the selected speech [accent] and replays the current word using the new accent. */
    fun setAccent(accent: SpeechAccent) {
        preferences.setSpeechAccent(accent)
        _uiState.update { it.copy(accent = accent) }
        speakCurrentWord(slow = false)
    }

    /** Speaks the current question's English word at normal or reduced ([slow]) playback speed. */
    fun speakCurrentWord(slow: Boolean) {
        val word = _uiState.value.currentQuestion?.card?.english ?: return
        speechManager.speak(word, _uiState.value.accent, slow = slow)
    }

    /** Speaks the current card's English example sentence if one is available. */
    fun speakCurrentExample() {
        val example = _uiState.value.currentQuestion?.card?.exampleEn ?: return
        if (example.isNotBlank()) {
            speechManager.speak(example, _uiState.value.accent, slow = false)
        }
    }

    /** Updates the typed dictation text while the current question has not yet been answered. */
    fun onDictationInputChange(value: String) {
        if (_uiState.value.isAnswered) return
        _uiState.update { it.copy(dictationInput = value) }
    }

    /** Evaluates the selected translation [option] in choice mode and updates card review state. */
    fun selectChoiceOption(option: String) {
        val state = _uiState.value
        if (state.isAnswered) return
        val question = state.currentQuestion ?: return
        val isCorrect = option == question.correctTranslation
        recordAnswer(question.card, isCorrect, selectedOption = option)
    }

    /** Normalizes and checks the user's dictation input against the target English word. */
    fun checkDictation() {
        val state = _uiState.value
        if (state.isAnswered) return
        val question = state.currentQuestion ?: return
        val userClean = CardValidator.normalizeAnswer(state.dictationInput)
        val targetClean = CardValidator.normalizeAnswer(question.card.english)
        val isCorrect = userClean.isNotEmpty() && userClean == targetClean
        recordAnswer(question.card, isCorrect, selectedOption = null)
    }

    /** Stops active text-to-speech playback when the ViewModel is cleared. */
    override fun onCleared() {
        super.onCleared()
        speechManager.stop()
    }

    private fun recordAnswer(card: WordCard, isCorrect: Boolean, selectedOption: String?) {
        val updated = SpacedRepetitionEngine.applyReview(
            card = card,
            outcome = if (isCorrect) ReviewOutcome.GOOD else ReviewOutcome.AGAIN
        )
        updatedCards.add(updated)
        _uiState.update {
            it.copy(
                selectedOption = selectedOption,
                isAnswered = true,
                isLastAnswerCorrect = isCorrect,
                correctCount = it.correctCount + if (isCorrect) 1 else 0
            )
        }
    }

    /** Advances to the next listening question or completes and records the finished session. */
    fun nextQuestion() {
        val state = _uiState.value
        if (!state.isAnswered) return
        val nextIndex = state.currentIndex + 1

        if (nextIndex >= state.questions.size) {
            val elapsed = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
            _uiState.update {
                it.copy(
                    currentIndex = nextIndex,
                    selectedOption = null,
                    dictationInput = "",
                    isAnswered = false,
                    isCompleted = true,
                    durationSeconds = elapsed
                )
            }
            viewModelScope.launch {
                repository.recordCompletedSession(
                    deckId = deckId.takeIf { it > 0L },
                    deckTitle = state.deckTitle,
                    mode = TrainingMode.LISTENING,
                    totalQuestions = state.questions.size,
                    correctAnswers = state.correctCount,
                    durationSeconds = elapsed,
                    updatedCards = updatedCards.toList()
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    currentIndex = nextIndex,
                    selectedOption = null,
                    dictationInput = "",
                    isAnswered = false,
                    isLastAnswerCorrect = false
                )
            }
            speakCurrentWord(slow = false)
        }
    }

    /** Provides factory construction helpers for [ListeningViewModel]. */
    companion object {
        /** Creates a [ViewModelProvider.Factory] for [ListeningViewModel] scoped to [deckId]. */
        fun factory(
            deckId: Long,
            repository: SyntaraRepository,
            preferences: UserPreferencesStore,
            speechManager: SpeechManager
        ) = object : ViewModelProvider.Factory {
            /** Instantiates [ListeningViewModel] with the configured deck ID, repository, preferences, and speech manager. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ListeningViewModel(deckId, repository, preferences, speechManager) as T
        }
    }
}
