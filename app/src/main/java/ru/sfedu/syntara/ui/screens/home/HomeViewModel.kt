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
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.ProgressOverview

/**
 * Immutable UI state snapshot for the home dashboard screen.
 */
@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val userLevel: CefrLevel = CefrLevel.A2,
    val overview: ProgressOverview = ProgressOverview(),
    val decks: List<DeckWithStats> = emptyList()
)

/**
 * ViewModel supplying progress overview, user CEFR level, and deck statistics for [HomeScreen].
 */
class HomeViewModel(
    private val repository: SyntaraRepository,
    private val preferences: UserPreferencesStore
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeProgressOverview(),
        repository.observeDecksWithStats(),
        preferences.userLevel
    ) { overview, decks, level ->
        HomeUiState(
            isLoading = false,
            userLevel = level,
            overview = overview,
            decks = decks
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState()
    )

    /** Factory helpers for constructing [HomeViewModel]. */
    companion object {
        /** Creates a [ViewModelProvider.Factory] for [HomeViewModel]. */
        fun factory(
            repository: SyntaraRepository,
            preferences: UserPreferencesStore
        ) = object : ViewModelProvider.Factory {
            /** Instantiates [HomeViewModel] with the supplied dependencies. */
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(repository, preferences) as T
        }
    }
}
