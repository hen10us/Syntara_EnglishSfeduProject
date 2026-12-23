package ru.sfedu.syntara.ui.screens.training

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.theme.LexiTheme

/** Displays the two-column English-to-Russian pair-matching exercise with mistake tracking and completion summary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchPairsScreen(
    viewModel: MatchPairsViewModel,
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
                        Text("Сопоставление пар", style = MaterialTheme.typography.titleMedium)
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

            state.totalPairs < 2 -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        title = "Нужно минимум 2 карточки",
                        description = "Добавьте хотя бы 2 слова в колоду для игры «Сопоставление пар».",
                        actionLabel = "Назад",
                        onAction = onBack
                    )
                }
            }

            state.isCompleted -> {
                val cleanCorrect = (state.totalPairs - state.mistakes).coerceAtLeast(0)
                TrainingSummaryView(
                    title = "Сопоставление пар",
                    deckTitle = state.deckTitle,
                    correctCount = cleanCorrect,
                    totalCount = state.totalPairs,
                    durationSeconds = state.durationSeconds,
                    onRetry = { viewModel.loadSession() },
                    onFinish = onBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Найдено пар: ${state.matchedIds.size} из ${state.totalPairs}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Ошибок: ${state.mistakes}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (state.mistakes == 0) extended.success else MaterialTheme.colorScheme.error
                            )
                        }
                        AnimatedLinearProgress(
                            progress = if (state.totalPairs == 0) 0f else state.matchedIds.size.toFloat() / state.totalPairs.toFloat()
                        )
                    }

                    Text(
                        text = "Соедините английское слово слева с его переводом справа",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            state.leftEnglish.forEach { item ->
                                MatchTileCard(
                                    text = item.text,
                                    isMatched = item.cardId in state.matchedIds,
                                    isSelected = state.selectedLeftId == item.cardId,
                                    isMismatched = state.mismatchPair?.first == item.cardId,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectLeft(item.cardId)
                                    }
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            state.rightRussian.forEach { item ->
                                MatchTileCard(
                                    text = item.text,
                                    isMatched = item.cardId in state.matchedIds,
                                    isSelected = state.selectedRightId == item.cardId,
                                    isMismatched = state.mismatchPair?.second == item.cardId,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectRight(item.cardId)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchTileCard(
    text: String,
    isMatched: Boolean,
    isSelected: Boolean,
    isMismatched: Boolean,
    onClick: () -> Unit
) {
    val extended = LexiTheme.extended
    val (bg, border, fg) = when {
        isMatched -> Triple(extended.successContainer, extended.success, extended.onSuccessContainer)
        isMismatched -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onErrorContainer)
        isSelected -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimaryContainer)
        else -> Triple(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.onSurface)
    }

    Surface(
        onClick = onClick,
        enabled = !isMatched,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp),
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(if (isSelected || isMatched || isMismatched) 2.dp else 1.dp, border)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected || isMatched) FontWeight.SemiBold else FontWeight.Medium,
                color = fg,
                textAlign = TextAlign.Center
            )
        }
    }
}
