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

enum class ListeningSubMode(val labelRu: String) {
    CHOICE("Выбор перевода"),
    DICTATION("Диктант")
}

@Immutable
data class ListeningQuestion(
    val card: WordCard,
    val options: List<String>,
    val correctTranslation: String
)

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

    fun setAccent(accent: SpeechAccent) {
        preferences.setSpeechAccent(accent)
        _uiState.update { it.copy(accent = accent) }
        speakCurrentWord(slow = false)
    }

    fun speakCurrentWord(slow: Boolean) {
        val word = _uiState.value.currentQuestion?.card?.english ?: return
        speechManager.speak(word, _uiState.value.accent, slow = slow)
    }

    fun speakCurrentExample() {
        val example = _uiState.value.currentQuestion?.card?.exampleEn ?: return
        if (example.isNotBlank()) {
            speechManager.speak(example, _uiState.value.accent, slow = false)
        }
    }

    fun onDictationInputChange(value: String) {
        if (_uiState.value.isAnswered) return
        _uiState.update { it.copy(dictationInput = value) }
    }

    fun selectChoiceOption(option: String) {
        val state = _uiState.value
        if (state.isAnswered) return
        val question = state.currentQuestion ?: return
        val isCorrect = option == question.correctTranslation
        recordAnswer(question.card, isCorrect, selectedOption = option)
    }

    fun checkDictation() {
        val state = _uiState.value
        if (state.isAnswered) return
        val question = state.currentQuestion ?: return
        val userClean = CardValidator.normalizeAnswer(state.dictationInput)
        val targetClean = CardValidator.normalizeAnswer(question.card.english)
        val isCorrect = userClean.isNotEmpty() && userClean == targetClean
        recordAnswer(question.card, isCorrect, selectedOption = null)
    }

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

    companion object {
        fun factory(
            deckId: Long,
            repository: SyntaraRepository,
            preferences: UserPreferencesStore,
            speechManager: SpeechManager
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ListeningViewModel(deckId, repository, preferences, speechManager) as T
        }
    }
}
