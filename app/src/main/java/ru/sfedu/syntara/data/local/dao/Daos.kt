package ru.sfedu.syntara.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import ru.sfedu.syntara.data.local.entity.CustomGrammarTopicEntity
import ru.sfedu.syntara.data.local.entity.DailyActivityEntity
import ru.sfedu.syntara.data.local.entity.DeckEntity
import ru.sfedu.syntara.data.local.entity.GrammarBookmarkEntity
import ru.sfedu.syntara.data.local.entity.TrainingSessionEntity
import ru.sfedu.syntara.data.local.entity.WordCardEntity

/** Room DAO for CRUD operations and reactive queries on vocabulary decks. */
@Dao
interface DeckDao {
    /** Observes all decks ordered with built-in decks first and newest creations first. */
    @Query("SELECT * FROM decks ORDER BY is_built_in DESC, created_at DESC")
    fun observeAllDecks(): Flow<List<DeckEntity>>

    /** Observes a single deck by [deckId], emitting `null` if it does not exist. */
    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    fun observeDeckById(deckId: Long): Flow<DeckEntity?>

    /** Fetches a single deck by [deckId], or returns `null` if not found. */
    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    suspend fun getDeckById(deckId: Long): DeckEntity?

    /** Fetches a one-shot list of all decks in the database. */
    @Query("SELECT * FROM decks")
    suspend fun getAllDecks(): List<DeckEntity>

    /** Returns the total number of stored decks. */
    @Query("SELECT COUNT(*) FROM decks")
    suspend fun countDecks(): Int

    /** Inserts or replaces a [deck] and returns its row ID. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeck(deck: DeckEntity): Long

    /** Updates an existing [deck] row. */
    @Update
    suspend fun updateDeck(deck: DeckEntity)

    /** Deletes the given [deck] entity. */
    @Delete
    suspend fun deleteDeck(deck: DeckEntity)

    /** Deletes a deck by its [deckId]. */
    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun deleteDeckById(deckId: Long)
}

/** Room DAO for querying, scheduling, and mutating vocabulary flashcards. */
@Dao
interface WordCardDao {
    /** Observes all word cards ordered by creation timestamp descending. */
    @Query("SELECT * FROM word_cards ORDER BY created_at DESC")
    fun observeAllCards(): Flow<List<WordCardEntity>>

    /** Observes all cards belonging to [deckId] ordered by creation timestamp descending. */
    @Query("SELECT * FROM word_cards WHERE deck_id = :deckId ORDER BY created_at DESC")
    fun observeCardsByDeck(deckId: Long): Flow<List<WordCardEntity>>

    /** Fetches all cards in [deckId] ordered by earliest scheduled review time. */
    @Query("SELECT * FROM word_cards WHERE deck_id = :deckId ORDER BY next_review_at ASC, id ASC")
    suspend fun getCardsByDeck(deckId: Long): List<WordCardEntity>

    /** Fetches all cards across all decks ordered by earliest scheduled review time. */
    @Query("SELECT * FROM word_cards ORDER BY next_review_at ASC, id ASC")
    suspend fun getAllCards(): List<WordCardEntity>

    /** Fetches cards that are not yet learned or are due for spaced-repetition review at [nowMillis]. */
    @Query(
        """
        SELECT * FROM word_cards
        WHERE status != 'LEARNED' OR next_review_at <= :nowMillis
        ORDER BY next_review_at ASC, repetitions ASC
        """
    )
    suspend fun getDueCards(nowMillis: Long): List<WordCardEntity>

    /** Fetches a single word card by [cardId], or returns `null` if absent. */
    @Query("SELECT * FROM word_cards WHERE id = :cardId LIMIT 1")
    suspend fun getCardById(cardId: Long): WordCardEntity?

    /** Inserts or replaces a single [card] and returns its row ID. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: WordCardEntity): Long

    /** Inserts or replaces a batch of [cards]. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(cards: List<WordCardEntity>)

    /** Updates an existing [card] row. */
    @Update
    suspend fun updateCard(card: WordCardEntity)

    /** Updates a batch of existing [cards]. */
    @Update
    suspend fun updateCards(cards: List<WordCardEntity>)

    /** Deletes a word card by its [cardId]. */
    @Query("DELETE FROM word_cards WHERE id = :cardId")
    suspend fun deleteCardById(cardId: Long)
}

/** Room DAO for observing and persisting completed training sessions. */
@Dao
interface TrainingSessionDao {
    /** Observes up to [limit] most recently completed training sessions. */
    @Query("SELECT * FROM training_sessions ORDER BY completed_at DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int = 25): Flow<List<TrainingSessionEntity>>

    /** Observes all training sessions ordered from newest to oldest. */
    @Query("SELECT * FROM training_sessions ORDER BY completed_at DESC")
    fun observeAllSessions(): Flow<List<TrainingSessionEntity>>

    /** Inserts or replaces a completed training [session] and returns its row ID. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: TrainingSessionEntity): Long
}

/** Room DAO for querying and upserting per-day study activity records. */
@Dao
interface DailyActivityDao {
    /** Observes all daily activity entries ordered from most recent date to oldest. */
    @Query("SELECT * FROM daily_activity ORDER BY date_key DESC")
    fun observeAllActivity(): Flow<List<DailyActivityEntity>>

    /** Fetches the activity record for ISO date [dateKey], or returns `null` if none exists. */
    @Query("SELECT * FROM daily_activity WHERE date_key = :dateKey LIMIT 1")
    suspend fun getByDate(dateKey: String): DailyActivityEntity?

    /** Inserts or replaces a daily [activity] summary record. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(activity: DailyActivityEntity)
}

/** Room DAO for managing user bookmarks on grammar reference topics. */
@Dao
interface GrammarBookmarkDao {
    /** Observes the list of all bookmarked grammar topic IDs. */
    @Query("SELECT topic_id FROM grammar_bookmarks")
    fun observeBookmarkedTopicIds(): Flow<List<String>>

    /** Returns `true` if the grammar topic with [topicId] is currently bookmarked. */
    @Query("SELECT EXISTS(SELECT 1 FROM grammar_bookmarks WHERE topic_id = :topicId)")
    suspend fun isBookmarked(topicId: String): Boolean

    /** Inserts or replaces a grammar [bookmark]. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(bookmark: GrammarBookmarkEntity)

    /** Removes the bookmark for [topicId]. */
    @Query("DELETE FROM grammar_bookmarks WHERE topic_id = :topicId")
    suspend fun removeBookmark(topicId: String)
}

/** Room DAO for storing and observing custom or imported grammar topics. */
@Dao
interface CustomGrammarTopicDao {
    /** Observes all custom grammar topics ordered by CEFR level and title. */
    @Query("SELECT * FROM custom_grammar_topics ORDER BY level ASC, title ASC")
    fun observeCustomTopics(): Flow<List<CustomGrammarTopicEntity>>

    /** Inserts or replaces a list of custom grammar [topics]. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopics(topics: List<CustomGrammarTopicEntity>)
}
