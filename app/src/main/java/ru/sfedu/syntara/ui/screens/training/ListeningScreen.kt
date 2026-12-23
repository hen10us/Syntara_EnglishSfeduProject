package ru.sfedu.syntara.ui.screens.training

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.domain.model.SpeechAccent
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.components.LevelTagChip
import ru.sfedu.syntara.ui.theme.LexiTheme

/** Displays the listening comprehension training screen with US/UK TTS playback, choice and dictation sub-modes, and session summary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningScreen(
    viewModel: ListeningViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val ttsError by viewModel.ttsError.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val extended = LexiTheme.extended

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Аудирование", style = MaterialTheme.typography.titleMedium)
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
                actions = {
                    Row(
                        modifier = Modifier.padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SpeechAccent.entries.forEach { acc ->
                            FilterChip(
                                selected = state.accent == acc,
                                onClick = { viewModel.setAccent(acc) },
                                label = { Text(acc.badge, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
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
                        title = "Недостаточно слов",
                        description = "Добавьте карточки в колоду, чтобы тренировать восприятие на слух."
                    )
                }
            }

            state.isCompleted -> {
                TrainingSummaryView(
                    title = "Аудирование (${state.subMode.labelRu})",
                    deckTitle = state.deckTitle,
                    correctCount = state.correctCount,
                    totalCount = state.questions.size,
                    durationSeconds = state.durationSeconds,
                    onRetry = viewModel::loadSession,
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
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Вопрос ${state.currentIndex + 1} из ${state.questions.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LevelTagChip(level = question.card.cefrLevel)
                    }

                    AnimatedLinearProgress(progress = state.progress)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ListeningSubMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.subMode == mode,
                                onClick = { viewModel.setSubMode(mode) },
                                label = { Text(mode.labelRu) }
                            )
                        }
                    }

                    // Audio stage card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = if (state.subMode == ListeningSubMode.CHOICE) {
                                    "Прослушайте и выберите перевод"
                                } else {
                                    "Прослушайте и запишите английское слово"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.speakCurrentWord(slow = false)
                                    },
                                    shape = CircleShape,
                                    color = if (isSpeaking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(72.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "Произнести слово",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }

                                FilledTonalButton(
                                    onClick = { viewModel.speakCurrentWord(slow = true) },
                                    modifier = Modifier.defaultMinSize(minHeight = 52.dp),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("0.7×", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (ttsError != null) {
                                Text(
                                    text = ttsError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center
                                )
                            }

                            if (state.isAnswered) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (state.isLastAnswerCorrect) extended.successContainer else MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = question.card.english,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (state.isLastAnswerCorrect) extended.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        if (question.card.transcription.isNotBlank()) {
                                            Text(
                                                text = question.card.transcription,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (state.isLastAnswerCorrect) extended.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                        Text(
                                            text = question.card.russian,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = if (state.isLastAnswerCorrect) extended.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        if (question.card.exampleEn.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = question.card.exampleEn,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontStyle = FontStyle.Italic,
                                                textAlign = TextAlign.Center,
                                                color = if (state.isLastAnswerCorrect) extended.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.subMode == ListeningSubMode.CHOICE) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            question.options.forEach { option ->
                                val isSelected = state.selectedOption == option
                                val isCorrect = option == question.correctTranslation

                                val containerColor: Color
                                val borderColor: Color
                                val contentColor: Color
                                when {
                                    !state.isAnswered -> {
                                        containerColor = MaterialTheme.colorScheme.surface
                                        borderColor = MaterialTheme.colorScheme.outlineVariant
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    }
                                    isCorrect -> {
                                        containerColor = extended.successContainer
                                        borderColor = extended.success
                                        contentColor = extended.onSuccessContainer
                                    }
                                    isSelected -> {
                                        containerColor = MaterialTheme.colorScheme.errorContainer
                                        borderColor = MaterialTheme.colorScheme.error
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    }
                                    else -> {
                                        containerColor = MaterialTheme.colorScheme.surface
                                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (!state.isAnswered) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.selectChoiceOption(option)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 56.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = containerColor,
                                    border = BorderStroke(1.5.dp, borderColor)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = contentColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (state.isAnswered && isCorrect) {
                                            Icon(Icons.Rounded.CheckCircle, null, tint = extended.success)
                                        } else if (state.isAnswered && isSelected && !isCorrect) {
                                            Icon(Icons.Rounded.Cancel, null, tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Dictation mode
                        OutlinedTextField(
                            value = state.dictationInput,
                            onValueChange = viewModel::onDictationInputChange,
                            label = { Text("Введите услышанное слово") },
                            placeholder = { Text("Например: architecture") },
                            singleLine = true,
                            enabled = !state.isAnswered,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (!state.isAnswered && state.dictationInput.isNotBlank()) {
                                        viewModel.checkDictation()
                                    }
                                }
                            )
                        )

                        if (!state.isAnswered) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.checkDictation()
                                },
                                enabled = state.dictationInput.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 52.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Проверить написание")
                            }
                        }
                    }

                    if (state.isAnswered) {
                        Button(
                            onClick = viewModel::nextQuestion,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                if (state.currentIndex + 1 >= state.questions.size) "Завершить тренировку"
                                else "Следующее слово"
                            )
                        }
                    }
                }
            }
        }
    }
}
