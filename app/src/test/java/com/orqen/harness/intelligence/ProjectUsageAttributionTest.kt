package com.orqen.harness.intelligence

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Test

class ProjectUsageAttributionTest {
    @Test fun localProfileReferenceSurvivesRoundtripAndLegacyDataRemainsUnknown() {
        val a = ApiRequestTelemetry(1, provider = "Apexie", model = "gpt-6.2-astra", providerSelectionId = "CUSTOM@profile-a")
        val b = ApiRequestTelemetry(1, provider = "Apexie", model = "gpt-6.2-astra", providerSelectionId = "CUSTOM@profile-b")
        assertEquals("CUSTOM@profile-a", ApiRequestTelemetry.fromJson(a.toJson()).providerSelectionId)
        assertEquals("CUSTOM@profile-b", ApiRequestTelemetry.fromJson(b.toJson()).providerSelectionId)
        assertEquals("", ApiRequestTelemetry.fromJson(JSONObject()).providerSelectionId)
        assertNull(a.actualCostUsd)
    }

    @Test fun transportConfigIsNotAProfileIdentifier() {
        assertEquals("", safeTelemetryProviderId("https://api.example.org/v1"))
        assertEquals("", safeTelemetryProviderId("Authorization: bearer redacted"))
        assertFalse(ApiRequestTelemetry(1).toJson().has("providerSelectionId"))
    }
    @Test fun parallelTurnKeepsImplicitNativeUsageOnPrimaryAndDoesNotFabricateRequests() {
        val store = SessionTelemetryStore()
        store.beginTurn("a/chat", "Apexie", "model-a", nowMillis = 1)
        store.beginTurn("b/chat", "DeepSeek", "model-b", nowMillis = 1, makeActive = false)
        store.recordApiRequest(inputTokens = 11)
        store.recordApiRequest(sessionKey = "b/chat", inputTokens = 26, providerSelectionId = "DEEPSEEK")
        val a = store.completeTurn("a/chat", "", "", 0, estimateMissing = false)!!
        val b = store.completeTurn("b/chat", "", "", 0, estimateMissing = false)!!
        assertEquals(11L, a.inputTokens)
        assertEquals(26L, b.inputTokens)
        assertEquals("DEEPSEEK", b.requests.single().providerSelectionId)
        assertNull(b.actualCostUsd)
        store.beginTurn("b/chat", "DeepSeek", "model-b", makeActive = false)
        assertNull(store.completeTurn("b/chat", "", "", 0, estimateMissing = false))
    }
}
