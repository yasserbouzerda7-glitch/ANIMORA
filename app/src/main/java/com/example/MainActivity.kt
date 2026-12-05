package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.i18n.AnimoraLocaleManager
import com.example.data.local.AnimoraThemeMode
import com.example.ui.AnimoraApp
import com.example.ui.theme.AnimoraTheme
import com.example.ui.theme.LightCanvas
import com.example.ui.theme.SunsetCanvas

class MainActivity : ComponentActivity() {
  override fun attachBaseContext(newBase: Context) {
    val preferredLanguage = AnimoraLocaleManager.resolvePlatformOrSystemLanguage(newBase)
    super.attachBaseContext(AnimoraLocaleManager.applyLocaleToContext(newBase, preferredLanguage))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val appContainer = (application as AnimoraApplication).container
    appContainer.handleOAuthRedirectIntent(intent)

    setContent {
      val themeMode by
        appContainer.sessionPreferences.themeMode.collectAsStateWithLifecycle(
          initialValue = AnimoraThemeMode.SUNSET_FLAMES
        )
      val orientationMode by
        appContainer.sessionPreferences.orientationMode.collectAsStateWithLifecycle(
          initialValue = "AUTO"
        )
      LaunchedEffect(orientationMode) {
        requestedOrientation =
          when (orientationMode) {
            "PORTRAIT" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            "LANDSCAPE" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
          }
      }
      val systemDark = isSystemInDarkTheme()
      val isDark =
        when (themeMode) {
          AnimoraThemeMode.LIGHT -> false
          AnimoraThemeMode.SYSTEM -> systemDark
          else -> true
        }
      LaunchedEffect(isDark) {
        if (isDark) {
          enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(SunsetCanvas.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(SunsetCanvas.toArgb()),
          )
        } else {
          enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(LightCanvas.toArgb(), LightCanvas.toArgb()),
            navigationBarStyle = SystemBarStyle.light(LightCanvas.toArgb(), LightCanvas.toArgb()),
          )
        }
      }
      AnimoraTheme(themeMode = themeMode) {
        Surface(
          color = MaterialTheme.colorScheme.background,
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

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration,
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      (application as AnimoraApplication).container.updatePictureInPictureMode(
        isInPictureInPictureMode
      )
    }
  }
}
