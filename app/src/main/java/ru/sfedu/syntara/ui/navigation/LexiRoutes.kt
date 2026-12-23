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
    /** Home dashboard route. */
    data object Home : LexiRoute("home")
    /** Onboarding CEFR placement test route. */
    data object PlacementTest : LexiRoute("placement")
    /** Vocabulary decks and dictionary browser route. */
    data object Dictionary : LexiRoute("dictionary")
    /** Offline grammar reference list route. */
    data object Grammar : LexiRoute("grammar")
    /** User profile, statistics, and settings route. */
    data object Profile : LexiRoute("profile")

    /** Deck detail screen route parameterized by deck ID. */
    data object DeckDetail : LexiRoute("deck/{deckId}") {
        /** Builds the navigation route for the given [deckId]. */
        fun createRoute(deckId: Long): String = "deck/$deckId"
    }

    /** Deck selection screen route for choosing a deck before starting a training [mode]. */
    data object TrainingDeckPicker : LexiRoute("train/picker/{mode}") {
        /** Builds the deck picker route for the specified training [mode]. */
        fun createRoute(mode: TrainingMode): String = "train/picker/${mode.name}"
    }

    /** Flashcards training route parameterized by deck ID. */
    data object Flashcards : LexiRoute("train/flashcards/{deckId}") {
        /** Builds the flashcards route for the given [deckId]. */
        fun createRoute(deckId: Long): String = "train/flashcards/$deckId"
    }

    /** Multiple-choice translation quiz route parameterized by deck ID. */
    data object MultipleChoice : LexiRoute("train/choice/{deckId}") {
        /** Builds the multiple-choice route for the given [deckId]. */
        fun createRoute(deckId: Long): String = "train/choice/$deckId"
    }

    /** Word-builder spelling exercise route parameterized by deck ID. */
    data object WordBuilder : LexiRoute("train/builder/{deckId}") {
        /** Builds the word-builder route for the given [deckId]. */
        fun createRoute(deckId: Long): String = "train/builder/$deckId"
    }

    /** Match-pairs vocabulary exercise route parameterized by deck ID. */
    data object MatchPairs : LexiRoute("train/match/{deckId}") {
        /** Builds the match-pairs route for the given [deckId]. */
        fun createRoute(deckId: Long): String = "train/match/$deckId"
    }

    /** Listening and dictation exercise route parameterized by deck ID. */
    data object Listening : LexiRoute("train/listening/{deckId}") {
        /** Builds the listening training route for the given [deckId]. */
        fun createRoute(deckId: Long): String = "train/listening/$deckId"
    }

    /** Control test route parameterized by deck ID (or `-1L` for all due words). */
    data object ControlTest : LexiRoute("test/{deckId}") {
        /** Builds the control test route; [deckId] == `-1L` targets all words due for review. */
        fun createRoute(deckId: Long = -1L): String = "test/$deckId"
    }

    /** Grammar topic detail route parameterized by topic ID. */
    data object GrammarDetail : LexiRoute("grammar/{topicId}") {
        /** Builds the grammar detail route for the given [topicId]. */
        fun createRoute(topicId: String): String = "grammar/$topicId"
    }

    /** Route resolution helpers for training modes. */
    companion object {
        /** Resolves the destination route string for the given training [mode] and [deckId]. */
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

/**
 * Top-level destinations displayed in the main bottom navigation bar.
 */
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
