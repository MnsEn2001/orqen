package com.orqen.harness.voice

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

internal data class SavedVoiceCall(val id: String, val startedAt: Long, val lines: List<VoiceLine>, val activity: List<AssistantActivity> = emptyList())

/** Separate local text history; neither the work transcript exporter nor provider can access it as a file. */
@OptIn(ExperimentalCoroutinesApi::class)
internal object VoiceCallHistory {
    private val disk = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + disk)
    val revision = MutableStateFlow(0L)
    private fun folder(context: Context, owner: VoiceChatOwner): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(owner.key.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(context.noBackupFilesDir, "voice-calls/$hash")
    }

    fun record(context: Context, call: VoiceCallStart, user: Boolean, text: String) {
        val safe = (if (user) assistantSafeText(text).trim() else assistantPresentationText(text)).take(16_000)
        if (safe.isBlank()) return
        val at = System.currentTimeMillis()
        save(context, call) { existing ->
            existing.getJSONArray("lines").put(JSONObject().put("user", user).put("text", safe).put("at", at))
        }
    }

    fun recordActivity(context: Context, call: VoiceCallStart, id: String, tool: String, status: String, turnId: String) {
        if (AssistantCatalog.find(tool) == null) return
        val capturedAt = System.currentTimeMillis()
        save(context, call) { existing ->
            val old = existing.optJSONArray("activity") ?: JSONArray()
            val index = (0 until old.length()).firstOrNull { old.optJSONObject(it)?.optString("id") == id }
            val row = JSONObject().put("id", id).put("tool", tool).put("status", status).put("turn", turnId)
                .put("at", index?.let { old.getJSONObject(it).optLong("at") } ?: capturedAt)
            if (index != null) old.put(index, row) else old.put(row)
            existing.put("activity", JSONArray((maxOf(0, old.length() - 500) until old.length()).map(old::getJSONObject)))
        }
    }

    private fun save(context: Context, call: VoiceCallStart, update: (JSONObject) -> Unit) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val dir = folder(app, call.owner)
                dir.mkdirs()
                val file = AtomicFile(File(dir, "${call.id}.json"))
                val existing = if (file.baseFile.exists()) JSONObject(String(file.readFully(), Charsets.UTF_8))
                    else JSONObject().put("startedAt", System.currentTimeMillis()).put("lines", JSONArray()).apply {
                        call.executionScope?.providerIdentity?.let { put("providerPin", it) }
                    }
                update(existing)
                val out = file.startWrite()
                try { out.write(existing.toString().toByteArray(Charsets.UTF_8)); file.finishWrite(out) }
                catch (failure: Exception) { file.failWrite(out); throw failure }
                revision.value++
            }
        }
    }

    fun has(context: Context, owner: VoiceChatOwner): Boolean = folder(context, owner).exists()

    fun delete(context: Context, owner: VoiceChatOwner) {
        val app = context.applicationContext
        scope.launch { if (folder(app, owner).deleteRecursively()) revision.value++ }
    }

    /** Delete only previously displayed call IDs, never the live call or typed assistant chat. */
    fun deleteSaved(context: Context, owner: VoiceChatOwner, requested: Set<String>) {
        if (owner == GLOBAL_TEXT || requested.isEmpty()) return
        val app = context.applicationContext
        scope.launch {
            val current = VoiceCallState.view.value?.takeIf { it.owner == owner }?.id
            val dir = folder(app, owner)
            var changed = false
            for (id in requested) {
                val valid = id.length == 36 &&
                    runCatching { java.util.UUID.fromString(id).toString() == id }.getOrDefault(false)
                if (!valid || id == current) continue
                val file = AtomicFile(File(dir, "$id.json"))
                if (file.baseFile.isFile) {
                    file.delete()
                    if (!file.baseFile.exists()) changed = true
                }
            }
            if (changed) {
                if (dir.listFiles()?.isEmpty() == true) dir.delete()
                revision.value++
            }
        }
    }

    suspend fun countSaved(context: Context, owners: List<VoiceChatOwner>): Int = withContext(disk) {
        owners.distinct().filterNot { it == GLOBAL_TEXT }.sumOf { owner ->
            folder(context, owner).listFiles()?.count { it.isFile && it.extension == "json" && it.nameWithoutExtension.length == 36 } ?: 0
        }
    }

    /** Read one prior call only. Unpinned legacy calls and other recipients are not reused. */
    suspend fun priorContext(context: Context, call: VoiceCallStart): List<VoiceLine> {
        if (!CallContinuityOptions.priorContext(context) || call.owner == GLOBAL_TEXT) return emptyList()
        return withContext(disk) {
            val latest = folder(context, call.owner).listFiles().orEmpty().asSequence().filter {
                it.isFile && it.extension == "json" && it.nameWithoutExtension != call.id
            }.maxByOrNull(File::lastModified) ?: return@withContext emptyList()
            if (latest.length() !in 1..3_000_000L || !CallContinuityOptions.priorContext(context))
                return@withContext emptyList()
            runCatching {
                val stored = JSONObject(String(AtomicFile(latest).readFully(), Charsets.UTF_8))
                boundedPriorCallContext(stored, call.executionScope?.providerIdentity)
            }.getOrDefault(emptyList())
        }
    }

    suspend fun read(context: Context, owner: VoiceChatOwner): List<SavedVoiceCall> = withContext(disk) {
        folder(context, owner).listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull { file ->
            runCatching {
                val json = JSONObject(String(AtomicFile(file).readFully(), Charsets.UTF_8))
                val lines = json.getJSONArray("lines")
                SavedVoiceCall(file.nameWithoutExtension, json.getLong("startedAt"), (0 until lines.length()).mapNotNull {
                    val row = lines.getJSONObject(it)
                    val fromUser = row.getBoolean("user")
                    val raw = row.getString("text")
                    val display = if (fromUser) raw else assistantPresentationText(raw)
                    display.takeIf(String::isNotBlank)?.let { value ->
                        VoiceLine(fromUser, value, row.optLong("at").takeIf { at -> at > 0 })
                    }
                }, json.optJSONArray("activity")?.let { events ->
                    (0 until events.length()).mapNotNull { i ->
                        val event = events.optJSONObject(i) ?: return@mapNotNull null
                        val status = event.optString("status")
                        val live = VoiceCallState.view.value?.id == file.nameWithoutExtension ||
                            owner == GLOBAL_TEXT && AssistantTypedTurns.running
                        AssistantActivity(event.getString("id"), event.getString("tool"),
                            if (!live && status in setOf("running", "approval")) "interrupted" else status,
                            event.getLong("at"), event.optString("turn"))
                    }
                }.orEmpty())
            }.getOrNull()
        }.sortedByDescending { it.startedAt }
    }
}

internal fun boundedPriorCallContext(stored: JSONObject, providerPin: String?): List<VoiceLine> {
    if (providerPin.isNullOrBlank() || stored.optString("providerPin") != providerPin) return emptyList()
    val lines = stored.optJSONArray("lines") ?: return emptyList()
    return ((lines.length() - 6).coerceAtLeast(0) until lines.length()).mapNotNull { index ->
        val row = lines.optJSONObject(index) ?: return@mapNotNull null
        val raw = row.optString("text")
        val text = (if (row.optBoolean("user")) assistantSafeText(raw).trim() else assistantPresentationText(raw)).take(350)
        text.takeIf { it.isNotBlank() }?.let { VoiceLine(row.optBoolean("user"), it) }
    }
}

internal object AssistantTypedTurns { @Volatile var running: Boolean = false }
