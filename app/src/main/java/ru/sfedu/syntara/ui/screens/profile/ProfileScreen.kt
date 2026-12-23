package ru.sfedu.syntara.ui.screens.profile

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import ru.sfedu.syntara.domain.model.SpeechAccent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import ru.sfedu.syntara.domain.model.AiProvider
import ru.sfedu.syntara.domain.model.CefrLevel
import ru.sfedu.syntara.domain.model.ProgressOverview
import ru.sfedu.syntara.domain.model.ThemePreference
import ru.sfedu.syntara.domain.model.TrainingSession
import ru.sfedu.syntara.ui.components.EmptyStateCard
import ru.sfedu.syntara.ui.theme.LexiTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DailyGoalOptions = listOf(10, 15, 25, 40)

/**
 * User profile screen displaying KPI metrics, 7-day activity chart, mastery breakdown, settings, and session history.
 */
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onRetakePlacementTest: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val extended = LexiTheme.extended

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Профиль и статистика",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Динамика усвоения словаря, ударный режим и настройки",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "kpi_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiStatCard(
                        title = "Выучено слов",
                        value = "${state.overview.learnedWords}",
                        subtitle = "из ${state.overview.totalWords}",
                        icon = Icons.Rounded.School,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        title = "Точность",
                        value = "${state.overview.overallAccuracyPercent}%",
                        subtitle = "по всем ответам",
                        icon = Icons.Rounded.CheckCircle,
                        accent = extended.success,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiStatCard(
                        title = "Ударный режим",
                        value = "${state.overview.currentStreakDays} дн.",
                        subtitle = "рекорд: ${state.overview.bestStreakDays} дн.",
                        icon = Icons.Rounded.LocalFireDepartment,
                        accent = extended.streakFlame,
                        modifier = Modifier.weight(1f)
                    )
                    KpiStatCard(
                        title = "Тренировок",
                        value = "${state.overview.totalSessions}",
                        subtitle = "сегодня: ${state.overview.todayReviewedWords} слов",
                        icon = Icons.Rounded.EmojiEvents,
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item(key = "weekly_chart") {
            WeeklyActivityChartCard(
                days = state.last7Days,
                dailyGoal = state.overview.dailyGoalWords
            )
        }

        item(key = "mastery_donut") {
            MasteryBreakdownCard(overview = state.overview)
        }

        item(key = "settings") {
            SettingsCard(
                userLevel = state.userLevel,
                speechAccent = state.speechAccent,
                aiProvider = state.aiProvider,
                hasAiApiKey = state.hasAiApiKey,
                themePreference = state.themePreference,
                dailyGoal = state.overview.dailyGoalWords,
                dynamicColor = state.dynamicColor,
                onUserLevelSelect = viewModel::setUserLevel,
                onSpeechAccentSelect = viewModel::setSpeechAccent,
                onAiProviderSelect = viewModel::setAiProvider,
                onSaveAiKey = viewModel::setAiApiKey,
                onRetakePlacementTest = onRetakePlacementTest,
                onThemeSelect = viewModel::setTheme,
                onDailyGoalSelect = viewModel::setDailyGoal,
                onDynamicColorToggle = viewModel::setDynamicColor
            )
        }

        item(key = "history_header") {
            Text(
                text = "История тренировок",
                style = MaterialTheme.typography.titleLarge
            )
        }

        if (state.recentSessions.isEmpty()) {
            item(key = "empty_history") {
                EmptyStateCard(
                    title = "Тренировок пока нет",
                    description = "Завершите первую тренировку или контрольный тест — результаты появятся здесь мгновенно."
                )
            }
        } else {
            items(state.recentSessions, key = { it.id }) { session ->
                SessionHistoryRow(session = session)
            }
        }

        item(key = "about_footer") {
            Text(
                text = "Синтара v1.2.0 • Offline-first + Cloud Hub • ЮФУ, ИКТИБ, каф. МОП ЭВМ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun KpiStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WeeklyActivityChartCard(
    days: List<DayBarPoint>,
    dailyGoal: Int
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val goalLineColor = MaterialTheme.colorScheme.tertiary

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Активность за 7 дней", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Повторено слов по дням (цель: $dailyGoal)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val maxVal = maxOf(dailyGoal, days.maxOfOrNull { it.wordsReviewed } ?: 0, 5)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                if (days.isEmpty()) return@Canvas
                val barSlotWidth = size.width / days.size
                val barWidth = (barSlotWidth * 0.46f).coerceAtMost(28.dp.toPx())
                val chartHeight = size.height - 8.dp.toPx()

                // Dashed goal threshold line
                val goalY = chartHeight - (dailyGoal.toFloat() / maxVal.toFloat()) * chartHeight
                drawLine(
                    color = goalLineColor.copy(alpha = 0.65f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )

                days.forEachIndexed { index, point ->
                    val centerX = barSlotWidth * index + barSlotWidth / 2f
                    val left = centerX - barWidth / 2f
                    // Track pill
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                    // Value bar
                    if (point.wordsReviewed > 0) {
                        val heightFraction = (point.wordsReviewed.toFloat() / maxVal.toFloat()).coerceIn(0.08f, 1f)
                        val barHeight = chartHeight * heightFraction
                        drawRoundRect(
                            color = if (point.isToday) secondaryColor else primaryColor,
                            topLeft = Offset(left, chartHeight - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                days.forEach { point ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = point.dayShortRu,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (point.isToday) FontWeight.Bold else FontWeight.Normal,
                            color = if (point.isToday) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${point.wordsReviewed}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MasteryBreakdownCard(overview: ProgressOverview) {
    val extended = LexiTheme.extended
    val learnedColor = extended.success
    val learningColor = extended.warning
    val newColor = extended.info
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val total = overview.totalWords.coerceAtLeast(1)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(104.dp)) {
                    val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Butt)
                    drawArc(trackColor, -90f, 360f, false, style = stroke)

                    val learnedSweep = (overview.learnedWords.toFloat() / total) * 360f
                    val learningSweep = (overview.learningWords.toFloat() / total) * 360f
                    val newSweep = (overview.newWords.toFloat() / total) * 360f

                    var start = -90f
                    if (learnedSweep > 0f) {
                        drawArc(learnedColor, start, learnedSweep, false, style = stroke)
                        start += learnedSweep
                    }
                    if (learningSweep > 0f) {
                        drawArc(learningColor, start, learningSweep, false, style = stroke)
                        start += learningSweep
                    }
                    if (newSweep > 0f) {
                        drawArc(newColor, start, newSweep, false, style = stroke)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${overview.totalWords}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "всего",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Статус словаря", style = MaterialTheme.typography.titleMedium)
                LegendRow("Выучено", overview.learnedWords, learnedColor)
                LegendRow("На изучении", overview.learningWords, learningColor)
                LegendRow("Новые", overview.newWords, newColor)
            }
        }
    }
}

@Composable
private fun LegendRow(label: String, count: Int, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = "$count",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettingsCard(
    userLevel: CefrLevel,
    speechAccent: SpeechAccent,
    aiProvider: AiProvider,
    hasAiApiKey: Boolean,
    themePreference: ThemePreference,
    dailyGoal: Int,
    dynamicColor: Boolean,
    onUserLevelSelect: (CefrLevel) -> Unit,
    onSpeechAccentSelect: (SpeechAccent) -> Unit,
    onAiProviderSelect: (AiProvider) -> Unit,
    onSaveAiKey: (String) -> Unit,
    onRetakePlacementTest: () -> Unit,
    onThemeSelect: (ThemePreference) -> Unit,
    onDailyGoalSelect: (Int) -> Unit,
    onDynamicColorToggle: (Boolean) -> Unit
) {
    val extended = LexiTheme.extended
    var keyDraft by remember { mutableStateOf("") }
    var keyStatusBanner by remember { mutableStateOf<String?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Уровень и персонализация", style = MaterialTheme.typography.titleMedium)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Ваш уровень английского (${userLevel.code} — ${userLevel.titleRu})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CefrLevel.entries.forEach { lvl ->
                        FilterChip(
                            selected = userLevel == lvl,
                            onClick = { onUserLevelSelect(lvl) },
                            label = { Text(lvl.code) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = onRetakePlacementTest,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Пройти входной тест уровня заново")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Тема оформления",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = themePreference == pref,
                            onClick = { onThemeSelect(pref) },
                            label = { Text(pref.titleRu) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Ежедневная цель (слов в день)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DailyGoalOptions.forEach { goal ->
                        FilterChip(
                            selected = dailyGoal == goal,
                            onClick = { onDailyGoalSelect(goal) },
                            label = { Text("$goal") }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Акцент озвучки (TTS)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpeechAccent.entries.forEach { acc ->
                        FilterChip(
                            selected = speechAccent == acc,
                            onClick = { onSpeechAccentSelect(acc) },
                            label = { Text(acc.labelRu) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "ИИ-генератор колод",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AiProvider.entries, key = { it.code }) { provider ->
                        FilterChip(
                            selected = aiProvider == provider,
                            onClick = {
                                onAiProviderSelect(provider)
                                keyStatusBanner = null
                            },
                            label = { Text(provider.titleRu, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text(
                    text = if (!aiProvider.requiresKey) {
                        "Статус: бесплатно без API-ключа (${aiProvider.subtitleRu})"
                    } else if (hasAiApiKey) {
                        "Статус: ключ для ${aiProvider.titleRu} сохранён локально"
                    } else {
                        "Статус: требуется API-ключ для ${aiProvider.titleRu}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!aiProvider.requiresKey || hasAiApiKey) extended.success else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (aiProvider.requiresKey) {
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = {
                            keyDraft = it
                            keyStatusBanner = null
                        },
                        label = { Text("API-ключ (${aiProvider.titleRu})") },
                        placeholder = { Text(aiProvider.keyHint) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onSaveAiKey(keyDraft)
                                keyDraft = ""
                                keyStatusBanner = "Ключ сохранён локально на устройстве"
                            },
                            enabled = keyDraft.isNotBlank(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Сохранить ключ")
                        }
                        if (hasAiApiKey) {
                            TextButton(
                                onClick = {
                                    onSaveAiKey("")
                                    keyDraft = ""
                                    keyStatusBanner = "Локальный ключ очищен"
                                }
                            ) {
                                Text("Сбросить")
                            }
                        }
                    }
                }
                keyStatusBanner?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.success
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dynamic Color (Material You)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Подстраивать палитру под обои Android 12+",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = dynamicColor, onCheckedChange = onDynamicColorToggle)
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryRow(session: TrainingSession) {
    val extended = LexiTheme.extended
    val formatter = remember { SimpleDateFormat("dd MMM, HH:mm", Locale("ru")) }
    val accuracy = session.accuracyPercent
    val badgeBg = when {
        accuracy >= 80 -> extended.successContainer
        accuracy >= 50 -> extended.warningContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeFg = when {
        accuracy >= 80 -> extended.onSuccessContainer
        accuracy >= 50 -> extended.onWarningContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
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
                Text(
                    text = session.mode.titleRu,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${session.deckTitle} • ${formatter.format(Date(session.completedAt))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.size(10.dp))
            Surface(shape = CircleShape, color = badgeBg) {
                Text(
                    text = "${session.correctAnswers}/${session.totalQuestions} ($accuracy%)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}
