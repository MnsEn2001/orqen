package com.orqen.harness.runtime

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import com.orqen.harness.model.ChangeItem
import com.orqen.harness.model.RuntimeEvent
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class AgentEventStoreTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()
    private fun path() = File(context.noBackupFilesDir, "${UUID.randomUUID()}.db")

    @Test fun detachedTerminalCanBeReopenedAndOnlyAckedAfterCommit() {
        val file = path()
        val run = DurableRunKey("project", "chat", "task")
        val id = AgentEventStore(context, file).use { db ->
            db.write(run, "session", "files_changed", changedFiles = true)
            db.write(run, "session", "model_completed", answer = "ผลที่บันทึก", terminal = "model_completed", dedup = "terminal")!!.eventId
        }
        AgentEventStore(context, file).use { reopened ->
            assertNull(reopened.pendingOutcome("project", "other-chat"))
            val first = reopened.pendingOutcome("project", "chat")!!
            assertEquals(id, first.eventId)
            assertEquals("task", first.taskId)
            assertEquals("session", first.sessionId)
            assertEquals("ผลที่บันทึก", first.text)
            assertTrue(first.changedFiles)
            assertFalse(first.failed)
            assertNull(reopened.write(run, "session", "model_completed", terminal = "model_completed", dedup = "terminal"))
            assertEquals(id, reopened.pendingOutcome("project")?.eventId)
            reopened.acknowledge(id)
        }
        AgentEventStore(context, file).use { assertNull(it.pendingOutcome("project", "chat")) }
    }

    @Test fun terminalOutcomeCannotBeOverwrittenByLatePostOrOlderSnapshot() {
        val run = DurableRunKey("project", "chat", "task")
        AgentEventStore(context, path()).use { db ->
            db.write(run, "s1", "answer_checkpoint", answer = "old")
            db.write(run, "s2", "failed", payload = "timeout", answer = "new", terminal = "failed")
            assertNull(db.write(run, "s1", "answer_checkpoint", answer = "stale draft"))
            assertEquals("new", db.load("project", "chat")?.answer)
            assertEquals("timeout", db.pendingOutcome("project")?.failureReason)
            assertEquals(listOf(1L, 2L), db.replay(run.runId, 0).map { it.sequence })
        }
    }

    @Test fun replayWindowSurvivesLossyUiBufferAndKeepsLatestSnapshot() {
        val run = DurableRunKey("project", "chat", "task")
        AgentEventStore(context, path()).use { db ->
            for (i in 1..545) db.write(run, "session", "answer_checkpoint", answer = "$i", now = i.toLong())
            val snapshot = db.load("project", "chat")!!
            assertEquals(545L, snapshot.sequence)
            assertEquals("545", snapshot.answer)
            val replay = db.replay(run.runId, 520)
            assertEquals((521L..545L).toList(), replay.map { it.sequence })
            assertTrue(db.replay(run.runId, 0).first().sequence > 1)
        }
    }

    @Test fun concurrentWriterAllocatesMonotonicUniqueSequenceAndDeduplicates() {
        val run = DurableRunKey("project", "chat", "task")
        AgentEventStore(context, path()).use { db ->
            val pool = Executors.newFixedThreadPool(4)
            try {
                (1..32).map { i ->
                    pool.submit<DurableAgentEvent?> { db.write(run, "session", "approval_granted", dedup = "request:${i % 8}") }
                }.forEach { it.get(15, TimeUnit.SECONDS) }
                val events = db.replay(run.runId, 0)
                assertEquals((1L..8L).toList(), events.map { it.sequence })
                assertEquals(8, events.map { it.eventId }.toSet().size)
            } finally { pool.shutdownNow() }
        }
    }

    @Test fun retentionNeverEjectsAnActiveRunOrUnacknowledgedOutcome() {
        val file = path()
        val active = DurableRunKey("project", "active", "task-active")
        val pending = DurableRunKey("project", "pending", "task-pending")
        val oldAcknowledged = DurableRunKey("project", "old-completed", "task-old")
        val approval = DurableRunKey("project", "waiting", "task-waiting")
        val outcomeId = AgentEventStore(context, file).use { db ->
            db.write(active, "active-session", "run_started", now = 1L)
            db.write(approval, "waiting-session", "approval_requested", payload = "Bash", toolCallId = "request", now = 2L)
            val id = db.write(pending, "pending-session", "model_completed", answer = "Keep", terminal = "model_completed", now = 3L)!!.eventId
            db.acknowledge(db.write(oldAcknowledged, "old", "model_completed", terminal = "model_completed", now = 4L)!!.eventId)
            (1..110).forEach { i ->
                val newer = DurableRunKey("other", "chat", "other-$i")
                db.acknowledge(db.write(newer, "done-$i", "model_completed", terminal = "model_completed", now = 5L + i)!!.eventId)
            }
            id
        }
        AgentEventStore(context, file).use { db ->
            assertEquals("active-session", db.load("project", "active")?.sessionId)
            assertEquals("approval_requested", db.replay(approval.runId, 0).single().kind)
            assertEquals(outcomeId, db.pendingOutcome("project", "pending")?.eventId)
            assertNull(db.load("project", "old-completed"))
        }
    }

    @Test fun effectReceiptSurvivesPruningAndOnlyMatchingCompletionClosesIt() {
        val file = path()
        val run = DurableRunKey("p", "c", "task")
        AgentEventStore(context, file).use { db ->
            db.write(run, "s", "approval_requested", payload = "Bash", toolCallId = "call")
            assertFalse(db.recoveryRequiresReview("p", "c", "task"))
            db.write(run, "s", "approval_granted", toolCallId = "call")
            assertTrue(db.recoveryRequiresReview("p", "c", "task"))
            db.write(run, "s", "tool_started", payload = "Bash", toolCallId = "call")
            for (i in 1..545) db.write(run, "s", "answer_checkpoint", answer = "$i")
            assertFalse(db.replay(run.runId, 0).any { it.kind == "tool_started" })
        }
        AgentEventStore(context, file).use { db ->
            assertTrue(db.recoveryRequiresReview("p", "c", "task"))
            assertFalse(db.recoveryRequiresReview("p", "other", "task"))
            db.write(run, "new-session", "tool_completed", toolCallId = "call")
            assertTrue(db.recoveryRequiresReview("p", "c", "task"))
            db.write(run, "s", "tool_completed", toolCallId = "call")
            db.write(run, "s", "tool_started", payload = "Read", toolCallId = "read")
            assertFalse(db.recoveryRequiresReview("p", "c", "task"))
        }
    }

    @Test fun upgradesVersionOneWithHistoryGapWithoutDeletingTaskState() {
        val file = path()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { raw ->
            raw.execSQL("""CREATE TABLE runs (run_id TEXT PRIMARY KEY, project_id TEXT, chat_id TEXT,
                task_id TEXT, seq INTEGER, session_id TEXT, answer TEXT, terminal TEXT, terminal_event TEXT,
                acknowledged INTEGER DEFAULT 0, changed_files INTEGER DEFAULT 0, updated_at INTEGER)""")
            raw.execSQL("""CREATE TABLE events (event_id TEXT PRIMARY KEY, run_id TEXT, seq INTEGER,
                session_id TEXT, kind TEXT, tool_call_id TEXT, payload TEXT, at_millis INTEGER, dedup TEXT)""")
            raw.execSQL("""INSERT INTO runs(run_id,project_id,chat_id,task_id,seq,session_id,answer,updated_at)
                VALUES ('truncated','p','c','missing',700,'s','draft kept',2), ('complete','p','c','open',2,'s','answer',1)""")
            raw.execSQL("""INSERT INTO events(event_id,run_id,seq,session_id,kind,tool_call_id,payload,at_millis,dedup)
                VALUES ('kept','truncated',700,'s','answer_checkpoint',NULL,'',2,'kept'),
                    ('approval','complete',1,'s','approval_requested','call','Bash',1,'approval'),
                    ('granted','complete',2,'s','approval_granted','call','',1,'granted')""")
            raw.version = 1
        }
        AgentEventStore(context, file).use { db ->
            assertEquals("draft kept", db.load("p", "c")?.answer)
            assertTrue(db.recoveryRequiresReview("p", "c", "missing"))
            assertTrue(db.recoveryRequiresReview("p", "c", "open"))
            assertFalse(db.recoveryRequiresReview("p", "c", "unknown"))
        }
    }

    @Test fun correlatesToolsWithoutStoringArgumentsAndOmitsTokenEvents() {
        val recorder = AgentEventRecorder(DurableRunKey("p", "c", "t"))
        val call = recorder.describe(RuntimeEvent.ToolStarted("s", "read_file", "token=hidden"), null)!!
        val done = recorder.describe(RuntimeEvent.ToolCompleted("s", "read_file", "private content"), null)!!
        assertEquals(call.toolCallId, done.toolCallId)
        assertFalse(call.payload.contains("hidden"))
        assertFalse(done.payload.contains("private content"))
        assertNull(recorder.describe(RuntimeEvent.AssistantDelta("s", "streaming"), null))
        val changed = recorder.describe(RuntimeEvent.FilesChanged("s", listOf(ChangeItem("src/Main.kt", 1, 1))), null)!!
        assertTrue(changed.changedFiles)
        val terminal = recorder.describe(RuntimeEvent.SessionCompleted("s"), "Authorization: Bearer sk-not-a-real-secret")!!
        assertFalse(terminal.answer!!.contains("sk-not-a-real-secret"))
    }
}
