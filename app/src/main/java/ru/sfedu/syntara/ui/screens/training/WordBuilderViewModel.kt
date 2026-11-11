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
data class LetterTile(
    val id: Int,
    val char: Char,
    val isUsed: Boolean = false
)

@Immutable
data class WordBuilderUiState(
    val isLoading: Boolean = true,
    val deckTitle: String = "",
    val cards: List<WordCard> = emptyList(),
    val currentIndex: Int = 0,
    val targetLetters: String = "",
    val tiles: List<LetterTile> = emptyList(),
    val selectedTileIds: List<Int> = emptyList(),
    val isChecked: Boolean = false,
    val isCorrect: Boolean = false,
    val usedHint: Boolean = false,
    val correctCount: Int = 0,
    val isCompleted: Boolean = false,
    val durationSeconds: Int = 0
) {
    val currentCard: WordCard? get() = cards.getOrNull(currentIndex)
    val assembledWord: String
        get() = selectedTileIds.mapNotNull { id -> tiles.firstOrNull { it.id == id }?.char }.joinToString("")
    val progress: Float get() = if (cards.isEmpty()) 0f else currentIndex.toFloat() / cards.size.toFloat()
}

class WordBuilderViewModel(
    private val deckId: Long,
    private val repository: SyntaraRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(WordBuilderUiState())
    val uiState: StateFlow<WordBuilderUiState> = _uiState.asStateFlow()

    private val updatedCards = mutableListOf<WordCard>()
    private var startedAtMillis: Long = System.currentTimeMillis()

    init {
        loadSession()
    }

    fun loadSession() {
        viewModelScope.launch {
            _uiState.value = WordBuilderUiState(isLoading = true)
            updatedCards.clear()
            startedAtMillis = System.currentTimeMillis()

            val deckTitle = if (deckId > 0L) {
                repository.getDeckById(deckId)?.title ?: "Колода"
            } else {
                "Слова на повторение"
            }
            val raw = repository.getCardsForTraining(deckId)
                .filter { extractLetters(it.english).length in 2..14 }
            val sessionCards = SpacedRepetitionEngine.prioritizeForSession(raw, maxCount = 8)

            if (sessionCards.isEmpty()) {
                _uiState.value = WordBuilderUiState(isLoading = false, deckTitle = deckTitle)
                return@launch
            }
            _uiState.value = buildQuestionState(
                deckTitle = deckTitle,
                cards = sessionCards,
                index = 0,
                correctCount = 0
            )
        }
    }

    fun tapTile(tileId: Int) {
        val state = _uiState.value
        if (state.isChecked) return
        val tile = state.tiles.firstOrNull { it.id == tileId } ?: return
        if (tile.isUsed) return

        val updatedTiles = state.tiles.map { if (it.id == tileId) it.copy(isUsed = true) else it }
        val updatedSelected = state.selectedTileIds + tileId

        _uiState.update {
            it.copy(tiles = updatedTiles, selectedTileIds = updatedSelected)
        }

        if (updatedSelected.size == state.targetLetters.length) {
            checkAnswer()
        }
    }

    fun removeLastLetter() {
        val state = _uiState.value
        if (state.isChecked || state.selectedTileIds.isEmpty()) return
        val removedId = state.selectedTileIds.last()
        _uiState.update {
            it.copy(
                selectedTileIds = it.selectedTileIds.dropLast(1),
                tiles = it.tiles.map { tile -> if (tile.id == removedId) tile.copy(isUsed = false) else tile }
            )
        }
    }

    fun clearSelection() {
        val state = _uiState.value
        if (state.isChecked) return
        _uiState.update {
            it.copy(
                selectedTileIds = emptyList(),
                tiles = it.tiles.map { tile -> tile.copy(isUsed = false) }
            )
        }
    }

    fun useHint() {
        val state = _uiState.value
        if (state.isChecked) return
        val nextPos = state.selectedTileIds.size
        if (nextPos >= state.targetLetters.length) return

        // Reset wrong prefix if needed
        val currentAssembled = state.assembledWord
        val expectedPrefix = state.targetLetters.take(currentAssembled.length)
        if (currentAssembled != expectedPrefix) {
            clearSelection()
            val firstChar = state.targetLetters.first()
            val match = _uiState.value.tiles.firstOrNull { !it.isUsed && it.char == firstChar } ?: return
            _uiState.update { it.copy(usedHint = true) }
            tapTile(match.id)
            return
        }

        val neededChar = state.targetLetters[nextPos]
        val matchingTile = state.tiles.firstOrNull { !it.isUsed && it.char == neededChar } ?: return
        _uiState.update { it.copy(usedHint = true) }
        tapTile(matchingTile.id)
    }

    fun checkAnswer() {
        val state = _uiState.value
        if (state.isChecked) return
        val card = state.currentCard ?: return
        val assembled = state.assembledWord
        val isCorrect = assembled.equals(state.targetLetters, ignoreCase = true)

        val updated = SpacedRepetitionEngine.applyReview(
            card = card,
            outcome = if (isCorrect && !state.usedHint) ReviewOutcome.GOOD else ReviewOutcome.AGAIN
        )
        updatedCards.add(updated)

        _uiState.update {
            it.copy(
                isChecked = true,
                isCorrect = isCorrect,
                correctCount = it.correctCount + if (isCorrect) 1 else 0
            )
        }
    }

    fun nextWord() {
        val state = _uiState.value
        if (!state.isChecked) return
        val nextIndex = state.currentIndex + 1

        if (nextIndex >= state.cards.size) {
            val elapsed = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(1)
            _uiState.update {
                it.copy(
                    currentIndex = nextIndex,
                    isCompleted = true,
                    durationSeconds = elapsed
                )
            }
            viewModelScope.launch {
                repository.recordCompletedSession(
                    deckId = deckId.takeIf { it > 0L },
                    deckTitle = state.deckTitle,
                    mode = TrainingMode.WORD_BUILDER,
                    totalQuestions = state.cards.size,
                    correctAnswers = state.correctCount,
                    durationSeconds = elapsed,
                    updatedCards = updatedCards.toList()
                )
            }
        } else {
            _uiState.value = buildQuestionState(
                deckTitle = state.deckTitle,
                cards = state.cards,
                index = nextIndex,
                correctCount = state.correctCount
            )
        }
    }

    private fun buildQuestionState(
        deckTitle: String,
        cards: List<WordCard>,
        index: Int,
        correctCount: Int
    ): WordBuilderUiState {
        val card = cards[index]
        val cleanTarget = extractLetters(card.english)
        var shuffled = cleanTarget.toList().shuffled()
        if (shuffled.joinToString("") == cleanTarget && cleanTarget.length > 2) {
            shuffled = shuffled.reversed()
        }
        val tiles = shuffled.mapIndexed { idx, c -> LetterTile(id = idx, char = c) }
        return WordBuilderUiState(
            isLoading = false,
            deckTitle = deckTitle,
            cards = cards,
            currentIndex = index,
            targetLetters = cleanTarget,
            tiles = tiles,
            correctCount = correctCount
        )
    }

    private fun extractLetters(word: String): String =
        word.lowercase().filter { it in 'a'..'z' }

    companion object {
        fun factory(deckId: Long, repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WordBuilderViewModel(deckId, repository) as T
        }
    }
}
