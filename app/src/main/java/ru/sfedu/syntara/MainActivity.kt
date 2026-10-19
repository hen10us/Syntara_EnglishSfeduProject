package ru.sfedu.syntara

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ru.sfedu.syntara.ui.navigation.SyntaraScaffold
import ru.sfedu.syntara.ui.theme.SyntaraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SyntaraTheme {
                SyntaraScaffold()
            }
        }
    }
}
