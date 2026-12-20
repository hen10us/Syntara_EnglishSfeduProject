package ru.sfedu.syntara.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Style
import androidx.compose.ui.graphics.vector.ImageVector
import ru.sfedu.syntara.domain.model.TrainingMode

/**
 * Typed navigation routes with consistent URI patterns for deep-linking.
 */
sealed class LexiRoute(val route: String) {
    data object Home : LexiRoute("home")
    data object PlacementTest : LexiRoute("placement")
    data object Dictionary : LexiRoute("dictionary")
    data object Grammar : LexiRoute("grammar")
    data object Profile : LexiRoute("profile")

    data object DeckDetail : LexiRoute("deck/{deckId}") {
        fun createRoute(deckId: Long): String = "deck/$deckId"
    }

    data object TrainingDeckPicker : LexiRoute("train/picker/{mode}") {
        fun createRoute(mode: TrainingMode): String = "train/picker/${mode.name}"
    }

    data object Flashcards : LexiRoute("train/flashcards/{deckId}") {
        fun createRoute(deckId: Long): String = "train/flashcards/$deckId"
    }

    data object MultipleChoice : LexiRoute("train/choice/{deckId}") {
        fun createRoute(deckId: Long): String = "train/choice/$deckId"
    }

    data object WordBuilder : LexiRoute("train/builder/{deckId}") {
        fun createRoute(deckId: Long): String = "train/builder/$deckId"
    }

    data object MatchPairs : LexiRoute("train/match/{deckId}") {
        fun createRoute(deckId: Long): String = "train/match/$deckId"
    }

    data object Listening : LexiRoute("train/listening/{deckId}") {
        fun createRoute(deckId: Long): String = "train/listening/$deckId"
    }

    data object ControlTest : LexiRoute("test/{deckId}") {
        // deckId == -1L means "All words due for review"
        fun createRoute(deckId: Long = -1L): String = "test/$deckId"
    }

    data object GrammarDetail : LexiRoute("grammar/{topicId}") {
        fun createRoute(topicId: String): String = "grammar/$topicId"
    }

    companion object {
        fun trainingRoute(mode: TrainingMode, deckId: Long): String = when (mode) {
            TrainingMode.FLASHCARDS -> Flashcards.createRoute(deckId)
            TrainingMode.MULTIPLE_CHOICE -> MultipleChoice.createRoute(deckId)
            TrainingMode.WORD_BUILDER -> WordBuilder.createRoute(deckId)
            TrainingMode.MATCH_PAIRS -> MatchPairs.createRoute(deckId)
            TrainingMode.LISTENING -> Listening.createRoute(deckId)
            TrainingMode.CONTROL_TEST -> ControlTest.createRoute(deckId)
        }
    }
}

enum class BottomNavDestination(
    val route: String,
    val labelRu: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(
        route = LexiRoute.Home.route,
        labelRu = "Главная",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    DICTIONARY(
        route = LexiRoute.Dictionary.route,
        labelRu = "Словарь",
        selectedIcon = Icons.Rounded.Style,
        unselectedIcon = Icons.Outlined.Style
    ),
    GRAMMAR(
        route = LexiRoute.Grammar.route,
        labelRu = "Справочник",
        selectedIcon = Icons.Rounded.AutoStories,
        unselectedIcon = Icons.Outlined.AutoStories
    ),
    PROFILE(
        route = LexiRoute.Profile.route,
        labelRu = "Профиль",
        selectedIcon = Icons.Rounded.Insights,
        unselectedIcon = Icons.Outlined.Insights
    )
}
