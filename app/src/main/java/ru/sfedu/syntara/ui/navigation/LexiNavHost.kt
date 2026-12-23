package ru.sfedu.syntara.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import ru.sfedu.syntara.data.content.DeckShareCodec
import ru.sfedu.syntara.data.content.DecodedShareLink
import ru.sfedu.syntara.data.content.MultiPartCollectSnapshot
import ru.sfedu.syntara.data.content.MultiPartShareAssembler
import ru.sfedu.syntara.data.content.ParsedContentPack
import ru.sfedu.syntara.di.AppContainer
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.ui.components.ImportPackPreviewDialog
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
import ru.sfedu.syntara.ui.screens.training.ListeningScreen
import ru.sfedu.syntara.ui.screens.training.ListeningViewModel
import ru.sfedu.syntara.ui.screens.training.MatchPairsScreen
import ru.sfedu.syntara.ui.screens.training.MatchPairsViewModel
import ru.sfedu.syntara.ui.screens.training.MultipleChoiceScreen
import ru.sfedu.syntara.ui.screens.training.MultipleChoiceViewModel
import ru.sfedu.syntara.ui.screens.training.TrainingDeckPickerScreen
import ru.sfedu.syntara.ui.screens.training.TrainingDeckPickerViewModel
import ru.sfedu.syntara.ui.screens.training.WordBuilderScreen
import ru.sfedu.syntara.ui.screens.training.WordBuilderViewModel

/**
 * Root application scaffold hosting the bottom navigation bar, NavHost graph, and deep-link pack import flow.
 */
@Composable
fun SyntaraScaffold(
    container: AppContainer,
    pendingDeepLinkUri: String? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val topLevelRoutes = BottomNavDestination.entries.map { it.route }.toSet()
    val showBottomBar = currentDestination?.route in topLevelRoutes
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pendingImportPack by remember { mutableStateOf<ParsedContentPack?>(null) }
    var pendingImportSource by remember { mutableStateOf("QR / ссылка") }
    var pendingMultiPart by remember { mutableStateOf<MultiPartCollectSnapshot?>(null) }
    val multiPartAssembler = remember { MultiPartShareAssembler() }

    LaunchedEffect(pendingDeepLinkUri) {
        val uri = pendingDeepLinkUri ?: return@LaunchedEffect
        onConsumeDeepLink()
        runCatching { DeckShareCodec.decodeDeepLink(uri) }
            .onSuccess { decoded ->
                when (decoded) {
                    is DecodedShareLink.InlinePack -> {
                        multiPartAssembler.reset()
                        pendingMultiPart = null
                        pendingImportSource = "QR / ссылка друга"
                        pendingImportPack = decoded.pack
                    }
                    is DecodedShareLink.PartialPack -> {
                        val snapshot = multiPartAssembler.accept(decoded)
                        pendingMultiPart = snapshot
                        pendingImportSource = "Составной QR (${snapshot.receivedParts.size}/${snapshot.totalParts})"
                        pendingImportPack = snapshot.mergedPack
                    }
                    is DecodedShareLink.RemotePackUrl -> {
                        scope.launch {
                            runCatching { container.repository.downloadAndImportPackFromUrl(decoded.url) }
                                .onSuccess { summary ->
                                    snackbarHostState.showSnackbar(
                                        "Импортировано по ссылке: ${summary.decksImported} колод, ${summary.cardsImported} слов"
                                    )
                                    navController.navigate(LexiRoute.Dictionary.route) {
                                        launchSingleTop = true
                                    }
                                }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "Не удалось загрузить пакет по ссылке")
                                }
                        }
                    }
                }
            }
            .onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "Некорректная ссылка syntara://")
            }
    }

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
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                    onSelectDeckForTraining = { mode ->
                        navController.navigate(LexiRoute.TrainingDeckPicker.createRoute(mode))
                    },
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
                val vm: DictionaryViewModel = viewModel(
                    factory = DictionaryViewModel.factory(container.repository, container.preferences)
                )
                DictionaryScreen(
                    viewModel = vm,
                    speechManager = container.speechManager,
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
                    speechManager = container.speechManager,
                    preferences = container.preferences,
                    onBack = { navController.popBackStack() },
                    onStartTraining = { mode, id -> navController.navigate(LexiRoute.trainingRoute(mode, id)) }
                )
            }

            composable(
                route = LexiRoute.TrainingDeckPicker.route,
                arguments = listOf(navArgument("mode") { type = NavType.StringType })
            ) { entry ->
                val rawMode = entry.arguments?.getString("mode")
                val mode = TrainingMode.entries.firstOrNull {
                    it.name.equals(rawMode, ignoreCase = true)
                } ?: TrainingMode.FLASHCARDS
                val vm: TrainingDeckPickerViewModel = viewModel(
                    key = "deck_picker_${mode.name}",
                    factory = TrainingDeckPickerViewModel.factory(mode, container.repository)
                )
                TrainingDeckPickerScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onStartDeckTraining = { selectedMode, deckId ->
                        navController.navigate(LexiRoute.trainingRoute(selectedMode, deckId))
                    },
                    onOpenDictionary = {
                        navController.navigate(LexiRoute.Dictionary.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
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
                FlashcardsScreen(
                    viewModel = vm,
                    speechManager = container.speechManager,
                    preferences = container.preferences,
                    onBack = { navController.popBackStack() }
                )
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
                route = LexiRoute.Listening.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: -1L
                val vm: ListeningViewModel = viewModel(
                    factory = ListeningViewModel.factory(
                        deckId = deckId,
                        repository = container.repository,
                        preferences = container.preferences,
                        speechManager = container.speechManager
                    )
                )
                ListeningScreen(viewModel = vm, onBack = { navController.popBackStack() })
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
                    onSpeakExample = { text ->
                        container.speechManager.speak(text, container.preferences.speechAccent.value)
                    },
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

    pendingImportPack?.let { pack ->
        val snap = pendingMultiPart
        ImportPackPreviewDialog(
            pack = pack,
            sourceLabel = pendingImportSource,
            multiPartSnapshot = snap,
            onDismiss = {
                pendingImportPack = null
                if (snap != null && !snap.isComplete) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "Собрано ${snap.receivedParts.size}/${snap.totalParts} частей — отсканируйте следующую часть QR"
                        )
                    }
                } else {
                    pendingMultiPart = null
                    multiPartAssembler.reset()
                }
            },
            onConfirm = {
                val targetPack = pack
                pendingImportPack = null
                pendingMultiPart = null
                multiPartAssembler.reset()
                scope.launch {
                    runCatching { container.repository.importParsedPack(targetPack) }
                        .onSuccess { summary ->
                            snackbarHostState.showSnackbar(
                                "Добавлено: ${summary.decksImported} колод, ${summary.cardsImported} слов"
                            )
                            navController.navigate(LexiRoute.Dictionary.route) {
                                launchSingleTop = true
                            }
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: "Ошибка импорта колоды")
                        }
                }
            }
        )
    }
}
