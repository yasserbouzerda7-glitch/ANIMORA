package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.AnimoraThemeMode
import com.example.ui.AnimoraApp
import com.example.ui.theme.AnimoraTheme
import com.example.ui.theme.ObsidianBlack

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(ObsidianBlack.toArgb()),
      navigationBarStyle = SystemBarStyle.dark(ObsidianBlack.toArgb()),
    )
    val appContainer = (application as AnimoraApplication).container
    appContainer.handleOAuthRedirectIntent(intent)

    setContent {
      val themeMode by
        appContainer.sessionPreferences.themeMode.collectAsStateWithLifecycle(
          initialValue = AnimoraThemeMode.OBSIDIAN_VIOLET
        )
      AnimoraTheme(themeMode = themeMode) {
        Surface(
          color = ObsidianBlack,
          modifier = Modifier.safeDrawingPadding(),
        ) {
          AnimoraApp(container = appContainer)
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    (application as AnimoraApplication).container.handleOAuthRedirectIntent(intent)
  }
}
