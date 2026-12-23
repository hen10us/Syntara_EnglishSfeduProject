package ru.sfedu.syntara.ui.screens.training

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.TrainingMode

/** Immutable UI state for [TrainingDeckPickerScreen], holding available decks, CEFR filter, selection, and eligibility threshold. */
@Immutable
data class TrainingDeckPickerUiState(
    val isLoading: Boolean = true,
    val mode: TrainingMode = TrainingMode.FLASHCARDS,
    val allDecks: List<DeckWithStats> = emptyList(),
    val visibleDecks: List<DeckWithStats> = emptyList(),
    val selectedLevelFilter: String? = null,
    val selectedDeckId: Long? = null,
    val minRequiredCards: Int = 1
) {
    val selectedDeck: DeckWithStats?
        get() = visibleDecks.firstOrNull { it.deck.id == selectedDeckId }

    val canStart: Boolean
        get() = selectedDeck != null && selectedDeck!!.totalCards >= minRequiredCards
}

/** Manages deck observation, CEFR filtering, and eligible deck selection for a specific [TrainingMode]. */
class TrainingDeckPickerViewModel(
    private val mode: TrainingMode,
    private val repository: SyntaraRepository
) : ViewModel() {

    private val levelFilter = MutableStateFlow<String?>(null)
    private val userSelectedDeckId = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    val uiState: StateFlow<TrainingDeckPickerUiState> = combine(
        repository.observeDecksWithStats(),
        levelFilter,
        userSelectedDeckId
    ) { allDecks, currentFilter, preferredDeckId ->
        val visibleDecks = filterDecksByLevel(allDecks, currentFilter)
        val resolvedSelectedId = resolveSelectedDeckId(
            visibleDecks = visibleDecks,
            currentSelectedId = preferredDeckId,
            mode = mode
        )
        TrainingDeckPickerUiState(
            isLoading = false,
            mode = mode,
            allDecks = allDecks,
            visibleDecks = visibleDecks,
            selectedLevelFilter = currentFilter,
            selectedDeckId = resolvedSelectedId,
            minRequiredCards = minRequiredCardsForMode(mode)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TrainingDeckPickerUiState(
            mode = mode,
            minRequiredCards = minRequiredCardsForMode(mode)
        )
    )

    /** Toggles or clears the active CEFR [level] filter for the visible deck list. */
    fun selectLevelFilter(level: String?) {
        val normalized = level?.trim()?.takeIf { it.isNotEmpty() }
        levelFilter.value = if (levelFilter.value.equals(normalized, ignoreCase = true)) {
            null
        } else {
            normalized
        }
    }

    /** Selects the deck with [deckId] if it is currently visible and meets the mode's minimum card requirement. */
    fun selectDeck(deckId: Long) {
        val target = uiState.value.visibleDecks.firstOrNull { it.deck.id == deckId } ?: return
        if (isDeckEligible(target, mode)) {
            userSelectedDeckId.value = deckId
        }
    }

    /** Provides deck eligibility helpers, filtering utilities, and factory construction for [TrainingDeckPickerViewModel]. */
    companion object {
        /** Returns the minimum number of cards a deck must contain to start the given training [mode]. */
        fun minRequiredCardsForMode(mode: TrainingMode): Int = when (mode) {
            TrainingMode.MATCH_PAIRS -> 2
            else -> 1
        }

        /** Returns true if [deckStats] has enough cards to run the specified training [mode]. */
        fun isDeckEligible(deckStats: DeckWithStats, mode: TrainingMode): Boolean =
            deckStats.totalCards >= minRequiredCardsForMode(mode)

        /** Filters [decks] to those whose level tag matches [levelFilter], or returns all decks when the filter is blank. */
        fun filterDecksByLevel(
            decks: List<DeckWithStats>,
            levelFilter: String?
        ): List<DeckWithStats> {
            val clean = levelFilter?.trim()?.uppercase()
            if (clean.isNullOrEmpty()) return decks
            return decks.filter { it.deck.levelTag.uppercase().contains(clean) }
        }

        /** Resolves the active deck ID, keeping [currentSelectedId] if still eligible or falling back to the first eligible deck. */
        fun resolveSelectedDeckId(
            visibleDecks: List<DeckWithStats>,
            currentSelectedId: Long?,
            mode: TrainingMode
        ): Long? {
            if (currentSelectedId != null &&
                visibleDecks.any { it.deck.id == currentSelectedId && isDeckEligible(it, mode) }
            ) {
                return currentSelectedId
            }
            return visibleDecks.firstOrNull { isDeckEligible(it, mode) }?.deck?.id
        }

        /** Creates a [ViewModelProvider.Factory] for [TrainingDeckPickerViewModel] configured for [mode]. */
        fun factory(
            mode: TrainingMode,
            repository: SyntaraRepository
        ) = object : ViewModelProvider.Factory {
            /** Instantiates [TrainingDeckPickerViewModel] with the configured training mode and repository. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                TrainingDeckPickerViewModel(mode, repository) as T
        }
    }
}
