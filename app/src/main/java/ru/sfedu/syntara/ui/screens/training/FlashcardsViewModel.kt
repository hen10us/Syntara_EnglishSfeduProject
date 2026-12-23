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

/** Immutable UI state for [FlashcardsScreen], tracking the active card queue, flip state, counts, and session completion. */
@Immutable
data class FlashcardsUiState(
    val isLoading: Boolean = true,
    val deckTitle: String = "Повторение",
    val cards: List<WordCard> = emptyList(),
    val currentIndex: Int = 0,
    val isFlipped: Boolean = false,
    val knownCount: Int = 0,
    val reviewAgainCount: Int = 0,
    val isCompleted: Boolean = false,
    val durationSeconds: Int = 0
) {
    val currentCard: WordCard? get() = cards.getOrNull(currentIndex)
    val progress: Float get() = if (cards.isEmpty()) 0f else currentIndex.toFloat() / cards.size.toFloat()
}

/** Manages a spaced-repetition flashcard training session and records completed results. */
class FlashcardsViewModel(
    private val deckId: Long,
    private val repository: SyntaraRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FlashcardsUiState())
    val uiState: StateFlow<FlashcardsUiState> = _uiState.asStateFlow()

    private val updatedCards = mutableListOf<WordCard>()
    private var startedAtMillis: Long = System.currentTimeMillis()

    init {
        loadSession()
    }

    /** Loads and prioritizes a fresh batch of flashcards for the configured deck or review queue. */
    fun loadSession() {
        viewModelScope.launch {
            _uiState.value = FlashcardsUiState(isLoading = true)
            updatedCards.clear()
            startedAtMillis = System.currentTimeMillis()

            val deckTitle = if (deckId > 0L) {
                repository.getDeckById(deckId)?.title ?: "Колода"
            } else {
                "Слова на повторение"
            }
            val rawCards = repository.getCardsForTraining(deckId)
            val prioritized = SpacedRepetitionEngine.prioritizeForSession(rawCards, maxCount = 12)

            _uiState.value = FlashcardsUiState(
                isLoading = false,
                deckTitle = deckTitle,
                cards = prioritized
            )
        }
    }

    /** Flips the current flashcard between its front (English) and back (translation/example) faces. */
    fun toggleFlip() {
        _uiState.update { it.copy(isFlipped = !it.isFlipped) }
    }

    /** Records the user's self-assessment for the current card, updates SM-2 progress, and advances or finishes the session. */
    fun submitAnswer(knowsWord: Boolean, markMasteredImmediately: Boolean = false) {
        val state = _uiState.value
        val card = state.currentCard ?: return
        val outcome = when {
            !knowsWord -> ReviewOutcome.AGAIN
            markMasteredImmediately -> ReviewOutcome.MASTERED
            else -> ReviewOutcome.GOOD
        }
        val updated = SpacedRepetitionEngine.applyReview(card, outcome)
        updatedCards.add(updated)

        val nextKnown = state.knownCount + if (knowsWord) 1 else 0
        val nextAgain = state.reviewAgainCount + if (knowsWord) 0 else 1
        val nextIndex = state.currentIndex + 1

        if (nextIndex >= state.cards.size) {
            val elapsed = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
            _uiState.update {
                it.copy(
                    currentIndex = nextIndex,
                    isFlipped = false,
                    knownCount = nextKnown,
                    reviewAgainCount = nextAgain,
                    isCompleted = true,
                    durationSeconds = elapsed
                )
            }
            viewModelScope.launch {
                repository.recordCompletedSession(
                    deckId = deckId.takeIf { it > 0L },
                    deckTitle = state.deckTitle,
                    mode = TrainingMode.FLASHCARDS,
                    totalQuestions = state.cards.size,
                    correctAnswers = nextKnown,
                    durationSeconds = elapsed,
                    updatedCards = updatedCards.toList()
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    currentIndex = nextIndex,
                    isFlipped = false,
                    knownCount = nextKnown,
                    reviewAgainCount = nextAgain
                )
            }
        }
    }

    /** Provides factory construction helpers for [FlashcardsViewModel]. */
    companion object {
        /** Creates a [ViewModelProvider.Factory] for [FlashcardsViewModel] scoped to [deckId]. */
        fun factory(deckId: Long, repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            /** Instantiates [FlashcardsViewModel] with the configured deck ID and repository. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                FlashcardsViewModel(deckId, repository) as T
        }
    }
}
