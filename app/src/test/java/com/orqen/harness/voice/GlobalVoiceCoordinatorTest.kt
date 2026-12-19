package com.orqen.harness.voice

import android.util.AtomicFile
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class GlobalVoiceCoordinatorTest {
    @get:Rule val root = TemporaryFolder()
    private val pin = GlobalVoiceRoutePin("CUSTOM@project", "model", "route-hash", "workspace-hash")
    private val access = VoiceAgentAccess.ASK

    @Test fun exactDestinationAndClaimPersistWithoutReplay() {
        val file = root.newFolder().resolve("queue.json")
        val a = GlobalVoiceCoordinator(AtomicFile(file)) { 10L }
        a.recordPin("one","chat",pin)
        assertNull(a.pin("two","chat"))
        assertNull(a.pin("one","other"))
        val work = requireNotNull(a.enqueue("one","chat","fix the tests",pin,"scope-one",access))
        assertEquals(work.id,a.enqueue("one","chat","fix the tests",pin,"scope-retry",access)?.id)
        assertNull(a.enqueue("one","chat","another task",pin,"scope-one",access))
        val different = requireNotNull(a.enqueue("two","chat","fix the tests",pin,"scope-one",access))
        assertNotEquals(work.id,different.id)
        assertTrue(a.claim(work.id))
        assertFalse(a.claim(work.id))
        val b = GlobalVoiceCoordinator(AtomicFile(file))
        assertEquals(pin,b.pin("one","chat"))
        assertEquals(listOf(different.id),b.waiting().map { it.id })
        assertFalse(b.cancel("two","chat",work.id))
        assertFalse(b.cancel("one","chat",work.id))
        assertTrue(b.transition(work.id,GlobalQueuePhase.CLAIMED,GlobalQueuePhase.ADMITTED,"runtime-work"))
        assertEquals(work.id,b.matchingRun("runtime-work")?.id)
        assertFalse(file.readText().contains("scope-one"))
    }

    @Test fun intentWithCredentialsIsRejectedBeforeDiskAndPermissionsAreBound() {
        val file = root.newFolder().resolve("queue.json")
        val queue = GlobalVoiceCoordinator(AtomicFile(file))
        assertNull(queue.enqueue("one","chat","token=not-for-tasks",pin,"secret-op",access))
        val work = requireNotNull(queue.enqueue("one","chat","ordinary text",pin,"approved-op",access))
        assertEquals(access.name,work.access)
        assertNull(queue.enqueue("one","chat","ordinary text",pin,"approved-op",VoiceAgentAccess.FULL))
        assertTrue(queue.cancel("one","chat",work.id))
        assertTrue(queue.waiting().isEmpty())
    }

    @Test fun explicitResumeKeepsJournalIdentityAndNeverClaimsAcrossChats() {
        val file = root.newFolder().resolve("queue.json")
        val queue = GlobalVoiceCoordinator(AtomicFile(file))
        val work = requireNotNull(queue.enqueue("one", "chat", "fix tests", pin, "original", access))
        assertTrue(queue.claim(work.id))
        assertTrue(queue.transition(work.id, GlobalQueuePhase.CLAIMED, GlobalQueuePhase.ADMITTED, "run-1"))
        assertTrue(queue.transition(work.id, GlobalQueuePhase.ADMITTED, GlobalQueuePhase.FAILED, resumableJournal = true))
        val stopped = requireNotNull(queue.latestTask("one", "chat", work.id))
        assertNull(queue.enqueue("one", "other", stopped.intent, pin, "wrong-chat", access, stopped))
        assertNull(queue.enqueue("one", "chat", stopped.intent, pin.copy(model = "different"), "wrong-provider", access, stopped))
        val resumed = requireNotNull(queue.enqueue("one", "chat", stopped.intent, pin, "resume-approved", access, stopped))
        assertNotEquals(work.id, resumed.id)
        assertEquals(work.id, resumed.journalTaskId)
        assertEquals(1, resumed.attempt)
        assertNull(queue.enqueue("one", "chat", stopped.intent, pin, "resume-again", access, stopped))
        assertTrue(queue.claim(resumed.id))
        val restarted = GlobalVoiceCoordinator(AtomicFile(file))
        assertEquals(GlobalQueuePhase.CLAIMED, restarted.latestTask("one", "chat", work.id)?.phase)
        assertEquals(emptyList<GlobalVoiceWork>(), restarted.waiting())
    }

    @Test fun legacyAndUnknownOutcomesCannotBeResumed() {
        val queue = GlobalVoiceCoordinator(AtomicFile(root.newFolder().resolve("queue.json")))
        val work = requireNotNull(queue.enqueue("one", "chat", "fix tests", pin, "original", access))
        assertTrue(queue.claim(work.id))
        val claimed = requireNotNull(queue.latestTask("one", "chat", work.id))
        assertNull(queue.enqueue("one", "chat", claimed.intent, pin, "not-confirmed", access, claimed))
        assertTrue(queue.transition(work.id, GlobalQueuePhase.CLAIMED, GlobalQueuePhase.ADMITTED, "legacy"))
        assertTrue(queue.transition(work.id, GlobalQueuePhase.ADMITTED, GlobalQueuePhase.FAILED))
        val legacy = requireNotNull(queue.latestTask("one", "chat", work.id))
        assertNull(queue.enqueue("one", "chat", legacy.intent, pin, "missing-journal", access, legacy))
    }
    @Test fun hostRestartSavesAmbiguousClaimsForReviewAndPreservesExactLiveRun() {
        val file = root.newFolder().resolve("queue.json")
        val owner = GlobalVoiceCoordinator(AtomicFile(file))
        val unknown = requireNotNull(owner.enqueue("one", "a", "verify one", pin, "one", access))
        val live = requireNotNull(owner.enqueue("one", "b", "verify two", pin, "two", access))
        val queued = requireNotNull(owner.enqueue("two", "a", "verify three", pin, "three", access))
        assertTrue(owner.claim(unknown.id))
        assertTrue(owner.claim(live.id))
        assertTrue(owner.transition(live.id, GlobalQueuePhase.CLAIMED, GlobalQueuePhase.ADMITTED, "run-2"))

        val restart = GlobalVoiceCoordinator(AtomicFile(file))
        assertTrue(restart.recoverDetachedRuns("run-2", "one", "b"))
        assertEquals(GlobalQueuePhase.RECOVERY_REVIEW, restart.latestTask("one", "a", unknown.id)?.phase)
        assertEquals(GlobalQueuePhase.ADMITTED, restart.latestTask("one", "b", live.id)?.phase)
        assertEquals(listOf(queued.id), restart.waiting().map { it.id })
        assertFalse(restart.claim(unknown.id))
        assertNull(restart.enqueue("one", "a", "verify one", pin, "unreviewed repeat", access))
        assertTrue(restart.recoverDetachedRuns("run-2", "one", "a"))
        assertEquals(GlobalQueuePhase.RECOVERY_REVIEW, restart.latestTask("one", "b", live.id)?.phase)
    }

    @Test fun workspaceQueueFlowDistinguishesWaitingFromAmbiguousAndSettled() {
        val file = AtomicFile(root.newFolder().resolve("queue.json"))
        val one = GlobalVoiceCoordinator(file)
        val a = requireNotNull(one.enqueue("a","chat","edit A",pin,"a-op",access))
        requireNotNull(one.enqueue("b","chat","edit B",pin,"b-op",access))
        assertEquals(mapOf("a" to GlobalQueuePhase.QUEUED, "b" to GlobalQueuePhase.QUEUED), one.workspaceCardPhases.value)
        assertTrue(one.claim(a.id))
        assertEquals(mapOf("b" to GlobalQueuePhase.QUEUED), one.workspaceCardPhases.value)
        val restored = GlobalVoiceCoordinator(file)
        assertEquals(mapOf("b" to GlobalQueuePhase.QUEUED), restored.workspaceCardPhases.value)
        assertTrue(restored.recoverDetachedRuns(null, null, null))
        assertEquals(mapOf("a" to GlobalQueuePhase.RECOVERY_REVIEW, "b" to GlobalQueuePhase.QUEUED),
            restored.workspaceCardPhases.value)
    }
}
