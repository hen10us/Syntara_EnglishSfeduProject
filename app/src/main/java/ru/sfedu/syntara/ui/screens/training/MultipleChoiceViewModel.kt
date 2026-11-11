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
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.engine.ReviewOutcome
import ru.sfedu.syntara.domain.engine.SpacedRepetitionEngine
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.WordCard

@Immutable
data class ChoiceQuestion(
    val card: WordCard,
    val options: List<String>,
    val correctOption: String
)

@Immutable
data class MultipleChoiceUiState(
    val isLoading: Boolean = true,
    val deckTitle: String = "",
    val questions: List<ChoiceQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val selectedOption: String? = null,
    val correctCount: Int = 0,
    val isCompleted: Boolean = false,
    val durationSeconds: Int = 0
) {
    val currentQuestion: ChoiceQuestion? get() = questions.getOrNull(currentIndex)
    val isAnswered: Boolean get() = selectedOption != null
    val progress: Float get() = if (questions.isEmpty()) 0f else currentIndex.toFloat() / questions.size.toFloat()
}

class MultipleChoiceViewModel(
    private val deckId: Long,
    private val repository: SyntaraRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MultipleChoiceUiState())
    val uiState: StateFlow<MultipleChoiceUiState> = _uiState.asStateFlow()

    private val updatedCards = mutableListOf<WordCard>()
    private var startedAtMillis: Long = System.currentTimeMillis()

    init {
        loadSession()
    }

    fun loadSession() {
        viewModelScope.launch {
            _uiState.value = MultipleChoiceUiState(isLoading = true)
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
                val options = (distractors + card.russian).shuffled()
                ChoiceQuestion(card = card, options = options, correctOption = card.russian)
            }

            _uiState.value = MultipleChoiceUiState(
                isLoading = false,
                deckTitle = deckTitle,
                questions = questions
            )
        }
    }

    fun selectOption(option: String) {
        val state = _uiState.value
        if (state.isAnswered) return
        val question = state.currentQuestion ?: return
        val isCorrect = option == question.correctOption

        val updated = SpacedRepetitionEngine.applyReview(
            card = question.card,
            outcome = if (isCorrect) ReviewOutcome.GOOD else ReviewOutcome.AGAIN
        )
        updatedCards.add(updated)

        _uiState.update {
            it.copy(
                selectedOption = option,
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
                    isCompleted = true,
                    durationSeconds = elapsed
                )
            }
            viewModelScope.launch {
                repository.recordCompletedSession(
                    deckId = deckId.takeIf { it > 0L },
                    deckTitle = state.deckTitle,
                    mode = TrainingMode.MULTIPLE_CHOICE,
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
                    selectedOption = null
                )
            }
        }
    }

    companion object {
        fun factory(deckId: Long, repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MultipleChoiceViewModel(deckId, repository) as T
        }
    }
}
