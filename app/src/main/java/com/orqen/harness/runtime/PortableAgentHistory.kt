package com.orqen.harness.runtime

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import java.io.BufferedReader
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import com.orqen.harness.backup.FullRestoreRequiresEmptyInstallException
import com.orqen.harness.backup.InvalidBackupException

/**
 * Logical, transaction-consistent transfer of the private SQLite ledger. Never copy a live
 * SQLite file/WAL or execute SQL supplied by a backup. Restoring rows does not dispatch tools.
 */
internal class PortableAgentHistory(private val context: Context) {
    fun export(destination: File, checkCancelled: () -> Unit): Boolean {
        if (!File(context.noBackupFilesDir, "agent-events.db").isFile) return false
        AgentEventStore(context).use { store ->
            val db = store.readableDatabase
            db.beginTransactionNonExclusive()
            try {
                destination.bufferedWriter().use { out ->
                    out.appendLine(MAGIC)
                    for (table in tables) {
                        db.query(table.name, table.fields.toTypedArray(), null, null, null, null, null).use { cursor ->
                            while (cursor.moveToNext()) {
                                checkCancelled()
                                val row = JSONArray().put(table.name)
                                table.fields.indices.forEach { index ->
                                    row.put(when (cursor.getType(index)) {
                                        Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                                        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                                        Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
                                        else -> error("Unexpected event ledger column type")
                                    })
                                }
                                val line = row.toString()
                                if (line.length > MAX_ROW) throw InvalidBackupException("Event history row is too large")
                                out.appendLine(line)
                            }
                        }
                    }
                }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
        return true
    }

    fun restore(source: File) {
        AgentEventStore(context).use { store ->
            val db = store.writableDatabase
            db.beginTransaction()
            try {
                if (db.rawQuery("SELECT 1 FROM runs LIMIT 1", null).use { it.moveToFirst() }) {
                    throw FullRestoreRequiresEmptyInstallException()
                }
                source.bufferedReader().use { input ->
                    if (input.readBackupLine() != MAGIC) throw InvalidBackupException("Invalid event history")
                    var currentTable = 0
                    while (true) {
                        val line = input.readBackupLine() ?: break
                        val row = JSONArray(line)
                        val index = tables.indexOfFirst { it.name == row.optString(0) }
                        if (index < currentTable || index !in tables.indices) throw InvalidBackupException("Invalid event history table")
                        currentTable = index
                        val table = tables[index]
                        if (row.length() != table.fields.size + 1) throw InvalidBackupException("Invalid event history row")
                        val values = ContentValues()
                        table.fields.forEachIndexed { fieldIndex, field ->
                            when (val value = row.get(fieldIndex + 1)) {
                                JSONObject.NULL -> values.putNull(field)
                                is Int -> values.put(field, value)
                                is Long -> values.put(field, value)
                                is String -> values.put(field, value)
                                else -> throw InvalidBackupException("Invalid event history field")
                            }
                        }
                        db.insertOrThrow(table.name, null, values)
                    }
                }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }
    }

    private fun BufferedReader.readBackupLine(): String? {
        val line = StringBuilder()
        while (true) {
            val char = read()
            if (char == -1) return line.takeIf { it.isNotEmpty() }?.toString()
            if (char == '\n'.code) return line.toString()
            if (line.length >= MAX_ROW) throw InvalidBackupException("Event history row is too large")
            line.append(char.toChar())
        }
    }

    private data class Table(val name: String, val fields: List<String>)
    private companion object {
        const val MAGIC = "orqen-event-history/1"
        const val MAX_ROW = 4 * 1024 * 1024
        val tables = listOf(
            Table("runs", listOf("run_id", "project_id", "chat_id", "task_id", "seq", "session_id", "answer",
                "terminal", "terminal_event", "acknowledged", "changed_files", "history_incomplete", "updated_at")),
            Table("events", listOf("event_id", "run_id", "seq", "session_id", "kind", "tool_call_id",
                "payload", "at_millis", "dedup")),
            Table("open_effects", listOf("run_id", "session_id", "tool_call_id", "state", "tool_name")),
        )
    }
}
