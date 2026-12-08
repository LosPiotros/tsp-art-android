package com.lospiotros.tspart

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/**
 * Keeps the app process alive while a drawing is generated, so Android does not stop a
 * minutes-long Generate when the user switches apps. The work itself runs in AppViewModel;
 * this service only holds a "Generating..." notification until it is stopped.
 */
class GenerateService : Service() {
  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL, tr("Drawing in progress"), NotificationManager.IMPORTANCE_LOW))
    val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java)
      .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    val n = NotificationCompat.Builder(this, CHANNEL)
      .setSmallIcon(android.R.drawable.ic_menu_edit)
      .setContentTitle(intent?.getStringExtra(EXTRA_TITLE) ?: tr("Generating the drawing"))
      .setContentText(intent?.getStringExtra(EXTRA_TEXT) ?: tr("Placing dots and finding the line"))
      .setOngoing(true).setContentIntent(open).build()
    ServiceCompat.startForeground(this, 1, n,
      if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
    return START_NOT_STICKY
  }

  companion object {
    private const val CHANNEL = "generate"
    private const val EXTRA_TITLE = "title"
    private const val EXTRA_TEXT = "text"

    fun start(context: Context, title: String, text: String) {
      context.startForegroundService(Intent(context, GenerateService::class.java)
        .putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text))
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, GenerateService::class.java))
    }
  }
}
