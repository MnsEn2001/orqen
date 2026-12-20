package com.orqen.harness.voice

import android.content.Context
import com.orqen.harness.runtime.redactPersistedText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/** Full access is limited to registered operations, never Android/agent permission changes. */
internal enum class VoiceAgentAccess(val display: String, val thai: String) {
    CONVERSATION("Conversation only", "สนทนาเท่านั้น"),
    READ_ONLY("Read-only access", "อ่านอย่างเดียว"),
    ASK("Ask before changes", "ถามก่อนแก้ไข"),
    TRUSTED("Trusted operations", "อนุญาตงานทั่วไป"),
    FULL("Full Orqen access", "เข้าถึง Orqen เต็มรูปแบบ");

    companion object {
        private fun prefs(context: Context) =
            context.applicationContext.getSharedPreferences("assistant_access", Context.MODE_PRIVATE)
        fun read(context: Context) = entries.firstOrNull { it.name == prefs(context).getString("level", null) } ?: ASK
        // Only a user-operated UI calls this. Not present in the tool catalog.
        fun save(context: Context, value: VoiceAgentAccess) { prefs(context).edit().putString("level", value.name).apply() }
    }
}

internal enum class AssistantRisk { READ, PRIVATE_READ, CHANGE, ORCHESTRATE, REVIEW }
internal fun AssistantRisk.isWrite() = this !in setOf(AssistantRisk.READ, AssistantRisk.PRIVATE_READ)
internal data class AssistantField(val name: String, val description: String, val max: Int = 120, val optional: Boolean = false)
internal data class AssistantTool(
    val name: String,
    val description: String,
    val risk: AssistantRisk,
    val fields: List<AssistantField> = emptyList(),
    val timeoutMs: Long = 6_000,
) {
    fun wire(): JSONObject {
        val properties = JSONObject()
        fields.forEach { field ->
            properties.put(field.name, JSONObject().put("type", "string").put("description", field.description)
                .put("maxLength", field.max))
        }
        return JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", name).put("description", description).put("parameters", JSONObject()
                .put("type", "object").put("properties", properties)
                .put("required", JSONArray(fields.filterNot { it.optional }.map { it.name }))
                .put("additionalProperties", false)))
    }

    fun validate(args: JSONObject): Boolean =
        args.keys().asSequence().all { key -> fields.any { it.name == key } } &&
            fields.all { f ->
                val raw = args.opt(f.name)
                if (f.optional && !args.has(f.name)) true else
                    raw is String && raw.isNotBlank() && raw.length <= f.max && '\u0000' !in raw
            }
}

internal object AssistantCatalog {
    private val project = AssistantField("project_id", "Exact ID discovered in this session, never inferred from a name.")
    private val chat = AssistantField("chat_id", "Exact chat ID from project_get_details.")
    private val name = AssistantField("name", "Exact name returned by the corresponding list tool.")
    private val setting = AssistantField("key", "Only use a key returned by settings_list.")
    private val workspaceTools = mapOf(
        "project_list_files" to "list", "project_get_file_metadata" to "metadata",
        "project_search_code" to "search_code", "project_find_symbol" to "find_symbol",
        "project_get_file_outline" to "get_file_outline",
        "project_get_dependencies" to "dependencies", "project_get_git_history" to "git_history",
        "project_get_git_status" to "git_status", "project_get_diff" to "git_diff",
    )
    fun isProjectEvidence(name: String) = name in workspaceTools ||
        name in setOf("project_read_source", "project_read_history", "project_tool_diagnostics")

