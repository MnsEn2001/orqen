package com.orqen.harness.voice

import com.orqen.harness.intelligence.ContextIntelligence
import com.orqen.harness.runtime.ManagedDshRoute
import com.orqen.harness.model.providerProtocolForAgent
import com.orqen.harness.model.selectionId
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import org.json.JSONObject

internal enum class AssistantScope { GLOBAL_ASSISTANT, PROJECT_ASSISTANT }

/** Local-only identity. No absolute path or account secret goes to the model. */
internal data class AssistantWorkspaceBinding(val root: Path, val fingerprint: String) {
    companion object {
        fun capture(
            workspaces: File, projectId: String, rootPath: String, fallbackDirectoryKey: ((Path) -> String?)? = null,
        ): AssistantWorkspaceBinding? = runCatching {
            require(projectId.matches(Regex("[A-Za-z0-9_-]{1,120}")))
            val home = workspaces.absoluteFile.toPath().normalize()
            require(home.toRealPath() == home)
            val parts = rootPath.takeIf(String::isNotBlank)?.split('/').orEmpty()
            require(parts.size <= 32 && parts.all {
                it.isNotBlank() && it !in setOf(".", "..") && !it.startsWith('.') &&
                    it.none { c -> c == '\\' || c == ':' || c.isISOControl() }
            })
            var folder = home
            val identities = ArrayList<String>()
            for (part in listOf(projectId) + parts) {
                folder = folder.resolve(part)
                require(!Files.isSymbolicLink(folder))
                val attrs = Files.readAttributes(folder, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                require(attrs.isDirectory)
                identities += attrs.fileKey()?.toString() ?: if (fallbackDirectoryKey == null) attrs.creationTime().toString()
                    else checkNotNull(fallbackDirectoryKey(folder))
            }
            require(folder.startsWith(home.resolve(projectId)) && folder.toRealPath() == folder)
            AssistantWorkspaceBinding(folder, ContextIntelligence.hash(folder.toString() + "\n" + identities.joinToString("\n")))
        }.getOrNull()
    }
}

internal data class AssistantExecutionScope(
    val scope: AssistantScope,
    val callId: String,
    val owner: VoiceChatOwner,
    val providerIdentity: String,
    val workspace: AssistantWorkspaceBinding?,
) {
    fun live(call: VoiceCallStart, host: VoiceProjectRoute): Boolean =
        call.id == callId && call.owner == owner &&
            host.target(owner, "")?.let(::assistantProviderIdentity) == providerIdentity &&
            (scope == AssistantScope.GLOBAL_ASSISTANT || host.workspaceBinding(owner) == workspace)

    fun allowsTool(name: String): Boolean =
        if (scope == AssistantScope.GLOBAL_ASSISTANT) name != ProjectMcpSession.catalog.name else name in projectTools || name in AssistantUtilityTools.names || name in AssistantDirectProjectTools.names

    fun authorizes(name: String, args: JSONObject): Boolean {
        if (!allowsTool(name)) return false
        if (scope == AssistantScope.GLOBAL_ASSISTANT) return true
        if (args.has("project_id") && (args.opt("project_id") as? String) != owner.projectId) return false
        if (args.has("chat_id") && (args.opt("chat_id") as? String) != owner.chatId) return false
        return true
    }

    companion object {
        private val projectTools = setOf(
            "project_get_details", "project_watch_task", "project_read_source", "project_tool_diagnostics",
            "project_read_history", "project_start_task", "project_request_stop", "browser_diagnostics",
            "browser_read_public", "project_list_files", "project_get_file_metadata", "project_search_code",
            "project_find_symbol", "project_get_file_outline",
            "project_mcp_list", "mcp_call_tool",
            "project_get_dependencies", "project_get_git_history", "project_get_git_status", "project_get_diff",
        )

        fun capture(call: VoiceCallStart, target: VoiceChatTarget, host: VoiceProjectRoute): AssistantExecutionScope? {
            if (call.owner != target.owner || call.id.isBlank()) return null
            val identity = assistantProviderIdentity(target) ?: return null
            val global = call.owner == GLOBAL_CALL || call.owner == GLOBAL_TEXT
            val workspace = if (global) null else host.workspaceBinding(call.owner) ?: return null
            return AssistantExecutionScope(
                if (global) AssistantScope.GLOBAL_ASSISTANT else AssistantScope.PROJECT_ASSISTANT,
                call.id, call.owner, identity, workspace,
            )
        }
    }
}

internal fun assistantProviderIdentity(target: VoiceChatTarget): String? {
    if (globalAccountRoute(target.profile, target.agent)) {
        if (target.profile.model.isBlank()) return null
        return ContextIntelligence.hash(listOf("account-managed", target.profile.selectionId,
            target.agent.name, target.profile.model).joinToString("\u0000"))
    }
    val route = ManagedDshRoute.from(target.profile) ?: return null
    val actual = providerProtocolForAgent(target.profile, target.agent)
    val url = runCatching { java.net.URI(route.baseUrl) }.getOrNull() ?: return null
    if (url.rawUserInfo != null || url.rawQuery != null || url.rawFragment != null || url.host.isNullOrBlank()) return null
    return ContextIntelligence.hash(listOf(target.profile.kind.name, target.profile.customProfileId.orEmpty(),
        route.baseUrl.trimEnd('/'), route.protocol.name, route.model, target.agent.name, actual.name).joinToString("\u0000"))
}

/** Project summaries cannot accidentally expose another chat's active work or associated history. */
internal fun scopeProjectResult(name: String, scope: AssistantExecutionScope, result: AssistantResult): AssistantResult {
    if (scope.scope != AssistantScope.PROJECT_ASSISTANT || name != "project_get_details") return result
    val row = result.payload as? JSONObject ?: return result
    return result.copy(payload = JSONObject().put("id", row.optString("id")).put("name", row.optString("name"))
        .put("description", row.optString("description")).put("type", row.optString("type"))
        .put("chat_id", scope.owner.chatId))
}
