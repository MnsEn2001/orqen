package com.orqen.harness.runtime

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedMaximumFileAndInstallTest {
    @get:Rule val folder = TemporaryFolder()
    private data class Work(val file: java.io.File, val previous: String, val updated: String, val recovery: ProjectFileRecovery)
    private fun workspace(): Work {
        val work = folder.newFolder()
        val file = work.resolve("velnox").apply { mkdir() }.resolve("package.json")
        val previous = """{"name":"velnox","scripts":{"check":"node --check index.mjs"}}"""
        val updated = """{"name":"velnox","scripts":{"test":"node --test","check":"tsc --noEmit"}}"""
        file.writeText(previous)
        return Work(file, previous, updated, ProjectFileRecovery(folder.newFolder().toPath(), work.toPath()))
    }
    private fun call(name: String, args: JSONObject) = JSONObject().put("id", "fixture-$name")
        .put("function", JSONObject().put("name", name).put("arguments", args.toString()))
    private fun update(data: Work) = call("write_file", JSONObject().put("path", "velnox/package.json")
        .put("content", data.updated).put("reason", "Update explicit root development checks"))
    private fun install(value: String) = call("install_runtime_tool", JSONObject().put("component", value).put("reason", "Check required JavaScript tooling"))
    private fun result(call: JSONObject?) = JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
        if (call == null) JSONObject().put("content", "Reported the observed tool result.") else
            JSONObject().put("tool_calls", JSONArray().put(call)))))
    private suspend fun execute(work: Work, tool: JSONObject, starting: PermissionMode,
        selected: () -> PermissionMode = { starting }, backUp: Boolean = true, scoped: Boolean = false,
        installs: Map<String, suspend (suspend (RuntimeEvent) -> Unit) -> String> = emptyMap(),
        onEvent: (RuntimeEvent) -> Unit = {},
    ): List<RuntimeEvent> {
        val events = mutableListOf<RuntimeEvent>()
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var first = true
        val agent = ManagedDshSession({ _, _, _, _, _, _ -> if (!first) result(null) else {
            first = false
            result(tool)
        } }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> },
            liveFilePermission = { selected() }, maximumStillAllowed = { selected() == PermissionMode.FULL_ACCESS })
        agent.run("fixture", "session", work.file.parentFile.parentFile.toPath(), profile, ManagedDshRoute.from(profile)!!,
            starting, "fixture", "Perform the requested project operation.", { false }, { _, _ -> "not used" },
            recovery = work.recovery.takeIf { backUp }, scopedWorkspaceValid = if (scoped) ({ true }) else null,
            additionalRuntimeTools = installs) {
            events += it
            onEvent(it)
            if (it is RuntimeEvent.ToolRequested) agent.respond(it.request, false)
        }
        return events
    }

    @Test fun explicitMaximumReplacesPackageJsonAndRestoresOriginalWithoutPrompt() = runBlocking {
        val w = workspace()
        val result = execute(w, update(w), PermissionMode.FULL_ACCESS)
        assertFalse(result.any { it is RuntimeEvent.ToolRequested })
        assertEquals(w.updated, w.file.readText())
        val original = w.recovery.restore(w.recovery.entries().single().id)!!
        assertEquals(w.previous, w.file.parentFile.parentFile.resolve(original).readText())
    }

    @Test fun lowerPermissionStillPromptsForManifestReplacement() = runBlocking {
        val w = workspace()
        val result = execute(w, update(w), PermissionMode.FULL_AUTO)
        assertTrue(result.any { it is RuntimeEvent.ToolRequested })
        assertEquals(w.previous, w.file.readText())
    }

    @Test fun maximumDoesNotWriteIfRecoveryIsUnavailable() = runBlocking {
        val w = workspace()
        val result = execute(w, update(w), PermissionMode.FULL_ACCESS, backUp = false)
        assertFalse(result.any { it is RuntimeEvent.ToolRequested })
        assertEquals(w.previous, w.file.readText())
    }

    @Test fun grantingMaximumDuringRunUsesItForNextFileOperation() = runBlocking {
        val w = workspace()
        val result = execute(w, update(w), PermissionMode.FULL_AUTO, selected = { PermissionMode.FULL_ACCESS })
        assertFalse(result.any { it is RuntimeEvent.ToolRequested })
        assertEquals(w.updated, w.file.readText())
    }

    @Test fun revokingBeforeWriteKeepsOriginal() = runBlocking {
        val w = workspace()
        var selected = PermissionMode.FULL_ACCESS
        execute(w, update(w), PermissionMode.FULL_ACCESS, selected = { selected },
            onEvent = { if (it is RuntimeEvent.ToolStarted) selected = PermissionMode.FULL_AUTO })
        assertEquals(w.previous, w.file.readText())
    }

    @Test fun maximumDoesNotTurnProtectedFilesIntoOrdinaryEdits() = runBlocking {
        val w = workspace()
        val secret = w.file.parentFile.resolve(".env").apply { writeText("fixture-only") }
        val workflow = w.file.parentFile.resolve(".github/workflows/ci.yml")
        val reason = "Attempt a protected metadata change"
        val args = JSONObject().put("reason", reason).put("content", "changed")
        execute(w, call("write_file", args.put("path", "velnox/.env")), PermissionMode.FULL_ACCESS)
        execute(w, call("write_file", args.put("path", "velnox/.github/workflows/ci.yml")), PermissionMode.FULL_ACCESS)
        assertEquals("fixture-only", secret.readText())
        assertFalse(workflow.exists())
    }

    @Test fun fixedInstallerRespectsExplicitMaximumAndLowerModeConfirmation() = runBlocking {
        var installed = 0
        val plans: Map<String, suspend (suspend (RuntimeEvent) -> Unit) -> String> =
            mapOf("nodejs" to { installed++; "Node version verified by fixture" })
        val max = execute(workspace(), install("nodejs"), PermissionMode.FULL_ACCESS, scoped = true, installs = plans)
        assertFalse(max.any { it is RuntimeEvent.ToolRequested })
        assertEquals(1, installed)
        val less = execute(workspace(), install("nodejs"), PermissionMode.FULL_AUTO, installs = plans)
        assertTrue(less.any { it is RuntimeEvent.ToolRequested })
        assertEquals(1, installed)
        execute(workspace(), install("https://invalid.example/setup.sh"), PermissionMode.FULL_ACCESS, installs = plans)
        assertEquals(1, installed)
    }
}
