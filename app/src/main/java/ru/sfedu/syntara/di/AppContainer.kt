package ru.sfedu.syntara.di

import android.content.Context
import ru.sfedu.syntara.data.local.SyntaraDatabase
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.repository.SyntaraRepository

class AppContainer(context: Context) {
    val database: SyntaraDatabase by lazy { SyntaraDatabase.getInstance(context) }
    val preferences: UserPreferencesStore by lazy { UserPreferencesStore(context) }
    val repository: SyntaraRepository by lazy { SyntaraRepository(database, preferences) }
}
