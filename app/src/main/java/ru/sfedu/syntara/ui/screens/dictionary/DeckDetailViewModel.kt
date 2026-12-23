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
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult

/** Immutable UI state for [DeckDetailScreen], holding deck metadata, card counts, filters, and validation errors. */
@Immutable
data class DeckDetailUiState(
    val deck: Deck? = null,
    val allCards: List<WordCard> = emptyList(),
    val allCardsCount: Int = 0,
    val learnedCount: Int = 0,
    val learningCount: Int = 0,
    val newCount: Int = 0,
    val visibleCards: List<WordCard> = emptyList(),
    val query: String = "",
    val statusFilter: LearningStatus? = null,
    val validationError: String? = null
)

/** Manages deck details, card filtering, CRUD operations, and JSON export for a single deck. */
class DeckDetailViewModel(
    private val deckId: Long,
    private val repository: SyntaraRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val statusFlow = MutableStateFlow<LearningStatus?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DeckDetailUiState> = combine(
        repository.observeDeck(deckId),
        repository.observeCardsByDeck(deckId),
        queryFlow,
        statusFlow,
        errorFlow
    ) { deck, cards, query, status, error ->
        val trimmed = query.trim()
        val filtered = cards.filter { card ->
            val matchesStatus = status == null || card.status == status
            val matchesQuery = trimmed.isEmpty() ||
                card.english.contains(trimmed, ignoreCase = true) ||
                card.russian.contains(trimmed, ignoreCase = true)
            matchesStatus && matchesQuery
        }
        DeckDetailUiState(
            deck = deck,
            allCards = cards,
            allCardsCount = cards.size,
            learnedCount = cards.count { it.status == LearningStatus.LEARNED },
            learningCount = cards.count { it.status == LearningStatus.LEARNING },
            newCount = cards.count { it.status == LearningStatus.NEW },
            visibleCards = filtered,
            query = query,
            statusFilter = status,
            validationError = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DeckDetailUiState()
    )

    /** Updates the in-deck search query used to filter visible cards. */
    fun onQueryChange(value: String) {
        queryFlow.value = value
    }

    /** Updates the optional [LearningStatus] filter applied to the deck's card list. */
    fun onStatusFilterChange(status: LearningStatus?) {
        statusFlow.value = status
    }

    /** Clears any active card form validation error message. */
    fun clearError() {
        errorFlow.value = null
    }

    /** Validates and inserts or updates a word card in the current deck, invoking [onSaved] on success. */
    fun saveCard(
        existing: WordCard?,
        english: String,
        transcription: String,
        russian: String,
        exampleEn: String,
        exampleRu: String,
        partOfSpeech: String,
        cefrLevel: String,
        onSaved: () -> Unit
    ) {
        when (val result = CardValidator.validateCard(english, russian, transcription, exampleEn, exampleRu)) {
            is ValidationResult.Invalid -> {
                errorFlow.value = result.messageRu
                return
            }
            ValidationResult.Valid -> errorFlow.value = null
        }

        viewModelScope.launch {
            val normalizedEn = english.trim().lowercase()
            val duplicate = repository.getCardsByDeckSnapshot(deckId).any { item ->
                item.id != existing?.id && item.english.trim().lowercase() == normalizedEn
            }
            if (duplicate) {
                errorFlow.value = "Такое слово уже есть в этой колоде"
                return@launch
            }
            val card = (existing ?: WordCard(
                deckId = deckId,
                english = "",
                transcription = "",
                russian = "",
                exampleEn = "",
                exampleRu = "",
                partOfSpeech = "noun",
                cefrLevel = cefrLevel
            )).copy(
                deckId = deckId,
                english = english.trim(),
                transcription = transcription.trim(),
                russian = russian.trim(),
                exampleEn = exampleEn.trim(),
                exampleRu = exampleRu.trim(),
                partOfSpeech = partOfSpeech,
                cefrLevel = cefrLevel
            )
            repository.upsertCard(card)
            onSaved()
        }
    }

    /** Permanently deletes the card with the given [cardId] from the repository. */
    fun deleteCard(cardId: Long) {
        viewModelScope.launch {
            repository.deleteCard(cardId)
        }
    }

    /** Exports the current deck to JSON and delivers the file name and payload to [onReady], or an error to [onError]. */
    fun exportDeckJson(onReady: (fileName: String, json: String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { repository.exportDeckToJson(deckId) }
                .onSuccess { (fileName, json) -> onReady(fileName, json) }
                .onFailure { err -> onError(err.message ?: "Не удалось экспортировать колоду") }
        }
    }

    /** Provides factory construction helpers for [DeckDetailViewModel]. */
    companion object {
        /** Creates a [ViewModelProvider.Factory] for [DeckDetailViewModel] scoped to [deckId]. */
        fun factory(deckId: Long, repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            /** Instantiates [DeckDetailViewModel] with the configured deck ID and repository. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                DeckDetailViewModel(deckId, repository) as T
        }
    }
}
