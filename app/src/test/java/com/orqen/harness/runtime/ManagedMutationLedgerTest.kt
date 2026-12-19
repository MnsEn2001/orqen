package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect
import com.orqen.harness.data.CheckpointStatus
import com.orqen.harness.data.ResumeCheckpointStore
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.ProviderKind
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.json.JSONArray
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Assert.*
import org.junit.Test

class ManagedMutationLedgerTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun interruptionAfterWriteDoesNotRepeatEffectOrTrustUnexpectedFile() {
        val backing = mutableMapOf<String, String>()
        fun checkpoint() = ResumeCheckpointStore(backing::get, { key, value -> backing[key] = value })
        val task = "p/c/task"
        val first = ManagedMutationLedger(checkpoint(), task, "first")
        val effect = CheckpointFileEffect("Main.kt", "before-sha", "after-sha")
        assertNotNull(first.reserve("call", "edit_file", effect))
        assertNull(first.reserve("call", "edit_file", effect))
        // Fake lost process after a commit point with three possible on-disk outcomes.
        val next = ManagedMutationLedger(checkpoint(), task, "next")
        assertFalse(next.reconcile("Main.kt") { "unknown-sha" })
        assertEquals(CheckpointStatus.UNCERTAIN, checkpoint().load(task).single().status)
        assertTrue(next.reconcile("Main.kt") { "after-sha" })
        assertEquals(CheckpointStatus.COMPLETED, checkpoint().load(task).single().status)
    }
    @Test fun managedWriteDoesNotOverwriteAFileWhosePreviousOutcomeCannotBeVerified() = runBlocking {
        val root = tmp.newFolder()
        val file = root.resolve("example.txt").apply { writeText("owner changed text after interruption") }
        val data = mutableMapOf<String, String>()
        val store = ResumeCheckpointStore(data::get, { key, value -> data[key] = value })
        val key = "p/c/task"
        val previous = ManagedMutationLedger(store, key, "old")
        previous.reserve("first", "write_file", CheckpointFileEffect(file.name, "old-sha", "new-sha"))
        val toolCall = JSONObject().put("id", "retry").put("function", JSONObject()
            .put("name", "write_file").put("arguments", JSONObject()
                .put("path", file.name).put("content", "different content").put("reason", "Targeted cleanup").toString()))
        val reply = JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
            JSONObject().put("tool_calls", JSONArray().put(toolCall)))))
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "test")
        val session = ManagedDshSession({ _, _, _, _, _, _ -> reply },
            { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val current = ManagedMutationLedger(store, key, "new")
        val result = runCatching {
            session.run("p", "new", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fake", "Write", { false }, { _, _ -> "" }, mutationLedger = current) { event ->
                if (event is com.orqen.harness.model.RuntimeEvent.ToolRequested)
                    session.respond(event.request, allowed = true)
            }
        }
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("ORQEN_MANAGED_SIDE_EFFECT_REVIEW"))
        assertEquals("owner changed text after interruption", file.readText())
        assertEquals(CheckpointStatus.UNCERTAIN, store.load(key).single().status)
    }

}
