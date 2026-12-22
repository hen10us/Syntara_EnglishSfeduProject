package ru.sfedu.syntara.ui.screens.dictionary

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.sfedu.syntara.data.ai.AiDeckGenerator
import ru.sfedu.syntara.data.ai.AiDeckRequest
import ru.sfedu.syntara.data.ai.AiGeneratedDeckResult
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.DecodedShareLink
import ru.sfedu.syntara.data.content.MultiPartCollectSnapshot
import ru.sfedu.syntara.data.content.MultiPartShareAssembler
import ru.sfedu.syntara.data.content.ParsedContentPack
import ru.sfedu.syntara.data.content.RemoteCatalog
import ru.sfedu.syntara.data.content.RemotePackItem
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.model.AiProvider
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.SpeechAccent
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.domain.validation.CardValidator
import ru.sfedu.syntara.domain.validation.ValidationResult

@Immutable
data class HubUiState(
    val isLoadingCatalog: Boolean = false,
    val catalog: RemoteCatalog? = null,
    val isCatalogOfflineFallback: Boolean = false,
    val catalogError: String? = null,
    val installingPackId: String? = null,
    val installedPackVersions: Map<String, Int> = emptyMap(),
    val isGeneratingAi: Boolean = false,
    val aiError: String? = null,
    val aiPreview: AiGeneratedDeckResult? = null,
    val aiProvider: AiProvider = AiProvider.FREE_AUTO,
    val hasAiApiKey: Boolean = false,
    val pendingShareImport: ParsedContentPack? = null,
    val pendingMultiPart: MultiPartCollectSnapshot? = null
)

@Immutable
data class DictionaryUiState(
    val query: String = "",
    val selectedStatus: LearningStatus? = null,
    val decks: List<DeckWithStats> = emptyList(),
    val allCards: List<WordCard> = emptyList(),
    val matchingCards: List<WordCard> = emptyList(),
    val deckTitlesById: Map<Long, String> = emptyMap(),
    val speechAccent: SpeechAccent = SpeechAccent.US,
    val validationError: String? = null,
    val isImportingPack: Boolean = false,
    val packStatusMessage: String? = null,
    val packStatusIsError: Boolean = false,
    val hub: HubUiState = HubUiState()
) {
    val isWordSearchActive: Boolean
        get() = query.isNotBlank() || selectedStatus != null
}

