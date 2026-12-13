package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.RelayHubApp
import com.example.ui.theme.MyApplicationTheme
import com.example.updater.notifications.UpdateNotificationController

class MainActivity : ComponentActivity() {

  private var triggerInstallFromIntent by mutableStateOf(false)

  @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleLaunchIntent(intent)

    setContent {
      val windowSizeClass = calculateWindowSizeClass(this)
      MyApplicationTheme {
        RelayHubApp(
          widthSizeClass = windowSizeClass.widthSizeClass,
          triggerInstallOnLaunch = triggerInstallFromIntent,
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleLaunchIntent(intent)
  }

  private fun handleLaunchIntent(intent: Intent?) {
    val tag = intent?.getStringExtra(UpdateNotificationController.EXTRA_ACTION_TAG)
    triggerInstallFromIntent = (tag == UpdateNotificationController.EXTRA_TRIGGER_INSTALL)
  }
}
