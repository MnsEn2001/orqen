package com.orqen.harness.runtime

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.orqen.harness.MainActivity
import com.orqen.harness.R
import com.orqen.harness.ui.AppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Keeps an explicitly enqueued download alive when the user backgrounds the app. */
class SkillInstallForegroundService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitor: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = SkillInstallManager.getInstance(this)
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel(
            CHANNEL, AppStrings.get(this, R.string.skills_title), NotificationManager.IMPORTANCE_LOW,
        ))
        try {
            startForeground(NOTIFICATION, notification(manager.jobs.value.firstOrNull { it.state.isActive }))
        } catch (_: RuntimeException) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        monitor?.cancel()
        monitor = scope.launch {
            manager.jobs.collect { jobs ->
                val active = jobs.firstOrNull { it.state.isActive && it.state != SkillInstallState.QUEUED }
                    ?: jobs.firstOrNull { it.state.isActive }
                if (active == null) stopSelf(startId)
                else notifications.notify(NOTIFICATION, notification(active))
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun notification(active: SkillInstallJob?): android.app.Notification {
        val open = PendingIntent.getActivity(this, NOTIFICATION, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(AppStrings.get(this, R.string.skills_title))
            .setContentText(active?.displayName.orEmpty())
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, ((active?.progress ?: 0f) * 100).toInt().coerceIn(0, 100), active == null)
            .build()
    }

    companion object {
        private const val CHANNEL = "orqen_skill_active_install"
        private const val NOTIFICATION = 12413

        fun tryStart(context: Context) {
            // When Android prevents foreground startup, the existing application-scoped
            // queue still works while the process lives and persists interruption on restart.
            try {
                ContextCompat.startForegroundService(context, Intent(context, SkillInstallForegroundService::class.java))
            } catch (_: RuntimeException) {
                // Do not cancel the authorized in-process operation.
            }
        }
    }
}
