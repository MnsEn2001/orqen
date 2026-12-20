package com.orqen.harness.voice

import android.util.AtomicFile
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.selectionId
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class GlobalVoiceRoutePin(
    val selection: String, val model: String, val route: String, val workspace: String,
) {
    fun resolved(candidates: List<ProviderProfile>): ProviderProfile? = candidates.asSequence()
        .filter { it.selectionId == selection }
        .map { it.copy(model = model) }
        .firstOrNull { voiceManagedRouteIdentity(it, AgentKind.DEEPSEEK_HARNESS) == route }

    fun json() = JSONObject().put("selection",selection).put("model",model).put("route",route).put("workspace",workspace)
    companion object {
        fun capture(profile: ProviderProfile, agent: AgentKind, root: File): GlobalVoiceRoutePin? =
            voiceManagedRouteIdentity(profile, agent)?.let {
                val scopedRoot = runCatching { root.canonicalFile }.getOrNull() ?: return@let null
                if (!scopedRoot.isDirectory) return@let null
                GlobalVoiceRoutePin(profile.selectionId, profile.model, it, voiceQueueDigest(scopedRoot.path))
            }
        fun read(row: JSONObject) = GlobalVoiceRoutePin(row.getString("selection"),row.getString("model"),
            row.getString("route"),row.getString("workspace"))
    }
}

internal enum class GlobalQueuePhase { QUEUED, CLAIMED, ADMITTED, ENDED, FAILED, REVIEW, RECOVERY_REVIEW, CANCELLED }

internal data class GlobalVoiceWork(
    val id: String, val projectId: String, val chatId: String, val intent: String,
    val pin: GlobalVoiceRoutePin, val queuedAt: Long, val access: String,
    val phase: GlobalQueuePhase = GlobalQueuePhase.QUEUED,
    val runId: String? = null,
    val resumedTaskId: String? = null,
    val resumableJournal: Boolean = false,
    val attempt: Int = 0,
    val permissionPin: String = "",
    val companionGrant: String = "",
) {
    val journalTaskId get() = resumedTaskId ?: id
    fun json() = JSONObject().put("resume",resumedTaskId).put("resumeReady",resumableJournal).put("attempt",attempt).put("permissionPin",permissionPin).put("companionGrant", companionGrant).put("id",id).put("project",projectId).put("chat",chatId).put("intent",intent)
        .put("pin",pin.json()).put("queuedAt",queuedAt).put("access",access).put("phase",phase.name).put("runId",runId)
    companion object {
        fun read(row: JSONObject) = GlobalVoiceWork(row.getString("id"),row.getString("project"),row.getString("chat"),
            row.getString("intent"), GlobalVoiceRoutePin.read(row.getJSONObject("pin")), row.getLong("queuedAt"), row.optString("access"),
            GlobalQueuePhase.valueOf(row.getString("phase")), row.optString("runId").takeIf(String::isNotBlank), row.optString("resume").takeIf(String::isNotBlank), row.optBoolean("resumeReady"), row.optInt("attempt"), row.optString("permissionPin"), row.optString("companionGrant"))
    }
}

/** Local, no-backup ledger. Claims are saved before handoff; uncertain claims never run again automatically. */
internal class GlobalVoiceCoordinator(private val file: AtomicFile, private val now: () -> Long = System::currentTimeMillis) {
    private val lock = Any()
    private var state: JSONObject? = null
    private fun snapshot(): JSONObject = state ?: try {
        val bytes = file.readFully()
        require(bytes.size <= 1_000_000)
        JSONObject(String(bytes, Charsets.UTF_8)).also { state = it }
    } catch (_: java.io.FileNotFoundException) {
        JSONObject().also { state = it }
    }
    private val cardPhases = MutableStateFlow(runCatching { projectCardPhases(rows()) }.getOrDefault(emptyMap()))
    val workspaceCardPhases = cardPhases.asStateFlow()
    private val taskRows = MutableStateFlow(runCatching { rows() }.getOrDefault(emptyList()))
    val visibleTasks = taskRows.asStateFlow()

