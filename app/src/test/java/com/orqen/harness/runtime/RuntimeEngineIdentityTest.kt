package com.orqen.harness.runtime

import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeEngineIdentityTest {
    @Test fun legacySelectionIdDoesNotLabelBuiltInRuntimeAsUpstreamDsh() {
        val restored = AgentKind.fromStored("deepseek-harness")
        assertEquals(AgentKind.DEEPSEEK_HARNESS, restored)
        assertTrue(RuntimeEngineIdentity.isBuiltIn(restored))
        assertEquals("Orqen Harness", RuntimeEngineIdentity.label(restored))
        assertEquals("DeepSeek Harness", restored.title)
        assertEquals("DeepSeek", ProviderKind.DEEPSEEK.title)
    }

    @Test fun distinctExternalRuntimeNamesAreRetained() {
        assertFalse(RuntimeEngineIdentity.isBuiltIn(AgentKind.CLAUDE_CODE))
        assertEquals("Claude Code", RuntimeEngineIdentity.label(AgentKind.CLAUDE_CODE))
        assertFalse(RuntimeEngineIdentity.isBuiltIn(AgentKind.ANTIGRAVITY))
        assertEquals("Antigravity CLI", RuntimeEngineIdentity.label(AgentKind.ANTIGRAVITY))
    }
}
