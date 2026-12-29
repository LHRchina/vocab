package com.picwords.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picwords.app.ui.AppLanguage
import com.picwords.app.ui.AppRoot
import com.picwords.app.ui.theme.PicWordsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The blue app bar shows through the status bar, which therefore needs light icons in both themes.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        val settings = PicWordsApp.container(this).settings
        val invitation = intent.dataString?.takeIf { it.startsWith("picwords://sync/") && it.length < 256 }
        intent.data = null
        setContent {
            val current by settings.state.collectAsStateWithLifecycle()
            AppLanguage(current.language) {
                PicWordsTheme {
                    AppRoot(invitation)
                }
            }
        }
    }
}
