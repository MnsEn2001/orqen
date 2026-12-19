package com.orqen.harness.runtime

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Looper
import com.orqen.harness.R
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuntimeExecutionServiceTest {
    @Test fun compactChipStatusCanBeDisabledWithoutRestartingTheService() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val first = RuntimeChipPreferences(service)
            val second = RuntimeChipPreferences(service)
            assertTrue(first.showStatus)
            second.showStatus = false
            assertFalse(first.showStatus)
            first.showStatus = true
            assertTrue(second.showStatus)
        } finally {
            controller.destroy()
        }
    }

    @Test fun taskPostsAnOngoingForegroundNotificationWithClockAndClearsItOnCancel() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val start = Intent(RuntimeExecutionService.ACTION_START)
                .putExtra(RuntimeExecutionService.EXTRA_PROJECT_NAME, "Workspace")
            assertEquals(Service.START_STICKY, service.onStartCommand(start, 0, 1))

            val shadow = shadowOf(service)
            val post = requireNotNull(shadow.lastForegroundNotification)
            assertTrue(post.flags and Notification.FLAG_ONGOING_EVENT != 0)
            assertTrue(post.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertEquals(service.getString(R.string.rt_notice_active_short), post.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertFalse(requireNotNull(post.publicVersion).extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("0:00"))
            assertTrue(post.`when` > 0)
            assertEquals("runtime", post.channelId)

            assertEquals(Service.START_NOT_STICKY,
                service.onStartCommand(Intent(RuntimeExecutionService.ACTION_CANCELLED), 0, 2))
            assertTrue(shadow.isStoppedBySelf)
            assertTrue(shadow.isForegroundStopped)
        } finally {
            controller.destroy()
        }
    }

    @Test fun notificationShadeUsesOneNativeHeaderAndOneActivityTitle() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            service.onStartCommand(Intent(RuntimeExecutionService.ACTION_START), 0, 1)
            val posted = requireNotNull(shadowOf(service).lastForegroundNotification)
            assertNull(posted.contentView)
            assertNull(posted.bigContentView)
            val phase = posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
            assertEquals(service.getString(R.string.rt_notice_active_short), phase)
            assertNull(posted.extras.getCharSequence(Notification.EXTRA_TEXT))
            assertTrue(posted.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        } finally {
            controller.destroy()
        }
    }

    @Test fun nativeClockUsesStableStartAndDoesNotRepostAfterCancellation() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val notifications = service.getSystemService(NotificationManager::class.java)
            val manager = shadowOf(notifications)
            service.onStartCommand(Intent(RuntimeExecutionService.ACTION_START), 0, 1)
            val startedAt = requireNotNull(shadowOf(service).lastForegroundNotification).`when`
            shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
            RuntimeChipPreferences(service).showStatus = false
            shadowOf(Looper.getMainLooper()).idle()
            val ticking = requireNotNull(manager.getNotification(41))
            assertEquals(startedAt, ticking.`when`)
            assertTrue(ticking.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertFalse(ticking.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("0:02"))

            service.onStartCommand(Intent(RuntimeExecutionService.ACTION_CANCELLED), 0, 2)
            notifications.cancelAll()
            shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
            assertNull(manager.getNotification(41))
        } finally {
            controller.destroy()
        }
    }

    @Test fun processRestartWithoutLiveWorkDoesNotPostAFakeRunningNotice() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1))
            assertNull(shadowOf(service).lastForegroundNotification)
        } finally {
            controller.destroy()
        }
    }
    @Test fun lostTerminalAgentReceiptClearsChronometerWithoutPostingSuccess() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val epoch = RuntimeTaskController.beginCoordinatorNotice()
            service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_START, epoch), 0, 1)
            service.onStartCommand(finalizingIntent(epoch, true), 0, 2)
            val manager = shadowOf(service.getSystemService(NotificationManager::class.java))
            assertTrue(requireNotNull(manager.getNotification(41)).extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))

            shadowOf(Looper.getMainLooper()).idleFor(RuntimeExecutionService.AGENT_FINALIZATION_LIMIT_MS, TimeUnit.MILLISECONDS)
            assertTrue(shadowOf(service).isForegroundStopped)
            assertTrue(shadowOf(service).isStoppedBySelf)
            assertNull(manager.getNotification(42))
        } finally {
            controller.destroy()
        }
    }

    @Test fun terminalReceiptFromOldTurnDoesNotStopTheNextTurnOrCloudFinalization() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val old = RuntimeTaskController.beginCoordinatorNotice()
            service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_START, old), 0, 1)
            service.onStartCommand(finalizingIntent(old, true), 0, 2)
            val fresh = RuntimeTaskController.beginCoordinatorNotice()
            service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_START, fresh), 0, 3)
            service.onStartCommand(finalizingIntent(fresh, false), 0, 4)

            assertEquals(Service.START_STICKY,
                service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_COMPLETE, old), 0, 5))
            shadowOf(Looper.getMainLooper()).idleFor(RuntimeExecutionService.AGENT_FINALIZATION_LIMIT_MS, TimeUnit.MILLISECONDS)
            assertFalse(shadowOf(service).isForegroundStopped)
            assertFalse(shadowOf(service).isStoppedBySelf)
        } finally {
            controller.destroy()
        }
    }

    @Test fun settledHostWithNoUiClearsTheLiveNoticeWithoutPostingSuccess() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val epoch = RuntimeTaskController.beginCoordinatorNotice()
            service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_START, epoch), 0, 1)
            val manager = shadowOf(service.getSystemService(NotificationManager::class.java))
            AgentRunHost.settleRunNotice(epoch)
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull(manager.getNotification(41))
            shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
            assertNull(manager.getNotification(41))
            assertNull(manager.getNotification(42))
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally { controller.destroy() }
    }

    @Test fun persistedTerminalAgentSummaryStopsRunningAndPostsAStaticResult() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val epoch = RuntimeTaskController.beginCoordinatorNotice()
            service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_START, epoch), 0, 1)
            service.onStartCommand(finalizingIntent(epoch, true), 0, 2)
            assertEquals(Service.START_NOT_STICKY,
                service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_COMPLETE, epoch), 0, 3))
            val manager = shadowOf(service.getSystemService(NotificationManager::class.java))
            assertTrue(shadowOf(service).isForegroundStopped)
            assertFalse(requireNotNull(manager.getNotification(42)).extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        } finally {
            controller.destroy()
        }
    }

    @Test fun pausedAgentPostsStaticAttentionWithoutWaitingForSummaryFinalization() {
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            val owner = RuntimeTaskController.beginCoordinatorNotice()
            service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_START, owner), 0, 1)
            assertEquals(Service.START_NOT_STICKY,
                service.onStartCommand(coordinatorIntent(RuntimeExecutionService.ACTION_FAILED, owner), 0, 2))
            assertTrue(shadowOf(service).isForegroundStopped)
            val manager = shadowOf(service.getSystemService(NotificationManager::class.java))
            val notice = requireNotNull(manager.getNotification(42))
            assertEquals(service.getString(R.string.rt_exec_task_attention), notice.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            assertFalse(notice.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
            assertFalse(notice.flags and Notification.FLAG_ONGOING_EVENT != 0)
        } finally {
            controller.destroy()
        }
    }

    private fun coordinatorIntent(action: String, epoch: Long): Intent =
        Intent(action)
            .putExtra(RuntimeExecutionService.EXTRA_COORDINATED_TASK, true)
            .putExtra(RuntimeExecutionService.EXTRA_NOTICE_EPOCH, epoch)

    private fun finalizingIntent(epoch: Long, terminalAgent: Boolean): Intent =
        coordinatorIntent(RuntimeExecutionService.ACTION_STAGE, epoch)
            .putExtra(RuntimeExecutionService.EXTRA_TASK_STAGE, RuntimeTaskStage.FINALIZING.name)
            .putExtra(RuntimeExecutionService.EXTRA_AGENT_TERMINAL_FINALIZATION, terminalAgent)
}
