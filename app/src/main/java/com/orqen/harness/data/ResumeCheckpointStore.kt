package com.orqen.harness.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** What kind of operation a checkpoint row describes. */
enum class CheckpointOperation(val id: String) {
    FILE_EDIT("file_edit"),
    TERMINAL_COMMAND("terminal_command"),
    MCP_TOOL_CALL("mcp_tool_call"),
    GIT_OPERATION("git_operation"),
    CLOUD_BUILD("cloud_build"),
    APK_DOWNLOAD("apk_download"),
    SWARM_TASK("swarm_task"),
    ;

    companion object {
        fun fromId(id: String?): CheckpointOperation =
            entries.firstOrNull { it.id == id } ?: TERMINAL_COMMAND
    }
}

/** Lifecycle of one operation, as far as Orqen can observe it. */
enum class CheckpointStatus(val id: String) {
    RUNNING("running"),
    COMPLETED("completed"),
    FAILED("failed"),
    /** Started, but the app stopped before the outcome was observed. */
    UNCERTAIN("uncertain"),
    ;

    companion object {
        fun fromId(id: String?): CheckpointStatus =
            entries.firstOrNull { it.id == id } ?: UNCERTAIN
    }
}

/** Expected file state uses fingerprints, never the original file or proposed content. */
data class CheckpointFileEffect(val path: String, val before: String, val after: String) {
    fun toJson() = JSONObject().put("path", path).put("before", before).put("after", after)
}
/**
 * One recorded operation.
 *
 * [callId] is stable for the life of the attempt, so a resumed agent can tell
 * "this already ran" from "this needs to be checked". [resultDigest] is a short,
 * non-secret summary — never a credential or full file body.
 */
data class ResumeCheckpoint(
    val callId: String = UUID.randomUUID().toString(),
    val operation: CheckpointOperation,
    val status: CheckpointStatus,
    val summary: String,
    val resultDigest: String = "",
    val startedAtMillis: Long = System.currentTimeMillis(),
    val finishedAtMillis: Long? = null,
    val ownerRunId: String? = null,
    val fileEffect: CheckpointFileEffect? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("callId", callId)
        .put("operation", operation.id)
        .put("status", status.id)
        .put("summary", summary)
        .put("resultDigest", resultDigest)
        .put("startedAtMillis", startedAtMillis)
        .put("finishedAtMillis", finishedAtMillis ?: -1L)
        .put("ownerRunId", ownerRunId.orEmpty())
        .put("fileEffect", fileEffect?.toJson())

    companion object {
        fun fromJson(json: JSONObject): ResumeCheckpoint = ResumeCheckpoint(
            callId = json.optString("callId").ifBlank { UUID.randomUUID().toString() },
            operation = CheckpointOperation.fromId(json.optString("operation")),
            status = CheckpointStatus.fromId(json.optString("status")),
            summary = json.optString("summary"),
            resultDigest = json.optString("resultDigest"),
            startedAtMillis = json.optLong("startedAtMillis"),
            finishedAtMillis = json.optLong("finishedAtMillis", -1L).takeIf { it > 0L },
            ownerRunId = json.optString("ownerRunId").takeIf(String::isNotBlank),
            fileEffect = json.optJSONObject("fileEffect")?.let {
                CheckpointFileEffect(it.getString("path"), it.getString("before"), it.getString("after"))
            },
        )
    }
}

/**
 * Operation ledger. A process-wide single writer serializes read/modify/commit
 * across instances (the runtime and UI share Android's default process).
 * Normal reads never infer a process death. Recovery can reclassify only rows
 * whose owner is independently known to be inactive.
 */
