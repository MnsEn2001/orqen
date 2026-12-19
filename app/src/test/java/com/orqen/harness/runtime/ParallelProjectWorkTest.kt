package com.orqen.harness.runtime

import com.orqen.harness.model.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.atomic.AtomicInteger

class ParallelProjectWorkTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun recommendsConfiguredAlternativeBeforeSharedProvider() {
        val open = ProviderProfile(ProviderKind.LLM_ROUTER)
        val api = ProviderProfile(ProviderKind.ANTHROPIC)
        assertTrue(ParallelProjectPolicy.sharesProvider(ProviderKind.CLAUDE, api.kind))
        assertFalse(ParallelProjectPolicy.sharesProvider(ProviderKind.CLAUDE, open.kind))
        assertEquals(listOf(open, api), ParallelProjectPolicy.order(ProviderKind.CLAUDE, listOf(api, open)))
        assertFalse(ParallelProjectPolicy.sharesProvider(null, api.kind))
    }

    @Test fun rejectsOverlappingCanonicalWorkspaces() {
        val first = folder.newFolder("first").canonicalFile.toPath()
        val second = folder.newFolder("second").canonicalFile.toPath()
        assertTrue(ParallelProjectPolicy.isolatedWorkspaces(first, second))
        assertFalse(ParallelProjectPolicy.isolatedWorkspaces(first, first))
        assertFalse(ParallelProjectPolicy.isolatedWorkspaces(first, first.resolve("nested")))
        assertFalse(ParallelProjectPolicy.isolatedWorkspaces(first.resolve("nested"), first))
    }

    @Test fun realManagedSessionsOverlapAndWriteOnlyTheirOwnProject() = runBlocking {
        val first = folder.newFolder("game")
        val second = folder.newFolder("site")
        val ready = AtomicInteger()
        val bothEnteredProvider = CompletableDeferred<Unit>()

        fun reply(message: JSONObject) = JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        suspend fun run(name: String, root: java.io.File, kind: ProviderKind, model: String): String {
            var calls = 0
            var answer = ""
            val profile = ProviderProfile(kind, model = model)
            val managed = ManagedDshSession({ selected, route, key, _, _, session ->
                assertEquals(kind, selected.kind)
                assertEquals(model, route.model)
                assertEquals("key-$name", key)
                assertEquals("run-$name", session)
                if (calls++ == 0) {
                    if (ready.incrementAndGet() == 2) bothEnteredProvider.complete(Unit)
                    bothEnteredProvider.await()
                    val args = JSONObject().put("path", "result.txt").put("content", name)
                    reply(JSONObject().put("tool_calls", JSONArray().put(JSONObject()
                        .put("id", "write-$name").put("type", "function").put("function", JSONObject()
                            .put("name", "write_file").put("arguments", args.toString())))))
                } else reply(JSONObject().put("content", "$name finished"))
            }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
            managed.run(name, "run-$name", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "key-$name", "Write result.txt.", { false }, { _, _ -> "" }) {
                if (it is RuntimeEvent.AssistantDelta) answer += it.text
            }
            return answer
        }
        withTimeout(5_000) {
            val game = async { run("game", first, ProviderKind.DEEPSEEK, "game-model") }
            val site = async { run("store", second, ProviderKind.LLM_ROUTER, "site-model") }
            assertEquals("game finished", game.await())
            assertEquals("store finished", site.await())
        }
        assertEquals(2, ready.get())
        assertEquals("game", first.resolve("result.txt").readText())
        assertEquals("store", second.resolve("result.txt").readText())
        assertTrue(runCatching {
            ManagedProjectTools(first.toPath()).prepare("read_file", JSONObject().put("path", "../site/result.txt"))
        }.isFailure)
    }

    @Test fun voiceContinuationRequiresSettledFileLedger() {
        val file = com.orqen.harness.data.ResumeCheckpoint(
            operation = com.orqen.harness.data.CheckpointOperation.FILE_EDIT,
            status = com.orqen.harness.data.CheckpointStatus.COMPLETED, summary = "",
            fileEffect = com.orqen.harness.data.CheckpointFileEffect("src/file.kt", "before", "after"),
        )
        assertTrue(settledGlobalVoiceLedger(listOf(file)))
        assertFalse(settledGlobalVoiceLedger(listOf(file.copy(fileEffect = null))))
        assertFalse(settledGlobalVoiceLedger(listOf(file.copy(status = com.orqen.harness.data.CheckpointStatus.UNCERTAIN))))
        assertFalse(settledGlobalVoiceLedger(listOf(file.copy(status = com.orqen.harness.data.CheckpointStatus.RUNNING))))
        assertFalse(settledGlobalVoiceLedger(listOf(file.copy(operation = com.orqen.harness.data.CheckpointOperation.CLOUD_BUILD))))
    }
}
