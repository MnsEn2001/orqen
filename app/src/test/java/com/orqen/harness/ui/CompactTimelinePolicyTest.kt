package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import org.junit.Assert.*
import org.junit.Test

class CompactTimelinePolicyTest {
    @Test fun failureAndUnknownAreNotSuccess() {
        assertEquals(ActivityUiStatus.FAILED, ActivityItem("verify_godot completed", "parse error",
            executionSucceeded = false).timelineStatus(false))
        assertEquals(ActivityUiStatus.SUCCEEDED, ActivityItem("Edit completed", "file",
            executionSucceeded = true).timelineStatus(false))
        assertEquals(ActivityUiStatus.RECORDED, ActivityItem("Tool completed", "unreported outcome").timelineStatus(false))
        assertEquals(ActivityUiStatus.RUNNING, ActivityItem("Running Read", "file", isComplete = false).timelineStatus(true))
        assertEquals(ActivityUiStatus.APPROVAL, ActivityItem("Waiting for approval", "", isComplete = false).timelineStatus(true))
    }

    @Test fun savedCollapseIdsAreScopedToChatAndRunSegment() {
        val run = activityMessageId("session-1", 1200, 2)!!
        assertEquals(run, activityMessageId("session-1", 1200, 2))
        assertNotEquals(run, activityMessageId("session-1", 1200, 3))
        assertNotEquals(run, activityMessageId("session-1", 1201, 2))
        assertNotEquals(run, activityMessageId("session-2", 1200, 2))
        assertNotEquals(ActivityTimelineExpansion.key("p/a", run), ActivityTimelineExpansion.key("p/b", run))
        assertNull(activityMessageId(null, 1200, 2))
    }

    @Test fun catalogsStayBoundToTheProviderAndEndpoint() {
        val base = ProviderProfile(ProviderKind.CUSTOM, "https://example.com/v1", "a", customProfileId = "one")
        val agent = AgentKind.DEEPSEEK_HARNESS
        val stable = composerCatalogKey(base, agent)
        assertEquals(stable, composerCatalogKey(base.copy(model = "b"), agent))
        assertNotEquals(stable, composerCatalogKey(base.copy(customProfileId = "two"), agent))
        assertNotEquals(stable, composerCatalogKey(base.copy(baseUrl = "https://another.example/v1"), agent))
        assertNotEquals(stable, composerCatalogKey(base, AgentKind.CLAUDE_CODE))
        assertFalse(stable.contains("example"))
    }
}
