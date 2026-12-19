package com.orqen.harness.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * How far a task got, persisted so a restart continues the same step instead of replaying
 * the whole instruction.
 *
 * The order matters: [TaskResumePlanner] walks the stages forward when it decides what to do
 * after the process was reclaimed, so a task that already pushed its commit never runs the
 * model again.
 */
enum class TaskPhase(val id: String, val terminal: Boolean = false) {
    PREPARING("preparing"),
    AI_RUNNING("ai_running"),
    AI_COMPLETED("ai_completed"),
    MODEL_TURN_COMPLETED("model_turn_completed"),
    AGENT_EXECUTION_COMPLETED("agent_execution_completed"),
    VERIFICATION_PENDING("verification_pending"),
    TESTS_PASSED("tests_passed"),
    BUILD_PASSED("build_passed"),
    ARTIFACT_VERIFIED("artifact_verified"),
    BLOCKED("blocked"),
    WAITING_EXTERNAL("waiting_external"),
    RECOVERING("recovering"),
    GIT_PUSH("git_push"),
    GIT_PUSHED("git_pushed"),
    CI_RUNNING("ci_running"),
    CI_SUCCEEDED("ci_succeeded"),
    APK_DOWNLOADING("apk_downloading"),
    APK_READY("apk_ready"),
    SUMMARY("summary"),
    DONE("done", terminal = true),
    CANCELLED("cancelled", terminal = true),
    FAILED("failed", terminal = true),
    ;

    companion object {
        fun fromId(id: String?): TaskPhase = entries.firstOrNull { it.id == id } ?: PREPARING
    }
}

/**
 * One task's durable state.
 *
 * Deliberately has no field that can hold a credential: API keys, cookies, OAuth tokens and
 * authorization headers never enter this record, so nothing secret can be written to disk by
 * accident. [originalPrompt] and [partialAssistantResponse] are the user's own text.
 */
