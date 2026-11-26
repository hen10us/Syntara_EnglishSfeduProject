package ru.sfedu.syntara.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ru.sfedu.syntara.data.local.dao.CustomGrammarTopicDao
import ru.sfedu.syntara.data.local.dao.DailyActivityDao
import ru.sfedu.syntara.data.local.dao.DeckDao
import ru.sfedu.syntara.data.local.dao.GrammarBookmarkDao
import ru.sfedu.syntara.data.local.dao.TrainingSessionDao
import ru.sfedu.syntara.data.local.dao.WordCardDao
import ru.sfedu.syntara.data.local.entity.CustomGrammarTopicEntity
import ru.sfedu.syntara.data.local.entity.DailyActivityEntity
import ru.sfedu.syntara.data.local.entity.DeckEntity
import ru.sfedu.syntara.data.local.entity.GrammarBookmarkEntity
import ru.sfedu.syntara.data.local.entity.TrainingSessionEntity
import ru.sfedu.syntara.data.local.entity.WordCardEntity

@Database(
    entities = [
        DeckEntity::class,
        WordCardEntity::class,
        TrainingSessionEntity::class,
        DailyActivityEntity::class,
        GrammarBookmarkEntity::class,
        CustomGrammarTopicEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class SyntaraDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun wordCardDao(): WordCardDao
    abstract fun trainingSessionDao(): TrainingSessionDao
    abstract fun dailyActivityDao(): DailyActivityDao
    abstract fun grammarBookmarkDao(): GrammarBookmarkDao
    abstract fun customGrammarTopicDao(): CustomGrammarTopicDao

    companion object {
        private const val DB_NAME = "syntara_app.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE word_cards ADD COLUMN cefr_level TEXT NOT NULL DEFAULT 'A1'")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_word_cards_cefr_level ON word_cards(cefr_level)")
                // Backfill existing cards with their parent deck's CEFR level
                db.execSQL(
                    """
                    UPDATE word_cards
                    SET cefr_level = COALESCE(
                        (SELECT level_tag FROM decks WHERE decks.id = word_cards.deck_id),
                        'A1'
                    )
                    """
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_grammar_topics (
                        id TEXT NOT NULL PRIMARY KEY,
                        category TEXT NOT NULL,
                        level TEXT NOT NULL,
                        title TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        formula TEXT NOT NULL,
                        explanation TEXT NOT NULL,
                        key_rules_joined TEXT NOT NULL,
                        examples_joined TEXT NOT NULL,
                        common_mistake TEXT
                    )
                    """
                )
            }
        }

        @Volatile
        private var INSTANCE: SyntaraDatabase? = null

        fun getInstance(context: Context): SyntaraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyntaraDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
