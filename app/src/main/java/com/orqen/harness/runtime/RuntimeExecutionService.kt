package com.orqen.harness.runtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.orqen.harness.MainActivity
import com.orqen.harness.R
import com.orqen.harness.data.TaskCheckpointStore
import com.orqen.harness.model.RunPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import com.orqen.harness.ui.AppStrings
import java.io.File

internal object RuntimeTaskController {
    @Volatile var stopAction: (() -> Unit)? = null
    private val noticeEpoch = java.util.concurrent.atomic.AtomicLong(0)
    fun beginCoordinatorNotice(): Long = noticeEpoch.incrementAndGet()
    fun coordinatorNoticeEpoch(): Long = noticeEpoch.get()

    fun requestStop() {
        stopAction?.invoke()
    }
}

internal enum class RuntimeTaskStage(val label: Int) {
    LOCAL_BUILD(R.string.an_notif_building_title),
    LOCAL_CLEAN(R.string.an_notif_cleaning_title),
    CLOUD_PREPARING(R.string.cloud_status_preparing_repository),
    CLOUD_PUSHING(R.string.cloud_status_pushing_changes),
    CLOUD_WAITING(R.string.cloud_status_waiting_for_actions),
    CLOUD_BUILDING(R.string.cloud_status_building_apk),
    CLOUD_TESTING(R.string.cloud_status_running_tests),
    CLOUD_DOWNLOADING(R.string.cloud_status_downloading_apk),
    CLOUD_REPAIR(R.string.cloud_status_ai_fixing),
    FINALIZING(R.string.rt_notice_finalizing_summary),
}

