package com.orqen.harness.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.orqen.harness.MainActivity
import com.orqen.harness.R

/** Periodic, inexpensive local wake-up. Does not launch a UI, model or arbitrary shell
 * from a killed process. Project tasks are handed off by the existing attached host. */
internal object CompanionScheduler {
    private const val JOB = 0x4f5251
    private const val CHANNEL = "orqen-companion"
    fun ensure(context: Context): Boolean = runCatching {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB) != null) true
        else scheduler.schedule(JobInfo.Builder(JOB, ComponentName(context, CompanionReminderJob::class.java))
            .setPeriodic(CompanionGoal.MIN_INTERVAL).setPersisted(true).build()) == JobScheduler.RESULT_SUCCESS
    }.getOrDefault(false)

    fun notifyOutcome(context: Context, goal: CompanionGoal) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (!manager.areNotificationsEnabled() || (Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)) return
            manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.companion_notification_channel),
                NotificationManager.IMPORTANCE_DEFAULT))
            val pending = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification_phone)
                .setContentTitle(context.getString(R.string.companion_notification_channel))
                .setContentText(context.getString(R.string.companion_outcome)).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(pending).setAutoCancel(true).build()
            manager.notify(goal.id, 2, notification)
        }
    }

    fun notifyDue(context: Context, store: CompanionStore, now: Long = System.currentTimeMillis()) {
        val due = store.goals.value.filter { it.due(now) && it.notifiedOccurrence != it.occurrence }
        if (due.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled() || (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL,
            context.getString(R.string.companion_notification_channel), NotificationManager.IMPORTANCE_DEFAULT))
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        for (goal in due) {
            // Generic public notification; no project instructions shown on the lock screen.
            val pending = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification_phone)
                .setContentTitle(context.getString(R.string.companion_notification_channel))
                .setContentText(if (goal.mode == GoalMode.REMINDER) goal.title else context.getString(R.string.companion_due_project))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(pending).setAutoCancel(true).build()
            // Fixed ID per goal: a process restart cannot produce multiple notification cards.
            val posted = runCatching { manager.notify(goal.id, 1, notification) }.isSuccess
            if (posted) {
                val next = if (goal.mode == GoalMode.REMINDER) CompanionGoalPolicy.remind(goal, now)
                    else goal.copy(notifiedOccurrence = goal.occurrence)
                next?.let { store.replace(goal, it) }
            }
        }
    }
}

class CompanionReminderJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        runCatching {
            val store = CompanionStore.get(this)
            CompanionScheduler.notifyDue(this, store)
            if (!store.goals.value.any { it.phase == GoalPhase.WAITING || it.phase in setOf(GoalPhase.CLAIMING, GoalPhase.QUEUED, GoalPhase.RUNNING) })
                getSystemService(JobScheduler::class.java).cancel(0x4f5251)
        }
        return false
    }
    override fun onStopJob(params: JobParameters): Boolean = false
}
