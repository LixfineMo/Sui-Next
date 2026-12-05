package rikka.suinext

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import rikka.suinext.ui.RootScreen
import rikka.suinext.ui.theme.SuiNextTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SuiNextTheme {
                RootScreen()
            }
        }
    }
}
