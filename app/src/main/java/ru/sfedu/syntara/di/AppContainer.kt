package ru.sfedu.syntara.di

import android.content.Context
import ru.sfedu.syntara.data.audio.SpeechManager
import ru.sfedu.syntara.data.local.SyntaraDatabase
import ru.sfedu.syntara.data.local.UserPreferencesStore
import ru.sfedu.syntara.data.repository.SyntaraRepository
import ru.sfedu.syntara.widget.WordOfDayWidgetProvider

/**
 * Manual dependency injection container providing lazily initialized app-wide singletons.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: SyntaraDatabase by lazy { SyntaraDatabase.getInstance(appContext) }
    val preferences: UserPreferencesStore by lazy { UserPreferencesStore(appContext) }
    val speechManager: SpeechManager by lazy { SpeechManager(appContext) }
    val repository: SyntaraRepository by lazy {
        SyntaraRepository(
            database = database,
            preferences = preferences,
            assetReader = { relativePath ->
                runCatching {
                    appContext.assets.open(relativePath).bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrNull()
            },
            onDataChanged = {
                WordOfDayWidgetProvider.requestUpdate(appContext)
            }
        )
    }
}