    private val workspaceSchemas = workspaceTools.map { (name, mode) ->
        val guidance = when (mode) {
            "dependencies" -> "Read recognized dependency declarations in one folder or manifest; does not resolve or execute dependencies."
            "git_history" -> "Read bounded first-parent history from verified local loose or supported packed Git objects. Use path '.'; no author, message, remote or config."
            "git_status" -> "Compare one exact workspace-relative source file with committed HEAD and the supported staging index; scoped raw-byte evidence, not complete repository status."
            "git_diff" -> "Read a bounded changed region for one exact workspace-relative source file compared with committed HEAD. Staging comparison appears separately in project_get_git_status."
            else -> "Read bounded workspace evidence: $mode. For directory scope use path '.'; no secrets or binary content."
        }
        AssistantTool(name, guidance, AssistantRisk.PRIVATE_READ, listOf(project,
                AssistantField("path", if (mode == "git_history") "Use '.' only." else "Workspace-relative directory or file", 240),
                AssistantField("offset", "Page offset 0 to 500", 3, true),
                AssistantField("limit", "Page size 1 to 40", 2, true),
            ) + if (mode in setOf("search_code", "find_symbol"))
                listOf(AssistantField("query", "Literal code or exact symbol name", 120)) else emptyList(),
            timeoutMs = 12_000)
    }
    val tools = listOf(
        AssistantTool("project_list", "Find local Orqen projects by name, GitHub owner/repo, or exact /workspace/ name. Returns display labels and opaque IDs, not source files. Clarify multiple matches before acting.", AssistantRisk.READ,
            listOf(AssistantField("query", "Project name, name fragment, GitHub owner/repo, or exact /workspace/ reference.", max = 160, optional = true),
                AssistantField("offset", "Zero-based offset as decimal text.", max = 7, optional = true))),
        AssistantTool("project_get_details", "Get description, status and available chat IDs for one authorized project.", AssistantRisk.READ, listOf(project)),
        AssistantTool("project_watch_task", "Get actual current task status for a named project; does not start or resume work.", AssistantRisk.READ, listOf(project)),
        AssistantTool("project_read_source", "Read an exact workspace-relative code path under the current disclosure policy. Returns a bounded excerpt to the configured model. No settings or credentials.", AssistantRisk.PRIVATE_READ,
            listOf(project, AssistantField("path", "Exact workspace-relative source path.", max = 240),
                AssistantField("start_line", "One-based start line; defaults to 1.", 5, optional = true),
                AssistantField("line_count", "1 to 80 lines; defaults to 40.", 2, optional = true))),
        AssistantTool("project_tool_diagnostics", "Diagnose a running or stalled project from actual tool receipts and last reported failure. Use the exact project and chat IDs; do not guess causes or execute tools. Returns only bounded, redacted evidence subject to the chat’s access and disclosure policy.", AssistantRisk.PRIVATE_READ,
            listOf(project, chat, AssistantField("limit", "Receipt count, 1 to 18.", max = 2, optional = true),
                AssistantField("offset", "Page offset, up to 1000.", max = 4, optional = true),
                AssistantField("tool", "Exact tool name.", max = 80, optional = true),
                AssistantField("outcome", "failed, succeeded, running or unconfirmed.", max = 15, optional = true),
                AssistantField("category", "Optional reported error category.", max = 30, optional = true),
                AssistantField("run_id", "Exact previously observed run ID.", max = 120, optional = true),
                AssistantField("file_path", "Exact project-relative file path.", max = 240, optional = true),
                AssistantField("from_millis", "Start of time interval as Unix milliseconds.", max = 16, optional = true),
                AssistantField("to_millis", "End of time interval as Unix milliseconds.", max = 16, optional = true),
                AssistantField("all_saved", "Use true to include retained older receipts.", max = 5, optional = true))),
        AssistantTool("project_read_history", "Read a short recent excerpt of the exact project chat, subject to its access and disclosure policy. Never reads private call history.", AssistantRisk.PRIVATE_READ,
            listOf(project, chat, AssistantField("limit", "Recent row count from 1 to 8; defaults to 4.", 1, optional = true))),
        AssistantTool("project_resume_task", "Ask approval and resume the exact existing task checkpoint. Previously coordinated off-screen work may be queued, not started immediately. Get task ID from project_watch_task or project_get_details.", AssistantRisk.REVIEW,
            listOf(project, chat, AssistantField("task_id", "Exact resumable task ID."))),
        AssistantTool("project_request_stop", "Request stop of the exact observed run in the exact chat. Does not mark it completed.", AssistantRisk.REVIEW,
            listOf(project, chat, AssistantField("run_id", "Exact currently observed run ID."))),
        AssistantTool("project_cancel_queued", "Cancel an exact task still queued by the Global assistant, not a running task.", AssistantRisk.REVIEW,
            listOf(project, chat, AssistantField("task_id", "Exact queued task ID."))),
        AssistantTool("project_start_task", "Send only the user's explicitly requested work to a project chat, not the private call or guesses. Use the exact destination chat ID.", AssistantRisk.ORCHESTRATE,
            listOf(project, AssistantField("chat_id", "Exact chat ID obtained for this project."),
                AssistantField("instruction", "The work the user actually requested, no transcript or secrets.", max = 3500))),
        AssistantTool("settings_optimize", "Inspect device constraints and recommend performance settings. Does not apply changes.", AssistantRisk.READ),
        AssistantTool("device_info", "Read device model, available RAM/storage, architecture and version without identifiers.", AssistantRisk.READ),
        AssistantTool("browser_diagnostics", "Read bounded status/error categories for the existing selected tab in the exact project after owner review. For Global only, may include bounded structural element counts. No page text, form values or raw logs.", AssistantRisk.REVIEW,
            listOf(project), timeoutMs = 12_000),
        AssistantTool("browser_scroll_selected", "After review scroll the existing selected tab in this project vertically. Does not read content, navigate or click.", AssistantRisk.REVIEW,
            listOf(project, AssistantField("direction", "up or down", 4), AssistantField("pixels", "Canonical decimal 1 to 600", 3))),
        AssistantTool("browser_read_public", "Read an exact public HTTPS URL provided directly by the user in this turn. No signed-in pages or cookies.", AssistantRisk.READ,
            listOf(AssistantField("url", "Exact HTTPS URL from the latest user turn.", max = 700)), timeoutMs = 15_000),
        AssistantTool("skills_list", "List installed app-wide skills.", AssistantRisk.READ),
        AssistantTool("skills_search", "Search the curated Orqen featured skills without network or installation.", AssistantRisk.READ,
            listOf(AssistantField("query", "Name, publisher or keyword", optional = true))),
        AssistantTool("skills_verify", "Verify the exact installed app-wide skill and get its reviewed revision fingerprint. Does not execute it.", AssistantRisk.READ, listOf(name)),
        AssistantTool("skills_install_status", "Read a recorded app-wide install or update status; not proof of current availability.", AssistantRisk.READ, listOf(name)),
        AssistantTool("skills_uninstall", "After review remove the exact app-wide skill revision from the library. Existing sessions may retain their snapshot.", AssistantRisk.REVIEW,
            listOf(name, AssistantField("revision", "Full revision from skills_verify", 64))),
        AssistantTool("skills_update", "Queue a reviewed curated pinned update of the exact installed app-wide skill revision. The update remains disabled.", AssistantRisk.REVIEW,
            listOf(name, AssistantField("revision", "Full revision from skills_verify", 64)), timeoutMs = 12_000),
        AssistantTool("skills_inspect", "Check installation status for a named skill.", AssistantRisk.READ, listOf(name)),
        AssistantTool("skills_install", "Install an exact featured skill through the existing installer (automatic in explicit maximum access; otherwise review). Does not claim installation succeeded.", AssistantRisk.REVIEW, listOf(name)),
        AssistantTool("skills_set_enabled", "Enable or disable an exact installed skill without changing its scope. Requires user review.", AssistantRisk.REVIEW,
            listOf(name, AssistantField("enabled", "true or false", max = 5))),
        AssistantTool("mcp_list", "List configured MCP servers and last check status, without secrets.", AssistantRisk.READ),
        AssistantTool("mcp_configure", "Stage an existing preset for user review; credentials are entered outside conversation.", AssistantRisk.REVIEW, listOf(name)),
        AssistantTool("mcp_test", "Test a named already-configured MCP connection after user approval. Does not invoke MCP tools.", AssistantRisk.REVIEW, listOf(name), timeoutMs = 36_000),
    ) + AssistantSettings.tools + workspaceSchemas + DeviceCapabilityTools.tools + AssistantMcpEvidence.tools + AssistantMcpEvidence.toggleTool + AssistantMcpInvocation.tool + ProjectMcpSession.catalog + com.orqen.harness.companion.CompanionTools.tools + AssistantUtilityTools.tools + AssistantDirectProjectTools.tools
    private val names = tools.associateBy(AssistantTool::name)
    fun find(name: String) = names[name]
    fun schema(access: VoiceAgentAccess, scope: AssistantExecutionScope? = null, projectMcp: Boolean = false, explicitMaximum: Boolean = false) =
        JSONArray(tools.filter { (it.name !in AssistantDirectProjectTools.names || explicitMaximum && access == VoiceAgentAccess.FULL) && permitted(access, it.risk) && (scope?.allowsTool(it.name) != false) &&
            (scope?.scope != AssistantScope.PROJECT_ASSISTANT || projectMcp ||
                it.name !in setOf(ProjectMcpSession.catalog.name, AssistantMcpInvocation.tool.name))
        }.map(AssistantTool::wire))

