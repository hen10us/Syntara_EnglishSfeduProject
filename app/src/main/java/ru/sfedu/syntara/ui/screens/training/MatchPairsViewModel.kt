package ru.sfedu.syntara.ui.screens.training

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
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

/** Represents a single selectable word or translation tile linked to a [WordCard] by [cardId]. */
@Immutable
data class MatchItem(
    val cardId: Long,
    val text: String
)

/** Immutable UI state for [MatchPairsScreen], tracking shuffled columns, selections, matched pairs, and mistakes. */
@Immutable
data class MatchPairsUiState(
    val isLoading: Boolean = true,
    val deckTitle: String = "",
    val leftEnglish: List<MatchItem> = emptyList(),
    val rightRussian: List<MatchItem> = emptyList(),
    val selectedLeftId: Long? = null,
    val selectedRightId: Long? = null,
    val matchedIds: Set<Long> = emptySet(),
    val mismatchPair: Pair<Long, Long>? = null,
    val mistakes: Int = 0,
    val totalPairs: Int = 0,
    val isCompleted: Boolean = false,
    val durationSeconds: Int = 0
)

/** Manages a pair-matching training round, evaluating tile selections and recording spaced-repetition results. */
class MatchPairsViewModel(
    private val deckId: Long,
    private val repository: SyntaraRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MatchPairsUiState())
    val uiState: StateFlow<MatchPairsUiState> = _uiState.asStateFlow()

    private var roundCards: List<WordCard> = emptyList()
    private val mistakeCardIds = mutableSetOf<Long>()
    private var startedAtMillis: Long = System.currentTimeMillis()

    init {
        loadSession()
    }

    /** Loads up to six distinct word-translation pairs and shuffles both columns for a new round. */
    fun loadSession() {
        viewModelScope.launch {
            _uiState.value = MatchPairsUiState(isLoading = true)
            mistakeCardIds.clear()
            startedAtMillis = System.currentTimeMillis()

            val deckTitle = if (deckId > 0L) {
                repository.getDeckById(deckId)?.title ?: "Колода"
            } else {
                "Слова на повторение"
            }
            val seenEnglish = HashSet<String>()
            val seenRussian = HashSet<String>()
            val distinctCandidates = repository.getCardsForTraining(deckId).filter { card ->
                val enKey = card.english.trim().lowercase()
                val ruKey = card.russian.trim().lowercase()
                enKey.isNotEmpty() && ruKey.isNotEmpty() && seenEnglish.add(enKey) && seenRussian.add(ruKey)
            }
            roundCards = SpacedRepetitionEngine.prioritizeForSession(
                distinctCandidates,
                maxCount = 6
            )

            _uiState.value = MatchPairsUiState(
                isLoading = false,
                deckTitle = deckTitle,
                leftEnglish = roundCards.map { MatchItem(it.id, it.english) }.shuffled(),
                rightRussian = roundCards.map { MatchItem(it.id, it.russian) }.shuffled(),
                totalPairs = roundCards.size
            )
        }
    }

    /** Toggles selection of an English tile in the left column and evaluates a match if a right tile is also selected. */
    fun selectLeft(cardId: Long) {
        val state = _uiState.value
        if (cardId in state.matchedIds || state.mismatchPair != null) return
        val nextLeft = if (state.selectedLeftId == cardId) null else cardId
        _uiState.update { it.copy(selectedLeftId = nextLeft) }
        evaluatePair()
    }

    /** Toggles selection of a Russian tile in the right column and evaluates a match if a left tile is also selected. */
    fun selectRight(cardId: Long) {
        val state = _uiState.value
        if (cardId in state.matchedIds || state.mismatchPair != null) return
        val nextRight = if (state.selectedRightId == cardId) null else cardId
        _uiState.update { it.copy(selectedRightId = nextRight) }
        evaluatePair()
    }

    private fun evaluatePair() {
        val state = _uiState.value
        val leftId = state.selectedLeftId ?: return
        val rightId = state.selectedRightId ?: return

        if (leftId == rightId) {
            val nextMatched = state.matchedIds + leftId
            val completed = nextMatched.size == state.totalPairs && state.totalPairs > 0
            val elapsed = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(1)

            _uiState.update {
                it.copy(
                    selectedLeftId = null,
                    selectedRightId = null,
                    matchedIds = nextMatched,
                    isCompleted = completed,
                    durationSeconds = if (completed) elapsed else 0
                )
            }

            if (completed) {
                val updatedCards = roundCards.map { card ->
                    val outcome = if (card.id in mistakeCardIds) ReviewOutcome.AGAIN else ReviewOutcome.GOOD
                    SpacedRepetitionEngine.applyReview(card, outcome)
                }
                val cleanCorrect = (roundCards.size - mistakeCardIds.size).coerceAtLeast(0)
                viewModelScope.launch {
                    repository.recordCompletedSession(
                        deckId = deckId.takeIf { it > 0L },
                        deckTitle = state.deckTitle,
                        mode = TrainingMode.MATCH_PAIRS,
                        totalQuestions = roundCards.size,
                        correctAnswers = cleanCorrect,
                        durationSeconds = elapsed,
                        updatedCards = updatedCards
                    )
                }
            }
        } else {
            mistakeCardIds.add(leftId)
            mistakeCardIds.add(rightId)
            _uiState.update {
                it.copy(
                    mismatchPair = leftId to rightId,
                    mistakes = it.mistakes + 1
                )
            }
            viewModelScope.launch {
                delay(550L)
                _uiState.update {
                    it.copy(
                        selectedLeftId = null,
                        selectedRightId = null,
                        mismatchPair = null
                    )
                }
            }
        }
    }

    /** Provides factory construction helpers for [MatchPairsViewModel]. */
    companion object {
        /** Creates a [ViewModelProvider.Factory] for [MatchPairsViewModel] scoped to [deckId]. */
        fun factory(deckId: Long, repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            /** Instantiates [MatchPairsViewModel] with the configured deck ID and repository. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MatchPairsViewModel(deckId, repository) as T
        }
    }
}
