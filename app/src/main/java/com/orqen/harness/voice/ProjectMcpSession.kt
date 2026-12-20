package com.orqen.harness.voice

import android.content.Context
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.intelligence.ContextIntelligence
import com.orqen.harness.model.AgentKind
import com.orqen.harness.runtime.ManagedMcpServer
import com.orqen.harness.runtime.ManagedMcpServers
import com.orqen.harness.runtime.McpRemoteChecks
import com.orqen.harness.runtime.remoteCheckKey
import java.io.File
import java.net.URI
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The owner selects exact current projects per server configuration. Imported MCP JSON never grants this. */
internal class ProjectMcpGrants(context: Context, private val registry: ManagedMcpServers = ManagedMcpServers(context)) {
    private val app = context.applicationContext
    private val settings = app.getSharedPreferences("project_mcp_grants", Context.MODE_PRIVATE)

    fun projects(server: ManagedMcpServer): Set<String> =
        grantKey(server)?.let { settings.getStringSet(it, emptySet()).orEmpty().toSet() }.orEmpty()

    fun save(expected: ManagedMcpServer, projectIds: Set<String>): Boolean = synchronized(lock) {
        val key = grantKey(expected) ?: return false
        val current = registry.list().singleOrNull { it.name == expected.name } ?: return false
        if (grantKey(current) != key || !current.enabled ||
            !AppPreferences(app).loadProjects().map { it.id }.toSet().containsAll(projectIds)) return false
        // Retire past revisions of this server so toggling between configurations cannot retain multiple grants.
        val prefix = "server:${expected.name}:"
        val edit = settings.edit()
        settings.all.keys.filter { it.startsWith(prefix) }.forEach(edit::remove)
        edit.putStringSet(key, projectIds.toSet()).commit()
    }

    companion object {
        private val lock = Any()
        fun grantKey(server: ManagedMcpServer): String? {
            val key = remoteCheckKey(server) ?: return null
            val protocol = runCatching { URI(server.config.optString("url").ifBlank { server.config.optString("serverUrl") }).scheme }
                .getOrNull()
            if (protocol != "https") return null
            val identity = ContextIntelligence.hash(listOf(key.fingerprint,
                server.agents.sortedBy { it.name }.joinToString(",") { it.name },
                server.allowClaudeTools.toString()).joinToString(":"))
            return "server:${server.name}:$identity"
        }

        fun eligible(server: ManagedMcpServer, agent: AgentKind): Boolean =
            server.enabled && grantKey(server) != null && agent in server.agents &&
                (agent != AgentKind.CLAUDE_CODE || server.allowClaudeTools)
    }
}

/** Frozen initial inventory plus live revocation, tied to the registered canonical project workspace. */
internal class ProjectMcpSession private constructor(
    private val app: Context,
    private val projectId: String,
    val projectName: String,
    private val workspace: AssistantWorkspaceBinding,
    private val agent: AgentKind,
    private val initiallyGranted: Set<String>,
    private val maximumAtOpen: Boolean,
    private val registry: ManagedMcpServers,
) {
    private val attempts = linkedSetOf<String>()

    private fun current(): List<ManagedMcpServer> {
        if (binding(app, projectId)?.second != workspace) return emptyList()
        val grants = ProjectMcpGrants(app)
        return registry.list().filter {
            ProjectMcpGrants.eligible(it, agent) && ProjectMcpGrants.grantKey(it) in initiallyGranted &&
                (projectId in grants.projects(it) || maximumAtOpen && maximumSelected())
        }
    }

    suspend fun discover(args: JSONObject): AssistantResult = withContext(Dispatchers.IO) {
        if (!catalog.validate(args)) return@withContext AssistantResult("rejected", "Invalid MCP list arguments.")
        val offset = args.optString("offset", "0").toIntOrNull()?.takeIf { it in 0..500 }
            ?: return@withContext AssistantResult("rejected", "Invalid MCP page.")
        val name = args.optString("name")
        val rows = current().filter { name.isBlank() || it.name == name }
        val items = rows.drop(if (name.isBlank()) offset else 0).take(12).map { server ->
            val state = remoteCheckKey(server)?.let { McpRemoteChecks.states.value[it] }
            AssistantMcpEvidence.payload(server, state, name.isNotBlank(), if (name.isBlank()) 0 else offset)
        }
        AssistantResult("observed", JSONObject().put("servers", JSONArray(items))
            .put("next_offset", (offset + items.size).takeIf { name.isBlank() && it < rows.size })
            .put("hint", "Enabled compatible servers allowed by the project grant or explicit maximum access. Test the connection in MCP Settings if the catalogue is unavailable."))
    }

    suspend fun bind(args: JSONObject): AssistantMcpInvocation.Review? = withContext(Dispatchers.IO) {
        val server = current().singleOrNull { it.name == args.optString("name") } ?: return@withContext null
        AssistantMcpInvocation.review(server, remoteCheckKey(server)?.let { McpRemoteChecks.states.value[it] }, agent, args)
    }

    // One run must not replay an uncertain call simply because the model proposes it again.
    fun reserve(review: AssistantMcpInvocation.Review): Boolean = synchronized(attempts) {
        if (attempts.size >= if (maximumSelected()) 12 else 4) return false
        attempts.add(ContextIntelligence.hash(review.server.name + "\n" + review.name + "\n" + review.arguments))
    }

    fun maximumSelected(): Boolean = com.orqen.harness.data.AgentSettingsStore(AppPreferences(app))
        .explicitlyAllowsMaximumProjectAutomation(projectId)

    suspend fun invoke(review: AssistantMcpInvocation.Review, stillAllowed: () -> Boolean = { true }): AssistantResult =
        AssistantMcpInvocation.invoke(app, review) {
            stillAllowed() && current().any { com.orqen.harness.runtime.sameReviewedRemoteMcp(it, review.server) }
        }

    companion object {
        val catalog = AssistantTool("project_mcp_list",
            "List compatible HTTPS MCP servers authorized for this project, including enabled servers in explicit maximum access. Pass an exact server name to list checked tool names. No network call or credentials.",
            AssistantRisk.READ, listOf(AssistantField("name", "Exact server name (omit to list servers).", 32, true),
                AssistantField("offset", "Page offset as decimal text.", 3, true)))

        fun open(context: Context, projectId: String, workspace: Path, agent: AgentKind,
            registry: ManagedMcpServers = ManagedMcpServers(context)): ProjectMcpSession? {
            val app = context.applicationContext
            val (label, pin) = binding(app, projectId) ?: return null
            if (pin.root != workspace) return null
            val grants = ProjectMcpGrants(app)
            val maximum = com.orqen.harness.data.AgentSettingsStore(AppPreferences(app)).explicitlyAllowsMaximumProjectAutomation(projectId)
            val available = registry.list().filter {
                ProjectMcpGrants.eligible(it, agent) && (maximum || projectId in grants.projects(it))
            }.mapNotNull { ProjectMcpGrants.grantKey(it) }.toSet()
            if (available.isEmpty()) return null
            return ProjectMcpSession(app, projectId, label, pin, agent, available, maximum, registry)
        }

        private fun binding(app: Context, projectId: String): Pair<String, AssistantWorkspaceBinding>? {
            val project = AppPreferences(app).loadProjects().singleOrNull { it.id == projectId } ?: return null
            val root = File(app.filesDir.canonicalFile, "workspaces")
            return AssistantWorkspaceBinding.capture(root, project.id, project.rootPath)?.let {
                assistantSafeText(project.name).take(120) to it
            }
        }
    }
}
