package ru.sfedu.syntara.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import ru.sfedu.syntara.di.AppContainer
import ru.sfedu.syntara.ui.screens.dictionary.DeckDetailScreen
import ru.sfedu.syntara.ui.screens.dictionary.DeckDetailViewModel
import ru.sfedu.syntara.ui.screens.dictionary.DictionaryScreen
import ru.sfedu.syntara.ui.screens.dictionary.DictionaryViewModel
import ru.sfedu.syntara.ui.screens.grammar.GrammarDetailScreen
import ru.sfedu.syntara.ui.screens.grammar.GrammarScreen
import ru.sfedu.syntara.ui.screens.grammar.GrammarViewModel
import ru.sfedu.syntara.ui.screens.home.HomeScreen
import ru.sfedu.syntara.ui.screens.home.HomeViewModel
import ru.sfedu.syntara.ui.screens.onboarding.PlacementTestScreen
import ru.sfedu.syntara.ui.screens.onboarding.PlacementTestViewModel
import ru.sfedu.syntara.ui.screens.profile.ProfileScreen
import ru.sfedu.syntara.ui.screens.profile.ProfileViewModel
import ru.sfedu.syntara.ui.screens.test.ControlTestScreen
import ru.sfedu.syntara.ui.screens.test.ControlTestViewModel
import ru.sfedu.syntara.ui.screens.training.FlashcardsScreen
import ru.sfedu.syntara.ui.screens.training.FlashcardsViewModel
import ru.sfedu.syntara.ui.screens.training.MatchPairsScreen
import ru.sfedu.syntara.ui.screens.training.MatchPairsViewModel
import ru.sfedu.syntara.ui.screens.training.MultipleChoiceScreen
import ru.sfedu.syntara.ui.screens.training.MultipleChoiceViewModel
import ru.sfedu.syntara.ui.screens.training.WordBuilderScreen
import ru.sfedu.syntara.ui.screens.training.WordBuilderViewModel

@Composable
fun SyntaraScaffold(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val topLevelRoutes = BottomNavDestination.entries.map { it.route }.toSet()
    val showBottomBar = currentDestination?.route in topLevelRoutes

    val startDestination = remember {
        if (container.preferences.placementCompleted.value) {
            LexiRoute.Home.route
        } else {
            LexiRoute.PlacementTest.route
        }
    }

    val grammarViewModel: GrammarViewModel = viewModel(
        factory = GrammarViewModel.factory(container.repository)
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    BottomNavDestination.entries.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.labelRu
                                )
                            },
                            label = {
                                Text(
                                    text = dest.labelRu,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(route = LexiRoute.PlacementTest.route) {
                val vm: PlacementTestViewModel = viewModel(
                    factory = PlacementTestViewModel.factory(container.preferences)
                )
                PlacementTestScreen(
                    viewModel = vm,
                    onCompleted = {
                        navController.navigate(LexiRoute.Home.route) {
                            popUpTo(LexiRoute.PlacementTest.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(
                route = LexiRoute.Home.route,
                deepLinks = listOf(navDeepLink { uriPattern = "syntara://home" })
            ) {
                val vm: HomeViewModel = viewModel(
                    factory = HomeViewModel.factory(container.repository, container.preferences)
                )
                HomeScreen(
                    viewModel = vm,
                    onOpenDeck = { deckId -> navController.navigate(LexiRoute.DeckDetail.createRoute(deckId)) },
                    onStartTraining = { mode, deckId -> navController.navigate(LexiRoute.trainingRoute(mode, deckId)) },
                    onOpenDictionary = {
                        navController.navigate(LexiRoute.Dictionary.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenProfile = {
                        navController.navigate(LexiRoute.Profile.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenPlacementTest = {
                        navController.navigate(LexiRoute.PlacementTest.route)
                    }
                )
            }

            composable(
                route = LexiRoute.Dictionary.route,
                deepLinks = listOf(navDeepLink { uriPattern = "syntara://dictionary" })
            ) {
                val vm: DictionaryViewModel = viewModel(factory = DictionaryViewModel.factory(container.repository))
                DictionaryScreen(
                    viewModel = vm,
                    onOpenDeck = { deckId -> navController.navigate(LexiRoute.DeckDetail.createRoute(deckId)) }
                )
            }

            composable(
                route = LexiRoute.DeckDetail.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType }),
                deepLinks = listOf(navDeepLink { uriPattern = "syntara://deck/{deckId}" })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: return@composable
                val vm: DeckDetailViewModel = viewModel(
                    factory = DeckDetailViewModel.factory(deckId, container.repository)
                )
                DeckDetailScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onStartTraining = { mode, id -> navController.navigate(LexiRoute.trainingRoute(mode, id)) }
                )
            }

            composable(
                route = LexiRoute.Flashcards.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: -1L
                val vm: FlashcardsViewModel = viewModel(
                    factory = FlashcardsViewModel.factory(deckId, container.repository)
                )
                FlashcardsScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            composable(
                route = LexiRoute.MultipleChoice.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: -1L
                val vm: MultipleChoiceViewModel = viewModel(
                    factory = MultipleChoiceViewModel.factory(deckId, container.repository)
                )
                MultipleChoiceScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            composable(
                route = LexiRoute.WordBuilder.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: -1L
                val vm: WordBuilderViewModel = viewModel(
                    factory = WordBuilderViewModel.factory(deckId, container.repository, container.preferences)
                )
                WordBuilderScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            composable(
                route = LexiRoute.MatchPairs.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: -1L
                val vm: MatchPairsViewModel = viewModel(
                    factory = MatchPairsViewModel.factory(deckId, container.repository)
                )
                MatchPairsScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            composable(
                route = LexiRoute.ControlTest.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: -1L
                val vm: ControlTestViewModel = viewModel(
                    factory = ControlTestViewModel.factory(deckId, container.repository)
                )
                ControlTestScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            composable(
                route = LexiRoute.Grammar.route,
                deepLinks = listOf(navDeepLink { uriPattern = "syntara://grammar" })
            ) {
                GrammarScreen(
                    viewModel = grammarViewModel,
                    onOpenTopic = { topicId -> navController.navigate(LexiRoute.GrammarDetail.createRoute(topicId)) }
                )
            }

            composable(
                route = LexiRoute.GrammarDetail.route,
                arguments = listOf(navArgument("topicId") { type = NavType.StringType }),
                deepLinks = listOf(navDeepLink { uriPattern = "syntara://grammar/{topicId}" })
            ) { entry ->
                val topicId = entry.arguments?.getString("topicId") ?: return@composable
                GrammarDetailScreen(
                    topicId = topicId,
                    viewModel = grammarViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = LexiRoute.Profile.route,
                deepLinks = listOf(navDeepLink { uriPattern = "syntara://profile" })
            ) {
                val vm: ProfileViewModel = viewModel(
                    factory = ProfileViewModel.factory(container.repository, container.preferences)
                )
                ProfileScreen(
                    viewModel = vm,
                    onRetakePlacementTest = { navController.navigate(LexiRoute.PlacementTest.route) }
                )
            }
        }
    }
}
