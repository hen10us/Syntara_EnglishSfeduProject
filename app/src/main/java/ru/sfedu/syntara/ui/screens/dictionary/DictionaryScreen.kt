package ru.sfedu.syntara.ui.screens.dictionary

import android.graphics.BitmapFactory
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.data.audio.SpeechManager
import ru.sfedu.syntara.data.content.QrCodeHelper
import ru.sfedu.syntara.data.content.RemotePackItem
import ru.sfedu.syntara.domain.model.AiProvider
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.WordCard
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.DeckIconBadge
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.components.ImportPackPreviewDialog
import ru.sfedu.syntara.ui.components.LevelTagChip
import ru.sfedu.syntara.ui.components.ShareDeckBottomSheet
import ru.sfedu.syntara.ui.components.SpeakIconButton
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
private val AiTopicSuggestions = listOf(
    "Собеседование в IT",
    "Стартапы и продукт",
    "Кино и сериалы",
    "Медицина и аптека",
    "Защита диплома"
)

/** Displays the user's deck library, global word search, remote catalog, AI deck generator, and QR/JSON import-export flows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    viewModel: DictionaryViewModel,
    speechManager: SpeechManager,
    onOpenDeck: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDeckSheet by remember { mutableStateOf(false) }
    var showHubSheet by remember { mutableStateOf(false) }
    var hubInitialTab by remember { mutableIntStateOf(0) }
    var editingDeck by remember { mutableStateOf<Deck?>(null) }
    var sharingDeck by remember { mutableStateOf<Deck?>(null) }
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

    val pickQrImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.Default) {
                        val stream = context.contentResolver.openInputStream(uri)
                            ?: throw IllegalStateException("Не удалось открыть изображение")
                        val bitmap = stream.use { BitmapFactory.decodeStream(it) }
                            ?: throw IllegalStateException("Файл не является корректным изображением")
                        QrCodeHelper.decodeQrFromBitmap(bitmap)
                            ?: throw IllegalArgumentException("QR-код на изображении не найден. Попробуйте обрезать скриншот ближе к QR-коду или используйте PNG-экспорт.")
                    }
                }.onSuccess { decodedText ->
                    viewModel.handleShareOrHttpsLink(decodedText)
                }.onFailure { err ->
                    viewModel.notifyExportError(err.message ?: "Ошибка распознавания QR-кода")
                }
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Словарь и колоды",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Облачный каталог паков, ИИ-генерация и обмен по QR/ссылкам",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                viewModel.clearPackStatus()
                                hubInitialTab = 0
                                showHubSheet = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Каталог", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        FilledTonalButton(
                            onClick = {
                                viewModel.clearPackStatus()
                                viewModel.clearAiPreview()
                                hubInitialTab = 1
                                showHubSheet = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ИИ-колода", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.clearPackStatus()
                                hubInitialTab = 2
                                showHubSheet = true
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 46.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.QrCode2, "Импорт QR", modifier = Modifier.size(20.dp))
                        }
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
                                viewModel.onStatusFilterChange(if (state.selectedStatus == status) null else status)
                            },
                            label = { Text(status.titleRu) }
                        )
                    }
                }
            }

            if (state.isWordSearchActive) {
                item(key = "words_header") {
                    Text(
                        text = "Найденные слова (${state.matchingCards.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (state.matchingCards.isEmpty()) {
                    item(key = "no_words") {
                        EmptyStateCard(
                            title = "Ничего не найдено",
                            description = "Попробуйте изменить запрос или сбросьте фильтр статуса."
                        )
                    }
                } else {
                    items(state.matchingCards, key = { "card_${it.id}" }) { card ->
                        SearchWordResultCard(
                            card = card,
                            deckTitle = state.deckTitlesById[card.deckId].orEmpty(),
                            onSpeak = { speechManager.speak(card.english, state.speechAccent, slow = false) },
                            onClick = { onOpenDeck(card.deckId) }
                        )
                    }
                }
            } else {
                if (state.decks.isEmpty()) {
                    item(key = "empty_decks") {
                        EmptyStateCard(
                            title = "Пока нет колод",
                            description = "Создайте первую колоду, скачайте пак из каталога или сгенерируйте её с ИИ.",
                            actionLabel = "Открыть каталог",
                            onAction = {
                                hubInitialTab = 0
                                showHubSheet = true
                            }
                        )
                    }
                } else {
                    items(state.decks, key = { it.deck.id }) { deckStats ->
                        DeckListItemCard(
                            deckStats = deckStats,
                            onClick = { onOpenDeck(deckStats.deck.id) },
                            onShare = { sharingDeck = deckStats.deck },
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
            onSave = { title, desc, level, iconKey, accent ->
                viewModel.saveDeck(
                    existingDeck = editingDeck,
                    title = title,
                    description = desc,
                    levelTag = level,
                    iconKey = iconKey,
                    accentHex = accent
                ) {
                    showDeckSheet = false
                }
            }
        )
    }

    if (showHubSheet) {
        LibraryHubBottomSheet(
            initialTab = hubInitialTab,
            state = state,
            onDismiss = { showHubSheet = false },
            onClearPackStatus = viewModel::clearPackStatus,
            onLoadCatalog = viewModel::loadRemoteCatalog,
            onInstallPack = viewModel::installRemotePack,
            onGenerateAi = viewModel::generateDeckWithAi,
            onSelectAiProvider = viewModel::selectAiProvider,
            onSaveAiKey = viewModel::saveUserAiKey,
            onConfirmSaveAiDeck = {
                viewModel.confirmSaveAiDeck { showHubSheet = false }
            },
            onClearAiPreview = viewModel::clearAiPreview,
            onSubmitLink = viewModel::handleShareOrHttpsLink,
            onPickLocalFile = {
                openJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onPickQrImage = {
                pickQrImageLauncher.launch("image/*")
            }
        )
    }

    sharingDeck?.let { targetDeck ->
        val deckCards = remember(targetDeck.id, state.allCards) {
            state.allCards.filter { it.deckId == targetDeck.id }
        }
        ShareDeckBottomSheet(
            deck = targetDeck,
            cards = deckCards,
            onDismiss = { sharingDeck = null },
            onExportFullJson = {
                viewModel.exportDeckJson(targetDeck.id) { fileName, json ->
                    pendingExportJson = fileName to json
                    createJsonLauncher.launch(fileName)
                }
            }
        )
    }

    state.hub.pendingShareImport?.let { pack ->
        val multiPart = state.hub.pendingMultiPart
        ImportPackPreviewDialog(
            pack = pack,
            sourceLabel = if (multiPart != null) {
                "Составной QR (${multiPart.receivedParts.size}/${multiPart.totalParts})"
            } else {
                "QR-код / ссылка syntara://"
            },
            multiPartSnapshot = multiPart,
            onScanMorePart = if (multiPart != null && !multiPart.isComplete) {
                {
                    viewModel.dismissPendingShareImport()
                    pickQrImageLauncher.launch("image/*")
                }
            } else null,
            onConfirm = {
                viewModel.confirmPendingShareImport { showHubSheet = false }
            },
            onDismiss = viewModel::dismissPendingShareImport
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
private fun LibraryHubBottomSheet(
    initialTab: Int,
    state: DictionaryUiState,
    onDismiss: () -> Unit,
    onClearPackStatus: () -> Unit,
    onLoadCatalog: (Boolean) -> Unit,
    onInstallPack: (RemotePackItem) -> Unit,
    onGenerateAi: (topic: String, level: CefrLevel, count: Int) -> Unit,
    onSelectAiProvider: (AiProvider) -> Unit,
    onSaveAiKey: (String) -> Unit,
    onConfirmSaveAiDeck: () -> Unit,
    onClearAiPreview: () -> Unit,
    onSubmitLink: (String) -> Unit,
    onPickLocalFile: () -> Unit,
    onPickQrImage: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabs = listOf("Каталог", "ИИ-колода", "QR / Файл")

    LaunchedEffect(selectedTab) {
        if (selectedTab == 0) onLoadCatalog(false)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Библиотека и импорт",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.packStatusMessage?.let { msg ->
                    PackStatusBanner(
                        message = msg,
                        isError = state.packStatusIsError,
                        onDismiss = onClearPackStatus
                    )
                }

                when (selectedTab) {
                    0 -> RemoteCatalogTab(
                        hub = state.hub,
                        onRefresh = { onLoadCatalog(true) },
                        onInstall = onInstallPack
                    )
                    1 -> AiGeneratorTab(
                        hub = state.hub,
                        onGenerate = onGenerateAi,
                        onSelectProvider = onSelectAiProvider,
                        onSaveKey = onSaveAiKey,
                        onConfirmSave = onConfirmSaveAiDeck,
                        onClearPreview = onClearAiPreview
                    )
                    else -> ShareAndFileTab(
                        isImporting = state.isImportingPack,
                        onSubmitLink = onSubmitLink,
                        onPickLocalFile = onPickLocalFile,
                        onPickQrImage = onPickQrImage
                    )
                }
            }
        }
    }
}

@Composable
private fun RemoteCatalogTab(
    hub: HubUiState,
    onRefresh: () -> Unit,
    onInstall: (RemotePackItem) -> Unit
) {
    val extended = LexiTheme.extended
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Облачный каталог GitHub",
            style = MaterialTheme.typography.titleMedium
        )
        IconButton(onClick = onRefresh, enabled = !hub.isLoadingCatalog) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить каталог")
        }
    }

    Text(
        text = "Скачивайте тематические наборы (355+ новых слов и 16 правил) в 1 клик. После установки всё работает офлайн.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (hub.catalogError != null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = extended.warningContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = hub.catalogError,
                style = MaterialTheme.typography.bodySmall,
                color = extended.onWarningContainer,
                modifier = Modifier.padding(10.dp)
            )
        }
    }

    when {
        hub.isLoadingCatalog -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        hub.catalog == null || hub.catalog.packs.isEmpty() -> {
            EmptyStateCard(
                title = "Каталог пуст",
                description = "Нажмите «Обновить», чтобы загрузить список пакетов."
            )
        }
        else -> {
            hub.catalog.packs.forEach { item ->
                val installedVer = hub.installedPackVersions[item.id]
                val isInstalled = installedVer != null && installedVer >= item.version
                val hasUpdate = installedVer != null && installedVer < item.version
                val isInstallingThis = hub.installingPackId == item.id

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LevelTagChip(level = item.levelTag)
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "~${item.sizeKb} КБ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.description.isNotBlank()) {
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badgeText = when {
                                item.cardsCount > 0 -> "${item.cardsCount} слов • v${item.version}"
                                else -> "${item.grammarCount} правил • v${item.version}"
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            when {
                                isInstallingThis -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Text("Загрузка…", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                isInstalled -> {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = extended.success, modifier = Modifier.size(18.dp))
                                        Text("Установлен", style = MaterialTheme.typography.labelMedium, color = extended.success)
                                    }
                                }
                                hasUpdate -> {
                                    Button(
                                        onClick = { onInstall(item) },
                                        enabled = hub.installingPackId == null,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text("Обновить")
                                    }
                                }
                                else -> {
                                    FilledTonalButton(
                                        onClick = { onInstall(item) },
                                        enabled = hub.installingPackId == null,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Скачать")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiGeneratorTab(
    hub: HubUiState,
    onGenerate: (topic: String, level: CefrLevel, count: Int) -> Unit,
    onSelectProvider: (AiProvider) -> Unit,
    onSaveKey: (String) -> Unit,
    onConfirmSave: () -> Unit,
    onClearPreview: () -> Unit
) {
    val extended = LexiTheme.extended
    var topic by remember { mutableStateOf("") }
    var level by remember { mutableStateOf(CefrLevel.B1) }
    var cardCount by remember { mutableIntStateOf(10) }
    var keyDraft by remember { mutableStateOf("") }
    var showKeyEditor by remember(hub.aiProvider) {
        mutableStateOf(hub.aiProvider.requiresKey && !hub.hasAiApiKey)
    }

    Text(
        text = "ИИ-генератор колод",
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        text = "Введите любую тему — подберём слова с IPA-транскрипцией, переводом и примерами. По умолчанию работает бесплатно без ключа.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(AiProvider.entries, key = { it.code }) { provider ->
            FilterChip(
                selected = hub.aiProvider == provider,
                onClick = { onSelectProvider(provider) },
                label = { Text(provider.titleRu, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }

    if (!hub.aiProvider.requiresKey) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = extended.successContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Бесплатный режим активен — API-ключ не требуется (${hub.aiProvider.subtitleRu})",
                style = MaterialTheme.typography.labelMedium,
                color = extended.onSuccessContainer,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (hub.hasAiApiKey) extended.successContainer else extended.warningContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hub.hasAiApiKey) {
                        "Ключ для ${hub.aiProvider.titleRu} подключён"
                    } else {
                        "Нужен ключ для ${hub.aiProvider.titleRu}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hub.hasAiApiKey) extended.onSuccessContainer else extended.onWarningContainer,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showKeyEditor = !showKeyEditor }) {
                    Text(if (showKeyEditor) "Скрыть" else "Настроить")
                }
            }
        }

        AnimatedVisibility(visible = showKeyEditor) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    label = { Text("API-ключ (${hub.aiProvider.titleRu})") },
                    placeholder = { Text(hub.aiProvider.keyHint) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onSaveKey(keyDraft)
                        keyDraft = ""
                        showKeyEditor = false
                    },
                    enabled = keyDraft.isNotBlank(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Сохранить ключ локально")
                }
            }
        }
    }

    OutlinedTextField(
        value = topic,
        onValueChange = { topic = it },
        label = { Text("Тема колоды") },
        placeholder = { Text("Например: Архитектура микросервисов") },
        singleLine = true,
        enabled = !hub.isGeneratingAi,
        modifier = Modifier.fillMaxWidth()
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(AiTopicSuggestions, key = { it }) { suggestion ->
            FilterChip(
                selected = topic == suggestion,
                onClick = { topic = suggestion },
                label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }

    Text("Уровень CEFR", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CefrLevel.entries.forEach { lvl ->
            FilterChip(
                selected = level == lvl,
                onClick = { level = lvl },
                label = { Text(lvl.code) }
            )
        }
    }

    Text("Количество слов", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(6, 10, 15).forEach { count ->
            FilterChip(
                selected = cardCount == count,
                onClick = { cardCount = count },
                label = { Text("$count слов") }
            )
        }
    }

    Button(
        onClick = { onGenerate(topic, level, cardCount) },
        enabled = !hub.isGeneratingAi && topic.trim().length >= 2,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        if (hub.isGeneratingAi) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Генерация карточек…")
        } else {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Сгенерировать колоду")
        }
    }

    hub.aiError?.let { err ->
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    hub.aiPreview?.let { preview ->
        val deck = preview.pack.decks.firstOrNull()
        if (deck != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LevelTagChip(level = deck.deck.levelTag)
                        Text(
                            text = deck.deck.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = "${deck.cards.size} карточек • ${preview.modelUsed}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    deck.cards.take(6).forEach { card ->
                        Text(
                            text = "• ${card.english} ${card.transcription} — ${card.russian}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (deck.cards.size > 6) {
                        Text(
                            text = "…и ещё ${deck.cards.size - 6}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onConfirmSave,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Сохранить в словарь")
                        }
                        OutlinedButton(
                            onClick = onClearPreview,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Сбросить")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareAndFileTab(
    isImporting: Boolean,
    onSubmitLink: (String) -> Unit,
    onPickLocalFile: () -> Unit,
    onPickQrImage: () -> Unit
) {
    var urlInput by remember { mutableStateOf("") }
    var showSchemaHint by remember { mutableStateOf(false) }

    Text(
        text = "Импорт по QR, ссылке или JSON",
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        text = "Откройте колоду от друга через скриншот QR-кода, ссылку syntara://import?... или скачайте пакет по HTTPS.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Button(
        onClick = onPickQrImage,
        enabled = !isImporting,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Импорт QR-кода из галереи / скриншота")
    }

    OutlinedTextField(
        value = urlInput,
        onValueChange = { urlInput = it },
        label = { Text("Ссылка syntara:// или https://") },
        placeholder = { Text("syntara://import?pack=... или https://...") },
        singleLine = true,
        enabled = !isImporting,
        modifier = Modifier.fillMaxWidth()
    )

    FilledTonalButton(
        onClick = { onSubmitLink(urlInput) },
        enabled = !isImporting && urlInput.isNotBlank(),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        if (isImporting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Обработка…")
        } else {
            Icon(Icons.Rounded.CloudDownload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Импортировать по ссылке")
        }
    }

    OutlinedButton(
        onClick = onPickLocalFile,
        enabled = !isImporting,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Выбрать JSON-файл на устройстве")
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

@Composable
private fun DeckListItemCard(
    deckStats: DeckWithStats,
    onClick: () -> Unit,
    onShare: () -> Unit,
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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DeckIconBadge(
                        iconKey = deckStats.deck.iconKey,
                        accentHex = deckStats.deck.accentHex,
                        size = 48.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Поделиться QR / ссылкой",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onExport) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = "Экспортировать в JSON",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
    onSpeak: () -> Unit,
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
            Spacer(modifier = Modifier.width(6.dp))
            SpeakIconButton(onClick = onSpeak, contentDescription = "Озвучить слово")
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
                label = { Text("Название колоды") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание (необязательно)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Уровень", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DeckLevelOptions, key = { it }) { opt ->
                    FilterChip(
                        selected = level == opt,
                        onClick = { level = opt },
                        label = { Text(opt) }
                    )
                }
            }

            Text("Иконка и цвет", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DeckIconOptions.forEach { key ->
                    val selected = iconKey == key
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(accentHex).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant)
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selected) 3.dp else 0.dp,
                                color = MaterialTheme.colorScheme.onSurface,
                                shape = CircleShape
                            )
                            .clickable { accentHex = hex }
                    )
                }
            }

            validationError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = { onSave(title, description, level, iconKey, accentHex) },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (initialDeck == null) "Создать колоду" else "Сохранить изменения")
            }
        }
    }
}
