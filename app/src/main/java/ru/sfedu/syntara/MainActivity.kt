package ru.sfedu.syntara

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import ru.sfedu.syntara.ui.navigation.SyntaraScaffold
import ru.sfedu.syntara.ui.theme.SyntaraTheme

/**
 * Main entry-point activity hosting the Compose UI, theme state, and deep-link handling.
 */
class MainActivity : ComponentActivity() {

    private val pendingDeepLinkUri = MutableStateFlow<String?>(null)

    /**
     * Enables edge-to-edge rendering, captures any incoming deep link, and mounts the Compose root.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureDeepLink(intent)

        val container = (application as SyntaraApp).container
        setContent {
            val themePreference by container.preferences.themePreference.collectAsStateWithLifecycle()
            val dynamicColor by container.preferences.dynamicColor.collectAsStateWithLifecycle()
            val deepLink by pendingDeepLinkUri.collectAsStateWithLifecycle()

            SyntaraTheme(
                themePreference = themePreference,
                dynamicColor = dynamicColor
            ) {
                SyntaraScaffold(
                    container = container,
                    pendingDeepLinkUri = deepLink,
                    onConsumeDeepLink = { pendingDeepLinkUri.value = null }
                )
            }
        }
    }

    /**
     * Handles new intents delivered to an existing activity instance and extracts import deep links.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLink(intent)
    }

    private fun captureDeepLink(intent: Intent?) {
        val data = intent?.dataString ?: return
        if (data.startsWith("syntara://import", ignoreCase = true)) {
            pendingDeepLinkUri.value = data
            // Clear consumed import data so configuration changes do not re-trigger the dialog
            intent.data = null
        }
    }
}
