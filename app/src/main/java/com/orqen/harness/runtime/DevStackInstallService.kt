package com.orqen.harness.runtime

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.orqen.harness.MainActivity
import com.orqen.harness.R
import com.orqen.harness.model.DevStack
import com.orqen.harness.ui.AppStrings
import com.orqen.harness.ui.localizedLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Shared by every Settings/project screen. Persistent status never silently restarts a download. */
internal object DevStackInstallController {
    private const val KEY = "devstack-install-queue"
    private var restored = false
    private var reserved = false
    private val current = MutableStateFlow<List<DevStackInstallItem>>(emptyList())
    val items = current.asStateFlow()

    @Synchronized
    fun restore(context: Context) {
        if (restored) return
        restored = true
        val saved = context.getSharedPreferences(KEY, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        val parsed = runCatching {
            val rows = JSONArray(saved)
            (0 until rows.length()).mapNotNull { index ->
                runCatching {
                    val row = rows.getJSONObject(index)
                    DevStackInstallItem(
                        DevStack.valueOf(row.getString("stack")),
                        DevStackInstallStatus.valueOf(row.getString("status")),
                        row.optString("error").ifBlank { null },
                    )
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
        current.value = recoverDevStackInstalls(parsed)
        if (current.value != parsed) persist(context)
    }

    @Synchronized
    fun start(context: Context, stacks: Iterable<DevStack>): Boolean {
        restore(context)
        val ordered = optionalInstallOrder(stacks)
        if (ordered.isEmpty() || reserved) return false
        reserved = true
        current.value = nextDevStackBatch(current.value, ordered)
        persist(context)
        try {
            ContextCompat.startForegroundService(context, Intent(context, DevStackInstallService::class.java))
        } catch (_: RuntimeException) {
            failStart(context)
            reserved = false
        }
        return true
    }

    @Synchronized
    fun update(context: Context, value: DevStackInstallItem) {
        val prior = current.value.firstOrNull { it.stack == value.stack } ?: return
        if (!prior.status.active) return
        current.value = current.value.map { if (it.stack == value.stack) value else it }
        if (prior.status != value.status) persist(context)
    }

    @Synchronized
    fun failStart(context: Context) {
        current.value = current.value.map { item ->
            if (item.status.active) item.copy(status = DevStackInstallStatus.FAILED,
                error = AppStrings.get(context, R.string.dev_install_foreground_unavailable)) else item
        }
        persist(context)
    }

    @Synchronized
    fun interrupt(context: Context) {
        reserved = false
        val recovered = recoverDevStackInstalls(current.value)
        if (recovered == current.value) return
        current.value = recovered
        persist(context)
    }

    private fun persist(context: Context) {
        val json = JSONArray()
        current.value.forEach { item ->
            json.put(JSONObject().put("stack", item.stack.name).put("status", item.status.name).put("error", item.error.orEmpty()))
        }
        context.getSharedPreferences(KEY, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).apply()
    }
}

class DevStackInstallService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var worker: Job? = null
    private var lastNotificationAt = 0L

    private val notifications get() = getSystemService(NotificationManager::class.java)
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val batch = DevStackInstallController.items.value.filter { it.status == DevStackInstallStatus.QUEUED }
        if (worker?.isActive == true) return START_NOT_STICKY
        notifications.createNotificationChannel(NotificationChannel(
            CHANNEL, AppStrings.get(this, R.string.settings_tools), NotificationManager.IMPORTANCE_LOW,
        ))
        try {
            startForeground(NOTIFICATION, notification())
        } catch (_: RuntimeException) {
            DevStackInstallController.failStart(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (batch.isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        worker = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val installer = RuntimeInstaller(this@DevStackInstallService)
                    runDevStackInstalls(batch.map { it.stack }, installer::ensureStackInstalled) { event ->
                        DevStackInstallController.update(this@DevStackInstallService, event)
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastNotificationAt >= 700L) {
                            lastNotificationAt = now
                            notifications.notify(NOTIFICATION, notification())
                        }
                    }
                }
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        scope.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        DevStackInstallController.interrupt(this)
        super.onDestroy()
    }

    private fun notification(): android.app.Notification {
        val rows = DevStackInstallController.items.value
        val active = rows.firstOrNull { it.status == DevStackInstallStatus.INSTALLING } ?: rows.firstOrNull { it.status == DevStackInstallStatus.QUEUED }
        val progress = active?.progress
        val open = PendingIntent.getActivity(this, NOTIFICATION, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(AppStrings.get(this, R.string.settings_tools))
            .setContentText(active?.stack?.localizedLabel(this).orEmpty())
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, ((progress?.fraction ?: 0f) * 100).toInt().coerceIn(0, 100),
                progress == null || progress.indeterminate)
            .build()
    }

    companion object {
        private const val CHANNEL = "orqen_dev_install"
        private const val NOTIFICATION = 12412
    }
}
