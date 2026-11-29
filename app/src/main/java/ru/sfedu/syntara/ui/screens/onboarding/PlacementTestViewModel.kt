package ru.sfedu.syntara.ui.screens.onboarding

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.domain.engine.PlacementQuestion
import ru.sfedu.syntara.domain.engine.PlacementResult
import ru.sfedu.syntara.domain.engine.PlacementTestEngine
import ru.sfedu.syntara.domain.model.CefrLevel

enum class PlacementStage {
    WELCOME,
    QUIZ,
    RESULT
}

@Immutable
data class PlacementUiState(
    val stage: PlacementStage = PlacementStage.WELCOME,
    val questions: List<PlacementQuestion> = PlacementTestEngine.questions,
    val currentIndex: Int = 0,
    val answers: Map<Int, String> = emptyMap(),
    val result: PlacementResult? = null,
    val selectedManualLevel: CefrLevel = CefrLevel.A2
) {
    val currentQuestion: PlacementQuestion? get() = questions.getOrNull(currentIndex)
    val progress: Float get() = if (questions.isEmpty()) 0f else currentIndex.toFloat() / questions.size.toFloat()
}

class PlacementTestViewModel(
    private val preferences: UserPreferencesStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PlacementUiState(selectedManualLevel = preferences.userLevel.value)
    )
    val uiState: StateFlow<PlacementUiState> = _uiState.asStateFlow()

    fun startQuiz() {
        _uiState.value = PlacementUiState(
            stage = PlacementStage.QUIZ,
            selectedManualLevel = preferences.userLevel.value
        )
    }

    fun answerQuestion(option: String) {
        val state = _uiState.value
        val question = state.currentQuestion ?: return
        val updatedAnswers = state.answers + (question.id to option)
        val nextIndex = state.currentIndex + 1

        if (nextIndex >= state.questions.size) {
            val result = PlacementTestEngine.evaluate(updatedAnswers)
            _uiState.update {
                it.copy(
                    stage = PlacementStage.RESULT,
                    answers = updatedAnswers,
                    currentIndex = nextIndex,
                    result = result,
                    selectedManualLevel = result.detectedLevel
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    answers = updatedAnswers,
                    currentIndex = nextIndex
                )
            }
        }
    }

    fun selectManualLevel(level: CefrLevel) {
        _uiState.update { it.copy(selectedManualLevel = level) }
    }

    fun confirmAndFinish(onDone: () -> Unit) {
        preferences.setUserLevel(_uiState.value.selectedManualLevel, markPlacementCompleted = true)
        onDone()
    }

    companion object {
        fun factory(preferences: UserPreferencesStore) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PlacementTestViewModel(preferences) as T
        }
    }
}
