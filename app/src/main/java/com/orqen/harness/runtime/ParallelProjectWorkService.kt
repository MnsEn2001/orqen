package com.orqen.harness.runtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.net.Uri
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.orqen.harness.MainActivity
import com.orqen.harness.R
import com.orqen.harness.ui.AppStrings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map


/** Separate foreground notification: stopping this project cannot cancel the main coding agent. */
class ParallelProjectWorkService : Service() {
    private val lifecycle = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val owned = mutableSetOf<String>()
    private var observer: Job? = null
    private var anchor: String? = null
    private var individual = emptySet<String>()

    private val notificationManager get() = getSystemService(NotificationManager::class.java)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(EXTRA_RUN)
        if (intent?.action == STOP) {
            if (id != null && id in owned) ParallelProjectWork.stop(id)
            return START_NOT_STICKY
        }
        val run = ParallelProjectWork.forRun(id)?.takeIf { it.running }
        try {
            val manager = notificationManager
            manager.createNotificationChannel(NotificationChannel(CHANNEL,
                AppStrings.get(this, R.string.parallel_work_title), NotificationManager.IMPORTANCE_LOW))
            val initial = ParallelProjectWork.forRun(anchor)?.takeIf { it.running } ?: run
            ServiceCompat.startForeground(this, NOTICE, notification(initial),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
            anchor = initial?.id
        } catch (_: Exception) {
            if (id != null) ParallelProjectWork.failedStart(id, AppStrings.get(this, R.string.parallel_work_incomplete))
            if (owned.isEmpty()) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (run != null && ParallelProjectWork.launch(application, run.id)) owned.add(run.id)
        else if (id != null) ParallelProjectWork.failedStart(id)
        observer?.cancel()
        observer = lifecycle.launch {
            // Token/status updates do not replace a project's notification or its Stop action.
            ParallelProjectWork.snapshots.map { runs ->
                runs.values.filter { it.running && it.id in owned }.map { it.id }
            }.distinctUntilChanged().collect { remaining ->
                owned.retainAll(remaining.toSet())
                val next = projectNoticeLayout(anchor, remaining)
                val manager = notificationManager
                val previous = individual
                if (next.anchor == null) {
                    previous.forEach { manager.cancel(it, NOTICE) }
                    individual = emptySet()
                    anchor = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    if (next.anchor != anchor) ParallelProjectWork.forRun(next.anchor)?.let {
                        manager.notify(NOTICE, notification(it))
                    }
                    next.tagged.filterNot(previous::contains).forEach { id ->
                        ParallelProjectWork.forRun(id)?.let { run -> manager.notify(id, NOTICE, notification(run)) }
                    }
                    (previous - next.tagged).forEach { manager.cancel(it, NOTICE) }
                    anchor = next.anchor
                    individual = next.tagged
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(run: ParallelProjectSnapshot?): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(run?.projectName ?: AppStrings.get(this, R.string.parallel_work_title))
            .setContentText(AppStrings.get(this, R.string.ws_project_work_active))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, NOTICE, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        if (run != null) {
            val stop = Intent(this, javaClass).setAction(STOP)
                .setData(Uri.Builder().scheme("orqen").authority("project-run").appendPath(run.id).build())
                .putExtra(EXTRA_RUN, run.id)
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, AppStrings.get(this, R.string.parallel_work_stop),
                PendingIntent.getService(this, run.id.hashCode(), stop, PendingIntent.FLAG_IMMUTABLE))
        }
        return builder.build()
    }

    override fun onDestroy() {
        lifecycle.cancel()
        individual.forEach { notificationManager.cancel(it, NOTICE) }
        owned.toList().forEach(ParallelProjectWork::stop)
        super.onDestroy()
    }

    internal companion object {
        const val EXTRA_RUN = "parallel_project_run"
        private const val STOP = "com.orqen.harness.STOP_PARALLEL_PROJECT"
        private const val CHANNEL = "parallel_project_work"
        private const val NOTICE = 64213
    }
}

internal data class ProjectNoticeLayout(val anchor: String?, val tagged: Set<String>)

/** Android requires one foreground anchor. Every other run gets a notice tagged by its own id. */
internal fun projectNoticeLayout(previousAnchor: String?, runningIds: List<String>): ProjectNoticeLayout {
    val active = runningIds.toSet()
    val anchor = previousAnchor?.takeIf { it in active } ?: runningIds.firstOrNull()
    return ProjectNoticeLayout(anchor, if (anchor == null) active else active - anchor)
}
