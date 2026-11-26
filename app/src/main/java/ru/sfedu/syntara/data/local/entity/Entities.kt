package ru.sfedu.syntara.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ru.sfedu.syntara.domain.model.DailyActivity
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.GrammarExample
import ru.sfedu.syntara.domain.model.GrammarTopic
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.TrainingSession
import ru.sfedu.syntara.domain.model.WordCard

@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val description: String,
    @ColumnInfo(name = "level_tag") val levelTag: String,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    @ColumnInfo(name = "accent_hex") val accentHex: Long,
    @ColumnInfo(name = "is_built_in") val isBuiltIn: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "word_cards",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["deck_id"]),
        Index(value = ["status"]),
        Index(value = ["next_review_at"]),
        Index(value = ["cefr_level"])
    ]
)
data class WordCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "deck_id") val deckId: Long,
    val english: String,
    val transcription: String,
    val russian: String,
    @ColumnInfo(name = "example_en") val exampleEn: String,
    @ColumnInfo(name = "example_ru") val exampleRu: String,
    @ColumnInfo(name = "part_of_speech") val partOfSpeech: String,
    @ColumnInfo(name = "cefr_level", defaultValue = "'A1'") val cefrLevel: String = "A1",
    val status: String = LearningStatus.NEW.name,
    val repetitions: Int = 0,
    @ColumnInfo(name = "ease_factor") val easeFactor: Float = 2.5f,
    @ColumnInfo(name = "interval_days") val intervalDays: Int = 0,
    @ColumnInfo(name = "next_review_at") val nextReviewAt: Long = 0L,
    @ColumnInfo(name = "correct_count") val correctCount: Int = 0,
    @ColumnInfo(name = "wrong_count") val wrongCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "training_sessions",
    foreignKeys = [
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["deck_id"]),
        Index(value = ["completed_at"])
    ]
)
data class TrainingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "deck_id") val deckId: Long?,
    @ColumnInfo(name = "deck_title") val deckTitle: String,
    val mode: String,
    @ColumnInfo(name = "total_questions") val totalQuestions: Int,
    @ColumnInfo(name = "correct_answers") val correctAnswers: Int,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int,
    @ColumnInfo(name = "completed_at") val completedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_activity")
data class DailyActivityEntity(
    @PrimaryKey
    @ColumnInfo(name = "date_key") val dateKey: String,
    @ColumnInfo(name = "words_reviewed") val wordsReviewed: Int = 0,
    @ColumnInfo(name = "sessions_count") val sessionsCount: Int = 0,
    @ColumnInfo(name = "correct_answers") val correctAnswers: Int = 0,
    @ColumnInfo(name = "total_answers") val totalAnswers: Int = 0
)

@Entity(tableName = "grammar_bookmarks")
data class GrammarBookmarkEntity(
    @PrimaryKey
    @ColumnInfo(name = "topic_id") val topicId: String,
    @ColumnInfo(name = "bookmarked_at") val bookmarkedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_grammar_topics")
data class CustomGrammarTopicEntity(
    @PrimaryKey
    val id: String,
    val category: String,
    val level: String,
    val title: String,
    val summary: String,
    val formula: String,
    val explanation: String,
    @ColumnInfo(name = "key_rules_joined") val keyRulesJoined: String,
    @ColumnInfo(name = "examples_joined") val examplesJoined: String,
    @ColumnInfo(name = "common_mistake") val commonMistake: String? = null
)

// Mappers
fun DeckEntity.toDomain() = Deck(
    id = id,
    title = title,
    description = description,
    levelTag = levelTag,
    iconKey = iconKey,
    accentHex = accentHex,
    isBuiltIn = isBuiltIn,
    createdAt = createdAt
)

fun Deck.toEntity() = DeckEntity(
    id = id,
    title = title,
    description = description,
    levelTag = levelTag,
    iconKey = iconKey,
    accentHex = accentHex,
    isBuiltIn = isBuiltIn,
    createdAt = createdAt
)

fun WordCardEntity.toDomain() = WordCard(
    id = id,
    deckId = deckId,
    english = english,
    transcription = transcription,
    russian = russian,
    exampleEn = exampleEn,
    exampleRu = exampleRu,
    partOfSpeech = partOfSpeech,
    cefrLevel = cefrLevel.ifBlank { "A1" },
    status = runCatching { LearningStatus.valueOf(status) }.getOrDefault(LearningStatus.NEW),
    repetitions = repetitions,
    easeFactor = easeFactor,
    intervalDays = intervalDays,
    nextReviewAt = nextReviewAt,
    correctCount = correctCount,
    wrongCount = wrongCount,
    createdAt = createdAt
)

fun WordCard.toEntity() = WordCardEntity(
    id = id,
    deckId = deckId,
    english = english,
    transcription = transcription,
    russian = russian,
    exampleEn = exampleEn,
    exampleRu = exampleRu,
    partOfSpeech = partOfSpeech,
    cefrLevel = cefrLevel.ifBlank { "A1" },
    status = status.name,
    repetitions = repetitions,
    easeFactor = easeFactor,
    intervalDays = intervalDays,
    nextReviewAt = nextReviewAt,
    correctCount = correctCount,
    wrongCount = wrongCount,
    createdAt = createdAt
)

fun TrainingSessionEntity.toDomain() = TrainingSession(
    id = id,
    deckId = deckId,
    deckTitle = deckTitle,
    mode = runCatching { TrainingMode.valueOf(mode) }.getOrDefault(TrainingMode.FLASHCARDS),
    totalQuestions = totalQuestions,
    correctAnswers = correctAnswers,
    durationSeconds = durationSeconds,
    completedAt = completedAt
)

fun TrainingSession.toEntity() = TrainingSessionEntity(
    id = id,
    deckId = deckId,
    deckTitle = deckTitle,
    mode = mode.name,
    totalQuestions = totalQuestions,
    correctAnswers = correctAnswers,
    durationSeconds = durationSeconds,
    completedAt = completedAt
)

fun DailyActivityEntity.toDomain() = DailyActivity(
    dateKey = dateKey,
    wordsReviewed = wordsReviewed,
    sessionsCount = sessionsCount,
    correctAnswers = correctAnswers,
    totalAnswers = totalAnswers
)

private const val RULE_SEP = "\n|||\n"
private const val EXAMPLE_PAIR_SEP = " => "

fun GrammarTopic.toCustomEntity() = CustomGrammarTopicEntity(
    id = id,
    category = category,
    level = level,
    title = title,
    summary = summary,
    formula = formula,
    explanation = explanation,
    keyRulesJoined = keyRules.joinToString(RULE_SEP),
    examplesJoined = examples.joinToString(RULE_SEP) { "${it.english}$EXAMPLE_PAIR_SEP${it.russian}" },
    commonMistake = commonMistake
)

fun CustomGrammarTopicEntity.toDomain(isBookmarked: Boolean = false) = GrammarTopic(
    id = id,
    category = category,
    level = level,
    title = title,
    summary = summary,
    formula = formula,
    explanation = explanation,
    keyRules = keyRulesJoined.split(RULE_SEP).filter { it.isNotBlank() },
    examples = examplesJoined.split(RULE_SEP).mapNotNull { line ->
        val parts = line.split(EXAMPLE_PAIR_SEP)
        if (parts.size >= 2) GrammarExample(parts[0].trim(), parts[1].trim()) else null
    },
    commonMistake = commonMistake,
    isBookmarked = isBookmarked
)