    fun permitted(access: VoiceAgentAccess, risk: AssistantRisk): Boolean = when (access) {
        VoiceAgentAccess.CONVERSATION -> false
        VoiceAgentAccess.READ_ONLY -> !risk.isWrite()
        else -> true
    }

    fun needsApproval(access: VoiceAgentAccess, risk: AssistantRisk) = risk in setOf(AssistantRisk.REVIEW, AssistantRisk.PRIVATE_READ) ||
        risk == AssistantRisk.CHANGE && access == VoiceAgentAccess.ASK ||
        risk == AssistantRisk.ORCHESTRATE && access != VoiceAgentAccess.FULL
}

internal data class AssistantActivity(val id: String, val tool: String, val status: String, val at: Long, val turnId: String = "")

internal fun assistantSafeText(text: String): String =
    redactPersistedText(text, text.length.coerceAtLeast(16_000))
        .replace(Regex("""(?i)("(?:api[_-]?key|token|authorization|password|secret|cookie)"\s*:\s*")((?:\\.|[^"\\])+)" """.trimEnd())) {
            it.groupValues[1] + "[REDACTED]\""
        }
        .replace(Regex("""(?i)(?:\b(?:bearer|basic)\s+[a-z0-9+/_=.\-]{8,}|\b(?:sk[-_]|ghp_|gho_|github_pat_)[a-z0-9_\-]{12,})"""), "[REDACTED]")

