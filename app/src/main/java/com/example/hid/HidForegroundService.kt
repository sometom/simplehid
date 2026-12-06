package com.example.hid

import android.app.Notification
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
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Lightweight Foreground Service with connectedDevice type to keep the Bluetooth HID
 * connection alive while the phone is locked, with a silent ongoing status notification.
 */
class HidForegroundService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_DISCONNECT) {
      HidController.getInstance(applicationContext).disconnect()
      stopSelf()
      return START_NOT_STICKY
    }

    val deviceName = intent?.getStringExtra(EXTRA_DEVICE_NAME).orEmpty().ifBlank { getString(R.string.app_name) }
    createNotificationChannel()
    val notification = buildNotification(deviceName)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
    return START_STICKY
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    // Closing the app from Recents disconnects if active and pauses HID readiness cleanly.
    HidController.getInstance(applicationContext).onAppClosing()
    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    stopForeground(STOP_FOREGROUND_REMOVE)
    super.onDestroy()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      val existing = manager.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
            .apply {
              description = getString(R.string.notification_channel_desc)
              setShowBadge(false)
              enableLights(false)
              enableVibration(false)
              setSound(null, null)
            }
        manager.createNotificationChannel(channel)
      }
    }
  }

  private fun buildNotification(deviceName: String): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val disconnectIntent =
      Intent(this, HidForegroundService::class.java).apply { action = ACTION_DISCONNECT }
    val disconnectPendingIntent =
      PendingIntent.getService(
        this,
        1,
        disconnectIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notification_mouse)
      .setContentTitle(getString(R.string.notification_title, deviceName))
      .setContentText(getString(R.string.notification_body))
      .setOngoing(true)
      .setSilent(true)
      .setOnlyAlertOnce(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setContentIntent(openPendingIntent)
      .addAction(0, getString(R.string.notification_disconnect), disconnectPendingIntent)
      .build()
  }

  companion object {
    private const val CHANNEL_ID = "simplehid_active_connection"
    private const val NOTIFICATION_ID = 1001
    private const val EXTRA_DEVICE_NAME = "extra_device_name"
    private const val ACTION_DISCONNECT = "com.example.hid.ACTION_DISCONNECT"

    fun start(context: Context, deviceName: String) {
      val intent =
        Intent(context, HidForegroundService::class.java).apply {
          putExtra(EXTRA_DEVICE_NAME, deviceName)
        }
      try {
        ContextCompat.startForegroundService(context, intent)
      } catch (_: Exception) {
      }
    }

    fun stop(context: Context) {
      val intent = Intent(context, HidForegroundService::class.java)
      try {
        context.stopService(intent)
      } catch (_: Exception) {
      }
    }
  }
}
