package ru.sfedu.syntara

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sfedu.syntara.ui.navigation.SyntaraScaffold
import ru.sfedu.syntara.ui.theme.SyntaraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SyntaraApp).container
        setContent {
            val themePreference by container.preferences.themePreference.collectAsStateWithLifecycle()
            val dynamicColor by container.preferences.dynamicColor.collectAsStateWithLifecycle()

            SyntaraTheme(
                themePreference = themePreference,
                dynamicColor = dynamicColor
            ) {
                SyntaraScaffold(container = container)
            }
        }
    }
}