data class TaskCheckpoint(
    val taskId: String,
    val projectId: String,
    val chatId: String?,
    val providerId: String,
    val model: String,
    /** Provider-side conversation id, when the runtime exposes one, for native session resume. */
    val nativeSessionId: String? = null,
    val originalPrompt: String,
    val partialAssistantResponse: String = "",
    val phase: TaskPhase = TaskPhase.PREPARING,
    val completedSteps: List<String> = emptyList(),
    val remainingSteps: List<String> = emptyList(),
    val modifiedFiles: List<String> = emptyList(),
    val pendingToolCalls: List<String> = emptyList(),
    val gitBranch: String? = null,
    val commitSha: String? = null,
    val workflowRunId: Long? = null,
    val workflowRunAttempt: Int? = null,
    val apkReady: Boolean = false,
    val retryCount: Int = 0,
    val attempts: Int = 0,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val resumeOnRequest: Boolean = false,
    val lastCheckpointAtMillis: Long = System.currentTimeMillis(),
    val agreedPlan: String = "",
    val resumeAddenda: List<String> = emptyList(),
    val resumeSelectedSkill: String? = null,
    val reopenedBuildMessageId: String? = null,
    val reopenedBuildSummary: String = "",
    /** Exact non-secret configured provider/model destination for voice-resume admission. */
    val managedRouteIdentity: String? = null,
    val projectProviderRevision: String? = null,
    val pausedByOwner: Boolean = false,
    val parallelManaged: Boolean = false,
    val projectRootPath: String? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("taskId", taskId)
        .put("projectId", projectId)
        .put("chatId", chatId.orEmpty())
        .put("providerId", providerId)
        .put("model", model)
        .put("nativeSessionId", nativeSessionId.orEmpty())
        .put("originalPrompt", originalPrompt)
        .put("partialAssistantResponse", partialAssistantResponse)
        .put("phase", phase.id)
        .put("completedSteps", JSONArray(completedSteps))
        .put("remainingSteps", JSONArray(remainingSteps))
        .put("modifiedFiles", JSONArray(modifiedFiles))
        .put("pendingToolCalls", JSONArray(pendingToolCalls))
        .put("gitBranch", gitBranch.orEmpty())
        .put("commitSha", commitSha.orEmpty())
        .put("workflowRunId", workflowRunId ?: -1L)
        .put("workflowRunAttempt", workflowRunAttempt ?: -1)
        .put("apkReady", apkReady)
        .put("retryCount", retryCount)
        .put("attempts", attempts)
        .put("startedAtMillis", startedAtMillis)
        .put("resumeOnRequest", resumeOnRequest)
        .put("lastCheckpointAtMillis", lastCheckpointAtMillis)
        .put("agreedPlan", agreedPlan)
        .put("resumeAddenda", JSONArray(resumeAddenda))
        .put("resumeSelectedSkill", resumeSelectedSkill.orEmpty())
        .put("reopenedBuildMessageId", reopenedBuildMessageId.orEmpty())
        .put("reopenedBuildSummary", reopenedBuildSummary)
        .put("managedRouteIdentity", managedRouteIdentity.orEmpty())
        .put("projectProviderRevision", projectProviderRevision.orEmpty())
        .put("pausedByOwner", pausedByOwner)
        .put("parallelManaged", parallelManaged)
        .put("projectRootPath", projectRootPath ?: JSONObject.NULL)

    internal fun pauseBeforeStop(partial: String, now: Long): TaskCheckpoint =
        if (phase in setOf(TaskPhase.PREPARING, TaskPhase.AI_RUNNING, TaskPhase.RECOVERING) &&
            !apkReady && workflowRunId == null && originalPrompt.isNotBlank()) copy(
                pausedByOwner = true, resumeOnRequest = true,
                partialAssistantResponse = partial.ifBlank { partialAssistantResponse }.takeLast(12_000),
                lastCheckpointAtMillis = now,
            ) else this

    /** Explicit owner action only: never automatically restart a terminal failure. */
    fun canManuallyResumeFailure(): Boolean = phase in setOf(TaskPhase.FAILED, TaskPhase.WAITING_EXTERNAL) && resumeOnRequest &&
        workflowRunId == null && !apkReady && originalPrompt.isNotBlank()

    companion object {
        private fun JSONObject.stringList(name: String): List<String> {
            val array = optJSONArray(name) ?: return emptyList()
            return (0 until array.length()).mapNotNull { array.optString(it)?.takeIf(String::isNotBlank) }
        }

        fun fromJson(json: JSONObject): TaskCheckpoint? {
            val taskId = json.optString("taskId").takeIf(String::isNotBlank) ?: return null
            val projectId = json.optString("projectId").takeIf(String::isNotBlank) ?: return null
            return TaskCheckpoint(
                taskId = taskId,
                projectId = projectId,
                chatId = json.optString("chatId").takeIf(String::isNotBlank),
                providerId = json.optString("providerId"),
                model = json.optString("model"),
                nativeSessionId = json.optString("nativeSessionId").takeIf(String::isNotBlank),
                originalPrompt = json.optString("originalPrompt"),
                partialAssistantResponse = json.optString("partialAssistantResponse"),
                phase = TaskPhase.fromId(json.optString("phase")),
                completedSteps = json.stringList("completedSteps"),
                remainingSteps = json.stringList("remainingSteps"),
                modifiedFiles = json.stringList("modifiedFiles"),
                pendingToolCalls = json.stringList("pendingToolCalls"),
                gitBranch = json.optString("gitBranch").takeIf(String::isNotBlank),
                commitSha = json.optString("commitSha").takeIf(String::isNotBlank),
                workflowRunId = json.optLong("workflowRunId", -1L).takeIf { it > 0L },
                workflowRunAttempt = json.optInt("workflowRunAttempt", -1).takeIf { it > 0 },
                apkReady = json.optBoolean("apkReady", false),
                retryCount = json.optInt("retryCount", 0),
                attempts = json.optInt("attempts", 0),
                startedAtMillis = json.optLong("startedAtMillis", 0L),
                resumeOnRequest = json.optBoolean("resumeOnRequest", false),
                lastCheckpointAtMillis = json.optLong("lastCheckpointAtMillis", 0L),
                agreedPlan = json.optString("agreedPlan").take(3200),
                resumeAddenda = json.stringList("resumeAddenda"),
                resumeSelectedSkill = json.optString("resumeSelectedSkill").takeIf(String::isNotBlank),
                reopenedBuildMessageId = json.optString("reopenedBuildMessageId").takeIf(String::isNotBlank),
                reopenedBuildSummary = json.optString("reopenedBuildSummary").take(3000),
                managedRouteIdentity = json.optString("managedRouteIdentity").takeIf { it.matches(Regex("[a-f0-9]{64}")) },
                projectProviderRevision = json.optString("projectProviderRevision").takeIf { it.matches(Regex("[a-f0-9]{64}")) },
                pausedByOwner = json.optBoolean("pausedByOwner", false),
                parallelManaged = json.optBoolean("parallelManaged", false),
                projectRootPath = if (json.has("projectRootPath") && !json.isNull("projectRootPath"))
                    json.optString("projectRootPath") else null,
            )
        }
    }
}

