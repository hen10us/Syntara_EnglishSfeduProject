package ru.sfedu.syntara.ui.screens.training

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.components.LevelTagChip
import ru.sfedu.syntara.ui.theme.LexiTheme

/** Displays the multiple-choice translation quiz with instant answer feedback, example sentences, and session summary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultipleChoiceScreen(
    viewModel: MultipleChoiceViewModel,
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
                        Text("Выбор перевода", style = MaterialTheme.typography.titleMedium)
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

            state.questions.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateCard(
                        title = "Недостаточно карточек",
                        description = "Добавьте слова в колоду для запуска тренировки.",
                        actionLabel = "Назад",
                        onAction = onBack
                    )
                }
            }

            state.isCompleted -> {
                TrainingSummaryView(
                    title = "Выбор перевода",
                    deckTitle = state.deckTitle,
                    correctCount = state.correctCount,
                    totalCount = state.questions.size,
                    durationSeconds = state.durationSeconds,
                    onRetry = { viewModel.loadSession() },
                    onFinish = onBack,
                    modifier = Modifier.padding(innerPadding)
                )
            }

            else -> {
                val question = state.currentQuestion ?: return@Scaffold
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
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Вопрос ${state.currentIndex + 1} из ${state.questions.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Верно: ${state.correctCount}",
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
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LevelTagChip(level = question.card.cefrLevel)
                                    Text(
                                        text = "Выберите правильный перевод",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = question.card.english,
                                    style = MaterialTheme.typography.headlineLarge,
                                    textAlign = TextAlign.Center
                                )
                                if (question.card.transcription.isNotBlank()) {
                                    Text(
                                        text = question.card.transcription,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            question.options.forEach { option ->
                                val isSelected = state.selectedOption == option
                                val isCorrectOption = option == question.correctOption

                                val (containerColor, borderColor, contentColor, trailingIcon) = when {
                                    !state.isAnswered -> Quad(
                                        MaterialTheme.colorScheme.surface,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        MaterialTheme.colorScheme.onSurface,
                                        null
                                    )
                                    isCorrectOption -> Quad(
                                        extended.successContainer,
                                        extended.success,
                                        extended.onSuccessContainer,
                                        Icons.Rounded.CheckCircle
                                    )
                                    isSelected -> Quad(
                                        MaterialTheme.colorScheme.errorContainer,
                                        MaterialTheme.colorScheme.error,
                                        MaterialTheme.colorScheme.onErrorContainer,
                                        Icons.Rounded.Cancel
                                    )
                                    else -> Quad(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        MaterialTheme.colorScheme.onSurfaceVariant,
                                        null
                                    )
                                }

                                Surface(
                                    onClick = {
                                        if (!state.isAnswered) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.selectOption(option)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 58.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = containerColor,
                                    border = BorderStroke(1.5.dp, borderColor)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected || (state.isAnswered && isCorrectOption)) {
                                                FontWeight.SemiBold
                                            } else FontWeight.Normal,
                                            color = contentColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (trailingIcon != null) {
                                            Icon(
                                                imageVector = trailingIcon,
                                                contentDescription = null,
                                                tint = borderColor,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = state.isAnswered && question.card.exampleEn.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = question.card.exampleEn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic
                                    )
                                    if (question.card.exampleRu.isNotBlank()) {
                                        Text(
                                            text = question.card.exampleRu,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = viewModel::nextQuestion,
                        enabled = state.isAnswered,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = if (state.currentIndex + 1 == state.questions.size) "Завершить" else "Следующий вопрос",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
