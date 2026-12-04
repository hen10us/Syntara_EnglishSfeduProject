package ru.sfedu.syntara.ui.screens.dictionary

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.DeckIconBadge
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.components.LevelTagChip
import ru.sfedu.syntara.ui.components.StatusBadge
import ru.sfedu.syntara.ui.components.deckIconForKey
import ru.sfedu.syntara.ui.theme.LexiTheme

private val DeckColorOptions = listOf(
    0xFF0D7377L,
    0xFFD95D39L,
    0xFF0369A1L,
    0xFFB57B00L,
    0xFF15803DL,
    0xFF334155L
)

private val DeckIconOptions = listOf("basics", "travel", "tech", "business", "phrases", "academic")
private val DeckLevelOptions = listOf("A1", "A2", "B1", "B2", "C1")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    viewModel: DictionaryViewModel,
    onOpenDeck: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeckSheet by remember { mutableStateOf(false) }
    var showPacksSheet by remember { mutableStateOf(false) }
    var editingDeck by remember { mutableStateOf<Deck?>(null) }
    var deckPendingDelete by remember { mutableStateOf<Deck?>(null) }
    var pendingExportJson by remember { mutableStateOf<Pair<String, String>?>(null) }

    val openJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("Не удалось открыть выбранный файл")
            }.onSuccess { json ->
                viewModel.importFromJson(json)
            }.onFailure { err ->
                viewModel.notifyExportError(err.message ?: "Ошибка чтения файла")
            }
        }
    }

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
                viewModel.notifyExportSuccess(payload.first)
            }.onFailure { err ->
                viewModel.notifyExportError(err.message ?: "Ошибка сохранения файла")
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingDeck = null
                    viewModel.clearError()
                    showDeckSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Новая колода") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Словарь и колоды",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Изучай готовые темы, импортируй JSON-пакеты или создавай свои",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = {
                            viewModel.clearPackStatus()
                            showPacksSheet = true
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = "Пакеты и импорт",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Пакеты", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            state.packStatusMessage?.let { statusMsg ->
                item(key = "pack_banner") {
                    PackStatusBanner(
                        message = statusMsg,
                        isError = state.packStatusIsError,
                        onDismiss = viewModel::clearPackStatus
                    )
                }
            }

            item(key = "search_bar") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    placeholder = { Text("Поиск слова, перевода или колоды...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Очистить поиск")
                            }
                        }
                    }
                )
            }

            item(key = "status_filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "all") {
                        FilterChip(
                            selected = state.selectedStatus == null,
                            onClick = { viewModel.onStatusFilterChange(null) },
                            label = { Text("Все") }
                        )
                    }
                    items(LearningStatus.entries, key = { it.name }) { status ->
                        FilterChip(
                            selected = state.selectedStatus == status,
                            onClick = {
                                viewModel.onStatusFilterChange(
                                    if (state.selectedStatus == status) null else status
                                )
                            },
                            label = { Text(status.titleRu) }
                        )
                    }
                }
            }

            if (state.isWordSearchActive) {
                item(key = "search_count") {
                    Text(
                        text = "Найденные карточки: ${state.matchingCards.size}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.matchingCards.isEmpty()) {
                    item(key = "empty_search") {
                        EmptyStateCard(
                            title = "Ничего не найдено",
                            description = "Попробуйте изменить поисковый запрос или сбросить фильтр по статусу."
                        )
                    }
                } else {
                    items(state.matchingCards, key = { "card_${it.id}" }) { card ->
                        SearchWordResultCard(
                            card = card,
                            deckTitle = state.deckTitlesById[card.deckId].orEmpty(),
                            onClick = { onOpenDeck(card.deckId) }
                        )
                    }
                }
            } else {
                if (state.decks.isEmpty()) {
                    item(key = "empty_decks") {
                        EmptyStateCard(
                            title = "Колод пока нет",
                            description = "Создайте свой первый набор карточек для изучения английских слов.",
                            actionLabel = "Создать колоду",
                            onAction = {
                                editingDeck = null
                                showDeckSheet = true
                            }
                        )
                    }
                } else {
                    items(state.decks, key = { "deck_${it.deck.id}" }) { deckStats ->
                        DeckListItemCard(
                            deckStats = deckStats,
                            onClick = { onOpenDeck(deckStats.deck.id) },
                            onExport = {
                                viewModel.exportDeckJson(deckStats.deck.id) { fileName, json ->
                                    pendingExportJson = fileName to json
                                    createJsonLauncher.launch(fileName)
                                }
                            },
                            onEdit = {
                                editingDeck = deckStats.deck
                                viewModel.clearError()
                                showDeckSheet = true
                            },
                            onDelete = { deckPendingDelete = deckStats.deck }
                        )
                    }
                }
            }
        }
    }

    if (showDeckSheet) {
        DeckEditorBottomSheet(
            initialDeck = editingDeck,
            validationError = state.validationError,
            onDismiss = { showDeckSheet = false },
            onSave = { title, desc, level, iconKey, accentHex ->
                viewModel.saveDeck(
                    existingDeck = editingDeck,
                    title = title,
                    description = desc,
                    levelTag = level,
                    iconKey = iconKey,
                    accentHex = accentHex
                ) {
                    showDeckSheet = false
                }
            }
        )
    }

    if (showPacksSheet) {
        ContentPacksBottomSheet(
            isImporting = state.isImportingPack,
            statusMessage = state.packStatusMessage,
            statusIsError = state.packStatusIsError,
            onDismiss = { showPacksSheet = false },
            onDownloadUrl = viewModel::downloadPackFromUrl,
            onPickLocalFile = {
                openJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        )
    }

    deckPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { deckPendingDelete = null },
            title = { Text("Удалить колоду?") },
            text = { Text("Колода «${target.title}» и все её карточки будут удалены без возможности восстановления.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDeck(target.id)
                        deckPendingDelete = null
                    }
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deckPendingDelete = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun PackStatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    val extended = LexiTheme.extended
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else extended.successContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else extended.onSuccessContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Скрыть", tint = fg)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContentPacksBottomSheet(
    isImporting: Boolean,
    statusMessage: String?,
    statusIsError: Boolean,
    onDismiss: () -> Unit,
    onDownloadUrl: (String) -> Unit,
    onPickLocalFile: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var urlInput by remember { mutableStateOf("") }
    var showSchemaHint by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Пакеты слов и правил (JSON)",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Загружайте дополнительные словари и правила грамматики из локальных JSON-файлов или по защищённой ссылке HTTPS.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (statusMessage != null) {
                PackStatusBanner(
                    message = statusMessage,
                    isError = statusIsError,
                    onDismiss = {}
                )
            }

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("HTTPS-ссылка на JSON-пакет") },
                placeholder = { Text("https://example.com/syntara-pack.json") },
                singleLine = true,
                enabled = !isImporting,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onDownloadUrl(urlInput) },
                enabled = !isImporting && urlInput.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Загрузка пакета...")
                } else {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Скачать и импортировать по HTTPS")
                }
            }

            OutlinedButton(
                onClick = onPickLocalFile,
                enabled = !isImporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Импорт из JSON-файла на устройстве")
            }

            TextButton(onClick = { showSchemaHint = !showSchemaHint }) {
                Text(if (showSchemaHint) "Скрыть формат JSON" else "Показать формат JSON-пакета")
            }

            AnimatedVisibility(visible = showSchemaHint) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = """
                        {
                          "packVersion": 2,
                          "decks": [{
                            "title": "Моя тема",
                            "levelTag": "B2",
                            "cards": [{"english": "insight", "russian": "понимание", "cefrLevel": "B2"}]
                          }],
                          "grammarTopics": []
                        }
                        """.trimIndent(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckListItemCard(
    deckStats: DeckWithStats,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DeckIconBadge(
                    iconKey = deckStats.deck.iconKey,
                    accentHex = deckStats.deck.accentHex,
                    size = 50.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = deckStats.deck.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        LevelTagChip(level = deckStats.deck.levelTag)
                    }
                    if (deckStats.deck.description.isNotBlank()) {
                        Text(
                            text = deckStats.deck.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row {
                    IconButton(onClick = onExport) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = "Экспортировать колоду в JSON",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!deckStats.deck.isBuiltIn) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Редактировать колоду",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Удалить колоду",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            AnimatedLinearProgress(
                progress = deckStats.progress,
                color = Color(deckStats.deck.accentHex)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Карточек: ${deckStats.totalCards}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Выучено: ${deckStats.learnedCards} • На повторении: ${deckStats.dueCards}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun SearchWordResultCard(
    card: WordCard,
    deckTitle: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = card.english,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    LevelTagChip(level = card.cefrLevel)
                }
                Text(
                    text = card.russian,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (deckTitle.isNotBlank()) {
                    Text(
                        text = deckTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            StatusBadge(status = card.status)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeckEditorBottomSheet(
    initialDeck: Deck?,
    validationError: String?,
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, level: String, iconKey: String, accentHex: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(initialDeck) { mutableStateOf(initialDeck?.title.orEmpty()) }
    var description by remember(initialDeck) { mutableStateOf(initialDeck?.description.orEmpty()) }
    var level by remember(initialDeck) { mutableStateOf(initialDeck?.levelTag ?: "A2") }
    var iconKey by remember(initialDeck) { mutableStateOf(initialDeck?.iconKey ?: "basics") }
    var accentHex by remember(initialDeck) { mutableLongStateOf(initialDeck?.accentHex ?: DeckColorOptions.first()) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (initialDeck == null) "Новая колода" else "Редактировать колоду",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Название колоды *") },
                placeholder = { Text("Например: Подготовка к IELTS") },
                singleLine = true,
                isError = validationError != null,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание") },
                placeholder = { Text("Краткое описание тематики набора") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (validationError != null) {
                Text(
                    text = validationError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Text(text = "Уровень сложности", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DeckLevelOptions, key = { it }) { option ->
                    FilterChip(
                        selected = level == option,
                        onClick = { level = option },
                        label = { Text(option) }
                    )
                }
            }

            Text(text = "Иконка и цвет акцента", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DeckIconOptions.forEach { key ->
                    val selected = iconKey == key
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) Color(accentHex).copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .border(
                                width = if (selected) 2.dp else 0.dp,
                                color = if (selected) Color(accentHex) else Color.Transparent,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { iconKey = key },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = deckIconForKey(key),
                            contentDescription = key,
                            tint = if (selected) Color(accentHex) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DeckColorOptions.forEach { hex ->
                    val selected = accentHex == hex
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selected) 3.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { accentHex = hex }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = { onSave(title, description, level, iconKey, accentHex) },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(text = if (initialDeck == null) "Создать колоду" else "Сохранить изменения")
            }
        }
    }
}
