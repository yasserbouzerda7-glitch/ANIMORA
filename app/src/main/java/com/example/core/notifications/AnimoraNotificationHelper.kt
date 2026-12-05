package com.example.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

class AnimoraNotificationHelper(private val context: Context) {

  fun ensureChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      val episodesChannel =
        NotificationChannel(
          CHANNEL_EPISODES,
          "Episodes & Airing Reminders",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Alerts for new anime episodes and airing reminders"
        }
      val downloadsChannel =
        NotificationChannel(
          CHANNEL_DOWNLOADS,
          "Offline Downloads",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Progress and completion alerts for downloaded episodes"
        }
      manager?.createNotificationChannel(episodesChannel)
      manager?.createNotificationChannel(downloadsChannel)
    }
  }

  fun hasNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun notifyEpisodeUpdate(notificationId: Int, title: String, body: String) {
    if (!hasNotificationPermission()) return
    ensureChannel()
    val notification =
      NotificationCompat.Builder(context, CHANNEL_EPISODES)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .build()
    runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
  }

  fun notifyDownloadComplete(notificationId: Int, title: String, body: String) {
    if (!hasNotificationPermission()) return
    ensureChannel()
    val notification =
      NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setAutoCancel(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()
    runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
  }

  companion object {
    const val CHANNEL_EPISODES = "animora_episodes"
    const val CHANNEL_DOWNLOADS = "animora_downloads"
  }
}