class RuntimeExecutionService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    // Resolved lazily: string resources are not reachable before the Service is attached.
    private var projectNameOverride: String? = null
    private var notificationTitleOverride: String? = null
    private val projectName: String
        get() = projectNameOverride ?: AppStrings.get(this, R.string.rt_exec_default_project)
    private val notificationTitle: String
        get() = notificationTitleOverride ?: AppStrings.get(this, R.string.rt_exec_default_title)
    private var canStop: Boolean = true
    private var taskRunning: Boolean = false
    private var stoppingRequested = false
    private var screenReceiverRegistered = false
    private var shownApproval: String? = null
    private val notificationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foregroundStartedAt: Long = 0L
    private var coordinatorOwnsTask = false
    private var coordinatorEpoch = 0L
    private var agentFinalizationEpoch = 0L
    private var taskStage: RuntimeTaskStage? = null
    private var currentNotice: RuntimeNotice? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val chipPreferences by lazy { RuntimeChipPreferences(this) }

    // An explicit terminal non-build receipt usually performs the normal finish. If its writer
    // or Activity vanishes, do not leave a permanent chronometer or claim persistence succeeded.
    private val agentFinalizationFallback = Runnable {
        if (taskRunning && coordinatorOwnsTask && taskStage == RuntimeTaskStage.FINALIZING &&
            agentFinalizationEpoch > 0L && agentFinalizationEpoch == coordinatorEpoch &&
            agentFinalizationEpoch == RuntimeTaskController.coordinatorNoticeEpoch() &&
            !AgentRunHost.isRunning && !AgentRunHost.isResuming
        ) {
            clearRunningNotice()
            stopSelf()
        }
    }

    private val ownerSettledFallback = Runnable {
        if (retireSettledAgentNotice()) {
            // No completion toast: the transcript or a deferred build may still need recovery.
            RuntimeTaskController.stopAction = null
            clearRunningNotice()
            stopSelf()
        }
    }

    private fun retireSettledAgentNotice(): Boolean = RuntimeForegroundLifecycle.shouldRetireAgentNotice(
        running = taskRunning, coordinator = coordinatorOwnsTask,
        agentStage = taskStage == null || (taskStage == RuntimeTaskStage.FINALIZING && agentFinalizationEpoch > 0L),
        noticeEpoch = coordinatorEpoch, receiptEpoch = AgentRunHost.noticeSettlements.value?.epoch ?: 0L,
        currentEpoch = RuntimeTaskController.coordinatorNoticeEpoch(),
        hostLive = AgentRunHost.isRunning || AgentRunHost.isResuming,
    )

    private fun scheduleSettledAgentCleanup() {
        mainHandler.removeCallbacks(ownerSettledFallback)
        if (retireSettledAgentNotice()) mainHandler.postDelayed(ownerSettledFallback, 4_000L)
    }

    private fun cancelAgentFinalizationFallback() {
        agentFinalizationEpoch = 0L
        mainHandler.removeCallbacks(agentFinalizationFallback)
    }

    /** Timestamp of the last progress notification, used to throttle the flood of updates. */
    private var lastProgressNotificationAt: Long = 0L
    private var pendingProgressDetail: String? = null
    private var progressFlushScheduled: Boolean = false

    /**
     * Re-arms the wake lock before the platform drops it.
     *
     * A wake lock acquired with a timeout expires silently. Without renewal, a task that runs
     * longer than the timeout loses the CPU as soon as the screen turns off, the model stream
     * stalls and the run looks like it stopped by itself. Renewing keeps long jobs alive.
     */
    private val wakeLockRenewal = object : Runnable {
        override fun run() {
            if (!taskRunning) return
            renewWakeLock()
            mainHandler.postDelayed(this, WAKE_LOCK_RENEW_INTERVAL_MS)
        }
    }

    /** Writes the deferred progress text once the throttle window has passed. */
    private val progressFlush = object : Runnable {
        override fun run() {
            progressFlushScheduled = false
            if (!taskRunning || pendingProgressDetail == null) return
            pendingProgressDetail = null
            lastProgressNotificationAt = SystemClock.elapsedRealtime()
            updateForegroundNotification()
        }
    }

    private val languagePrefs by lazy { getSharedPreferences("orqen_preferences", Context.MODE_PRIVATE) }
    private val appearanceChanges = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "language_code" || key == "show_activity_chip_v2") {
            updateForegroundNotification()
            if (shownApproval != null) {
                cancelApprovalAlert()
                syncApprovalAlert()
            }
        }
    }
    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON && taskRunning) updateForegroundNotification()
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels(this)
        languagePrefs.registerOnSharedPreferenceChangeListener(appearanceChanges)
        chipPreferences.prefs.registerOnSharedPreferenceChangeListener(appearanceChanges)
        screenReceiverRegistered = runCatching {
            ContextCompat.registerReceiver(this, screenEvents,
                IntentFilter(Intent.ACTION_SCREEN_ON),
                ContextCompat.RECEIVER_NOT_EXPORTED)
        }.isSuccess
        notificationScope.launch {
            AgentRunHost.noticeSettlements.collect { scheduleSettledAgentCleanup() }
        }
        notificationScope.launch {
            AgentRunHost.runtimeNotice.collect { notice ->
                currentNotice = notice
                if (taskRunning) {
                    pushProgressNotification("activity")
                    syncApprovalAlert()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            // A sticky service can also be recreated while the owner still lives in this
            // process. Re-attach to that run before consulting an on-disk recovery checkpoint.
            val live = AgentRunHost.runtimeNotice.value?.takeUnless { it.phase.isTerminal }
            if (live != null) {
                currentNotice = live
                coordinatorOwnsTask = true
                coordinatorEpoch = RuntimeTaskController.coordinatorNoticeEpoch()
                foregroundStartedAt = live.startedAtMillis
                startOrRestoreForeground()
                return START_STICKY
            }
            // Restarted by the system after the process was reclaimed. Nothing is running in this
            // fresh process, but a task may still be unfinished on disk — so the restart is
            // answered from persistent state instead of a blind stopSelf() that hides the work.
            taskRunning = false
            val pending = pendingTaskLabel()
            if (pending != null) {
                notifyPendingRecovery(pending)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        val action = intent.action ?: ACTION_START
        val coordinator = intent.getBooleanExtra(EXTRA_COORDINATED_TASK, false)
        val expectedEpoch = intent.getLongExtra(EXTRA_NOTICE_EPOCH, 0L)
        if (coordinator && expectedEpoch > 0L &&
            (expectedEpoch != RuntimeTaskController.coordinatorNoticeEpoch() ||
                (action != ACTION_START && expectedEpoch != coordinatorEpoch))
        ) {
            if (!taskRunning) stopSelf(startId)
            return if (taskRunning) START_STICKY else START_NOT_STICKY
        }
        // Provider sessions end during build retries and before the final chat summary.
        // Only the task coordinator can close its foreground notification.
        if (action in LIFECYCLE_ACTIONS && !RuntimeForegroundLifecycle.acceptsLifecycle(
                coordinatorOwnsTask, coordinator, taskRunning, action != ACTION_START,
            )) {
            if (!taskRunning) stopSelf(startId)
            return if (taskRunning) START_STICKY else START_NOT_STICKY
        }
        if (action == ACTION_STAGE) {
            if (taskRunning && coordinatorOwnsTask && coordinator) {
                val next = RuntimeTaskStage.entries.find { it.name == intent.getStringExtra(EXTRA_TASK_STAGE) }
                if (next != null) {
                    cancelAgentFinalizationFallback()
                    if (next != taskStage) {
                        taskStage = next
                        updateForegroundNotification()
                    }
                    if (next == RuntimeTaskStage.FINALIZING && expectedEpoch > 0L &&
                        intent.getBooleanExtra(EXTRA_AGENT_TERMINAL_FINALIZATION, false)
                    ) {
                        agentFinalizationEpoch = expectedEpoch
                        mainHandler.postDelayed(agentFinalizationFallback, AGENT_FINALIZATION_LIMIT_MS)
                    }
                }
            } else if (!taskRunning) stopSelf(startId)
            return if (taskRunning) START_STICKY else START_NOT_STICKY
        }
        if (action == ACTION_START && coordinator) {
            cancelAgentFinalizationFallback()
            coordinatorOwnsTask = true
            coordinatorEpoch = expectedEpoch
            taskStage = RuntimeTaskStage.entries.find { it.name == intent.getStringExtra(EXTRA_TASK_STAGE) }
        }
        intent.getStringExtra(EXTRA_PROJECT_NAME)?.takeIf(String::isNotBlank)?.let { projectNameOverride = it }
        intent.getStringExtra(EXTRA_TITLE)?.takeIf(String::isNotBlank)?.let { notificationTitleOverride = it }
        if (intent.hasExtra(EXTRA_CAN_STOP)) canStop = intent.getBooleanExtra(EXTRA_CAN_STOP, true)
        when (intent.action ?: ACTION_START) {
            ACTION_STOP -> {
                RuntimeTaskController.requestStop()
                if (taskRunning) {
                    stoppingRequested = true
                    cancelApprovalAlert()
                    updateForegroundNotification()
                }
            }
            ACTION_PROGRESS -> {
                // Live step updates only matter while a task is actually running.
                if (!taskRunning) return START_NOT_STICKY
                val detail = intent.getStringExtra(EXTRA_DETAIL)?.takeIf { it.isNotBlank() }
                    ?: AppStrings.get(this, R.string.rt_exec_working_in, projectName)
                pushProgressNotification(detail)
            }
            ACTION_COMPLETE -> finishTask(
                title = AppStrings.get(this, R.string.rt_exec_task_completed),
                detail = intent.getStringExtra(EXTRA_DETAIL) ?: AppStrings.get(this, R.string.rt_exec_finished_in, projectName),
                failed = false,
            )
            ACTION_FAILED -> {
                // A continuation in flight means the task is not over: keep the progress
                // notification instead of flashing a failure the supervisor will erase.
                val reason = intent.getStringExtra(EXTRA_DETAIL).orEmpty()
                if (!coordinator && AgentRunHost.plansToResume(reason)) {
                    if (taskRunning) return START_STICKY
                    // ACTION_FAILED by itself cannot silently create a foreground run.
                    // The host starts the next continuation with ACTION_START.
                    stopSelf(startId)
                    return START_NOT_STICKY
                }
                finishTask(
                    title = AppStrings.get(this, R.string.rt_exec_task_attention),
                    detail = intent.getStringExtra(EXTRA_DETAIL) ?: AppStrings.get(this, R.string.rt_exec_could_not_finish),
                    failed = true,
                )
            }
            ACTION_CANCELLED -> {
                clearRunningNotice()
                stopSelf()
            }
            else -> {
                startOrRestoreForeground()
            }
        }
        // While a task runs the service is sticky, so a system kill restarts it instead of
        // silently dropping the foreground state. The null-intent branch above stops it again
        // when nothing is actually running.
        return if (taskRunning) START_STICKY else START_NOT_STICKY
    }

    private fun startOrRestoreForeground() {
        if (!taskRunning) stoppingRequested = false
        foregroundStartedAt = RuntimeForegroundLifecycle.startWall(
            foregroundStartedAt, System.currentTimeMillis(), taskRunning, coordinatorOwnsTask,
        )
        postRunningNotification { notification -> startForeground(RUNNING_NOTIFICATION_ID, notification) }
        taskRunning = true
        acquireWakeLock()
        scheduleWakeLockRenewal()
        syncApprovalAlert()
        scheduleSettledAgentCleanup()
    }

    private fun syncApprovalAlert() {
        val notice = currentNotice?.takeUnless { it.phase.isTerminal }
        val request = notice?.approval
        val key = request?.let { "${notice.generation}/${it.sessionId}/${it.approvalId}" }
        if (shownApproval == key) return
        cancelApprovalAlert()
        if (key == null || !taskRunning || stoppingRequested) return
        shownApproval = key
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(APPROVAL_NOTIFICATION_ID, runningNotification(includeStop = false, rich = false, attention = true))
        }.onFailure { android.util.Log.w(TAG, "Could not post approval alert", it) }
    }

    private fun cancelApprovalAlert() {
        if (shownApproval == null) return
        shownApproval = null
        getSystemService(NotificationManager::class.java).cancel(APPROVAL_NOTIFICATION_ID)
    }

    private fun updateForegroundNotification(stopping: Boolean = stoppingRequested) {
        if (!taskRunning) return
        runCatching {
            postRunningNotification(stopping) { notification ->
                getSystemService(NotificationManager::class.java).notify(RUNNING_NOTIFICATION_ID, notification)
            }
        }.onFailure { android.util.Log.w(TAG, "Could not update foreground notification", it) }
    }

    private inline fun postRunningNotification(stopping: Boolean = false, post: (Notification) -> Unit) {
        // A rich/status-chip rendering failure must not prevent the foreground service and
        // the ordinary notification shade from getting a native chronometer.
        try {
            post(runningNotification(includeStop = canStop && !stopping, stopping = stopping))
        } catch (error: RuntimeException) {
            android.util.Log.w(TAG, "Using standard foreground notification", error)
            post(runningNotification(includeStop = canStop && !stopping, stopping = stopping, rich = false))
        }
    }

    private fun clearProgressFlush() {
        mainHandler.removeCallbacks(progressFlush)
        progressFlushScheduled = false
        pendingProgressDetail = null
        lastProgressNotificationAt = 0L
    }

    /**
     * Rate-limits progress notifications.
     *
     * A busy session emits many steps per second; posting each one wakes the notification
     * shade repeatedly, wastes battery and makes the panel stutter. The latest text is kept
     * and written once the window has elapsed, so nothing important is lost.
     */
    private fun pushProgressNotification(detail: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastProgressNotificationAt >= PROGRESS_NOTIFICATION_INTERVAL_MS) {
            lastProgressNotificationAt = now
            pendingProgressDetail = null
            updateForegroundNotification()
            return
        }
        pendingProgressDetail = detail
        if (progressFlushScheduled) return
        progressFlushScheduled = true
        mainHandler.postDelayed(
            progressFlush,
            (PROGRESS_NOTIFICATION_INTERVAL_MS - (now - lastProgressNotificationAt)).coerceAtLeast(0L),
        )
    }

    private fun scheduleWakeLockRenewal() {
        mainHandler.removeCallbacks(wakeLockRenewal)
        if (!taskRunning) return
        mainHandler.postDelayed(wakeLockRenewal, WAKE_LOCK_RENEW_INTERVAL_MS)
    }

    private fun stopWakeLockRenewal() {
        mainHandler.removeCallbacks(wakeLockRenewal)
        cancelApprovalAlert()
        mainHandler.removeCallbacks(progressFlush)
        progressFlushScheduled = false
        pendingProgressDetail = null
    }

    private fun publicRuntimeNotification(whenMillis: Long? = null): Notification =
        Notification.Builder(this, RUNNING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(AppStrings.get(this, R.string.rt_notice_private_title))
            .setShowWhen(whenMillis != null)
            .apply { if (whenMillis != null) setWhen(whenMillis).setUsesChronometer(true) }
            .build()

    private fun runningNotification(
        includeStop: Boolean, stopping: Boolean = false, rich: Boolean = true, attention: Boolean = false,
    ): Notification {
        val notice = currentNotice?.takeUnless { it.phase.isTerminal }
        val request = notice?.approval?.takeUnless { stopping }
        val nowWall = System.currentTimeMillis()
        val startedWall = if (coordinatorOwnsTask) foregroundStartedAt.takeIf { it > 0L } ?: nowWall
            else notice?.startedAtMillis ?: foregroundStartedAt.takeIf { it > 0L } ?: nowWall
        val whenMillis = startedWall.coerceAtMost(nowWall)
        val localized = AppStrings.context(this)
        val presentation = RuntimeNoticePresentation.render(notice, taskStage, stopping) { id, args ->
            localized.getString(id, *args)
        }
        fun label(id: Int, vararg args: Any) = localized.getString(id, *args)
        val tool = request?.toolName?.let(RuntimeNotificationPrivacy::toolName)
        val approval = request?.let(RuntimeNotificationPrivacy::directApprovalDetails)
        val builder = Notification.Builder(this, if (attention) APPROVAL_CHANNEL_ID else RUNNING_CHANNEL_ID)
            .setSmallIcon(presentation.icon)
            // SystemUI supplies the app-name and chronometer header. Never repeat it in
            // the app-owned title or a custom card. The chip has its own compact text.
            .setContentTitle(presentation.title)
            .setContentText(if (request == null) presentation.lines.firstOrNull() else tool)
            .setContentIntent(openAppIntent())
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicRuntimeNotification(whenMillis))
            .setWhen(whenMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(false)
        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (request == null && presentation.lines.isNotEmpty()) {
            builder.setStyle(Notification.BigTextStyle().bigText(presentation.lines.joinToString("\n")))
        }
        val wantsPromotion = rich && chipPreferences.showStatus &&
            (notice != null || coordinatorOwnsTask) && Build.VERSION.SDK_INT >= 36 && runCatching {
                getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
            }.onFailure { android.util.Log.w(TAG, "Live Update eligibility unavailable; using notification shade", it) }
            .getOrDefault(false)
        if (wantsPromotion && Build.VERSION.SDK_INT >= 36) {
            builder.addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
            // The chip presents only short activity text. Use the Android header clock for detail.
            builder.setShortCriticalText(presentation.chip)
        }
        if (notice != null && request != null) {
            fun addDecision(approved: Boolean, remember: Boolean = false) {
                val intent = RuntimeNotificationApprovalReceiver.pendingIntent(this, notice, approved, remember) ?: return
                val action = Notification.Action.Builder(
                    null as android.graphics.drawable.Icon?,
                    label(if (remember && request.toolName == "verify_godot") R.string.godot_allow_this_game
                        else if (remember) R.string.ws_allow_project_edits
                        else if (approved) R.string.rt_notice_allow else R.string.ws_reject),
                    intent,
                )
                // Older platforms cannot request lock authentication from the action. There the
                // private screen opens instead of approving without a system unlock challenge.
                if (Build.VERSION.SDK_INT >= 31) builder.addAction(action.setAuthenticationRequired(true).build())
            }
            if (approval != null && Build.VERSION.SDK_INT >= 31) {
                val operation = label(when (approval.decision) {
                    RuntimeNotificationPrivacy.FileDecision.READ -> R.string.rt_notice_approval_read
                    RuntimeNotificationPrivacy.FileDecision.EDIT -> R.string.rt_notice_approval_edit
                    RuntimeNotificationPrivacy.FileDecision.DELETE -> R.string.rt_notice_approval_delete
                })
                builder.setContentText(RuntimeNotificationPrivacy.expandedLine(operation, approval.target))
                    .setStyle(Notification.BigTextStyle().bigText(
                        listOfNotNull(RuntimeNotificationPrivacy.expandedLine(operation, approval.target), approval.reason).joinToString("\n")
                    ))
                addDecision(true)
                if (request.canRememberForProject) addDecision(true, remember = true)
            } else {
                builder.addAction(Notification.Action.Builder(
                    null as android.graphics.drawable.Icon?, label(R.string.rt_notice_review), openAppIntent(),
                ).build())
            }
            addDecision(false)
        } else if (includeStop && taskStage != RuntimeTaskStage.FINALIZING) {
            val stopIntent = PendingIntent.getService(
                this, 2, Intent(this, RuntimeExecutionService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(Notification.Action.Builder(
                null as android.graphics.drawable.Icon?, label(R.string.rt_exec_stop_task), stopIntent,
            ).build())
        }
        return builder.build()
    }

    /**
     * Describes an unfinished task left on disk, or `null` when there is nothing to recover.
     *
     * The service cannot resume an agent on its own — the runtime host lives in the app process
     * and needs the screen to rebuild the request — but it can tell "a task is waiting" from
     * "nothing was running", which is the difference between a restart that silently drops work
     * and one that tells the user to reopen the app.
     */
    private fun pendingTaskLabel(): String? = runCatching {
        val store = TaskCheckpointStore.forApp(filesDir)
        store.loadAll().firstOrNull { !it.phase.terminal }?.let { checkpoint ->
            val name = checkpoint.gitBranch?.takeIf { it.isNotBlank() }
            listOfNotNull(checkpoint.phase.id, name).joinToString(" · ")
        }
    }.getOrNull()

    /** Surfaces a recoverable task after a system restart, so the user can reopen and continue. */
    private fun notifyPendingRecovery(label: String) {
        runCatching {
            val notification = NotificationCompat.Builder(this, RESULT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(AppStrings.get(this, R.string.rt_exec_recovery_pending_title))
                .setContentText(AppStrings.get(this, R.string.rt_exec_recovery_pending_detail, label))
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(AppStrings.get(this, R.string.rt_exec_recovery_pending_detail, label)),
                )
                .setContentIntent(openAppIntent())
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicRuntimeNotification())
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            getSystemService(NotificationManager::class.java).notify(RESULT_NOTIFICATION_ID, notification)
        }
    }

    private fun clearRunningNotice() {
        taskRunning = false
        foregroundStartedAt = 0L
        taskStage = null
        coordinatorOwnsTask = false
        coordinatorEpoch = 0L
        cancelAgentFinalizationFallback()
        mainHandler.removeCallbacks(ownerSettledFallback)
        cancelApprovalAlert()
        clearProgressFlush()
        stopWakeLockRenewal()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun finishTask(title: String, detail: String, failed: Boolean) {
        clearRunningNotice()
        val notification = NotificationCompat.Builder(this, RESULT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicRuntimeNotification())
            .setCategory(if (failed) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        getSystemService(NotificationManager::class.java).notify(RESULT_NOTIFICATION_ID, notification)
        stopSelf()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        1,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun acquireWakeLock() {
        acquireWifiLock()
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "com.orqen.harness:active-coding-task")
            .apply {
                // Not reference counted: a renewal re-acquires the same single lock instead of
                // stacking counts that a single release could never clear.
                setReferenceCounted(false)
                acquire(MAX_WAKE_LOCK_MS)
            }
    }

    /** Re-takes the CPU lock when the previous timeout lapsed, so a long task keeps running. */
    private fun renewWakeLock() {
        if (!taskRunning) return
        if (wakeLock?.isHeld != true) {
            wakeLock = null
            acquireWakeLock()
        } else {
            acquireWifiLock()
        }
    }

    /**
     * Many phones power Wi-Fi down shortly after the screen turns off, which cuts long model
     * streams mid-task (#57, #89). Hold a Wi-Fi lock only while a coding task runs.
     */
    private fun acquireWifiLock() {
        if (wifiLock?.isHeld == true) return
        wifiLock = runCatching {
            val wifi = applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
            @Suppress("DEPRECATION")
            val mode = if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF
            } else {
                android.net.wifi.WifiManager.WIFI_MODE_FULL
            }
            wifi?.createWifiLock(mode, "com.orqen.harness:active-coding-task")
                ?.apply { setReferenceCounted(false); acquire() }
        }.getOrNull()
    }

    private fun releaseWakeLock() {
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
        wifiLock = null
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    override fun onDestroy() {
        if (screenReceiverRegistered) unregisterReceiver(screenEvents)
        languagePrefs.unregisterOnSharedPreferenceChangeListener(appearanceChanges)
        chipPreferences.prefs.unregisterOnSharedPreferenceChangeListener(appearanceChanges)
        notificationScope.cancel()
        cancelAgentFinalizationFallback()
        mainHandler.removeCallbacks(ownerSettledFallback)
        clearProgressFlush()
        stopWakeLockRenewal()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.orqen.harness.START_RUNTIME"
        const val ACTION_STAGE = "com.orqen.harness.STAGE_RUNTIME"
        const val ACTION_STOP = "com.orqen.harness.STOP_RUNTIME"
        const val ACTION_PROGRESS = "com.orqen.harness.PROGRESS_RUNTIME"
        const val ACTION_COMPLETE = "com.orqen.harness.COMPLETE_RUNTIME"
        const val ACTION_FAILED = "com.orqen.harness.FAIL_RUNTIME"
        const val ACTION_CANCELLED = "com.orqen.harness.CANCEL_RUNTIME"
        const val EXTRA_PROJECT_NAME = "project_name"
        const val EXTRA_DETAIL = "detail"
        const val EXTRA_TITLE = "title"
        const val EXTRA_CAN_STOP = "can_stop"
        const val EXTRA_COORDINATED_TASK = "coordinated_task"
        const val EXTRA_TASK_STAGE = "task_stage"
        const val EXTRA_NOTICE_EPOCH = "notice_epoch"
        const val EXTRA_AGENT_TERMINAL_FINALIZATION = "agent_terminal_finalization"
        internal const val AGENT_FINALIZATION_LIMIT_MS = 45_000L
        private val LIFECYCLE_ACTIONS = setOf(ACTION_START, ACTION_COMPLETE, ACTION_FAILED, ACTION_CANCELLED)



        private const val RUNNING_CHANNEL_ID = "runtime"
        private const val TAG = "RuntimeExecutionService"
        private const val RESULT_CHANNEL_ID = "task-results"
        private const val APPROVAL_CHANNEL_ID = "runtime-approvals"
        private const val APPROVAL_NOTIFICATION_ID = 43
        private const val RUNNING_NOTIFICATION_ID = 41
        private const val RESULT_NOTIFICATION_ID = 42
        private const val MAX_WAKE_LOCK_MS = 90 * 60 * 1_000L

        /**
         * How often the wake lock is renewed. Comfortably below [MAX_WAKE_LOCK_MS] so the lock
         * is always re-taken before the platform drops it.
         */
        private const val WAKE_LOCK_RENEW_INTERVAL_MS = 30 * 60 * 1_000L

        /** Minimum gap between progress notification writes; changes are coalesced. */
        private const val PROGRESS_NOTIFICATION_INTERVAL_MS = 750L

        /** Directory of the per-task checkpoints, shared with the view model's store. */

        fun ensureNotificationChannels(context: android.content.Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    RUNNING_CHANNEL_ID,
                    AppStrings.get(context, R.string.rt_exec_channel_running),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = AppStrings.get(context, R.string.rt_exec_channel_running_description)
                },
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    APPROVAL_CHANNEL_ID,
                    AppStrings.get(context, R.string.rt_notice_channel_approval),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = AppStrings.get(context, R.string.rt_notice_channel_approval_description)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                },
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    RESULT_CHANNEL_ID,
                    AppStrings.get(context, R.string.rt_exec_channel_results),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = AppStrings.get(context, R.string.rt_exec_channel_results_description)
                },
            )
        }
    }
}