    private fun projectCardPhases(entries: List<GlobalVoiceWork>): Map<String, GlobalQueuePhase> =
        entries.groupBy(GlobalVoiceWork::projectId).mapNotNull { (projectId, jobs) ->
            val phase = if (jobs.any { it.phase == GlobalQueuePhase.QUEUED }) GlobalQueuePhase.QUEUED
            else jobs.last().phase
            // A committed queue claim is not a live runtime receipt.
            phase.takeIf { it in setOf(GlobalQueuePhase.QUEUED, GlobalQueuePhase.FAILED,
                GlobalQueuePhase.REVIEW, GlobalQueuePhase.RECOVERY_REVIEW) }?.let { projectId to it }
        }.toMap()

    private fun persist(next: JSONObject) {
        file.baseFile.parentFile?.mkdirs()
        val out = file.startWrite()
        try {
            out.write(next.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
            state = next
            val updated = rows(next)
            cardPhases.value = projectCardPhases(updated)
            taskRows.value = updated
        } catch (failure: Exception) {
            file.failWrite(out)
            throw failure
        }
    }
    private fun List<GlobalVoiceWork>.json() = JSONArray(map(GlobalVoiceWork::json))
    private fun rows(snapshot: JSONObject = snapshot()): List<GlobalVoiceWork> {
        val a = snapshot.optJSONArray("rows") ?: return emptyList()
        return (0 until a.length()).map { GlobalVoiceWork.read(a.getJSONObject(it)) }
    }
    private fun scope(project: String, chat: String) = voiceQueueDigest(project + "\u0000" + chat)

    fun pin(project: String, chat: String): GlobalVoiceRoutePin? = synchronized(lock) {
        runCatching { snapshot().optJSONObject("pins")?.optJSONObject(scope(project,chat))?.let(GlobalVoiceRoutePin::read) }.getOrNull()
    }
    fun recordPin(project: String, chat: String, pin: GlobalVoiceRoutePin?): Unit = synchronized(lock) {
        runCatching {
            val s = JSONObject(snapshot().toString())
            val pins = s.optJSONObject("pins") ?: JSONObject()
            val key = scope(project,chat)
            if (pin == null) {
                if (!pins.has(key)) return@runCatching
                pins.remove(key)
            } else {
                if (pins.optJSONObject(key)?.let(GlobalVoiceRoutePin::read) == pin) return@runCatching
                if (!pins.has(key) && pins.length() >= 200) pins.keys().asSequence().firstOrNull()?.let { pins.remove(it) }
                pins.put(key,pin.json())
            }
            persist(s.put("pins",pins))
        }
        Unit
    }
    fun enqueue(project: String, chat: String, intent: String, pin: GlobalVoiceRoutePin, operationId: String, access: VoiceAgentAccess, resume: GlobalVoiceWork? = null, permissionPin: String = "", companionGrant: String = ""): GlobalVoiceWork? =
        synchronized(lock) { runCatching {
            val payload = intent.trim()
            if (payload.length !in 1..4000 || assistantHasSecretText(payload) || operationId.isBlank()) return@runCatching null
            val id = voiceQueueDigest(operationId + "\u0000" + project + "\u0000" + chat)
            val old = rows()
            val resumeId = resume?.journalTaskId
            if (resume != null && (resume != old.lastOrNull { it.journalTaskId == resumeId } ||
                    resume.phase != GlobalQueuePhase.FAILED || !resume.resumableJournal || resume.attempt >= 3 || resume.runId == null ||
                    resume.projectId != project || resume.chatId != chat || resume.pin != pin ||
                    resume.intent != payload)) return@runCatching null
            old.firstOrNull { it.id == id }?.let { return@runCatching it.takeIf { it.intent == payload && it.pin == pin && it.access == access.name && it.resumedTaskId == resumeId && it.permissionPin == permissionPin && it.companionGrant == companionGrant } }
            if (old.any { it.projectId == project && it.chatId == chat && it.intent == payload &&
                    it.phase == GlobalQueuePhase.RECOVERY_REVIEW }) return@runCatching null
            // A retried user request from a fresh voice turn must not launch duplicates while pending.
            old.firstOrNull { it.projectId == project && it.chatId == chat && it.intent == payload &&
                (it.phase in setOf(GlobalQueuePhase.QUEUED,GlobalQueuePhase.CLAIMED,GlobalQueuePhase.ADMITTED)) }
                ?.let { return@runCatching it.takeIf { it.pin == pin && it.access == access.name && it.resumedTaskId == resumeId && it.permissionPin == permissionPin && it.companionGrant == companionGrant } }
            if (old.count { it.phase in setOf(GlobalQueuePhase.QUEUED,GlobalQueuePhase.CLAIMED,GlobalQueuePhase.ADMITTED) } >= 30)
                return@runCatching null
            val work = GlobalVoiceWork(id,project,chat,payload,pin,now(),access.name, resumedTaskId = resumeId, attempt = resume?.attempt?.plus(1) ?: 0, permissionPin = permissionPin, companionGrant = companionGrant)
            val retained = old.filter { it.phase in setOf(GlobalQueuePhase.QUEUED,GlobalQueuePhase.CLAIMED,GlobalQueuePhase.ADMITTED) }
            val completed = old.filterNot { it in retained }.takeLast(95 - retained.size)
            persist(JSONObject(snapshot().toString()).put("rows",(completed + retained + work).json()))
            work
        }.getOrNull() }
    /**
     * Called by a freshly attached host. A durable claim with no exact live process receipt
     * is ambiguous, not failed and not safe to enqueue again. Queued rows remain eligible.
     */
    fun recoverDetachedRuns(observedRunId: String?, observedProjectId: String?, observedChatId: String?): Boolean =
        synchronized(lock) { runCatching {
            val previous = rows()
            val next = previous.map { entry ->
                when {
                    entry.phase !in setOf(GlobalQueuePhase.CLAIMED, GlobalQueuePhase.ADMITTED) -> entry
                    observedRunId != null && entry.runId == observedRunId &&
                        entry.projectId == observedProjectId && entry.chatId == observedChatId -> entry
                    else -> entry.copy(phase = GlobalQueuePhase.RECOVERY_REVIEW, resumableJournal = false)
                }
            }
            if (next != previous) persist(JSONObject(snapshot().toString()).put("rows", next.json()))
            true
        }.getOrDefault(false) }

    fun waiting(): List<GlobalVoiceWork> = synchronized(lock) {
        runCatching { rows().filter { it.phase == GlobalQueuePhase.QUEUED }.sortedBy { it.queuedAt } }.getOrDefault(emptyList())
    }
    fun latest(project: String): GlobalVoiceWork? = synchronized(lock) {
        runCatching { rows().lastOrNull { it.projectId == project } }.getOrNull()
    }
    fun latestTask(project: String, chat: String, taskId: String? = null): GlobalVoiceWork? = synchronized(lock) {
        runCatching { rows().lastOrNull { it.projectId == project && it.chatId == chat &&
            (taskId == null || it.journalTaskId == taskId) } }.getOrNull()
    }
    fun matchingRun(id: String): GlobalVoiceWork? = synchronized(lock) {
        runCatching { rows().lastOrNull { it.runId == id } }.getOrNull()
    }
    fun claim(id: String): Boolean = transition(id,GlobalQueuePhase.QUEUED,GlobalQueuePhase.CLAIMED)
    fun cancel(project: String, chat: String, id: String): Boolean = synchronized(lock) {
        runCatching { rows().any { it.id == id && it.projectId == project && it.chatId == chat } &&
            transition(id, GlobalQueuePhase.QUEUED, GlobalQueuePhase.CANCELLED) }.getOrDefault(false)
    }
    fun transition(id: String, from: GlobalQueuePhase, to: GlobalQueuePhase, runId: String? = null, resumableJournal: Boolean = false): Boolean = synchronized(lock) {
        runCatching {
            val old = rows()
            if (old.none { it.id == id && it.phase == from }) return@runCatching false
            val next = old.map { if (it.id == id) it.copy(phase = to,runId = runId ?: it.runId, resumableJournal = resumableJournal && to == GlobalQueuePhase.FAILED) else it }
            persist(JSONObject(snapshot().toString()).put("rows",next.json()))
            true
        }.getOrDefault(false)
    }
}
