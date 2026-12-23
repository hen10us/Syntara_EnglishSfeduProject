package ru.sfedu.syntara

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.sfedu.syntara.di.AppContainer

/**
 * Application subclass that initializes the dependency container and triggers initial data seeding.
 */
class SyntaraApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Creates the application-wide [AppContainer] and ensures built-in content is seeded asynchronously.
     */
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            container.repository.ensureSeeded()
        }
    }
}
