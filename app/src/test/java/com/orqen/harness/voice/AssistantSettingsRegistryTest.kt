package com.orqen.harness.voice

import org.robolectric.RuntimeEnvironment
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AssistantSettingsRegistryTest {
    private class Host : VoiceProjectRoute {
        val values = mutableMapOf("primary_color" to "default", "theme" to "dark",
            "speech_rate" to "1.0", "app_language" to "system", "context_preset" to "custom",
            "provider_token" to "must-not-disclose")
        private val revisions = mutableMapOf<String, Long>()
        fun userSet(key: String, value: String) {
            values[key] = value
            revisions[key] = settingRevision(key) + 1
        }
        var failedKey: String? = null
        override fun setting(key: String) = values[key]
        override fun settingRevision(key: String) = revisions[key] ?: 0L
        override fun saveSetting(key: String, value: String): Boolean {
            if (key == failedKey) return true // deliberately pretend success, never change repository
            userSet(key, value)
            return true
        }
        override fun projects() = emptyList<AssistantProject>()
        override fun summary(projectId: String) = null
        override fun activate(projectId: String) = null
        override fun target(owner: VoiceChatOwner, utterance: String) = null
        override fun submit(target: VoiceChatTarget, utterance: String, imageNotes: String?) = VoiceAdmission.Rejected
        override fun stopProjectWork(projectId: String, chatId: String?) = false
        override fun report(owner: VoiceChatOwner, text: String) = false
        override fun watch(owner: VoiceChatOwner, userId: String) = kotlinx.coroutines.flow.emptyFlow<VoiceWorkStatus>()
    }

    private val context get() = RuntimeEnvironment.getApplication()
    private fun args(key: String, value: String? = null) = JSONObject().put("key", key).apply {
        if (value != null) put("value", value)
    }
    private fun scope(owner: VoiceChatOwner) = AssistantExecutionScope(
        if (owner == GLOBAL_CALL || owner == GLOBAL_TEXT) AssistantScope.GLOBAL_ASSISTANT else AssistantScope.PROJECT_ASSISTANT,
        "test", owner, "route", null)
    private suspend fun use(host: Host, name: String, args: JSONObject, operation: Char = 'a',
                            owner: VoiceChatOwner = GLOBAL_CALL, granted: Boolean = true) =
        assistantLocalTool(context, host, name, args, true, "user explicitly requested operation",
            operation.toString().repeat(32), scope(owner), { granted })

    @Test fun searchIsScopedAndExposesOnlyRealBoundNonSecretSettings() = runBlocking {
        val host = Host()
        val found = use(host, "settings_search", JSONObject().put("query", "เปลี่ยนสีแอปเป็นสีฟ้าหน่อย"))
        assertTrue(found.wire().contains("primary_color"))
        assertFalse(found.wire().contains("background_color"))
        assertFalse(use(host, "settings_get", args("provider_token")).wire().contains("must-not-disclose"))
        val project = VoiceChatOwner("p", "c")
        assertFalse(AssistantCatalog.schema(VoiceAgentAccess.FULL, scope(project)).toString().contains("settings_update"))
        assertEquals("rejected", use(host, "settings_update", args("theme", "light"), owner = project).status)
        assertEquals("rejected", use(host, "settings_update", args("theme", "light"), granted = false).status)
        assertEquals("rejected", use(host, "settings_update", args("app_language", "th")).status)
        assertEquals("system", host.values["app_language"])
        assertEquals("rejected", use(host, "settings_restore_default", args("context_preset")).status)
        assertEquals("custom", host.values["context_preset"])
    }

    @Test fun batchSharesRealReceiptsAcrossTextAndVoiceAndUndoChecksCurrentState() = runBlocking {
        val host = Host()
        val batch = JSONObject().put("changes", JSONArray().put(args("primary_color", "สีม่วงเข้ม"))
            .put(args("speech_rate", "0.8")).toString())
        assertEquals("succeeded", use(host, "settings_update_batch", batch, owner = GLOBAL_TEXT).status)
        assertEquals("#4C1D95", host.values["primary_color"])
        assertEquals("0.8", host.values["speech_rate"])
        val proof = use(host, "settings_verify", args("primary_color", "#4c1d95"))
        assertTrue((proof.payload as JSONObject).getBoolean("matches"))
        val audit = use(host, "settings_history", args("primary_color"))
        assertTrue(audit.wire().contains("main-text"))
        val undo = args("primary_color").put("operation_id", "a".repeat(32))
        assertEquals("succeeded", use(host, "settings_undo", undo, 'b').status)
        assertEquals("default", host.values["primary_color"])
        host.userSet("primary_color", "#111111")
        host.userSet("primary_color", "default")
        assertEquals("rejected", use(host, "settings_undo",
            args("primary_color").put("operation_id", "b".repeat(32)), 'c').status)
        assertEquals("default", host.values["primary_color"])
    }

    @Test fun fullAccessDoesNotReapproveLowRiskColorBatchButStillReviewsBudgetOrUntrustedData() {
        val batch = requireNotNull(AssistantCatalog.find("settings_update_batch"))
        fun changes(second: JSONObject) = JSONObject().put("changes", JSONArray()
            .put(args("primary_color", "#2A6FD6")).put(second).toString())
        val colors = changes(args("accent_color", "#4FA3E3"))
        assertTrue(batch.validate(colors))
        assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.FULL, batch, colors, false))
        assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.TRUSTED, batch, colors, false))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.ASK, batch, colors, false))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, batch, colors, true))
        assertFalse(AssistantCatalog.permitted(VoiceAgentAccess.READ_ONLY, batch.risk))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, batch,
            changes(args("context_preset", "auto")), false))
    }

    @Test fun batchValidatesBeforeWritesAndNeverTreatsUnverifiedRepositoryAsSuccess() = runBlocking {
        val host = Host()
        fun batch(second: JSONObject) = JSONObject().put("changes", JSONArray()
            .put(args("primary_color", "blue")).put(second).toString())
        assertEquals("rejected", use(host, "settings_update_batch", batch(args("speech_rate", "9"))).status)
        assertEquals("default", host.values["primary_color"])
        host.failedKey = "speech_rate"
        val partial = use(host, "settings_update_batch", batch(args("speech_rate", "0.8")))
        assertEquals("partial", partial.status)
        assertTrue(partial.wire().contains("not_verified"))
        assertEquals("1.0", host.values["speech_rate"])
        assertFalse(use(host, "settings_history", args("speech_rate")).wire().contains("0.8"))
    }
}
