package ru.sfedu.syntara.data.repository

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.sfedu.syntara.data.content.ContentPackManager
import ru.sfedu.syntara.data.content.ImportSummary
import ru.sfedu.syntara.data.content.ParsedContentPack
import ru.sfedu.syntara.data.content.RemoteCatalog
import ru.sfedu.syntara.data.content.RemoteCatalogManager
import ru.sfedu.syntara.data.content.RemotePackItem
import ru.sfedu.syntara.data.local.GrammarCatalog
import ru.sfedu.syntara.data.local.SyntaraDatabase
import ru.sfedu.syntara.data.local.SeedData
import ru.sfedu.syntara.data.local.SeedDeckBundle
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.local.entity.DailyActivityEntity
import ru.sfedu.syntara.data.local.entity.DeckEntity
import ru.sfedu.syntara.data.local.entity.GrammarBookmarkEntity
import ru.sfedu.syntara.data.local.entity.TrainingSessionEntity
import ru.sfedu.syntara.data.local.entity.toCustomEntity
import ru.sfedu.syntara.data.local.entity.toDomain
import ru.sfedu.syntara.data.local.entity.toEntity
import ru.sfedu.syntara.domain.model.DailyActivity
import ru.sfedu.syntara.domain.model.Deck
import ru.sfedu.syntara.domain.model.DeckWithStats
import ru.sfedu.syntara.domain.model.GrammarTopic
import ru.sfedu.syntara.domain.model.LearningStatus
import ru.sfedu.syntara.domain.model.ProgressOverview
import ru.sfedu.syntara.domain.model.TrainingMode
import ru.sfedu.syntara.domain.model.TrainingSession
import ru.sfedu.syntara.domain.model.WordCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class SyntaraRepository(
    private val database: SyntaraDatabase,
    private val preferences: UserPreferencesStore,
    private val assetReader: (String) -> String? = { null },
    private val onDataChanged: () -> Unit = {}
) {
    private val deckDao = database.deckDao()
    private val wordCardDao = database.wordCardDao()
    private val sessionDao = database.trainingSessionDao()
    private val activityDao = database.dailyActivityDao()
    private val bookmarkDao = database.grammarBookmarkDao()
    private val customGrammarDao = database.customGrammarTopicDao()

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            val needsSeedOrUpgrade = deckDao.countDecks() == 0 ||
                preferences.getContentPackVersion() < CURRENT_ASSET_PACK_VERSION

            if (needsSeedOrUpgrade) {
                val vocabJson = assetReader(ASSET_VOCAB_PATH)
                val vocabBundles = if (!vocabJson.isNullOrBlank()) {
                    runCatching { ContentPackManager.parsePack(vocabJson, markDecksBuiltIn = true).decks }
                        .getOrElse { SeedData.buildInitialDecks() }
                        .ifEmpty { SeedData.buildInitialDecks() }
                } else {
                    SeedData.buildInitialDecks()
                }

                val grammarJson = assetReader(ASSET_GRAMMAR_PATH)
                val assetGrammarTopics = if (!grammarJson.isNullOrBlank()) {
                    runCatching { ContentPackManager.parsePack(grammarJson).grammarTopics }
                        .getOrElse { GrammarCatalog.topics }
                } else {
                    GrammarCatalog.topics
                }

                database.withTransaction {
                    mergeDecksSafely(vocabBundles)
                    if (assetGrammarTopics.isNotEmpty()) {
                        customGrammarDao.upsertTopics(assetGrammarTopics.map { it.toCustomEntity() })
                    }
                }
                preferences.setContentPackVersion(CURRENT_ASSET_PACK_VERSION)
            }
            seeded = true
        }
    }

    private suspend fun mergeDecksSafely(bundles: List<SeedDeckBundle>): Pair<Int, Int> {
        val existingDecksByTitle = deckDao.getAllDecks()
            .associateBy { it.title.trim().lowercase() }
            .toMutableMap()

        var decksAddedOrUpdated = 0
        var cardsInserted = 0

        bundles.forEach { bundle ->
            val normalizedTitle = bundle.deck.title.trim().lowercase()
            val existingDeck = existingDecksByTitle[normalizedTitle]
            val targetDeckId = if (existingDeck != null) {
                existingDeck.id
            } else {
                val newId = deckDao.insertDeck(bundle.deck)
                existingDecksByTitle[normalizedTitle] = bundle.deck.copy(id = newId)
                decksAddedOrUpdated++
                newId
            }

            val existingWords = wordCardDao.getCardsByDeck(targetDeckId)
                .map { it.english.trim().lowercase() }
                .toHashSet()

            val newCards = bundle.cards
                .filter { card ->
                    val key = card.english.trim().lowercase()
                    key.isNotEmpty() && existingWords.add(key)
                }
                .map { card ->
                    card.copy(
                        deckId = targetDeckId,
                        cefrLevel = card.cefrLevel.ifBlank { bundle.deck.levelTag }
                    )
                }

            if (newCards.isNotEmpty()) {
                wordCardDao.insertCards(newCards)
                cardsInserted += newCards.size
                if (existingDeck != null) {
                    decksAddedOrUpdated++
                }
            }
        }
        return decksAddedOrUpdated to cardsInserted
    }

    suspend fun importParsedPack(parsed: ParsedContentPack): ImportSummary {
        ensureSeeded()
        if (parsed.decks.isEmpty() && parsed.grammarTopics.isEmpty()) {
            throw IllegalArgumentException("Пакет не содержит валидных колод или правил грамматики")
        }

        var decksCount = 0
        var cardsCount = 0
        database.withTransaction {
            val (dCount, cCount) = mergeDecksSafely(parsed.decks)
            decksCount = dCount
            cardsCount = cCount
            if (parsed.grammarTopics.isNotEmpty()) {
                customGrammarDao.upsertTopics(parsed.grammarTopics.map { it.toCustomEntity() })
            }
        }
        onDataChanged()
        return ImportSummary(
            decksImported = decksCount,
            cardsImported = cardsCount,
            grammarTopicsImported = parsed.grammarTopics.size
        )
    }

    suspend fun importPackFromJson(jsonText: String): ImportSummary {
        val parsed = ContentPackManager.parsePack(jsonText, markDecksBuiltIn = false)
        return importParsedPack(parsed)
    }

    suspend fun downloadAndImportPackFromUrl(url: String): ImportSummary {
        val json = withContext(Dispatchers.IO) {
            ContentPackManager.downloadJsonOverHttps(url)
        }
        return importPackFromJson(json)
    }

    /**
     * Loads the remote catalog manifest over HTTPS. Returns (catalog, isOfflineFallback).
     */
    suspend fun fetchRemoteCatalog(): Pair<RemoteCatalog, Boolean> {
        return withContext(Dispatchers.IO) {
            try {
                RemoteCatalogManager.fetchManifest() to false
            } catch (networkError: Throwable) {
                val fallbackJson = assetReader(ASSET_CATALOG_MANIFEST_PATH)
                if (!fallbackJson.isNullOrBlank()) {
                    RemoteCatalogManager.parseManifest(fallbackJson) to true
                } else {
                    throw networkError
                }
            }
        }
    }

    suspend fun downloadAndInstallRemotePack(item: RemotePackItem): ImportSummary {
        val json = withContext(Dispatchers.IO) {
            RemoteCatalogManager.downloadPackJson(item)
        }
        val summary = importPackFromJson(json)
        preferences.markRemotePackInstalled(item.id, item.version)
        return summary
    }

    suspend fun exportDeckToJson(deckId: Long): Pair<String, String> {
        val deck = deckDao.getDeckById(deckId)?.toDomain()
            ?: throw IllegalArgumentException("Колода не найдена")
        val cards = wordCardDao.getCardsByDeck(deckId).map { it.toDomain() }
        val safeName = deck.title
            .lowercase()
            .replace(Regex("[^a-zа-я0-9_-]+"), "_")
            .trim('_')
            .ifEmpty { "deck_$deckId" }
        return "${safeName}.json" to ContentPackManager.exportDeckToJson(deck, cards)
    }

    fun observeAllGrammarTopics(): Flow<List<GrammarTopic>> =
        combine(
            customGrammarDao.observeCustomTopics(),
            bookmarkDao.observeBookmarkedTopicIds()
        ) { customEntities, bookmarkedIdsList ->
            val bookmarked = bookmarkedIdsList.toSet()
            val mergedById = LinkedHashMap<String, GrammarTopic>()
            GrammarCatalog.topics.forEach { topic ->
                mergedById[topic.id] = topic.copy(isBookmarked = topic.id in bookmarked)
            }
            customEntities.forEach { entity ->
                mergedById[entity.id] = entity.toDomain(isBookmarked = entity.id in bookmarked)
            }
            mergedById.values.toList()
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
        onDataChanged()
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
        val id = if (cleaned.id == 0L) {
            wordCardDao.insertCard(cleaned.toEntity())
        } else {
            wordCardDao.updateCard(cleaned.toEntity())
            cleaned.id
        }
        onDataChanged()
        return id
    }

    suspend fun deleteCard(cardId: Long) {
        wordCardDao.deleteCardById(cardId)
        onDataChanged()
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
        onDataChanged()
    }

    suspend fun toggleGrammarBookmark(topicId: String) {
        if (bookmarkDao.isBookmarked(topicId)) {
            bookmarkDao.removeBookmark(topicId)
        } else {
            bookmarkDao.addBookmark(GrammarBookmarkEntity(topicId = topicId))
        }
    }

    companion object {
        const val CURRENT_ASSET_PACK_VERSION = 3
        private const val ASSET_VOCAB_PATH = "content/vocabulary_packs.json"
        private const val ASSET_GRAMMAR_PATH = "content/grammar_topics.json"
        private const val ASSET_CATALOG_MANIFEST_PATH = "content/catalog_manifest.json"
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
