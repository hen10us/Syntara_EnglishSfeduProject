package ru.sfedu.syntara.ui.screens.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.ProgressOverview
import ru.sfedu.syntara.domain.model.ThemePreference
import ru.sfedu.syntara.domain.model.TrainingSession
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Immutable
data class DayBarPoint(
    val dateKey: String,
    val dayShortRu: String,
    val wordsReviewed: Int,
    val isToday: Boolean
)

@Immutable
data class ProfileUiState(
    val overview: ProgressOverview = ProgressOverview(),
    val userLevel: CefrLevel = CefrLevel.A2,
    val last7Days: List<DayBarPoint> = emptyList(),
    val recentSessions: List<TrainingSession> = emptyList(),
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColor: Boolean = false
)

class ProfileViewModel(
    private val repository: SyntaraRepository,
    private val preferences: UserPreferencesStore
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        repository.observeProgressOverview(),
        repository.observeDailyActivity(),
        repository.observeRecentSessions(limit = 15),
        combine(
            preferences.themePreference,
            preferences.dynamicColor,
            preferences.userLevel
        ) { theme, dynamic, level -> Triple(theme, dynamic, level) }
    ) { overview, activities, sessions, prefsTriple ->
        val (theme, dynamicColor, userLevel) = prefsTriple
        val byDate = activities.associateBy { it.dateKey }
        val today = LocalDate.now()
        val ruLocale = Locale("ru")
        val bars = (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val key = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val label = date.dayOfWeek.getDisplayName(TextStyle.SHORT, ruLocale)
                .replaceFirstChar { it.uppercase() }
                .take(2)
            DayBarPoint(
                dateKey = key,
                dayShortRu = label,
                wordsReviewed = byDate[key]?.wordsReviewed ?: 0,
                isToday = offset == 0
            )
        }
        ProfileUiState(
            overview = overview,
            userLevel = userLevel,
            last7Days = bars,
            recentSessions = sessions,
            themePreference = theme,
            dynamicColor = dynamicColor
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProfileUiState()
    )

    fun setTheme(preference: ThemePreference) {
        preferences.setThemePreference(preference)
    }

    fun setDailyGoal(words: Int) {
        preferences.setDailyGoalWords(words)
    }

    fun setDynamicColor(enabled: Boolean) {
        preferences.setDynamicColor(enabled)
    }

    fun setUserLevel(level: CefrLevel) {
        preferences.setUserLevel(level, markPlacementCompleted = true)
    }

    companion object {
        fun factory(
            repository: SyntaraRepository,
            preferences: UserPreferencesStore
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ProfileViewModel(repository, preferences) as T
        }
    }
}