internal fun assistantHasSecretText(text: String): Boolean = assistantSafeText(text) != text

/** Results use one output envelope. Provenance is always the local host, never model-authored prose. */
internal data class AssistantResult(val status: String, val payload: Any) {
    fun wire() = JSONObject().put("status", status).put("data", payload).toString()
}

internal suspend fun runAssistantTool(
    tool: AssistantTool,
    args: JSONObject,
    granted: () -> Boolean,
    action: suspend () -> AssistantResult,
): AssistantResult {
    if (!tool.validate(args)) return AssistantResult("rejected", "Invalid tool arguments.")
    if (!granted()) return AssistantResult("rejected", "The current access level does not permit this tool.")
    return try {
        withTimeoutOrNull(tool.timeoutMs) { action() }
            ?: AssistantResult("unknown", "Timed out; inspect actual state before retrying.")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        AssistantResult("failed", "The local operation failed. No outcome was verified.")
    }
}

internal suspend fun assistantLocalTool(
    context: Context, host: VoiceProjectRoute, name: String, args: JSONObject, thai: Boolean, originalRequest: String,
    operationId: String = "",
    settingsScope: AssistantExecutionScope? = null,
    canContinue: () -> Boolean = { false },
): AssistantResult {
    fun ok(payload: Any) = AssistantResult("succeeded", payload)
    fun reject(text: String) = AssistantResult("rejected", text)
    fun safe(text: String, n: Int = 200) = assistantSafeText(text).take(n)
    val project = args.optString("project_id")
    if (name.startsWith("settings_")) {
        if (settingsScope?.scope != AssistantScope.GLOBAL_ASSISTANT ||
            settingsScope.owner !in setOf(GLOBAL_TEXT, GLOBAL_CALL) || !canContinue())
            return reject("Settings require a live, authorized Global Assistant session.")
        AssistantSettings.execute(context, host, name, args, operationId, settingsScope.owner, canContinue)?.let { return it }
    }
    AssistantDirectProjectTools.execute(host, name, args, settingsScope, canContinue)?.let { return it }
    AssistantUtilityTools.execute(name, args)?.let { return it }
    DeviceCapabilityTools.execute(context, name, args)?.let { return it }
    AssistantMcpEvidence.execute(context, name, args)?.let { return it }
    val workspaceMode = when (name) {
        "project_list_files" -> "list"
        "project_get_file_metadata" -> "metadata"
        "project_search_code" -> "search_code"
        "project_find_symbol" -> "find_symbol"
        "project_get_file_outline" -> "get_file_outline"
        "project_get_dependencies" -> "dependencies"
        "project_get_git_history" -> "git_history"
        "project_get_git_status" -> "git_status"
        "project_get_diff" -> "git_diff"
        else -> null
    }
    if (workspaceMode != null) {
        val offset = args.optString("offset", "0").toIntOrNull()?.takeIf { it in 0..500 }
            ?: return reject("Invalid workspace offset.")
        val limit = args.optString("limit", "12").toIntOrNull()?.takeIf { it in 1..40 }
            ?: return reject("Invalid workspace page size.")
        return host.inspectWorkspace(project, workspaceMode, args.getString("path"), args.optString("query"),
            offset, limit)?.let {
                AssistantResult(if (it.optBoolean("available", true)) "observed" else "unknown", it)
            } ?: reject("Cannot verify this workspace, path, object format or stable file revision.")
    }
    return when (name) {
        "project_list" -> {
            val query = args.optString("query").trim()
            val allProjects = findAssistantProjects(host.projects(), query)
            val offset = args.optString("offset", "0").toIntOrNull()?.coerceIn(0, allProjects.size)
                ?: return reject("Invalid offset.")
            ok(JSONObject().put("count", allProjects.size)
                .put("ambiguous", query.isNotBlank() && allProjects.size > 1)
                .put("results", JSONArray(allProjects.drop(offset).take(20).map {
                    JSONObject().put("id", it.id).put("name", safe(it.name)).put("kind", it.kind)
                        .put("github_repo", it.repository?.let { value -> safe(value) })
                        .put("workspace", it.workspaceRef)
                })).apply { if (offset + 20 < allProjects.size) put("next_offset", offset + 20) })
        }
        "project_get_details" -> host.projectDetails(project)?.let(::ok) ?: reject("Project not found.")
        "project_watch_task" -> host.projectStatus(project)?.let(::ok) ?: reject("Project not found.")
        "project_read_source" -> {
            val start = args.optString("start_line", "1").toIntOrNull()?.takeIf { it in 1..15_000 } ?: return reject("Invalid start line.")
            val count = args.optString("line_count", "40").toIntOrNull()?.takeIf { it in 1..80 } ?: return reject("Invalid line count.")
            host.projectExcerpt(project, args.getString("path"), start, count)?.let(::ok)
                ?: reject("Unavailable or excluded file. No source read was disclosed.")
        }
        "project_tool_diagnostics" -> {
            val limit = args.optString("limit", "12").toIntOrNull()?.takeIf { it in 1..18 }
                ?: return reject("Invalid receipt limit.")
            fun optional(name: String) = args.optString(name).ifBlank { null }
            val offset = args.optString("offset", "0").toIntOrNull() ?: return reject("Invalid offset.")
            val after = optional("from_millis")?.let { it.toLongOrNull() ?: return reject("Invalid start time.") }
            val before = optional("to_millis")?.let { it.toLongOrNull() ?: return reject("Invalid end time.") }
            val all = args.optString("all_saved", "false").toBooleanStrictOrNull() ?: return reject("Invalid older history option.")
            val filter = AssistantRunEvidence.Filter(offset, optional("tool"), optional("outcome"), optional("category"),
                after, before, optional("run_id"), all, optional("file_path"))
            if (!filter.valid()) return reject("Invalid receipt filter.")
            host.projectToolDiagnostics(project, args.getString("chat_id"), limit, filter)?.let(::ok)
                ?: reject("No exact authorized chat was found.")
        }
        "project_read_history" -> {
            val limit = args.optString("limit", "4").toIntOrNull()?.takeIf { it in 1..8 } ?: return reject("Invalid row count.")
            host.projectHistory(project, args.getString("chat_id"), limit)?.let(::ok) ?: reject("Exact authorized chat not found.")
        }
        "project_resume_task" -> {
            if (operationId.isBlank()) return reject("No authorized resume operation ID.")
            when (val admission = host.resumeGlobalProject(project, args.getString("chat_id"), args.getString("task_id"), operationId)) {
                is VoiceAdmission.Queued -> AssistantResult("queued", JSONObject().put("task_id", admission.taskId)
                    .put("state", "waiting_to_resume"))
                is VoiceAdmission.Posted -> AssistantResult("observed", JSONObject().put("task_id", admission.userId)
                    .put("state", if (admission.running) "running" else "accepted"))
                else -> reject("The original checkpoint is unavailable or its provider, workspace, or chat changed. Nothing started.")
            }
        }
        "project_request_stop" -> {
            val chat = args.getString("chat_id")
            if (host.stopObservedRun(project, chat, args.getString("run_id"))) AssistantResult("observed", "A stop was requested. Check status before calling it stopped.")
            else reject("No matching running task in this chat.")
        }
        "project_cancel_queued" -> if (host.cancelQueuedProject(project, args.getString("chat_id"), args.getString("task_id")))
            AssistantResult("observed", "The exact queued item was cancelled before admission.")
        else reject("No such queued task remains in that chat.")
        "settings_optimize" -> {
            val activity = context.getSystemService(android.app.ActivityManager::class.java)
            val memory = android.app.ActivityManager.MemoryInfo().also(activity::getMemoryInfo)
            val power = context.getSystemService(android.os.PowerManager::class.java)
            val battery = context.getSystemService(android.os.BatteryManager::class.java)
            val lowMemory = activity.isLowRamDevice || memory.lowMemory || memory.totalMem <= 4L * 1024 * 1024 * 1024
            val batteryPercent = battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val savePower = power.isPowerSaveMode
            ok(JSONObject()
                .put("ram_total_mib", memory.totalMem / 1048576)
                .put("ram_available_mib", memory.availMem / 1048576)
                .put("storage_available_mib", android.os.StatFs(context.filesDir.path).availableBytes / 1048576)
                .apply { if (batteryPercent in 0..100) put("battery_percent", batteryPercent) }
                .put("battery_saver", savePower)
                .put("recommended_parallel_workers", if (lowMemory || savePower) 1 else 2)
                .put("recommend_cloud_build_if_configured", lowMemory || savePower)
                .put("recommended_auto_compact", true)
                .put("note", "Recommendation only. No setting, model, context cap or permissions were changed."))
        }
        "device_info" -> ok(safe(host.appAction(AssistantAppCommand.DeviceInfo, thai), 2400))
        "skills_list" -> ok(safe(host.appAction(AssistantAppCommand.ListSkills, thai), 2400))
        "skills_search" -> ok(com.orqen.harness.runtime.AssistantSkillLifecycle.search(args.optString("query")))
        "skills_verify" -> com.orqen.harness.runtime.AssistantSkillLifecycle.verify(context, args.getString("name"))
            ?.let { AssistantResult("observed", it) } ?: reject("The exact installed app-wide skill is unavailable or cannot be verified.")
        "skills_install_status" -> com.orqen.harness.runtime.AssistantSkillLifecycle.installStatus(context, args.getString("name"))
            ?.let { AssistantResult("observed", it) } ?: reject("No matching app-wide installer receipt.")
        "skills_uninstall" -> com.orqen.harness.runtime.AssistantSkillLifecycle.uninstall(context, args.getString("name"), args.getString("revision"))
            ?.let(::ok) ?: reject("The installed skill changed or removal could not be verified.")
        "skills_update" -> com.orqen.harness.runtime.AssistantSkillLifecycle.update(context, args.getString("name"), args.getString("revision"))
            ?.let { AssistantResult("queued", it) } ?: reject("No eligible reviewed pinned update for this exact installed revision.")
        "skills_inspect" -> ok(safe(host.appAction(AssistantAppCommand.InspectSkill(args.getString("name")), thai), 2400))
        "skills_install" -> if (settingsScope?.scope == AssistantScope.GLOBAL_ASSISTANT &&
            VoiceAgentAccess.read(context) == VoiceAgentAccess.FULL && canContinue()) {
            com.orqen.harness.runtime.AssistantSkillLifecycle.installFeatured(context, args.getString("name")) {
                VoiceAgentAccess.read(context) == VoiceAgentAccess.FULL
            }?.let { AssistantResult(if (it.optString("state") == "already_installed") "observed" else "queued", it) }
                ?: reject("No eligible featured skill. Use skills_search for exact names.")
        } else AssistantResult("review_required", safe(host.appAction(AssistantAppCommand.InstallSkill(args.getString("name")), thai), 1200))
        "skills_set_enabled" -> {
            val enabled = args.optString("enabled").toBooleanStrictOrNull() ?: return reject("Use true or false.")
            com.orqen.harness.runtime.AssistantSkillLifecycle.setEnabled(context, args.getString("name"), enabled)
                ?.let(::ok) ?: reject("No installed skill with this exact name, or the change could not be verified.")
        }
        "mcp_list" -> ok(safe(host.appAction(AssistantAppCommand.ListMcp, thai), 2400))
        "mcp_configure" -> AssistantResult("review_required", safe(host.appAction(AssistantAppCommand.ConfigureMcp(args.getString("name")), thai), 1200))
        "mcp_test" -> AssistantResult("observed", safe(host.appAction(AssistantAppCommand.TestMcp(args.getString("name")), thai), 1200))
        "browser_read_public" -> {
            val reader = com.orqen.harness.browser.PublicWebReader
            val target = reader.target(args.getString("url"), null)
                ?: return reject("Not a supported public URL.")
            if (!reader.authorizes(originalRequest, target)) return reject("The user did not provide this exact URL in the current turn.")
            val result = reader.read(target)
            AssistantResult(if (result.ok) "observed" else "failed", JSONObject()
                .put("url", target.toString()).put("untrusted_page_data", safe(result.output, 5200)))
        }
        else -> reject("Unavailable tool.")
    }
}