/** Storage behind [TaskCheckpointStore]; narrow so tests never need Android. */
interface CheckpointStorage {
    fun read(key: String): String?
    fun write(key: String, value: String)
    fun delete(key: String)
}

/**
 * Durable key/value storage on the app's private files directory.
 *
 * A checkpoint is written to a temporary file and renamed into place. `rename` is atomic on the
 * same filesystem, so a process killed mid-write leaves the previous checkpoint intact instead
 * of a truncated one — which is exactly the case this store exists for.
 */
class FileCheckpointStorage(private val directory: File) : CheckpointStorage {

    private fun fileFor(key: String): File = File(directory, "$key.json")

    private fun tempFor(key: String): File = File(directory, "$key.json.tmp")

    override fun read(key: String): String? {
        val file = fileFor(key)
        if (!file.isFile) return null
        return runCatching { file.readText() }.getOrNull()
    }

    override fun write(key: String, value: String) {
        directory.mkdirs()
        val temp = tempFor(key)
        try {
            temp.writeText(value)
            java.nio.file.Files.move(temp.toPath(), fileFor(key).toPath(),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    override fun delete(key: String) {
        fileFor(key).delete()
        tempFor(key).delete()
    }
}

/**
 * Persists one checkpoint per task, not one per chat.
 *
 * A chat can hold several tasks over its life; keying by chat would let a new task overwrite
 * the record of the one that is still running. Reads and writes are serialised on a monitor so
 * two coroutines cannot interleave a load-modify-save and lose an update.
 */
class TaskCheckpointStore(private val storage: CheckpointStorage) {

    companion object {
        const val INDEX_KEY = "task_index"
        private val processLock = Any()

        private const val LEGACY_PLAN_PREFIX = "Implement the plan just approved in this chat:\n"

        /** App-private and deliberately outside every Git checkout. Existing records migrate atomically. */
        @Synchronized
        fun forApp(filesDir: File): TaskCheckpointStore {
            val old = File(filesDir, "task-checkpoints")
            val current = File(filesDir, ".orqen/work")
            if (old.isDirectory && !current.exists()) {
                current.parentFile?.mkdirs()
                if (!old.renameTo(current)) return TaskCheckpointStore(FileCheckpointStorage(old))
            }
            return TaskCheckpointStore(FileCheckpointStorage(current))
        }
    }

    private val lock get() = processLock

    fun save(checkpoint: TaskCheckpoint) {
        synchronized(lock) {
            storage.write(keyFor(checkpoint.taskId), checkpoint.toJson().toString())
            val index = readIndex().toMutableSet()
            if (index.add(checkpoint.taskId)) writeIndex(index)
        }
    }

    internal fun update(taskId: String, transform: (TaskCheckpoint) -> TaskCheckpoint): TaskCheckpoint? =
        synchronized(lock) {
            val old = readCheckpoint(taskId) ?: return@synchronized null
            val changed = transform(old)
            require(changed.taskId == old.taskId && changed.projectId == old.projectId && changed.chatId == old.chatId)
            if (changed != old) save(changed)
            changed
        }

    fun load(taskId: String): TaskCheckpoint? {
        if (taskId.isBlank()) return null
        return synchronized(lock) { readCheckpoint(taskId) }
    }

    fun clear(taskId: String) {
        synchronized(lock) {
            storage.delete(keyFor(taskId))
            val index = readIndex().toMutableSet()
            if (index.remove(taskId)) writeIndex(index)
        }
    }

    /** Every checkpoint still on disk, newest first. */
    fun loadAll(): List<TaskCheckpoint> = synchronized(lock) {
        readIndex()
            .mapNotNull { readCheckpoint(it) }
            .sortedByDescending { it.lastCheckpointAtMillis }
    }

    /**
     * The newest unfinished checkpoint for a project.
     *
     * Terminal phases are skipped: a task that finished or was cancelled must not be revived
     * when the user merely reopens the project.
     */
    fun activeForProject(projectId: String): TaskCheckpoint? = synchronized(lock) {
        readIndex()
            .mapNotNull { readCheckpoint(it) }
            .filter { it.projectId == projectId && !it.phase.terminal }
            .maxByOrNull { it.lastCheckpointAtMillis }
    }

    fun activeForChat(projectId: String, chatId: String?): TaskCheckpoint? =
        latestForChat(projectId, chatId)?.takeUnless { it.phase.terminal }

    fun latestForChat(projectId: String, chatId: String?): TaskCheckpoint? {
        if (chatId.isNullOrBlank()) return null
        return synchronized(lock) {
            readIndex()
                .mapNotNull { readCheckpoint(it) }
                .filter { it.projectId == projectId && it.chatId == chatId }
                .maxWithOrNull(compareBy<TaskCheckpoint> { it.startedAtMillis }.thenBy { it.lastCheckpointAtMillis })

        }
    }

    fun latestAgreedPlan(projectId: String, chatId: String?): String? {
        if (chatId.isNullOrBlank()) return null
        return synchronized(lock) {
            readIndex().asSequence().mapNotNull(::readCheckpoint)
                .filter { it.projectId == projectId && it.chatId == chatId && it.phase != TaskPhase.CANCELLED }
                .sortedByDescending { it.startedAtMillis }
                .mapNotNull { checkpoint ->
                    checkpoint.agreedPlan.ifBlank {
                        checkpoint.originalPrompt.takeIf { it.startsWith(LEGACY_PLAN_PREFIX) }
                            ?.removePrefix(LEGACY_PLAN_PREFIX)?.substringBefore("<attached_files>")?.trim().orEmpty()
                    }.trim().take(3200).takeIf(String::isNotBlank)
                }.firstOrNull()
        }
    }

    /** Drops terminal checkpoints older than [keepMillis] so the directory cannot grow forever. */
    fun prune(nowMillis: Long, keepMillis: Long) {
        synchronized(lock) {
            val survivors = mutableSetOf<String>()
            readIndex().forEach { taskId ->
                val checkpoint = readCheckpoint(taskId)
                val stale = checkpoint != null &&
                    checkpoint.phase.terminal &&
                    nowMillis - checkpoint.lastCheckpointAtMillis > keepMillis
                if (checkpoint == null || stale) {
                    storage.delete(keyFor(taskId))
                } else {
                    survivors.add(taskId)
                }
            }
            writeIndex(survivors)
        }
    }

    private fun readCheckpoint(taskId: String): TaskCheckpoint? {
        val raw = storage.read(keyFor(taskId)) ?: return null
        if (raw.isBlank()) return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return TaskCheckpoint.fromJson(json)
    }

    private fun readIndex(): List<String> {
        val raw = storage.read(INDEX_KEY) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optString(it)?.takeIf(String::isNotBlank) }
    }

    private fun writeIndex(ids: Set<String>) {
        storage.write(INDEX_KEY, JSONArray(ids.toList()).toString())
    }

    private fun keyFor(taskId: String): String = "task_$taskId"


}
