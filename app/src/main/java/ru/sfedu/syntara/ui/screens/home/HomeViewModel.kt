package ru.sfedu.syntara.ui.screens.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.ProgressOverview

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val overview: ProgressOverview = ProgressOverview(),
    val decks: List<DeckWithStats> = emptyList()
)

class HomeViewModel(
    private val repository: SyntaraRepository
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeProgressOverview(),
        repository.observeDecksWithStats()
    ) { overview, decks ->
        HomeUiState(
            isLoading = false,
            overview = overview,
            decks = decks
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState()
    )

    companion object {
        fun factory(repository: SyntaraRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(repository) as T
        }
    }
}
