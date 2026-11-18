package ru.sfedu.syntara.ui.screens.test

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.engine.ControlTestEngine
import ru.sfedu.syntara.domain.engine.ControlTestQuestion
import ru.sfedu.syntara.domain.engine.TestEvaluationSummary
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.TrainingMode

@Immutable
data class ControlTestUiState(
    val isLoading: Boolean = true,
    val showSetupPicker: Boolean = false,
    val availableDecks: List<DeckWithStats> = emptyList(),
    val selectedDeckId: Long = -1L,
    val deckTitle: String = "Слова на повторение",
    val questions: List<ControlTestQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val currentTypedInput: String = "",
    val answers: Map<Int, String> = emptyMap(),
    val summary: TestEvaluationSummary? = null,
    val durationSeconds: Int = 0
) {
    val currentQuestion: ControlTestQuestion? get() = questions.getOrNull(currentIndex)
    val progress: Float get() = if (questions.isEmpty()) 0f else currentIndex.toFloat() / questions.size.toFloat()
}

class ControlTestViewModel(
    private val initialDeckId: Long,
    private val repository: SyntaraRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ControlTestUiState())
    val uiState: StateFlow<ControlTestUiState> = _uiState.asStateFlow()

    private var startedAtMillis: Long = System.currentTimeMillis()

    init {
        if (initialDeckId > 0L) {
            startTest(initialDeckId)
        } else {
            loadDeckSelector()
        }
    }

    private fun loadDeckSelector() {
        viewModelScope.launch {
            repository.ensureSeeded()
            val decks = repository.observeDecksWithStats().first()
            _uiState.value = ControlTestUiState(
                isLoading = false,
                showSetupPicker = true,
                availableDecks = decks,
                selectedDeckId = -1L,
                deckTitle = "Слова на повторение"
            )
        }
    }

    fun selectScope(deckId: Long) {
        _uiState.update { it.copy(selectedDeckId = deckId) }
    }

    fun startTest(deckId: Long = _uiState.value.selectedDeckId) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, showSetupPicker = false, summary = null) }
            startedAtMillis = System.currentTimeMillis()

            val title = if (deckId > 0L) {
                repository.getDeckById(deckId)?.title ?: "Колода"
            } else {
                "Слова на повторение"
            }
            val targetCards = repository.getCardsForTraining(deckId)
            val allCards = repository.getAllCardsSnapshot()
            val questions = ControlTestEngine.generateQuestions(
                sourceCards = targetCards,
                allDictionaryCards = allCards,
                maxQuestions = 10
            )

            _uiState.update {
                it.copy(
                    isLoading = false,
                    selectedDeckId = deckId,
                    deckTitle = title,
                    questions = questions,
                    currentIndex = 0,
                    currentTypedInput = "",
                    answers = emptyMap(),
                    summary = null
                )
            }
        }
    }

    fun onTypedInputChange(value: String) {
        _uiState.update { it.copy(currentTypedInput = value) }
    }

    fun submitChoice(option: String) {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        recordAndAdvance(question.id, option)
    }

    fun submitTypedAnswer() {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        recordAndAdvance(question.id, state.currentTypedInput)
    }

    private fun recordAndAdvance(questionId: Int, answer: String) {
        val state = _uiState.value
        val updatedAnswers = state.answers + (questionId to answer.trim())
        val nextIndex = state.currentIndex + 1

        if (nextIndex >= state.questions.size) {
            val elapsed = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
            val summary = ControlTestEngine.evaluateTest(
                questions = state.questions,
                answersByQuestionId = updatedAnswers
            )
            _uiState.update {
                it.copy(
                    answers = updatedAnswers,
                    currentIndex = nextIndex,
                    currentTypedInput = "",
                    summary = summary,
                    durationSeconds = elapsed
                )
            }
            viewModelScope.launch {
                repository.recordCompletedSession(
                    deckId = state.selectedDeckId.takeIf { it > 0L },
                    deckTitle = state.deckTitle,
                    mode = TrainingMode.CONTROL_TEST,
                    totalQuestions = summary.totalQuestions,
                    correctAnswers = summary.correctAnswers,
                    durationSeconds = elapsed,
                    updatedCards = summary.updatedCards
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    answers = updatedAnswers,
                    currentIndex = nextIndex,
                    currentTypedInput = ""
                )
            }
        }
    }

    companion object {
        fun factory(deckId: Long, repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ControlTestViewModel(deckId, repository) as T
        }
    }
}
