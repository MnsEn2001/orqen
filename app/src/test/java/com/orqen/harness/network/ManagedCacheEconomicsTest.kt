package com.orqen.harness.network

import com.orqen.harness.intelligence.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ManagedCacheEconomicsTest {
    @Test fun observedWarmCacheMakesSmallSoftCompactionLessAttractive() {
        val sample = ManagedCacheEconomics.Sample(40_000, 30_000, 1)
        assertTrue(ManagedCacheEconomics.useful(40_000, 28_000, null, null))
        assertFalse(ManagedCacheEconomics.useful(40_000, 28_000, sample, CustomModelPricing(10.0, 5.0, 1.0, 10.0)))
        assertTrue(ManagedCacheEconomics.useful(40_000, 28_000, sample, CustomModelPricing(10.0, 5.0, 10.0, 10.0)))
        assertNull(sample.reusable(300_000_000_000))
    }

    @Test fun softBudgetKeepsHeadroomForLargeTasksAndNeverMovesHardLimit() {
        val limits = EffectiveContextLimits(100_000, 100_000, 8_000, 8_000, true, 85, false, ContextSettingsScope.GLOBAL)
        val small = JSONArray((0 until 14).map { JSONObject().put("role", "user").put("content", "quick check") })
        val broad = JSONArray(small.toString()).put(JSONObject().put("role", "user").put("content", "deep ".repeat(500)))
        assertEquals(62_000L, ManagedCacheEconomics.target(limits, 8_000, small))
        assertEquals(77_000L, ManagedCacheEconomics.target(limits, 8_000, broad))
        assertEquals(100_000L, limits.effectiveWindowTokens)
    }
}
