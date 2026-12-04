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
    val validationError: String? = null,
    val isImportingPack: Boolean = false,
    val packStatusMessage: String? = null,
    val packStatusIsError: Boolean = false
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
    private val packStateFlow = MutableStateFlow(Triple(false, null as String?, false))

    val uiState: StateFlow<DictionaryUiState> = combine(
        queryFlow,
        statusFilterFlow,
        repository.observeDecksWithStats(),
        repository.observeAllCards(),
        combine(errorFlow, packStateFlow) { err, pack -> err to pack }
    ) { query, status, decks, cards, (error, packTriple) ->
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
            validationError = error,
            isImportingPack = packTriple.first,
            packStatusMessage = packTriple.second,
            packStatusIsError = packTriple.third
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

    fun clearPackStatus() {
        packStateFlow.value = Triple(false, null, false)
    }

    fun importFromJson(jsonText: String) {
        viewModelScope.launch {
            packStateFlow.value = Triple(true, null, false)
            runCatching { repository.importPackFromJson(jsonText) }
                .onSuccess { summary ->
                    packStateFlow.value = Triple(
                        false,
                        "Импортировано: ${summary.decksImported} колод, ${summary.cardsImported} слов, ${summary.grammarTopicsImported} правил",
                        false
                    )
                }
                .onFailure { err ->
                    packStateFlow.value = Triple(
                        false,
                        err.message ?: "Не удалось прочитать JSON-пакет",
                        true
                    )
                }
        }
    }

    fun downloadPackFromUrl(url: String) {
        if (url.isBlank()) {
            packStateFlow.value = Triple(false, "Введите HTTPS-ссылку на JSON-пакет", true)
            return
        }
        viewModelScope.launch {
            packStateFlow.value = Triple(true, null, false)
            runCatching { repository.downloadAndImportPackFromUrl(url) }
                .onSuccess { summary ->
                    packStateFlow.value = Triple(
                        false,
                        "Скачано и добавлено: ${summary.decksImported} колод, ${summary.cardsImported} слов, ${summary.grammarTopicsImported} правил",
                        false
                    )
                }
                .onFailure { err ->
                    packStateFlow.value = Triple(
                        false,
                        err.message ?: "Ошибка загрузки пакета по HTTPS",
                        true
                    )
                }
        }
    }

    fun exportDeckJson(deckId: Long, onReady: (fileName: String, json: String) -> Unit) {
        viewModelScope.launch {
            runCatching { repository.exportDeckToJson(deckId) }
                .onSuccess { (fileName, json) ->
                    onReady(fileName, json)
                }
                .onFailure { err ->
                    packStateFlow.value = Triple(
                        false,
                        err.message ?: "Не удалось экспортировать колоду",
                        true
                    )
                }
        }
    }

    fun notifyExportSuccess(fileName: String) {
        packStateFlow.value = Triple(false, "Колода сохранена в файл $fileName", false)
    }

    fun notifyExportError(message: String) {
        packStateFlow.value = Triple(false, message, true)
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
