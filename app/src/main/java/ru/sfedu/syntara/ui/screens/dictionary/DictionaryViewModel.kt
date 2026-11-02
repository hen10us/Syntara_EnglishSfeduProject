package ru.sfedu.syntara.ui.screens.dictionary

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
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult

@Immutable
data class DictionaryUiState(
    val query: String = "",
    val selectedStatus: LearningStatus? = null,
    val decks: List<DeckWithStats> = emptyList(),
    val matchingCards: List<WordCard> = emptyList(),
    val deckTitlesById: Map<Long, String> = emptyMap(),
    val validationError: String? = null
) {
    val isWordSearchActive: Boolean
        get() = query.isNotBlank() || selectedStatus != null
}

class DictionaryViewModel(
    private val repository: SyntaraRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val statusFilterFlow = MutableStateFlow<LearningStatus?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DictionaryUiState> = combine(
        queryFlow,
        statusFilterFlow,
        repository.observeDecksWithStats(),
        repository.observeAllCards(),
        errorFlow
    ) { query, status, decks, cards, error ->
        val trimmed = query.trim()
        val filteredCards = cards.filter { card ->
            val matchesStatus = status == null || card.status == status
            val matchesQuery = trimmed.isEmpty() ||
                card.english.contains(trimmed, ignoreCase = true) ||
                card.russian.contains(trimmed, ignoreCase = true) ||
                card.exampleEn.contains(trimmed, ignoreCase = true)
            matchesStatus && matchesQuery
        }
        val filteredDecks = if (trimmed.isEmpty()) {
            decks
        } else {
            decks.filter {
                it.deck.title.contains(trimmed, ignoreCase = true) ||
                    it.deck.description.contains(trimmed, ignoreCase = true) ||
                    it.deck.levelTag.contains(trimmed, ignoreCase = true)
            }
        }
        DictionaryUiState(
            query = query,
            selectedStatus = status,
            decks = filteredDecks,
            matchingCards = filteredCards,
            deckTitlesById = decks.associate { it.deck.id to it.deck.title },
            validationError = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DictionaryUiState()
    )

    fun onQueryChange(value: String) {
        queryFlow.value = value
    }

    fun onStatusFilterChange(status: LearningStatus?) {
        statusFilterFlow.value = status
    }

    fun clearError() {
        errorFlow.value = null
    }

    fun saveDeck(
        existingDeck: Deck?,
        title: String,
        description: String,
        levelTag: String,
        iconKey: String,
        accentHex: Long,
        onSaved: () -> Unit
    ) {
        when (val result = CardValidator.validateDeck(title, description)) {
            is ValidationResult.Invalid -> {
                errorFlow.value = result.messageRu
                return
            }
            ValidationResult.Valid -> errorFlow.value = null
        }

        viewModelScope.launch {
            if (existingDeck == null) {
                repository.createDeck(
                    title = title,
                    description = description,
                    levelTag = levelTag,
                    iconKey = iconKey,
                    accentHex = accentHex
                )
            } else {
                repository.updateDeck(
                    existingDeck.copy(
                        title = title.trim(),
                        description = description.trim(),
                        levelTag = levelTag,
                        iconKey = iconKey,
                        accentHex = accentHex
                    )
                )
            }
            onSaved()
        }
    }

    fun deleteDeck(deckId: Long) {
        viewModelScope.launch {
            repository.deleteDeck(deckId)
        }
    }

    companion object {
        fun factory(repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = DictionaryViewModel(repository) as T
        }
    }
}
