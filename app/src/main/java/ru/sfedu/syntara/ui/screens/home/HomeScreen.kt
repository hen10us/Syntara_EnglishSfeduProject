package ru.sfedu.syntara.ui.screens.home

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.ProgressOverview
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.ui.components.AnimatedLinearProgress
import ru.sfedu.syntara.ui.components.CircularProgressRing
import ru.sfedu.syntara.ui.components.DeckIconBadge
import ru.sfedu.syntara.ui.components.LevelTagChip
import ru.sfedu.syntara.ui.components.SectionHeader
import ru.sfedu.syntara.ui.theme.LexiTheme
import java.time.LocalTime

/**
 * Main dashboard screen showing daily review progress, streak, training modes, control test banner, and deck previews.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenDeck: (Long) -> Unit,
    onStartTraining: (TrainingMode, Long) -> Unit,
    onSelectDeckForTraining: (TrainingMode) -> Unit,
    onOpenDictionary: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPlacementTest: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Доброе утро"
            in 12..17 -> "Добрый день"
            in 18..22 -> "Добрый вечер"
            else -> "Доброй ночи"
        }
    }

    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val defaultDeckId = state.decks.firstOrNull()?.deck?.id ?: -1L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Синтара",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onOpenPlacementTest,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = state.userLevel.code,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    StreakBadgePill(
                        streakDays = state.overview.currentStreakDays,
                        onClick = onOpenProfile
                    )
                }
            }
        }

        item(key = "hero") {
            DailyHeroCard(
                overview = state.overview,
                onStartReview = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onStartTraining(TrainingMode.FLASHCARDS, -1L)
                }
            )
        }

        item(key = "quick_modes_header") {
            SectionHeader(
                title = "Интерактивные тренировки",
                subtitle = "Выбери режим и колоду для занятия на 3–5 минут"
            )
        }

        item(key = "quick_modes_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrainingModeCard(
                        title = "Флэш-карточки",
                        subtitle = "3D-переворот",
                        icon = Icons.Rounded.Style,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectDeckForTraining(TrainingMode.FLASHCARDS) }
                    )
                    TrainingModeCard(
                        title = "Выбор перевода",
                        subtitle = "4 варианта",
                        icon = Icons.Rounded.Quiz,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectDeckForTraining(TrainingMode.MULTIPLE_CHOICE) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrainingModeCard(
                        title = "Сбор слова",
                        subtitle = "Из букв",
                        icon = Icons.Rounded.Abc,
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectDeckForTraining(TrainingMode.WORD_BUILDER) }
                    )
                    TrainingModeCard(
                        title = "Пары слов",
                        subtitle = "Сопоставление",
                        icon = Icons.AutoMirrored.Rounded.CompareArrows,
                        accent = LexiTheme.extended.success,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectDeckForTraining(TrainingMode.MATCH_PAIRS) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrainingModeCard(
                        title = "Аудирование",
                        subtitle = "Слух и диктант (US/UK)",
                        icon = Icons.Rounded.Headphones,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelectDeckForTraining(TrainingMode.LISTENING) }
                    )
                }
            }
        }

        item(key = "control_test_banner") {
            ControlTestBannerCard(
                dueCount = state.overview.dueForReviewCount,
                onStartTest = { onStartTraining(TrainingMode.CONTROL_TEST, -1L) }
            )
        }

        item(key = "decks_header") {
            SectionHeader(
                title = "Твои колоды",
                subtitle = "${state.overview.learnedWords} из ${state.overview.totalWords} слов выучено",
                actionLabel = "Все колоды",
                onActionClick = onOpenDictionary
            )
        }

        item(key = "decks_carousel") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 8.dp)
            ) {
                items(
                    items = state.decks,
                    key = { it.deck.id }
                ) { deckStats ->
                    DeckPreviewCard(
                        deckStats = deckStats,
                        onClick = { onOpenDeck(deckStats.deck.id) }
                    )
                }
            }
        }

        if (defaultDeckId > 0L) {
            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun StreakBadgePill(
    streakDays: Int,
    onClick: () -> Unit
) {
    val extended = LexiTheme.extended
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = extended.streakFlame.copy(alpha = 0.14f),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = "Ударный режим",
                tint = extended.streakFlame,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "$streakDays дн.",
                style = MaterialTheme.typography.labelLarge,
                color = extended.streakFlame,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun DailyHeroCard(
    overview: ProgressOverview,
    onStartReview: () -> Unit
) {
    val extended = LexiTheme.extended
    val goalProgress = if (overview.dailyGoalWords == 0) 0f
    else (overview.todayReviewedWords.toFloat() / overview.dailyGoalWords.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.linearGradient(
                    colors = listOf(extended.heroStart, extended.heroEnd)
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Цель на сегодня",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = if (overview.dueForReviewCount > 0) {
                            "${overview.dueForReviewCount} слов ждут повторения"
                        } else {
                            "Все слова повторены!"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    Text(
                        text = "Точность ответов: ${overview.overallAccuracyPercent}% • Сессий: ${overview.totalSessions}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                CircularProgressRing(
                    progress = goalProgress,
                    centerTitle = "${overview.todayReviewedWords}/${overview.dailyGoalWords}",
                    centerSubtitle = "слов",
                    size = 86.dp,
                    strokeWidth = 8.dp,
                    progressColor = Color(0xFFFFC857),
                    trackColor = Color.White.copy(alpha = 0.22f)
                )
            }

            Button(
                onClick = onStartReview,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF0A4E52)
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Начать повторение по карточкам",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TrainingModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 112.dp),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ControlTestBannerCard(
    dueCount: Int,
    onStartTest: () -> Unit
) {
    Card(
        onClick = onStartTest,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(MaterialTheme.colorScheme.secondary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.FactCheck,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Контрольное тестирование",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Проверь усвоение ($dueCount слов на повторении) и обнови статусы",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun DeckPreviewCard(
    deckStats: DeckWithStats,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(216.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                DeckIconBadge(
                    iconKey = deckStats.deck.iconKey,
                    accentHex = deckStats.deck.accentHex,
                    size = 44.dp
                )
                LevelTagChip(level = deckStats.deck.levelTag)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = deckStats.deck.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${deckStats.learnedCards} / ${deckStats.totalCards} выучено",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedLinearProgress(
                progress = deckStats.progress,
                color = Color(deckStats.deck.accentHex)
            )
        }
    }
}
