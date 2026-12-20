package com.orqen.harness.runtime

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedNodeCheckTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun fixture(): File = tmp.newFolder().apply {
        resolve("package.json").writeText("""{"private":true}""")
        resolve("apps/api/test").mkdirs()
        resolve("apps/api/package.json").writeText("""{"private":true}""")
        resolve("apps/api/tsconfig.json").writeText("{}")
        resolve("apps/api/test/auth.unit.test.ts").writeText("// trusted test fixture")
        resolve("node_modules/typescript/bin").mkdirs()
        resolve("node_modules/typescript/bin/tsc").writeText("// compiler fixture")
        resolve("node_modules/.pnpm/vitest-fixture/node_modules/vitest").mkdirs()
        resolve("node_modules/.pnpm/vitest-fixture/node_modules/vitest/vitest.mjs").writeText("// runner fixture")
        Files.createSymbolicLink(resolve("node_modules/vitest").toPath(),
            resolve("node_modules/.pnpm/vitest-fixture/node_modules/vitest").toPath())
    }
    private val typecheck = """{"check":"typecheck","package_path":"apps/api"}"""
    private val unit = """{"check":"unit_test","package_path":"apps/api","test_file":"test/auth.unit.test.ts"}"""

    @Test fun exactNodeCommandsUseTheSelectedPackageAndTheLocalDependencyStore() {
        val root = fixture().toPath()
        val tsc = ManagedNodeCheck.prepare(root, typecheck)
        val vitest = ManagedNodeCheck.prepare(root, unit)
        assertEquals("/workspace/apps/api", tsc.guestCwd)
        assertEquals(listOf("/usr/local/bin/node", "/workspace/node_modules/typescript/bin/tsc",
            "--noEmit", "--pretty", "false", "--project", "tsconfig.json"), tsc.args)
        assertEquals("/workspace/node_modules/.pnpm/vitest-fixture/node_modules/vitest/vitest.mjs", vitest.args[1])
        assertEquals("./test/auth.unit.test.ts", vitest.args.last())
        assertFalse(ManagedNodeCheck.environment.keys.any { it.contains("TOKEN") || it.contains("DATABASE") })
        assertEquals("Vitest: apps/api/test/auth.unit.test.ts", vitest.title)
    }

    @Test fun disallowsExtraArgumentsOutsideTargetsAndDeploymentOrDatabaseSuites() {
        val root = fixture().toPath()
        for (args in listOf(
            typecheck.replace("apps/api", "../other"),
            typecheck.replace("apps/api", "apps/api; echo bad"),
            typecheck.replace("typecheck", "deploy"),
            typecheck.dropLast(1) + ""","argv":["cmd"]}""",
            unit.replace("auth.unit", "identity.integration"),
            unit.replace("auth.unit", "identity.e2e"),
        )) assertTrue(args, runCatching { ManagedNodeCheck.prepare(root, args) }.exceptionOrNull() is ManagedNodeCheck.Unavailable)
    }

    @Test fun rejectsExternalDependencyAndLinkedTestEvenIfFilenameLooksValid() {
        val root = fixture()
        val source = root.resolve("apps/api/test/auth.unit.test.ts").toPath()
        val outside = tmp.newFile().toPath()
        Files.delete(source)
        Files.createSymbolicLink(source, outside)
        assertEquals("linked_project_path", (runCatching { ManagedNodeCheck.prepare(root.toPath(), unit) }
            .exceptionOrNull() as ManagedNodeCheck.Unavailable).code)
        val entry = root.resolve("node_modules/typescript/bin/tsc").toPath()
        Files.delete(entry); Files.createSymbolicLink(entry, outside)
        assertEquals("dependency_outside_project", (runCatching { ManagedNodeCheck.prepare(root.toPath(), typecheck) }
            .exceptionOrNull() as ManagedNodeCheck.Unavailable).code)
    }

    @Test fun changedManifestConfigurationTestOrRunnerInvalidatesApproval() {
        for (path in listOf("apps/api/package.json", "apps/api/test/auth.unit.test.ts", "apps/api/vitest.config.mts",
            "node_modules/.pnpm/vitest-fixture/node_modules/vitest/vitest.mjs")) {
            val root = fixture()
            val plan = ManagedNodeCheck.prepare(root.toPath(), unit)
            assertTrue(ManagedNodeCheck.stillMatches(plan, unit))
            root.resolve(path).writeText("changed")
            assertFalse(path, ManagedNodeCheck.stillMatches(plan, unit))
        }
    }

    @Test fun receiptReportsOnlyExitAndBoundedDiagnosticsAndNeverPassesNoTests() {
        val plan = ManagedNodeCheck.prepare(fixture().toPath(), unit)
        val summary = ManagedNodeCheck.diagnosticsFor(plan,
            "DATABASE_URL=private-fixture\n ✓ test/auth.unit.test.ts (2 tests)\n Test Files  1 passed (1)\n Tests  2 passed (2)\nsource.ts(1,1): error TS2322: private detail")
        assertEquals(listOf("Test Files: 1 passed", "Tests: 2 passed", "TS2322 source.ts:1:1", "Verified file: test/auth.unit.test.ts"), summary)
        assertTrue(ManagedNodeCheck.outcome(plan, 0, summary).passed)
        assertFalse(ManagedNodeCheck.outcome(plan, 0, summary.dropLast(1)).passed)
        assertFalse(ManagedNodeCheck.outcome(plan, 0, listOf("Tests: 0 passed")).passed)
        assertFalse(ManagedNodeCheck.outcome(plan, 1, summary).passed)
        assertEquals(1, JSONObject(ManagedNodeCheck.outcome(plan, 1, summary).wire(plan)).getInt("exit_code"))
        assertFalse(ManagedNodeCheck.outcome(plan, 1, summary).wire(plan).contains("private"))
    }

    @Test fun exactJournalStepNeedsItsOwnCurrentEvidence() {
        val local = tmp.newFolder()
        val title = "Typecheck: apps/api"
        val journal = ManagedWorkJournal(local, "project", "chat", "task", "Typecheck the API and report.")
        assertTrue(journal.recordPlan(listOf(title, "Summarize the result"), emptySet()))
        assertTrue(journal.update(1, "start", ""))
        assertFalse(journal.update(1, "done", "model says passed"))
        assertFalse(journal.observeNodeCheck("Typecheck: apps/web"))
        assertTrue(journal.observeNodeCheck(title))
        journal.observe("edit_file", "apps/api/example.ts", succeeded = true, changed = true, output = "Updated")
        assertFalse(journal.update(1, "done", "old evidence"))
        assertTrue(journal.observeNodeCheck(title))
        assertTrue(journal.update(1, "done", "observed exit code 0"))
        assertTrue(journal.isCompleted(1))
    }

    private suspend fun dispatch(approve: Boolean, mutate: Boolean = false,
        replaceRoot: Boolean = false, lane: WorkspaceBuildLane = WorkspaceBuildLane.WEBSITE, fileOnly: Boolean = false): Pair<Int, List<RuntimeEvent>> {
        val root = fixture()
        val events = mutableListOf<RuntimeEvent>()
        var exchange = 0
        var launched = 0
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val session = ManagedDshSession({ _, _, _, _, schemas, _ ->
            if (exchange == 0) {
                val names = (0 until schemas.length()).map { schemas.getJSONObject(it).getJSONObject("function").getString("name") }
                assertEquals(!fileOnly && lane == WorkspaceBuildLane.WEBSITE, ManagedNodeCheck.TOOL in names)
            }
            val message = if (exchange++ == 0) JSONObject().put("tool_calls", JSONArray().put(
                JSONObject().put("id", "fixture-check").put("function", JSONObject()
                    .put("name", ManagedNodeCheck.TOOL).put("arguments", typecheck))))
            else JSONObject().put("content", "The workspace check is reported separately.")
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> },
            maximumStillAllowed = { true }, liveFilePermission = { PermissionMode.FULL_ACCESS })
        session.run("fixture", "session", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_ACCESS, "fixture", "Run the workspace TypeScript check.", { false },
            { _, _ -> error("No syntax fallback") }, workflowLane = lane,
            scopedWorkspaceValid = if (fileOnly) ({ true }) else null, nodeCheck = { _, approved ->
                assertTrue(approved()); launched++
                ManagedNodeCheck.Result("passed", 0)
            }) {
            events += it
            if (it is RuntimeEvent.ToolRequested) {
                assertFalse(it.request.canRememberForProject)
                if (mutate) root.resolve("apps/api/tsconfig.json").writeText("""{"changed":true}""")
                if (replaceRoot) {
                    Files.move(root.toPath(), root.resolveSibling(root.name + "-original").toPath())
                    val replacement = fixture()
                    Files.move(replacement.toPath(), root.toPath())
                }
                assertTrue(session.respond(it.request, approve))
            }
        }
        return launched to events
    }

    @Test fun managedChatRequiresOneTimeConsentEvenWithFullAccess() = runBlocking {
        val denied = dispatch(false)
        assertEquals(0, denied.first)
        assertTrue(denied.second.any { it is RuntimeEvent.ToolRequested })
        assertTrue(denied.second.any { it is RuntimeEvent.ToolRejected })
        val allowed = dispatch(true)
        assertEquals(1, allowed.first)
        assertTrue(allowed.second.any { it is RuntimeEvent.ToolCompleted && it.succeeded == true })
    }

    @Test fun staleApprovalAndUnsupportedLanesCannotStartTheRunner() = runBlocking {
        for (stale in listOf(dispatch(true, mutate = true), dispatch(true, replaceRoot = true))) {
            assertEquals(0, stale.first)
            assertTrue(stale.second.any { it is RuntimeEvent.ToolRequested })
        }
        for (outcome in listOf(dispatch(true, lane = WorkspaceBuildLane.ANDROID),
            dispatch(true, lane = WorkspaceBuildLane.GAME), dispatch(true, fileOnly = true))) {
            assertEquals(0, outcome.first)
            assertFalse(outcome.second.any { it is RuntimeEvent.ToolRequested })
        }
    }
}
