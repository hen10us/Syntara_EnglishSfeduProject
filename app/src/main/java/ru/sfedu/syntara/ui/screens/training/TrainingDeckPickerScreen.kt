package ru.sfedu.syntara.ui.screens.training

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.DeckIconBadge
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.components.LevelTagChip
import ru.sfedu.syntara.ui.theme.LexiTheme

private data class TrainingModeVisuals(
    val icon: ImageVector,
    val accentColor: Color,
    val roundHintRu: String
)

@Composable
private fun modeVisuals(mode: TrainingMode): TrainingModeVisuals = when (mode) {
    TrainingMode.FLASHCARDS -> TrainingModeVisuals(
        icon = Icons.Rounded.Style,
        accentColor = MaterialTheme.colorScheme.primary,
        roundHintRu = "До 12 карточек за сессию • 3D-переворот и самооценка SM-2"
    )
    TrainingMode.MULTIPLE_CHOICE -> TrainingModeVisuals(
        icon = Icons.Rounded.Quiz,
        accentColor = MaterialTheme.colorScheme.secondary,
        roundHintRu = "До 10 вопросов • Выбор верного перевода из 4 вариантов"
    )
    TrainingMode.WORD_BUILDER -> TrainingModeVisuals(
        icon = Icons.Rounded.Abc,
        accentColor = MaterialTheme.colorScheme.tertiary,
        roundHintRu = "До 8 слов • Сборка английского слова из букв с подсказками"
    )
    TrainingMode.MATCH_PAIRS -> TrainingModeVisuals(
        icon = Icons.AutoMirrored.Rounded.CompareArrows,
        accentColor = LexiTheme.extended.success,
        roundHintRu = "До 6 пар за раунд • Сопоставление слов и переводов"
    )
    TrainingMode.LISTENING -> TrainingModeVisuals(
        icon = Icons.Rounded.Headphones,
        accentColor = MaterialTheme.colorScheme.primary,
        roundHintRu = "До 10 заданий • Озвучка US/UK, выбор перевода и диктант"
    )
    TrainingMode.CONTROL_TEST -> TrainingModeVisuals(
        icon = Icons.AutoMirrored.Rounded.FactCheck,
        accentColor = MaterialTheme.colorScheme.primary,
        roundHintRu = mode.subtitleRu
    )
}

/** Displays a CEFR-filterable list of decks so the user can choose an eligible deck before starting a training mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingDeckPickerScreen(
    viewModel: TrainingDeckPickerViewModel,
    onBack: () -> Unit,
    onStartDeckTraining: (TrainingMode, Long) -> Unit,
    onOpenDictionary: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val visuals = modeVisuals(state.mode)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.mode.titleRu,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Выберите колоду для тренировки",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Назад"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            state.allDecks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        title = "У вас пока нет колод",
                        description = "Создайте собственную колоду или импортируйте JSON-пакет в разделе «Словарь».",
                        actionLabel = "Перейти в словарь",
                        onAction = onOpenDictionary
                    )
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "mode_banner") {
                            ModeContextBanner(
                                visuals = visuals,
                                deckCount = state.allDecks.size
                            )
                        }

                        item(key = "level_filters") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item(key = "lvl_all") {
                                    FilterChip(
                                        selected = state.selectedLevelFilter == null,
                                        onClick = { viewModel.selectLevelFilter(null) },
                                        label = { Text("Все") }
                                    )
                                }
                                items(CefrLevel.entries, key = { it.code }) { level ->
                                    FilterChip(
                                        selected = state.selectedLevelFilter.equals(level.code, ignoreCase = true),
                                        onClick = { viewModel.selectLevelFilter(level.code) },
                                        label = { Text(level.code) }
                                    )
                                }
                            }
                        }

                        if (state.visibleDecks.isEmpty()) {
                            item(key = "empty_filter") {
                                EmptyStateCard(
                                    title = "Нет колод уровня ${state.selectedLevelFilter}",
                                    description = "Выберите другой уровень CEFR или покажите все доступные колоды.",
                                    actionLabel = "Показать все уровни",
                                    onAction = { viewModel.selectLevelFilter(null) }
                                )
                            }
                        } else {
                            items(
                                items = state.visibleDecks,
                                key = { it.deck.id }
                            ) { deckStats ->
                                val isEligible = deckStats.totalCards >= state.minRequiredCards
                                val isSelected = isEligible && state.selectedDeckId == deckStats.deck.id
                                DeckPickerItemCard(
                                    deckStats = deckStats,
                                    minRequiredCards = state.minRequiredCards,
                                    isEligible = isEligible,
                                    isSelected = isSelected,
                                    accentColor = visuals.accentColor,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectDeck(deckStats.deck.id)
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        tonalElevation = 0.dp
                    ) {
                        Button(
                            onClick = {
                                val targetId = state.selectedDeck?.deck?.id ?: return@Button
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartDeckTraining(state.mode, targetId)
                            },
                            enabled = state.canStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .defaultMinSize(minHeight = 56.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = state.selectedDeck?.let { "Начать • ${it.deck.title}" }
                                    ?: "Выберите колоду",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeContextBanner(
    visuals: TrainingModeVisuals,
    deckCount: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = visuals.accentColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, visuals.accentColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(visuals.accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visuals.icon,
                    contentDescription = null,
                    tint = visuals.accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Доступно колод: $deckCount",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = visuals.accentColor
                )
                Text(
                    text = visuals.roundHintRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DeckPickerItemCard(
    deckStats: DeckWithStats,
    minRequiredCards: Int,
    isEligible: Boolean,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = isEligible,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isEligible) 1f else 0.55f),
        shape = MaterialTheme.shapes.large,
        color = if (isSelected) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = deckStats.deck.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isEligible) {
                    Icon(
                        imageVector = if (isSelected) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = if (isSelected) "Выбрано" else "Не выбрано",
                        tint = if (isSelected) accentColor else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            if (isEligible) {
                AnimatedLinearProgress(
                    progress = deckStats.progress,
                    color = Color(deckStats.deck.accentHex),
                    height = 6.dp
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
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    text = if (deckStats.totalCards == 0) {
                        "В колоде пока нет карточек"
                    } else {
                        "Нужно минимум $minRequiredCards карточки (сейчас ${deckStats.totalCards})"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