class DictionaryViewModel(
    private val repository: SyntaraRepository,
    private val preferences: UserPreferencesStore
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val statusFilterFlow = MutableStateFlow<LearningStatus?>(null)
    private val errorFlow = MutableStateFlow<String?>(null)
    private val packStateFlow = MutableStateFlow(Triple(false, null as String?, false))
    private val multiPartAssembler = MultiPartShareAssembler()
    private val hubStateFlow = MutableStateFlow(
        HubUiState(
            installedPackVersions = preferences.installedRemotePacks.value,
            aiProvider = preferences.aiProvider.value,
            hasAiApiKey = preferences.aiApiKey.value.isNotBlank()
        )
    )

    val uiState: StateFlow<DictionaryUiState> = combine(
        combine(queryFlow, statusFilterFlow) { q, s -> q to s },
        repository.observeDecksWithStats(),
        repository.observeAllCards(),
        combine(errorFlow, packStateFlow) { err, pack -> err to pack },
        combine(hubStateFlow, preferences.installedRemotePacks, preferences.speechAccent, preferences.aiProvider, preferences.aiApiKey) { hub, installed, accent, provider, key ->
            Triple(
                hub.copy(
                    installedPackVersions = installed,
                    aiProvider = provider,
                    hasAiApiKey = key.isNotBlank()
                ),
                accent,
                installed
            )
        }
    ) { (query, status), decks, cards, (error, packTriple), (hub, accent, _) ->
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
            allCards = cards,
            matchingCards = filteredCards,
            deckTitlesById = decks.associate { it.deck.id to it.deck.title },
            speechAccent = accent,
            validationError = error,
            isImportingPack = packTriple.first,
            packStatusMessage = packTriple.second,
            packStatusIsError = packTriple.third,
            hub = hub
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

    fun loadRemoteCatalog(forceRefresh: Boolean = false) {
        val current = hubStateFlow.value
        if (current.isLoadingCatalog) return
        if (!forceRefresh && current.catalog != null && !current.isCatalogOfflineFallback) return

        viewModelScope.launch {
            hubStateFlow.value = hubStateFlow.value.copy(
                isLoadingCatalog = true,
                catalogError = null
            )
            runCatching { repository.fetchRemoteCatalog() }
                .onSuccess { (catalog, isFallback) ->
                    hubStateFlow.value = hubStateFlow.value.copy(
                        isLoadingCatalog = false,
                        catalog = catalog,
                        isCatalogOfflineFallback = isFallback,
                        catalogError = if (isFallback) {
                            "Нет связи с GitHub — показан встроенный список паков"
                        } else null
                    )
                }
                .onFailure { err ->
                    hubStateFlow.value = hubStateFlow.value.copy(
                        isLoadingCatalog = false,
                        catalogError = err.message ?: "Не удалось загрузить каталог"
                    )
                }
        }
    }

    fun installRemotePack(item: RemotePackItem) {
        if (hubStateFlow.value.installingPackId != null) return
        viewModelScope.launch {
            hubStateFlow.value = hubStateFlow.value.copy(installingPackId = item.id)
            packStateFlow.value = Triple(true, null, false)
            runCatching { repository.downloadAndInstallRemotePack(item) }
                .onSuccess { summary ->
                    hubStateFlow.value = hubStateFlow.value.copy(installingPackId = null)
                    val details = buildList {
                        if (summary.cardsImported > 0) add("${summary.cardsImported} слов")
                        if (summary.grammarTopicsImported > 0) add("${summary.grammarTopicsImported} правил")
                    }.joinToString(", ").ifEmpty { "без новых записей (уже добавлено)" }
                    packStateFlow.value = Triple(false, "Пак «${item.title}» установлен: $details", false)
                }
                .onFailure { err ->
                    hubStateFlow.value = hubStateFlow.value.copy(installingPackId = null)
                    packStateFlow.value = Triple(
                        false,
                        err.message ?: "Ошибка загрузки пака «${item.title}»",
                        true
                    )
                }
        }
    }

    fun selectAiProvider(provider: AiProvider) {
        preferences.setAiProvider(provider)
        hubStateFlow.value = hubStateFlow.value.copy(
            aiProvider = provider,
            aiError = null
        )
    }

    fun saveUserAiKey(key: String) {
        preferences.setAiApiKey(key)
        hubStateFlow.value = hubStateFlow.value.copy(
            hasAiApiKey = key.trim().isNotEmpty(),
            aiError = null
        )
    }

    fun generateDeckWithAi(topic: String, level: CefrLevel, cardCount: Int) {
        val provider = preferences.aiProvider.value
        val apiKey = preferences.aiApiKey.value.trim()
        if (provider.requiresKey && apiKey.isEmpty()) {
            hubStateFlow.value = hubStateFlow.value.copy(
                aiError = "Укажите API-ключ для «${provider.titleRu}» или переключитесь на бесплатный режим без ключа"
            )
            return
        }
        viewModelScope.launch {
            hubStateFlow.value = hubStateFlow.value.copy(
                isGeneratingAi = true,
                aiError = null,
                aiPreview = null
            )
            runCatching {
                withContext(Dispatchers.IO) {
                    AiDeckGenerator.generateDeckPack(
                        request = AiDeckRequest(
                            topic = topic,
                            level = level,
                            cardCount = cardCount,
                            provider = provider
                        ),
                        apiKey = apiKey
                    )
                }
            }.onSuccess { result ->
                hubStateFlow.value = hubStateFlow.value.copy(
                    isGeneratingAi = false,
                    aiPreview = result,
                    aiError = null
                )
            }.onFailure { err ->
                hubStateFlow.value = hubStateFlow.value.copy(
                    isGeneratingAi = false,
                    aiError = err.message ?: "Ошибка генерации колоды"
                )
            }
        }
    }

    fun confirmSaveAiDeck(onSaved: () -> Unit = {}) {
        val preview = hubStateFlow.value.aiPreview ?: return
        viewModelScope.launch {
            packStateFlow.value = Triple(true, null, false)
            runCatching { repository.importParsedPack(preview.pack) }
                .onSuccess { summary ->
                    hubStateFlow.value = hubStateFlow.value.copy(aiPreview = null, aiError = null)
                    packStateFlow.value = Triple(
                        false,
                        "ИИ-колода сохранена: ${summary.cardsImported} новых карточек",
                        false
                    )
                    onSaved()
                }
                .onFailure { err ->
                    packStateFlow.value = Triple(
                        false,
                        err.message ?: "Не удалось сохранить сгенерированную колоду",
                        true
                    )
                }
        }
    }

    fun clearAiPreview() {
        hubStateFlow.value = hubStateFlow.value.copy(aiPreview = null, aiError = null)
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

    fun handleShareOrHttpsLink(rawLink: String) {
        val extracted = DeckShareCodec.extractShareLink(rawLink) ?: rawLink.trim()
        if (extracted.isEmpty()) {
            packStateFlow.value = Triple(false, "Вставьте ссылку syntara:// или https://", true)
            return
        }
        if (extracted.startsWith("syntara://", ignoreCase = true)) {
            runCatching { DeckShareCodec.decodeDeepLink(extracted) }
                .onSuccess { decoded ->
                    when (decoded) {
                        is DecodedShareLink.InlinePack -> {
                            multiPartAssembler.reset()
                            hubStateFlow.value = hubStateFlow.value.copy(
                                pendingShareImport = decoded.pack,
                                pendingMultiPart = null
                            )
                        }
                        is DecodedShareLink.PartialPack -> {
                            val snapshot = multiPartAssembler.accept(decoded)
                            hubStateFlow.value = hubStateFlow.value.copy(
                                pendingShareImport = snapshot.mergedPack,
                                pendingMultiPart = snapshot
                            )
                        }
                        is DecodedShareLink.RemotePackUrl -> {
                            downloadPackFromUrl(decoded.url)
                        }
                    }
                }
                .onFailure { err ->
                    packStateFlow.value = Triple(
                        false,
                        err.message ?: "Некорректная ссылка или QR-код syntara://",
                        true
                    )
                }
        } else {
            downloadPackFromUrl(extracted)
        }
    }

    fun confirmPendingShareImport(onImported: () -> Unit = {}) {
        val pack = hubStateFlow.value.pendingShareImport ?: return
        multiPartAssembler.reset()
        hubStateFlow.value = hubStateFlow.value.copy(
            pendingShareImport = null,
            pendingMultiPart = null
        )
        viewModelScope.launch {
            packStateFlow.value = Triple(true, null, false)
            runCatching { repository.importParsedPack(pack) }
                .onSuccess { summary ->
                    packStateFlow.value = Triple(
                        false,
                        "Импортировано из QR/ссылки: ${summary.decksImported} колод, ${summary.cardsImported} слов",
                        false
                    )
                    onImported()
                }
                .onFailure { err ->
                    packStateFlow.value = Triple(
                        false,
                        err.message ?: "Ошибка импорта колоды",
                        true
                    )
                }
        }
    }

    fun dismissPendingShareImport() {
        val currentMulti = hubStateFlow.value.pendingMultiPart
        if (currentMulti != null && !currentMulti.isComplete) {
            hubStateFlow.value = hubStateFlow.value.copy(pendingShareImport = null)
            packStateFlow.value = Triple(
                false,
                "Собрано частей: ${currentMulti.receivedParts.size}/${currentMulti.totalParts}. Загрузите следующую часть QR.",
                false
            )
        } else {
            multiPartAssembler.reset()
            hubStateFlow.value = hubStateFlow.value.copy(
                pendingShareImport = null,
                pendingMultiPart = null
            )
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
        fun factory(
            repository: SyntaraRepository,
            preferences: UserPreferencesStore
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                DictionaryViewModel(repository, preferences) as T
        }
    }
}
