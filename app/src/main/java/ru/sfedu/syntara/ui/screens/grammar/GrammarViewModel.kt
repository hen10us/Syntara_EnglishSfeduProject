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

@Immutable
data class GrammarUiState(
    val query: String = "",
    val selectedCategory: String? = null,
    val onlyBookmarked: Boolean = false,
    val categories: List<String> = GrammarCatalog.categories,
    val topics: List<GrammarTopic> = emptyList()
)

class GrammarViewModel(
    private val repository: SyntaraRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow<String?>(null)
    private val bookmarksOnlyFlow = MutableStateFlow(false)

    val uiState: StateFlow<GrammarUiState> = combine(
        queryFlow,
        categoryFlow,
        bookmarksOnlyFlow,
        repository.observeBookmarkedGrammarIds()
    ) { query, category, onlyBookmarked, bookmarkedIds ->
        val trimmed = query.trim()
        val enriched = GrammarCatalog.topics.map { topic ->
            topic.copy(isBookmarked = topic.id in bookmarkedIds)
        }.filter { topic ->
            val matchesCat = category == null || topic.category == category
            val matchesBm = !onlyBookmarked || topic.isBookmarked
            val matchesQuery = trimmed.isEmpty() ||
                topic.title.contains(trimmed, ignoreCase = true) ||
                topic.summary.contains(trimmed, ignoreCase = true) ||
                topic.formula.contains(trimmed, ignoreCase = true) ||
                topic.category.contains(trimmed, ignoreCase = true)
            matchesCat && matchesBm && matchesQuery
        }
        GrammarUiState(
            query = query,
            selectedCategory = category,
            onlyBookmarked = onlyBookmarked,
            topics = enriched
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = GrammarUiState()
    )

    fun onQueryChange(value: String) {
        queryFlow.value = value
    }

    fun onCategorySelect(category: String?) {
        categoryFlow.value = category
    }

    fun onToggleBookmarksOnly() {
        bookmarksOnlyFlow.value = !bookmarksOnlyFlow.value
    }

    fun toggleBookmark(topicId: String) {
        viewModelScope.launch {
            repository.toggleGrammarBookmark(topicId)
        }
    }

    companion object {
        fun factory(repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = GrammarViewModel(repository) as T
        }
    }
}
