package com.example.sandbox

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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class CloneKeepAliveService : Service() {
  override fun onCreate() {
    super.onCreate()
    ensureNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP_ALL) {
      ActiveSandboxRegistry.stopAllSessions(this)
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val sessions = ActiveSandboxRegistry.sessions.value
    if (sessions.isEmpty()) {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val notification = buildNotification(sessions)
    val serviceType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
      } else {
        0
      }
    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    return START_STICKY
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    super.onTaskRemoved(rootIntent)
    val sessions = ActiveSandboxRegistry.sessions.value
    if (sessions.isNotEmpty()) {
      val manager = getSystemService(NotificationManager::class.java)
      manager?.notify(NOTIFICATION_ID, buildNotification(sessions))
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(NotificationManager::class.java) ?: return
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel =
          NotificationChannel(
              CHANNEL_ID,
              "Background Clones",
              NotificationManager.IMPORTANCE_LOW,
            )
            .apply {
              description =
                "Keeps your opened cloned and unpacked apps running persistently in the background."
              setShowBadge(false)
            }
        manager.createNotificationChannel(channel)
      }
    }
  }

  private fun buildNotification(sessions: List<ActiveSandboxSession>): Notification {
    val count = sessions.size
    val namesPreview =
      sessions.take(2).joinToString(", ") { it.displayName } +
        if (count > 2) " +${count - 2} more" else ""

    val openDashboardIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
      }
    val openDashboardPending =
      PendingIntent.getActivity(
        this,
        100,
        openDashboardIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val latestWebSession = sessions.firstOrNull { it.isWebSession }
    val resumePending =
      if (latestWebSession != null) {
        val resumeIntent =
          WebSandboxManager.buildLaunchIntent(
            this,
            ActiveSandboxRegistry.toCloneEntity(latestWebSession),
          )
        PendingIntent.getActivity(
          this,
          101,
          resumeIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      } else {
        openDashboardPending
      }

    val stopAllIntent =
      Intent(this, CloneKeepAliveService::class.java).apply { action = ACTION_STOP_ALL }
    val stopAllPending =
      PendingIntent.getService(
        this,
        102,
        stopAllIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_zerocrypt)
      .setContentTitle("Zerocrypt Cloud Twin • $count Running")
      .setContentText("$namesPreview active in background")
      .setContentIntent(resumePending)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .addAction(0, "Resume", resumePending)
      .addAction(0, "Stop All", stopAllPending)
      .build()
  }

  companion object {
    private const val CHANNEL_ID = "zerocrypt_bg_clones"
    private const val NOTIFICATION_ID = 4401
    private const val ACTION_STOP_ALL = "com.example.sandbox.ACTION_STOP_ALL_CLONES"

    fun sync(context: Context) {
      val appCtx = context.applicationContext
      val hasSessions = ActiveSandboxRegistry.sessions.value.isNotEmpty()
      if (hasSessions) {
        val intent = Intent(appCtx, CloneKeepAliveService::class.java)
        runCatching { ContextCompat.startForegroundService(appCtx, intent) }
      } else {
        runCatching { appCtx.stopService(Intent(appCtx, CloneKeepAliveService::class.java)) }
      }
    }
  }
}
