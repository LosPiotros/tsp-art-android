package com.lospiotros.tspart.system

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
import com.lospiotros.tspart.MainActivity
import com.lospiotros.tspart.R
import com.lospiotros.tspart.tr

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
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle(intent?.getStringExtra(EXTRA_TITLE) ?: tr("Generating the drawing"))
      .setContentText(intent?.getStringExtra(EXTRA_TEXT) ?: tr("Placing dots and finding the line"))
      .setOngoing(true).setContentIntent(open).build()
    // Service.startForeground directly: ServiceCompat drops types newer than Android 14, and
    // Android 16 refuses a service started with no type (found on the emulator, 0.6).
    when {
      Build.VERSION.SDK_INT >= 35 -> startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
      Build.VERSION.SDK_INT >= 29 -> startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
      else -> startForeground(1, n)
    }
    return START_NOT_STICKY
  }

  /** Android 15+ ends a long-running foreground service after its daily time; the service must
   *  stop within seconds or the app is stopped. Generate goes on as long as Android lets it. */
  override fun onTimeout(startId: Int, fgsType: Int) {
    stopSelf()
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

    /** A drawing is ready: a short vibration, and a notification when the app is not on screen. */
    fun finished(context: Context, title: String, text: String, notify: Boolean) {
      runCatching {
        val v = if (Build.VERSION.SDK_INT >= 31)
          context.getSystemService(android.os.VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(android.os.Vibrator::class.java)
        v?.vibrate(android.os.VibrationEffect.createOneShot(120, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
      }
      if (!notify) return
      val nm = context.getSystemService(NotificationManager::class.java)
      nm.createNotificationChannel(NotificationChannel(DONE, tr("Drawing ready"), NotificationManager.IMPORTANCE_DEFAULT))
      val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
      runCatching {
        nm.notify(2, NotificationCompat.Builder(context, DONE).setSmallIcon(R.drawable.ic_notification)
          .setContentTitle(title).setContentText(text).setAutoCancel(true).setContentIntent(open).build())
      }
    }
    private const val DONE = "done"
  }
}
