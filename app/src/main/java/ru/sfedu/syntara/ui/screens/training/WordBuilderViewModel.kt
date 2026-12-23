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
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.engine.ReviewOutcome
import ru.sfedu.syntara.domain.engine.SpacedRepetitionEngine
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.WordCard

/** Difficulty presets controlling scaffolding and decoy letters in [WordBuilderScreen]. */
enum class WordBuilderDifficulty(val titleRu: String, val hintRu: String) {
    EASY("Лёгкий", "1-я буква открыта"),
    NORMAL("Стандарт", "Точный набор букв"),
    HARD("Сложный", "+ лишние буквы")
}

/** Represents an individual selectable letter tile and whether it is currently placed in the word. */
@Immutable
data class LetterTile(
    val id: Int,
    val char: Char,
    val isUsed: Boolean = false
)

/** Immutable UI state for [WordBuilderScreen], tracking CEFR/difficulty settings, letter tiles, assembled input, and results. */
@Immutable
data class WordBuilderUiState(
    val isLoading: Boolean = true,
    val deckTitle: String = "",
    val userLevel: CefrLevel = CefrLevel.A2,
    val selectedLevelFilter: CefrLevel? = null,
    val difficulty: WordBuilderDifficulty = WordBuilderDifficulty.NORMAL,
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

/** Manages adaptive word-building sessions, tile placement, hint assistance, answer checking, and session persistence. */
class WordBuilderViewModel(
    private val deckId: Long,
    private val repository: SyntaraRepository,
    private val preferences: UserPreferencesStore
) : ViewModel() {

    private val initialUserLevel = preferences.userLevel.value
    private val initialDifficulty = when (initialUserLevel) {
        CefrLevel.A1 -> WordBuilderDifficulty.EASY
        CefrLevel.A2, CefrLevel.B1 -> WordBuilderDifficulty.NORMAL
        CefrLevel.B2, CefrLevel.C1 -> WordBuilderDifficulty.HARD
    }

    private val _uiState = MutableStateFlow(
        WordBuilderUiState(
            userLevel = initialUserLevel,
            selectedLevelFilter = if (deckId <= 0L) initialUserLevel else null,
            difficulty = initialDifficulty
        )
    )
    val uiState: StateFlow<WordBuilderUiState> = _uiState.asStateFlow()

    private val updatedCards = mutableListOf<WordCard>()
    private var startedAtMillis: Long = System.currentTimeMillis()

    init {
        loadSession()
    }

    /** Updates the optional CEFR [level] filter and reloads the word-building session. */
    fun selectLevelFilter(level: CefrLevel?) {
        _uiState.update { it.copy(selectedLevelFilter = level) }
        loadSession()
    }

    /** Switches the word-building [difficulty] preset and reloads the session. */
    fun selectDifficulty(difficulty: WordBuilderDifficulty) {
        _uiState.update { it.copy(difficulty = difficulty) }
        loadSession()
    }

    /** Loads eligible words matching the active deck, CEFR filter, and difficulty, then prepares the first puzzle. */
    fun loadSession() {
        viewModelScope.launch {
            val currentFilter = _uiState.value.selectedLevelFilter
            val currentDifficulty = _uiState.value.difficulty
            val currentUserLevel = preferences.userLevel.value

            _uiState.update {
                it.copy(
                    isLoading = true,
                    userLevel = currentUserLevel,
                    isCompleted = false
                )
            }
            updatedCards.clear()
            startedAtMillis = System.currentTimeMillis()

            val deckTitle = if (deckId > 0L) {
                repository.getDeckById(deckId)?.title ?: "Колода"
            } else {
                currentFilter?.let { "Уровень ${it.code}" } ?: "Все уровни"
            }

            val allEligible = (if (deckId > 0L) {
                repository.getCardsForTraining(deckId)
            } else {
                repository.getAllCardsSnapshot()
            }).filter { extractLetters(it.english).length in 2..14 }

            val filtered = if (currentFilter != null) {
                val exact = allEligible.filter { CefrLevel.fromCode(it.cefrLevel) == currentFilter }
                if (exact.isNotEmpty()) exact else {
                    // Fallback to nearest CEFR levels so user never hits an empty screen unnecessarily
                    allEligible.sortedBy {
                        kotlin.math.abs(CefrLevel.fromCode(it.cefrLevel).order - currentFilter.order)
                    }
                }
            } else {
                // Adapt ordering toward user's CEFR level
                allEligible.sortedBy {
                    kotlin.math.abs(CefrLevel.fromCode(it.cefrLevel).order - currentUserLevel.order)
                }
            }

            val sessionCards = SpacedRepetitionEngine.prioritizeForSession(filtered, maxCount = 8)

            if (sessionCards.isEmpty()) {
                _uiState.value = WordBuilderUiState(
                    isLoading = false,
                    deckTitle = deckTitle,
                    userLevel = currentUserLevel,
                    selectedLevelFilter = currentFilter,
                    difficulty = currentDifficulty
                )
                return@launch
            }

            _uiState.value = buildQuestionState(
                deckTitle = deckTitle,
                userLevel = currentUserLevel,
                levelFilter = currentFilter,
                difficulty = currentDifficulty,
                cards = sessionCards,
                index = 0,
                correctCount = 0
            )
        }
    }

    /** Places the unused letter tile with [tileId] into the next slot and auto-checks the answer when full. */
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

    /** Removes the most recently placed letter tile and returns it to the available pool. */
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

    /** Clears all currently placed letter tiles for the active word. */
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

    /** Fills the next expected letter (resetting first if the current prefix is wrong) and marks the word as hint-assisted. */
    fun useHint() {
        val state = _uiState.value
        if (state.isChecked) return
        val nextPos = state.selectedTileIds.size
        if (nextPos >= state.targetLetters.length) return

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

    /** Compares the assembled letters against the target word, records the SM-2 review, and updates check state. */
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

    /** Advances to the next word puzzle or completes and persists the finished training session. */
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
                userLevel = state.userLevel,
                levelFilter = state.selectedLevelFilter,
                difficulty = state.difficulty,
                cards = state.cards,
                index = nextIndex,
                correctCount = state.correctCount
            )
        }
    }

    private fun buildQuestionState(
        deckTitle: String,
        userLevel: CefrLevel,
        levelFilter: CefrLevel?,
        difficulty: WordBuilderDifficulty,
        cards: List<WordCard>,
        index: Int,
        correctCount: Int
    ): WordBuilderUiState {
        val card = cards[index]
        val cleanTarget = extractLetters(card.english)

        val extraDecoys = if (difficulty == WordBuilderDifficulty.HARD) {
            val pool = "etaoinshrdlcumwfgypbvk".filter { it !in cleanTarget }
            pool.toList().shuffled().take(if (cleanTarget.length >= 7) 3 else 2)
        } else {
            emptyList()
        }

        var shuffled = (cleanTarget.toList() + extraDecoys).shuffled()
        if (shuffled.joinToString("") == cleanTarget && cleanTarget.length > 2) {
            shuffled = shuffled.reversed()
        }
        val baseTiles = shuffled.mapIndexed { idx, c -> LetterTile(id = idx, char = c) }

        // On EASY mode, auto-place the first letter as a scaffold
        val (tiles, selectedIds) = if (difficulty == WordBuilderDifficulty.EASY && cleanTarget.length >= 3) {
            val firstTile = baseTiles.firstOrNull { it.char == cleanTarget.first() }
            if (firstTile != null) {
                baseTiles.map { if (it.id == firstTile.id) it.copy(isUsed = true) else it } to listOf(firstTile.id)
            } else baseTiles to emptyList()
        } else {
            baseTiles to emptyList()
        }

        return WordBuilderUiState(
            isLoading = false,
            deckTitle = deckTitle,
            userLevel = userLevel,
            selectedLevelFilter = levelFilter,
            difficulty = difficulty,
            cards = cards,
            currentIndex = index,
            targetLetters = cleanTarget,
            tiles = tiles,
            selectedTileIds = selectedIds,
            correctCount = correctCount
        )
    }

    private fun extractLetters(word: String): String =
        word.lowercase().filter { it in 'a'..'z' }

    /** Provides factory construction helpers for [WordBuilderViewModel]. */
    companion object {
        /** Creates a [ViewModelProvider.Factory] for [WordBuilderViewModel] scoped to [deckId]. */
        fun factory(
            deckId: Long,
            repository: SyntaraRepository,
            preferences: UserPreferencesStore
        ) = object : ViewModelProvider.Factory {
            /** Instantiates [WordBuilderViewModel] with the configured deck ID, repository, and preferences store. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WordBuilderViewModel(deckId, repository, preferences) as T
        }
    }
}
