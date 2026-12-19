package com.orqen.harness.runtime

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.util.UUID

/** One logical owner across bridge reconnects; bridge session IDs identify individual legs. */
internal data class DurableRunKey(
    val projectId: String,
    val chatId: String?,
    val taskId: String?,
    val runId: String = UUID.randomUUID().toString(),
)

internal data class DurableAgentEvent(
    val eventId: String, val sequence: Long, val run: DurableRunKey,
    val sessionId: String, val kind: String, val toolCallId: String?, val payload: String,
    val atMillis: Long,
)

internal data class DurableRunSnapshot(
    val run: DurableRunKey, val sequence: Long, val sessionId: String, val answer: String,
    val terminal: String?, val updatedAtMillis: Long,
)

/** App-private analytical ledger; replay is read-only and never replays operations/approvals. */
internal class AgentEventStore(context: Context, file: File = File(context.noBackupFilesDir, "agent-events.db")) :
    SQLiteOpenHelper(context, file.absolutePath, null, SCHEMA_VERSION) {

    init { setWriteAheadLoggingEnabled(true) }

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE runs (
            run_id TEXT PRIMARY KEY, project_id TEXT NOT NULL, chat_id TEXT, task_id TEXT,
            seq INTEGER NOT NULL, session_id TEXT NOT NULL, answer TEXT NOT NULL,
            terminal TEXT, terminal_event TEXT, acknowledged INTEGER NOT NULL DEFAULT 0,
            changed_files INTEGER NOT NULL DEFAULT 0,
            history_incomplete INTEGER NOT NULL DEFAULT 0,
            updated_at INTEGER NOT NULL
        )""")
        db.execSQL("""CREATE TABLE events (
            event_id TEXT PRIMARY KEY, run_id TEXT NOT NULL REFERENCES runs(run_id) ON DELETE CASCADE,
            seq INTEGER NOT NULL, session_id TEXT NOT NULL, kind TEXT NOT NULL,
            tool_call_id TEXT, payload TEXT NOT NULL, at_millis INTEGER NOT NULL,
            dedup TEXT NOT NULL, UNIQUE(run_id, seq), UNIQUE(run_id, dedup)
        )""")
        db.execSQL("CREATE INDEX run_project_chat ON runs(project_id, chat_id, updated_at)")
        createOpenEffects(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion == 1 && newVersion == SCHEMA_VERSION) {
            "Unexpected agent event-store migration: $oldVersion to $newVersion"
        }
        db.execSQL("ALTER TABLE runs ADD COLUMN history_incomplete INTEGER NOT NULL DEFAULT 0")
        createOpenEffects(db)
        // A truncated v1 replay cannot prove the absence of an unknown action.
        db.execSQL("""UPDATE runs SET history_incomplete=1 WHERE seq>
            (SELECT COUNT(*) FROM events WHERE events.run_id=runs.run_id)""")
        // The last useful event per call determines whether its effect is still open.
        db.execSQL("""INSERT INTO open_effects(run_id, session_id, tool_call_id, state, tool_name)
            SELECT e.run_id, e.session_id, e.tool_call_id, e.kind,
                COALESCE((SELECT t.payload FROM events t
                    WHERE t.run_id=e.run_id AND t.session_id=e.session_id AND t.tool_call_id=e.tool_call_id
                    AND t.kind IN ('tool_started','approval_requested') ORDER BY t.seq DESC LIMIT 1), '')
            FROM events e WHERE e.tool_call_id IS NOT NULL
                AND e.kind IN ('tool_started','approval_requested','approval_granted')
                AND NOT EXISTS (SELECT 1 FROM events later WHERE later.run_id=e.run_id
                    AND later.session_id=e.session_id AND later.tool_call_id=e.tool_call_id AND later.seq>e.seq
                    AND later.kind IN ('tool_started','tool_completed','approval_requested','approval_granted','approval_denied'))""")
    }

    private fun createOpenEffects(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE open_effects (
            run_id TEXT NOT NULL REFERENCES runs(run_id) ON DELETE CASCADE,
            session_id TEXT NOT NULL, tool_call_id TEXT NOT NULL, state TEXT NOT NULL, tool_name TEXT NOT NULL,
            PRIMARY KEY (run_id, session_id, tool_call_id)
        )""")
        db.execSQL("CREATE INDEX event_call ON events(run_id, session_id, tool_call_id, seq)")
    }

    /** A compact receipt survives pruning of the presentation/event replay window. */
    private fun recordEffect(db: SQLiteDatabase, runId: String, sessionId: String, toolCallId: String?, kind: String, tool: String) {
        if (toolCallId == null) return
        val scope = "run_id=? AND session_id=? AND tool_call_id=?"
        val args = arrayOf(runId, sessionId, toolCallId)
        when (kind) {
            "approval_requested", "approval_granted", "tool_started" -> {
                val permitted = when (kind) {
                    "approval_requested" -> " AND state='approval_requested'"
                    "approval_granted" -> " AND state='approval_requested'"
                    else -> ""
                }
                if (db.update("open_effects", ContentValues().apply {
                        put("state", kind)
                        if (tool.isNotBlank()) put("tool_name", tool)
                    }, scope + permitted, args) == 0) {
                    db.insertWithOnConflict("open_effects", null, ContentValues().apply {
                        put("run_id", runId); put("session_id", sessionId); put("tool_call_id", toolCallId)
                        put("state", kind); put("tool_name", tool)
                    }, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            "approval_denied" -> db.delete("open_effects", "$scope AND state='approval_requested'", args)
            "tool_completed" -> db.delete("open_effects", scope, args)
        }
    }

    private fun pruneAcknowledgedRuns(db: SQLiteDatabase) {
        val removable = "terminal IS NOT NULL AND acknowledged=1 AND run_id NOT IN (SELECT run_id FROM open_effects)"
        db.execSQL("""DELETE FROM runs WHERE $removable AND run_id NOT IN
            (SELECT run_id FROM runs WHERE $removable ORDER BY updated_at DESC, run_id DESC LIMIT $MAX_RUNS)""")
    }

    /**
     * Updates the run snapshot and its replay event in the same transaction. A duplicated
     * terminal/approval does not allocate a new sequence. Null answer leaves the prior draft.
     */
    fun write(
        key: DurableRunKey, sessionId: String, kind: String, payload: String = "",
        answer: String? = null, toolCallId: String? = null, terminal: String? = null,
        changedFiles: Boolean = false,
        dedup: String = UUID.randomUUID().toString(), now: Long = System.currentTimeMillis(),
    ): DurableAgentEvent? {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("runs", null, ContentValues().apply {
                put("run_id", key.runId); put("project_id", key.projectId)
                put("chat_id", key.chatId); put("task_id", key.taskId)
                put("seq", 0); put("session_id", ""); put("answer", ""); put("updated_at", now)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            val last = db.rawQuery("SELECT seq, terminal FROM runs WHERE run_id=?",
                arrayOf(key.runId)).use { it.moveToFirst(); it.getLong(0) to it.getString(1) }
            if (last.second != null) return null
            val sequence = last.first + 1
            val id = UUID.randomUUID().toString()
            val inserted = db.insertWithOnConflict("events", null, ContentValues().apply {
                put("event_id", id); put("run_id", key.runId); put("seq", sequence)
                put("session_id", sessionId); put("kind", kind); put("tool_call_id", toolCallId)
                put("payload", payload); put("at_millis", now); put("dedup", dedup)
            }, SQLiteDatabase.CONFLICT_IGNORE)
            if (inserted == -1L) return null
            recordEffect(db, key.runId, sessionId, toolCallId, kind, payload)
            db.update("runs", ContentValues().apply {
                put("seq", sequence); put("session_id", sessionId); put("updated_at", now)
                if (answer != null) put("answer", answer)
                if (changedFiles) put("changed_files", 1)
                if (terminal != null) { put("terminal", terminal); put("terminal_event", id) }
            }, "run_id=?", arrayOf(key.runId))
            // Preserve the newest bounded replay window. Snapshot remains authoritative if lag exceeds it.
            if (sequence > MAX_EVENTS && sequence % 32 == 0L) {
                db.delete("events", "run_id=? AND seq<=?", arrayOf(key.runId, (sequence - MAX_EVENTS).toString()))
            }
            if (sequence == 1L || terminal != null) {
                pruneAcknowledgedRuns(db)
            }
            db.setTransactionSuccessful()
            return DurableAgentEvent(id, sequence, key, sessionId, kind, toolCallId, payload, now)
        } finally { db.endTransaction() }
    }

    fun load(projectId: String, chatId: String?): DurableRunSnapshot? {
        val where = if (chatId == null) "project_id=? AND chat_id IS NULL" else "project_id=? AND chat_id=?"
        val args = if (chatId == null) arrayOf(projectId) else arrayOf(projectId, chatId)
        return readableDatabase.rawQuery(
            "SELECT run_id, chat_id, task_id, seq, session_id, answer, terminal, updated_at FROM runs WHERE $where ORDER BY updated_at DESC LIMIT 1",
            args,
        ).use {
            if (!it.moveToFirst()) null else DurableRunSnapshot(
                DurableRunKey(projectId, it.getString(1), it.getString(2), it.getString(0)),
                it.getLong(3), it.getString(4), it.getString(5), it.getString(6), it.getLong(7),
            )
        }
    }

    fun replay(runId: String, after: Long, limit: Int = 512): List<DurableAgentEvent> =
        readableDatabase.rawQuery(
            """SELECT e.event_id, e.seq, r.project_id, r.chat_id, r.task_id, e.session_id, e.kind,
                e.tool_call_id, e.payload, e.at_millis FROM events e JOIN runs r USING(run_id)
                WHERE run_id=? AND e.seq>? ORDER BY e.seq LIMIT ?""",
            arrayOf(runId, after.toString(), limit.coerceIn(1, MAX_EVENTS).toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(DurableAgentEvent(c.getString(0), c.getLong(1),
                    DurableRunKey(c.getString(2), c.getString(3), c.getString(4), runId),
                    c.getString(5), c.getString(6), c.getString(7), c.getString(8), c.getLong(9)))
            }
        }

    fun pendingOutcome(projectId: String, chatId: String? = null): AgentRunHost.RunOutcome? {
        val gate = if (chatId == null) "" else " AND chat_id=?"
        val args = if (chatId == null) arrayOf(projectId) else arrayOf(projectId, chatId)
        return readableDatabase.rawQuery(
            """SELECT r.chat_id, r.answer, r.terminal, r.updated_at, r.terminal_event,
                r.task_id, r.session_id, r.run_id, e.payload, r.changed_files
                FROM runs r JOIN events e ON e.event_id=r.terminal_event
                WHERE r.project_id=? AND r.terminal IS NOT NULL AND r.acknowledged=0$gate
                ORDER BY r.updated_at DESC LIMIT 1""", args,
        ).use {
            if (!it.moveToFirst()) null else AgentRunHost.RunOutcome(projectId, it.getString(0),
                it.getString(1), it.getString(2) != "model_completed", it.getLong(3),
                it.getString(4), it.getString(5), it.getString(6), it.getString(7), it.getString(8), it.getInt(9) != 0)
        }
    }

    /** Read durable evidence only; a receipt never grants or replays approval. */
    fun recoveryRequiresReview(projectId: String, chatId: String?, taskId: String): Boolean {
        val chatFilter = if (chatId == null) "r.chat_id IS NULL" else "r.chat_id=?"
        val args = if (chatId == null) arrayOf(projectId, taskId) else arrayOf(projectId, taskId, chatId)
        return readableDatabase.rawQuery(
            """SELECT r.history_incomplete, e.state, e.tool_name
                FROM runs r LEFT JOIN open_effects e ON e.run_id=r.run_id
                WHERE r.project_id=? AND r.task_id=? AND $chatFilter""", args,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getInt(0) != 0) return@use true
                val state = cursor.getString(1)
                if (state != null && state != "approval_requested" &&
                    !RunReplaySafety.isObservationTool(cursor.getString(2).orEmpty())) return@use true
            }
            false
        }
    }

    fun acknowledge(eventId: String) = acknowledgeMatching("terminal_event=?", eventId)

    fun acknowledgeSession(sessionId: String) = acknowledgeMatching("session_id=? AND terminal IS NOT NULL", sessionId)

    private fun acknowledgeMatching(where: String, value: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.update("runs", ContentValues().apply { put("acknowledged", 1) }, where, arrayOf(value))
            pruneAcknowledgedRuns(db)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    private companion object {
        const val SCHEMA_VERSION = 2
        const val MAX_EVENTS = 512
        const val MAX_RUNS = 96
    }
}