class ResumeCheckpointStore internal constructor(
    private val read: (String) -> String?,
    private val write: (String, String) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    constructor(preferences: AppPreferences) : this(preferences::rawString, preferences::commitRawString)

    private fun keyFor(chatKey: String) = "resume_checkpoints_$chatKey"

    fun load(chatKey: String): List<ResumeCheckpoint> = synchronized(writer) { readRows(chatKey) }

    fun loadForRecovery(chatKey: String, canConfirmOwnerInactive: (ResumeCheckpoint) -> Boolean): List<ResumeCheckpoint> =
        synchronized(writer) {
            val previous = readRows(chatKey)
            val updated = previous.map { entry ->
                if (entry.status != CheckpointStatus.RUNNING || !canConfirmOwnerInactive(entry)) entry
                else entry.copy(status = CheckpointStatus.UNCERTAIN)
            }
            if (updated != previous) writeRows(chatKey, updated)
            updated
        }

    private fun readRows(chatKey: String): List<ResumeCheckpoint> {
        if (chatKey.isBlank()) return emptyList()
        val raw = read(keyFor(chatKey)).orEmpty()
        if (raw.isBlank()) return emptyList()
        // A damaged operation ledger must not be mistaken for an empty one: fail
        // closed instead of losing evidence and starting a second side effect.
        val json = JSONArray(raw)
        return (0 until json.length()).map { ResumeCheckpoint.fromJson(json.getJSONObject(it)) }
    }

    private fun writeRows(chatKey: String, rows: List<ResumeCheckpoint>) {
        val pending = rows.filter { it.status.isUnresolved() }
        require(pending.size <= MAX_ENTRIES) { "Too many operations still need verification." }
        val keep = pending.mapTo(HashSet()) { it.callId }
        rows.asReversed().filterNot { it.status.isUnresolved() }.take(MAX_ENTRIES - pending.size)
            .mapTo(keep) { it.callId }
        write(keyFor(chatKey), JSONArray(rows.filter { it.callId in keep }.map { it.toJson() }).toString())
    }

    /** Reserve a stable call ID before executing. A repeated ID is denied, not overwritten. */
    fun record(chatKey: String, entry: ResumeCheckpoint): Boolean = synchronized(writer) {
        if (chatKey.isBlank() || entry.callId.isBlank()) return@synchronized false
        val current = readRows(chatKey)
        if (current.any { it.callId == entry.callId }) return@synchronized false
        writeRows(chatKey, current + entry.copy(
            summary = com.orqen.harness.runtime.redactSecrets(entry.summary).take(MAX_DIGEST_CHARS),
            resultDigest = com.orqen.harness.runtime.redactSecrets(entry.resultDigest).take(MAX_DIGEST_CHARS),
        ))
        true
    }

    /** Observe the first terminal result from the original owner; never replace a settled result. */
    fun complete(
        chatKey: String, callId: String, status: CheckpointStatus, resultDigest: String = "",
        ownerRunId: String? = null,
    ): Boolean = synchronized(writer) {
        if (chatKey.isBlank() || status == CheckpointStatus.RUNNING) return@synchronized false
        val rows = readRows(chatKey)
        val index = rows.indexOfFirst { it.callId == callId && it.status == CheckpointStatus.RUNNING && it.ownerRunId == ownerRunId }
        if (index < 0) return@synchronized false
        val updated = rows.toMutableList()
        updated[index] = rows[index].copy(status = status, resultDigest = safeDigest(resultDigest),
            finishedAtMillis = if (status == CheckpointStatus.UNCERTAIN) null else clock())
        writeRows(chatKey, updated)
        true
    }

    /** Record externally verified state, never a guess from an exit code or a model answer. */
    fun resolveUncertain(
        chatKey: String, callId: String, effectObserved: Boolean, verificationDigest: String,
    ): Boolean = synchronized(writer) {
        if (chatKey.isBlank() || verificationDigest.isBlank()) return@synchronized false
        val rows = readRows(chatKey)
        val i = rows.indexOfFirst { it.callId == callId && it.status == CheckpointStatus.UNCERTAIN }
        if (i < 0) return@synchronized false
        val updated = rows.toMutableList()
        updated[i] = rows[i].copy(status = if (effectObserved) CheckpointStatus.COMPLETED else CheckpointStatus.FAILED,
            resultDigest = safeDigest(verificationDigest), finishedAtMillis = clock())
        writeRows(chatKey, updated)
        true
    }

    fun clear(chatKey: String) = synchronized(writer) {
        if (chatKey.isNotBlank()) write(keyFor(chatKey), "")
    }

    fun resumeContext(chatKey: String): String = ResumeCheckpointPrompt.build(load(chatKey))

    private fun safeDigest(value: String): String =
        com.orqen.harness.runtime.redactSecrets(value).take(MAX_DIGEST_CHARS)

    private fun CheckpointStatus.isUnresolved() = this == CheckpointStatus.RUNNING || this == CheckpointStatus.UNCERTAIN

    private companion object {
        val writer = Any()
        const val MAX_ENTRIES = 200
        const val MAX_DIGEST_CHARS = 200
    }
}

/**
 * Renders the checkpoint ledger as the prompt block that tells a resumed agent what already ran.
 *
 * This is the last line of defence against a repeated side effect. Completed rows are stated as
 * authoritative so the agent does not write, deploy or send payment twice; rows whose outcome was
 * never observed are stated as needing an inspection first; failed rows with verified absence of side effects may be retried safely; an error alone is not proof.
 */
object ResumeCheckpointPrompt {

    const val MAX_PROMPT_ENTRIES = 30

    fun build(entries: List<ResumeCheckpoint>): String {
        if (entries.isEmpty()) return ""
        val completed = entries.filter { it.status == CheckpointStatus.COMPLETED }
        val uncertain = entries.filter {
            it.status == CheckpointStatus.UNCERTAIN || it.status == CheckpointStatus.RUNNING
        }
        val failed = entries.filter { it.status == CheckpointStatus.FAILED }
        if (completed.isEmpty() && uncertain.isEmpty() && failed.isEmpty()) return ""
        return buildString {
            appendLine("## Saved progress for this chat")
            if (completed.isNotEmpty()) {
                appendLine("Completed operations (authoritative — do not repeat them):")
                completed.takeLast(MAX_PROMPT_ENTRIES).forEach { entry ->
                    appendLine(
                        "- [${entry.operation.id}] ${entry.summary}" +
                            entry.resultDigest.takeIf { it.isNotBlank() }?.let { " → $it" }.orEmpty(),
                    )
                }
            }
            if (uncertain.isNotEmpty()) {
                appendLine("Operations with an unknown outcome (inspect before acting):")
                uncertain.takeLast(MAX_PROMPT_ENTRIES).forEach { entry ->
                    appendLine("- [${entry.operation.id}] ${entry.summary}")
                }
            }
            if (failed.isNotEmpty()) {
                appendLine("Failed operations (only safe to retry after checking that no side effect occurred):")
                failed.takeLast(MAX_PROMPT_ENTRIES).forEach { entry ->
                    appendLine("- [${entry.operation.id}] ${entry.summary}")
                }
            }
        }.trim()
    }
}
