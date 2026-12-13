package com.example.updater.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.RelayHubApplication

class NotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val app = context.applicationContext as? RelayHubApplication ?: return
    when (intent.action) {
      UpdateNotificationController.ACTION_CANCEL_DOWNLOAD -> {
        app.updateManager.cancelDownload(deletePartialFile = true)
      }
      UpdateNotificationController.ACTION_RETRY_DOWNLOAD -> {
        app.updateManager.retryCurrentOrLastRelease()
      }
    }
  }
}
