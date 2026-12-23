package ru.sfedu.syntara.ui.screens.dictionary

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.data.audio.SpeechManager
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.DeckIconBadge
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.components.LevelTagChip
import ru.sfedu.syntara.ui.components.ShareDeckBottomSheet
import ru.sfedu.syntara.ui.components.SpeakIconButton
import ru.sfedu.syntara.ui.components.StatusBadge

private val PartOfSpeechOptions = listOf("noun", "verb", "adj", "adv", "phrase")
private val CardLevelOptions = listOf("A1", "A2", "B1", "B2", "C1")

/** Displays the contents of a single deck with progress summary, training shortcuts, search/status filters, and card management. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckDetailScreen(
    viewModel: DeckDetailViewModel,
    speechManager: SpeechManager,
    preferences: UserPreferencesStore,
    onBack: () -> Unit,
    onStartTraining: (TrainingMode, Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accent by preferences.speechAccent.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val deck = state.deck
    var showCardSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<WordCard?>(null) }
    var cardPendingDelete by remember { mutableStateOf<WordCard?>(null) }
    var pendingExportJson by remember { mutableStateOf<Pair<String, String>?>(null) }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = pendingExportJson
        pendingExportJson = null
        if (uri != null && payload != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(payload.second)
                } ?: throw IllegalStateException("Не удалось записать файл")
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("Колода сохранена в ${payload.first}") }
            }.onFailure { err ->
                scope.launch { snackbarHostState.showSnackbar(err.message ?: "Ошибка сохранения файла") }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(deck?.title ?: "Колода") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (deck != null) {
                        IconButton(onClick = { showShareSheet = true }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Поделиться QR / ссылкой")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingCard = null
                    viewModel.clearError()
                    showCardSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Добавить слово") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (deck != null) {
                item(key = "deck_summary") {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                DeckIconBadge(iconKey = deck.iconKey, accentHex = deck.accentHex, size = 52.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LevelTagChip(level = deck.levelTag)
                                        Text(
                                            text = "${state.allCardsCount} слов",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (deck.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = deck.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            val progress = if (state.allCardsCount == 0) 0f
                            else state.learnedCount.toFloat() / state.allCardsCount.toFloat()
                            AnimatedLinearProgress(
                                progress = progress,
                                color = Color(deck.accentHex)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Выучено: ${state.learnedCount}", style = MaterialTheme.typography.labelMedium)
                                Text("В процессе: ${state.learningCount}", style = MaterialTheme.typography.labelMedium)
                                Text("Новые: ${state.newCount}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                if (state.allCardsCount > 0) {
                    val canBuildWords = state.allCards.any { card ->
                        card.english.lowercase().count { it in 'a'..'z' } in 2..14
                    }
                    item(key = "training_launchers") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "m_flash") {
                                AssistChip(
                                    onClick = { onStartTraining(TrainingMode.FLASHCARDS, deck.id) },
                                    label = { Text("Карточки") },
                                    leadingIcon = { Icon(Icons.Rounded.Style, null, Modifier.size(18.dp)) },
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                                )
                            }
                            item(key = "m_choice") {
                                AssistChip(
                                    onClick = { onStartTraining(TrainingMode.MULTIPLE_CHOICE, deck.id) },
                                    label = { Text("Выбор") },
                                    leadingIcon = { Icon(Icons.Rounded.Quiz, null, Modifier.size(18.dp)) },
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                                )
                            }
                            if (canBuildWords) {
                                item(key = "m_builder") {
                                    AssistChip(
                                        onClick = { onStartTraining(TrainingMode.WORD_BUILDER, deck.id) },
                                        label = { Text("Сбор слова") },
                                        leadingIcon = { Icon(Icons.Rounded.Abc, null, Modifier.size(18.dp)) },
                                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                                    )
                                }
                            }
                            if (state.allCardsCount >= 2) {
                                item(key = "m_match") {
                                    AssistChip(
                                        onClick = { onStartTraining(TrainingMode.MATCH_PAIRS, deck.id) },
                                        label = { Text("Пары") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, null, Modifier.size(18.dp)) },
                                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                                    )
                                }
                            }
                            item(key = "m_listen") {
                                AssistChip(
                                    onClick = { onStartTraining(TrainingMode.LISTENING, deck.id) },
                                    label = { Text("Аудирование") },
                                    leadingIcon = { Icon(Icons.Rounded.Headphones, null, Modifier.size(18.dp)) },
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                                )
                            }
                            item(key = "m_test") {
                                AssistChip(
                                    onClick = { onStartTraining(TrainingMode.CONTROL_TEST, deck.id) },
                                    label = { Text("Тест") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FactCheck, null, Modifier.size(18.dp)) },
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "search_in_deck") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    placeholder = { Text("Поиск внутри колоды...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Очистить")
                            }
                        }
                    }
                )
            }

            item(key = "status_filter_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "all") {
                        FilterChip(
                            selected = state.statusFilter == null,
                            onClick = { viewModel.onStatusFilterChange(null) },
                            label = { Text("Все (${state.allCardsCount})") }
                        )
                    }
                    items(LearningStatus.entries, key = { it.name }) { status ->
                        FilterChip(
                            selected = state.statusFilter == status,
                            onClick = {
                                viewModel.onStatusFilterChange(if (state.statusFilter == status) null else status)
                            },
                            label = { Text(status.titleRu) }
                        )
                    }
                }
            }

            if (state.visibleCards.isEmpty()) {
                item(key = "empty_cards") {
                    EmptyStateCard(
                        title = if (state.allCardsCount == 0) "В колоде пока нет карточек" else "Нет карточек по фильтру",
                        description = if (state.allCardsCount == 0) {
                            "Добавьте первое слово с переводом, транскрипцией и примером."
                        } else {
                            "Сбросьте поиск или выберите другой статус."
                        },
                        actionLabel = if (state.allCardsCount == 0) "Добавить карточку" else null,
                        onAction = if (state.allCardsCount == 0) {
                            {
                                editingCard = null
                                showCardSheet = true
                            }
                        } else null
                    )
                }
            } else {
                items(state.visibleCards, key = { it.id }) { card ->
                    WordCardRow(
                        card = card,
                        onSpeak = { speechManager.speak(card.english, accent, slow = false) },
                        onEdit = {
                            editingCard = card
                            viewModel.clearError()
                            showCardSheet = true
                        },
                        onDelete = { cardPendingDelete = card }
                    )
                }
            }
        }
    }

    if (showCardSheet) {
        CardEditorBottomSheet(
            initialCard = editingCard,
            defaultLevel = deck?.levelTag ?: "A1",
            validationError = state.validationError,
            onDismiss = { showCardSheet = false },
            onSave = { en, tr, ru, exEn, exRu, pos, lvl ->
                viewModel.saveCard(
                    existing = editingCard,
                    english = en,
                    transcription = tr,
                    russian = ru,
                    exampleEn = exEn,
                    exampleRu = exRu,
                    partOfSpeech = pos,
                    cefrLevel = lvl
                ) {
                    showCardSheet = false
                }
            }
        )
    }

    if (showShareSheet && deck != null) {
        ShareDeckBottomSheet(
            deck = deck,
            cards = state.allCards,
            onDismiss = { showShareSheet = false },
            onExportFullJson = {
                viewModel.exportDeckJson(
                    onReady = { fileName, json ->
                        pendingExportJson = fileName to json
                        createJsonLauncher.launch(fileName)
                    },
                    onError = { msg ->
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                )
            }
        )
    }

    cardPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { cardPendingDelete = null },
            title = { Text("Удалить карточку?") },
            text = { Text("Слово «${target.english}» (${target.russian}) будет удалено из колоды.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCard(target.id)
                        cardPendingDelete = null
                    }
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { cardPendingDelete = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun WordCardRow(
    card: WordCard,
    onSpeak: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = card.english,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        LevelTagChip(level = card.cefrLevel)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = card.partOfSpeech,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (card.transcription.isNotBlank()) {
                        Text(
                            text = card.transcription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = card.russian,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SpeakIconButton(onClick = onSpeak, contentDescription = "Озвучить слово")
                    StatusBadge(status = card.status)
                }
            }

            if (card.exampleEn.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = card.exampleEn,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (card.exampleRu.isNotBlank()) {
                            Text(
                                text = card.exampleRu,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Изменить")
                }
                TextButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardEditorBottomSheet(
    initialCard: WordCard?,
    defaultLevel: String,
    validationError: String?,
    onDismiss: () -> Unit,
    onSave: (en: String, tr: String, ru: String, exEn: String, exRu: String, pos: String, level: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var english by remember(initialCard) { mutableStateOf(initialCard?.english.orEmpty()) }
    var transcription by remember(initialCard) { mutableStateOf(initialCard?.transcription.orEmpty()) }
    var russian by remember(initialCard) { mutableStateOf(initialCard?.russian.orEmpty()) }
    var exampleEn by remember(initialCard) { mutableStateOf(initialCard?.exampleEn.orEmpty()) }
    var exampleRu by remember(initialCard) { mutableStateOf(initialCard?.exampleRu.orEmpty()) }
    var partOfSpeech by remember(initialCard) { mutableStateOf(initialCard?.partOfSpeech ?: "noun") }
    var cefrLevel by remember(initialCard) { mutableStateOf(initialCard?.cefrLevel ?: defaultLevel) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialCard == null) "Новая флэш-карточка" else "Редактировать карточку",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = english,
                onValueChange = { english = it },
                label = { Text("Слово на английском *") },
                placeholder = { Text("Например: resilient") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = transcription,
                onValueChange = { transcription = it },
                label = { Text("Транскрипция (IPA)") },
                placeholder = { Text("/rɪˈzɪl.jənt/") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = russian,
                onValueChange = { russian = it },
                label = { Text("Перевод на русский *") },
                placeholder = { Text("устойчивый, гибкий") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = exampleEn,
                onValueChange = { exampleEn = it },
                label = { Text("Пример (EN)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = exampleRu,
                onValueChange = { exampleRu = it },
                label = { Text("Перевод примера (RU)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PartOfSpeechOptions, key = { it }) { option ->
                    FilterChip(
                        selected = partOfSpeech == option,
                        onClick = { partOfSpeech = option },
                        label = { Text(option) }
                    )
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CardLevelOptions, key = { it }) { lvl ->
                    FilterChip(
                        selected = cefrLevel == lvl,
                        onClick = { cefrLevel = lvl },
                        label = { Text("Уровень $lvl") }
                    )
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = { onSave(english, transcription, russian, exampleEn, exampleRu, partOfSpeech, cefrLevel) },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (initialCard == null) "Добавить карточку" else "Сохранить")
            }
        }
    }
}
