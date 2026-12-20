package com.orqen.harness.voice

import com.orqen.harness.data.AppPreferences
import com.orqen.harness.data.ApiKeyVault
import javax.crypto.spec.SecretKeySpec
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import com.orqen.harness.runtime.ManagedDshRoute
import com.orqen.harness.runtime.ManagedDshSession
import com.orqen.harness.runtime.ManagedMcpServer
import com.orqen.harness.runtime.ManagedMcpServers
import com.orqen.harness.runtime.PermissionMode
import com.orqen.harness.runtime.PermissionPolicy
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.orqen.harness.OrqenApplication::class)
class ProjectMcpSessionTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val registry get() = ManagedMcpServers(app, ApiKeyVault(app, SecretKeySpec(ByteArray(32) { 8 }, "AES")))
    private fun open(id: String, workspace: java.nio.file.Path, agent: AgentKind) =
        ProjectMcpSession.open(app, id, workspace, agent, registry)
    private val agent = AgentKind.DEEPSEEK_HARNESS
    private val first = Project(id = "project-a", name = "A", description = "", language = "Kotlin")
    private val second = Project(id = "project-b", name = "B", description = "", language = "Kotlin")
    private val server = ManagedMcpServer("lookup", JSONObject().put("type", "http")
        .put("url", "https://example.invalid/mcp"), setOf(agent))
    private fun root(id: String) = File(app.filesDir.canonicalFile, "workspaces/$id").apply { mkdirs() }.toPath()
    private fun fixture() {
        AppPreferences(app).saveProjects(listOf(first, second))
        root(first.id)
        root(second.id)
        registry.put(listOf(server))
    }

    @Test fun grantsBindExactProjectRootAndAgentAndCanBeRevoked() = runBlocking {
        fixture()
        val grants = ProjectMcpGrants(app, registry)
        assertFalse(grants.save(server, setOf("not-registered")))
        assertTrue(grants.save(server, setOf(first.id)))
        val scoped = requireNotNull(open(first.id, root(first.id), agent))
        assertNull(open(first.id, root(second.id), agent))
        assertNull(open(second.id, root(second.id), agent))
        assertNull(open(first.id, root(first.id), AgentKind.ANTIGRAVITY))
        assertTrue(scoped.discover(JSONObject()).wire().contains("lookup"))
        assertTrue(grants.save(server, emptySet()))
        assertFalse(scoped.discover(JSONObject()).wire().contains("\"name\":\"lookup\""))
        assertNull(open(first.id, root(first.id), agent))
    }

    @Test fun maximumDoesNotGrantAnotherProjectsMcpAndRevocationStillApplies() = runBlocking {
        fixture()
        val settings = com.orqen.harness.data.AgentSettingsStore(AppPreferences(app))
        settings.setProjectPermissionMode(first.id, PermissionMode.FULL_ACCESS)
        settings.setProjectPermissionMode(second.id, PermissionMode.FULL_ACCESS)
        assertNull(open(first.id, root(first.id), agent))
        val grants = ProjectMcpGrants(app, registry)
        assertTrue(grants.save(server, setOf(first.id)))
        val scoped = requireNotNull(open(first.id, root(first.id), agent))
        assertTrue(scoped.discover(JSONObject()).wire().contains("lookup"))
        assertNull(open(second.id, root(second.id), agent))
        settings.setProjectPermissionMode(first.id, PermissionMode.CONFIRM_RISKY)
        assertTrue(scoped.discover(JSONObject()).wire().contains("lookup"))
        assertTrue(grants.save(server, setOf(second.id)))
        assertFalse(scoped.discover(JSONObject()).wire().contains("lookup"))
        assertNull(open(first.id, root(first.id), agent))
        assertNotNull(open(second.id, root(second.id), agent))
    }

    @Test fun changedEndpointCannotInheritAnEarlierProjectGrant() {
        fixture()
        val grants = ProjectMcpGrants(app, registry)
        assertTrue(grants.save(server, setOf(first.id, second.id)))
        val replacement = server.copy(config = JSONObject().put("url", "https://elsewhere.invalid/mcp"))
        registry.put(listOf(replacement), replacing = server.name)
        assertNull(open(first.id, root(first.id), agent))
        assertNull(open(second.id, root(second.id), agent))
        val executable = server.copy(config = JSONObject().put("command", "node"))
        assertNull(ProjectMcpGrants.grantKey(executable))
    }

    @Test fun realManagedCatalogueListsOnlySharedServersAndRefusesUncheckedInvocations() = runBlocking {
        fixture()
        assertTrue(ProjectMcpGrants(app, registry).save(server, setOf(first.id)))
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val route = requireNotNull(ManagedDshRoute.from(profile))
        val scope = requireNotNull(open(first.id, root(first.id), agent))
        var exchange = 0
        val session = ManagedDshSession({ _, _, _, messages, tools, _ ->
            assertTrue(tools.toString().contains("project_mcp_list"))
            val reply = JSONObject().put("role", "assistant")
            if (exchange < 2) {
                if (exchange == 1) assertTrue(messages.toString().contains("lookup"))
                val name = if (exchange == 0) "project_mcp_list" else "mcp_call_tool"
                val args = if (exchange == 0) "{}" else """{"name":"lookup","tool":"get","arguments":"{}"}"""
                reply.put("tool_calls", JSONArray().put(JSONObject().put("id", "mcp-$exchange")
                    .put("function", JSONObject().put("name", name).put("arguments", args))))
            } else {
                assertTrue(messages.toString().contains("No matching enabled, checked MCP tool"))
                reply.put("content", "Connection needs a check.")
            }
            exchange++
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", reply)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run(first.id, "session", root(first.id), profile, route, PermissionMode.FULL_ACCESS, "fixture",
            "Find a shared MCP server for this project", { false }, { _, _ -> "" }, projectMcp = scope) {
            assertFalse(it is RuntimeEvent.ToolRequested)
        }
        assertEquals(3, exchange)
    }
}
