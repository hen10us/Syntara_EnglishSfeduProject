package ru.sfedu.syntara.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import ru.sfedu.syntara.data.local.dao.DailyActivityDao
import ru.sfedu.syntara.data.local.dao.DeckDao
import ru.sfedu.syntara.data.local.dao.GrammarBookmarkDao
import ru.sfedu.syntara.data.local.dao.TrainingSessionDao
import ru.sfedu.syntara.data.local.dao.WordCardDao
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
        GrammarBookmarkEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SyntaraDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun wordCardDao(): WordCardDao
    abstract fun trainingSessionDao(): TrainingSessionDao
    abstract fun dailyActivityDao(): DailyActivityDao
    abstract fun grammarBookmarkDao(): GrammarBookmarkDao

    companion object {
        private const val DB_NAME = "syntara_app.db"

        @Volatile
        private var INSTANCE: SyntaraDatabase? = null

        fun getInstance(context: Context): SyntaraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SyntaraDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
