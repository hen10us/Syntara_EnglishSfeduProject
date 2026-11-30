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

@Dao
interface DeckDao {
    @Query("SELECT * FROM decks ORDER BY is_built_in DESC, created_at DESC")
    fun observeAllDecks(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    fun observeDeckById(deckId: Long): Flow<DeckEntity?>

    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    suspend fun getDeckById(deckId: Long): DeckEntity?

    @Query("SELECT * FROM decks")
    suspend fun getAllDecks(): List<DeckEntity>

    @Query("SELECT COUNT(*) FROM decks")
    suspend fun countDecks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeck(deck: DeckEntity): Long

    @Update
    suspend fun updateDeck(deck: DeckEntity)

    @Delete
    suspend fun deleteDeck(deck: DeckEntity)

    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun deleteDeckById(deckId: Long)
}

@Dao
interface WordCardDao {
    @Query("SELECT * FROM word_cards ORDER BY created_at DESC")
    fun observeAllCards(): Flow<List<WordCardEntity>>

    @Query("SELECT * FROM word_cards WHERE deck_id = :deckId ORDER BY created_at DESC")
    fun observeCardsByDeck(deckId: Long): Flow<List<WordCardEntity>>

    @Query("SELECT * FROM word_cards WHERE deck_id = :deckId ORDER BY next_review_at ASC, id ASC")
    suspend fun getCardsByDeck(deckId: Long): List<WordCardEntity>

    @Query("SELECT * FROM word_cards ORDER BY next_review_at ASC, id ASC")
    suspend fun getAllCards(): List<WordCardEntity>

    @Query(
        """
        SELECT * FROM word_cards
        WHERE status != 'LEARNED' OR next_review_at <= :nowMillis
        ORDER BY next_review_at ASC, repetitions ASC
        """
    )
    suspend fun getDueCards(nowMillis: Long): List<WordCardEntity>

    @Query("SELECT * FROM word_cards WHERE id = :cardId LIMIT 1")
    suspend fun getCardById(cardId: Long): WordCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCard(card: WordCardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(cards: List<WordCardEntity>)

    @Update
    suspend fun updateCard(card: WordCardEntity)

    @Update
    suspend fun updateCards(cards: List<WordCardEntity>)

    @Query("DELETE FROM word_cards WHERE id = :cardId")
    suspend fun deleteCardById(cardId: Long)
}

@Dao
interface TrainingSessionDao {
    @Query("SELECT * FROM training_sessions ORDER BY completed_at DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int = 25): Flow<List<TrainingSessionEntity>>

    @Query("SELECT * FROM training_sessions ORDER BY completed_at DESC")
    fun observeAllSessions(): Flow<List<TrainingSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: TrainingSessionEntity): Long
}

@Dao
interface DailyActivityDao {
    @Query("SELECT * FROM daily_activity ORDER BY date_key DESC")
    fun observeAllActivity(): Flow<List<DailyActivityEntity>>

    @Query("SELECT * FROM daily_activity WHERE date_key = :dateKey LIMIT 1")
    suspend fun getByDate(dateKey: String): DailyActivityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(activity: DailyActivityEntity)
}

@Dao
interface GrammarBookmarkDao {
    @Query("SELECT topic_id FROM grammar_bookmarks")
    fun observeBookmarkedTopicIds(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM grammar_bookmarks WHERE topic_id = :topicId)")
    suspend fun isBookmarked(topicId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(bookmark: GrammarBookmarkEntity)

    @Query("DELETE FROM grammar_bookmarks WHERE topic_id = :topicId")
    suspend fun removeBookmark(topicId: String)
}

@Dao
interface CustomGrammarTopicDao {
    @Query("SELECT * FROM custom_grammar_topics ORDER BY level ASC, title ASC")
    fun observeCustomTopics(): Flow<List<CustomGrammarTopicEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopics(topics: List<CustomGrammarTopicEntity>)
}
