package ru.sfedu.syntara.ui.screens.training

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.theme.LexiTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordBuilderScreen(
    viewModel: WordBuilderViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val extended = LexiTheme.extended

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Сбор слова из букв", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = state.deckTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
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
                ) { CircularProgressIndicator() }
            }

            state.cards.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        title = "Нет подходящих слов",
                        description = "Добавьте слова длиной от 2 до 14 букв в колоду.",
                        actionLabel = "Назад",
                        onAction = onBack
                    )
                }
            }

            state.isCompleted -> {
                TrainingSummaryView(
                    title = "Сбор слова",
                    deckTitle = state.deckTitle,
                    correctCount = state.correctCount,
                    totalCount = state.cards.size,
                    durationSeconds = state.durationSeconds,
                    onRetry = { viewModel.loadSession() },
                    onFinish = onBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }

            else -> {
                val card = state.currentCard ?: return@Scaffold
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Слово ${state.currentIndex + 1} из ${state.cards.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Собрано: ${state.correctCount}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extended.success
                                )
                            }
                            AnimatedLinearProgress(progress = state.progress)
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Соберите перевод на английском",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = card.russian,
                                    style = MaterialTheme.typography.headlineMedium,
                                    textAlign = TextAlign.Center
                                )
                                if (card.transcription.isNotBlank()) {
                                    Text(
                                        text = "${card.partOfSpeech} • ${state.targetLetters.length} букв",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Answer slots
                        val slotBorderColor = when {
                            !state.isChecked -> MaterialTheme.colorScheme.primary
                            state.isCorrect -> extended.success
                            else -> MaterialTheme.colorScheme.error
                        }
                        val slotBgColor = when {
                            !state.isChecked -> MaterialTheme.colorScheme.surface
                            state.isCorrect -> extended.successContainer
                            else -> MaterialTheme.colorScheme.errorContainer
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val assembled = state.assembledWord
                            repeat(state.targetLetters.length) { idx ->
                                val ch = assembled.getOrNull(idx)
                                Surface(
                                    modifier = Modifier.size(width = 40.dp, height = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (ch != null) slotBgColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(
                                        width = if (ch != null) 1.5.dp else 1.dp,
                                        color = if (ch != null) slotBorderColor else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = ch?.uppercaseChar()?.toString().orEmpty(),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = state.isChecked) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = if (state.isCorrect) extended.successContainer else MaterialTheme.colorScheme.errorContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        tint = if (state.isCorrect) extended.success else MaterialTheme.colorScheme.error
                                    )
                                    Column {
                                        Text(
                                            text = if (state.isCorrect) "Отлично! Верно собрано" else "Правильное слово: ${card.english}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (state.isCorrect) extended.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        if (card.transcription.isNotBlank()) {
                                            Text(
                                                text = card.transcription,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Scrambled 48dp letter tiles
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            state.tiles.forEach { tile ->
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.tapTile(tile.id)
                                    },
                                    enabled = !tile.isUsed && !state.isChecked,
                                    modifier = Modifier.size(50.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (tile.isUsed) {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (tile.isUsed) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                    ),
                                    shadowElevation = if (tile.isUsed) 0.dp else 2.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = tile.char.uppercaseChar().toString(),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (tile.isUsed) {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (!state.isChecked) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = viewModel::useHint,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Подсказка")
                            }
                            OutlinedButton(
                                onClick = viewModel::removeLastLetter,
                                enabled = state.selectedTileIds.isNotEmpty(),
                                modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Удалить букву")
                            }
                            OutlinedButton(
                                onClick = viewModel::clearSelection,
                                enabled = state.selectedTileIds.isNotEmpty(),
                                modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = "Сбросить")
                            }
                        }
                    } else {
                        Button(
                            onClick = viewModel::nextWord,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = if (state.currentIndex + 1 == state.cards.size) "Завершить" else "Дальше",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}
