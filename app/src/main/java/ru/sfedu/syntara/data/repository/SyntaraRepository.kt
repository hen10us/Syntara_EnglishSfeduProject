package ru.sfedu.syntara.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.sfedu.syntara.data.local.SyntaraDatabase
import ru.sfedu.syntara.data.local.SeedData
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.local.entity.DailyActivityEntity
import ru.sfedu.syntara.data.local.entity.DeckEntity
import ru.sfedu.syntara.data.local.entity.GrammarBookmarkEntity
import ru.sfedu.syntara.data.local.entity.TrainingSessionEntity
import ru.sfedu.syntara.data.local.entity.toDomain
import ru.sfedu.syntara.data.local.entity.toEntity
import ru.sfedu.syntara.domain.model.DailyActivity
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.ProgressOverview
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.TrainingSession
import ru.sfedu.syntara.domain.model.WordCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class SyntaraRepository(
    private val database: SyntaraDatabase,
    private val preferences: UserPreferencesStore
) {
    private val deckDao = database.deckDao()
    private val wordCardDao = database.wordCardDao()
    private val sessionDao = database.trainingSessionDao()
    private val activityDao = database.dailyActivityDao()
    private val bookmarkDao = database.grammarBookmarkDao()

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            if (deckDao.countDecks() == 0) {
                database.withTransaction {
                    if (deckDao.countDecks() == 0) {
                        SeedData.buildInitialDecks().forEach { bundle ->
                            val deckId = deckDao.insertDeck(bundle.deck)
                            val cardsWithDeck = bundle.cards.map {
                                it.copy(
                                    deckId = deckId,
                                    cefrLevel = it.cefrLevel.ifBlank { bundle.deck.levelTag }
                                )
                            }
                            wordCardDao.insertCards(cardsWithDeck)
                        }
                    }
                }
            }
            seeded = true
        }
    }

    fun observeDecksWithStats(): Flow<List<DeckWithStats>> =
        combine(
            deckDao.observeAllDecks(),
            wordCardDao.observeAllCards()
        ) { decks, allCards ->
            val now = System.currentTimeMillis()
            val byDeck = allCards.groupBy { it.deckId }
            decks.map { deckEntity ->
                val cards = byDeck[deckEntity.id].orEmpty().map { it.toDomain() }
                DeckWithStats(
                    deck = deckEntity.toDomain(),
                    totalCards = cards.size,
                    learnedCards = cards.count { it.status == LearningStatus.LEARNED },
                    learningCards = cards.count { it.status == LearningStatus.LEARNING },
                    newCards = cards.count { it.status == LearningStatus.NEW },
                    dueCards = cards.count { it.status != LearningStatus.LEARNED || it.nextReviewAt <= now }
                )
            }
        }

    fun observeDeck(deckId: Long): Flow<Deck?> =
        deckDao.observeDeckById(deckId).map { it?.toDomain() }

    fun observeCardsByDeck(deckId: Long): Flow<List<WordCard>> =
        wordCardDao.observeCardsByDeck(deckId).map { list -> list.map { it.toDomain() } }

    fun observeAllCards(): Flow<List<WordCard>> =
        wordCardDao.observeAllCards().map { list -> list.map { it.toDomain() } }

    fun observeRecentSessions(limit: Int = 20): Flow<List<TrainingSession>> =
        sessionDao.observeRecentSessions(limit).map { list -> list.map { it.toDomain() } }

    fun observeDailyActivity(): Flow<List<DailyActivity>> =
        activityDao.observeAllActivity().map { list -> list.map { it.toDomain() } }

    fun observeBookmarkedGrammarIds(): Flow<Set<String>> =
        bookmarkDao.observeBookmarkedTopicIds().map { it.toSet() }

    fun observeProgressOverview(): Flow<ProgressOverview> =
        combine(
            wordCardDao.observeAllCards(),
            sessionDao.observeAllSessions(),
            activityDao.observeAllActivity(),
            preferences.dailyGoalWords
        ) { cards, sessions, activities, dailyGoal ->
            val now = System.currentTimeMillis()
            val domainCards = cards.map { it.toDomain() }
            val totalQuestions = sessions.sumOf { it.totalQuestions }
            val totalCorrect = sessions.sumOf { it.correctAnswers }
            val accuracy = if (totalQuestions == 0) 0 else ((totalCorrect * 100f) / totalQuestions).toInt()
            val todayKey = todayDateKey()
            val todayReviewed = activities.firstOrNull { it.dateKey == todayKey }?.wordsReviewed ?: 0
            val (currentStreak, bestStreak) = calculateStreaks(
                activeDateKeys = activities.filter { it.wordsReviewed > 0 || it.sessionsCount > 0 }
                    .map { it.dateKey }
                    .toSet()
            )
            ProgressOverview(
                totalWords = domainCards.size,
                learnedWords = domainCards.count { it.status == LearningStatus.LEARNED },
                learningWords = domainCards.count { it.status == LearningStatus.LEARNING },
                newWords = domainCards.count { it.status == LearningStatus.NEW },
                dueForReviewCount = domainCards.count { it.status != LearningStatus.LEARNED || it.nextReviewAt <= now },
                totalSessions = sessions.size,
                overallAccuracyPercent = accuracy,
                currentStreakDays = currentStreak,
                bestStreakDays = bestStreak,
                todayReviewedWords = todayReviewed,
                dailyGoalWords = dailyGoal
            )
        }

    suspend fun getDeckById(deckId: Long): Deck? = deckDao.getDeckById(deckId)?.toDomain()

    suspend fun getCardsForTraining(deckId: Long): List<WordCard> {
        ensureSeeded()
        val entities = if (deckId <= 0L) {
            val due = wordCardDao.getDueCards(System.currentTimeMillis())
            if (due.isNotEmpty()) due else wordCardDao.getAllCards()
        } else {
            wordCardDao.getCardsByDeck(deckId)
        }
        return entities.map { it.toDomain() }
    }

    suspend fun getAllCardsSnapshot(): List<WordCard> {
        ensureSeeded()
        return wordCardDao.getAllCards().map { it.toDomain() }
    }

    suspend fun createDeck(
        title: String,
        description: String,
        levelTag: String,
        iconKey: String,
        accentHex: Long
    ): Long = deckDao.insertDeck(
        DeckEntity(
            title = title.trim(),
            description = description.trim(),
            levelTag = levelTag.trim().ifEmpty { "A1" },
            iconKey = iconKey,
            accentHex = accentHex,
            isBuiltIn = false
        )
    )

    suspend fun updateDeck(deck: Deck) {
        deckDao.updateDeck(
            deck.copy(
                title = deck.title.trim(),
                description = deck.description.trim()
            ).toEntity()
        )
    }

    suspend fun deleteDeck(deckId: Long) {
        deckDao.deleteDeckById(deckId)
    }

    suspend fun upsertCard(card: WordCard): Long {
        val cleaned = card.copy(
            english = card.english.trim(),
            transcription = card.transcription.trim(),
            russian = card.russian.trim(),
            exampleEn = card.exampleEn.trim(),
            exampleRu = card.exampleRu.trim(),
            partOfSpeech = card.partOfSpeech.trim().ifEmpty { "word" }
        )
        return if (cleaned.id == 0L) {
            wordCardDao.insertCard(cleaned.toEntity())
        } else {
            wordCardDao.updateCard(cleaned.toEntity())
            cleaned.id
        }
    }

    suspend fun deleteCard(cardId: Long) {
        wordCardDao.deleteCardById(cardId)
    }

    suspend fun updateCardProgress(updatedCard: WordCard) {
        wordCardDao.updateCard(updatedCard.toEntity())
    }

    suspend fun recordCompletedSession(
        deckId: Long?,
        deckTitle: String,
        mode: TrainingMode,
        totalQuestions: Int,
        correctAnswers: Int,
        durationSeconds: Int,
        updatedCards: List<WordCard> = emptyList()
    ) {
        val dateKey = todayDateKey()
        database.withTransaction {
            if (updatedCards.isNotEmpty()) {
                wordCardDao.updateCards(updatedCards.map { it.toEntity() })
            }
            sessionDao.insertSession(
                TrainingSessionEntity(
                    deckId = deckId?.takeIf { it > 0L },
                    deckTitle = deckTitle,
                    mode = mode.name,
                    totalQuestions = totalQuestions,
                    correctAnswers = correctAnswers,
                    durationSeconds = durationSeconds.coerceAtLeast(1)
                )
            )
            val existing = activityDao.getByDate(dateKey)
            val updatedActivity = if (existing == null) {
                DailyActivityEntity(
                    dateKey = dateKey,
                    wordsReviewed = totalQuestions,
                    sessionsCount = 1,
                    correctAnswers = correctAnswers,
                    totalAnswers = totalQuestions
                )
            } else {
                existing.copy(
                    wordsReviewed = existing.wordsReviewed + totalQuestions,
                    sessionsCount = existing.sessionsCount + 1,
                    correctAnswers = existing.correctAnswers + correctAnswers,
                    totalAnswers = existing.totalAnswers + totalQuestions
                )
            }
            activityDao.upsert(updatedActivity)
        }
    }

    suspend fun toggleGrammarBookmark(topicId: String) {
        if (bookmarkDao.isBookmarked(topicId)) {
            bookmarkDao.removeBookmark(topicId)
        } else {
            bookmarkDao.addBookmark(GrammarBookmarkEntity(topicId = topicId))
        }
    }

    companion object {
        private val DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE

        fun todayDateKey(today: LocalDate = LocalDate.now()): String = today.format(DATE_FORMAT)

        /**
         * Pure streak calculation: returns (currentStreakDays, bestStreakDays).
         */
        fun calculateStreaks(
            activeDateKeys: Set<String>,
            today: LocalDate = LocalDate.now()
        ): Pair<Int, Int> {
            if (activeDateKeys.isEmpty()) return 0 to 0

            val parsedDates = activeDateKeys.mapNotNull {
                runCatching { LocalDate.parse(it, DATE_FORMAT) }.getOrNull()
            }.sorted()

            if (parsedDates.isEmpty()) return 0 to 0

            // Best streak across history
            var best = 1
            var run = 1
            for (i in 1 until parsedDates.size) {
                if (parsedDates[i] == parsedDates[i - 1].plusDays(1)) {
                    run++
                    if (run > best) best = run
                } else if (parsedDates[i] != parsedDates[i - 1]) {
                    run = 1
                }
            }

            // Current streak ending today or yesterday
            val dateSet = parsedDates.toSet()
            var anchor = when {
                today in dateSet -> today
                today.minusDays(1) in dateSet -> today.minusDays(1)
                else -> return 0 to best
            }
            var current = 0
            while (anchor in dateSet) {
                current++
                anchor = anchor.minusDays(1)
            }
            return current to best
        }
    }
}
