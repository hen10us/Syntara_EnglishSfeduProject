package ru.sfedu.syntara.ui.screens.grammar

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
import ru.sfedu.syntara.data.local.GrammarCatalog
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.model.GrammarTopic

/**
 * Immutable UI state for the grammar catalog and topic detail screens.
 */
@Immutable
data class GrammarUiState(
    val query: String = "",
    val selectedCategory: String? = null,
    val onlyBookmarked: Boolean = false,
    val categories: List<String> = GrammarCatalog.categories,
    val topics: List<GrammarTopic> = emptyList(),
    val allTopics: List<GrammarTopic> = emptyList()
)

/**
 * ViewModel providing filtered grammar topics, dynamic categories, and bookmark toggling.
 */
class GrammarViewModel(
    private val repository: SyntaraRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow<String?>(null)
    private val bookmarksOnlyFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    val uiState: StateFlow<GrammarUiState> = combine(
        queryFlow,
        categoryFlow,
        bookmarksOnlyFlow,
        repository.observeAllGrammarTopics()
    ) { query, category, onlyBookmarked, allTopics ->
        val trimmed = query.trim()
        val filtered = allTopics.filter { topic ->
            val matchesCat = category == null || topic.category == category
            val matchesBm = !onlyBookmarked || topic.isBookmarked
            val matchesQuery = trimmed.isEmpty() ||
                topic.title.contains(trimmed, ignoreCase = true) ||
                topic.summary.contains(trimmed, ignoreCase = true) ||
                topic.formula.contains(trimmed, ignoreCase = true) ||
                topic.category.contains(trimmed, ignoreCase = true)
            matchesCat && matchesBm && matchesQuery
        }
        val dynamicCategories = allTopics.map { it.category }.distinct()
            .ifEmpty { GrammarCatalog.categories }

        GrammarUiState(
            query = query,
            selectedCategory = category,
            onlyBookmarked = onlyBookmarked,
            categories = dynamicCategories,
            topics = filtered,
            allTopics = allTopics
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GrammarUiState()
    )

    /** Updates the search query used to filter grammar topics. */
    fun onQueryChange(value: String) {
        queryFlow.value = value
    }

    /** Selects a grammar [category] filter, or clears it when `null`. */
    fun onCategorySelect(category: String?) {
        categoryFlow.value = category
    }

    /** Toggles filtering to show only bookmarked grammar topics. */
    fun onToggleBookmarksOnly() {
        bookmarksOnlyFlow.value = !bookmarksOnlyFlow.value
    }

    /** Persists toggling the bookmark status for the topic identified by [topicId]. */
    fun toggleBookmark(topicId: String) {
        viewModelScope.launch {
            repository.toggleGrammarBookmark(topicId)
        }
    }

    /** Factory helpers for constructing [GrammarViewModel]. */
    companion object {
        /** Creates a [ViewModelProvider.Factory] for [GrammarViewModel]. */
        fun factory(repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            /** Instantiates [GrammarViewModel] with the supplied [repository]. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = GrammarViewModel(repository) as T
        }
    }
}
