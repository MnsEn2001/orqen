package com.orqen.harness.intelligence

import com.orqen.harness.model.CustomProviderProfile
import org.junit.Assert.*
import org.junit.Test

class CustomModelPricingTest {
    @Test fun ratesAreScopedAndNeverPresentedAsActualCost() {
        val profile = CustomProviderProfile(name = "Apexie", baseUrl = "https://api.apexie.online/v1",
            model = "gpt-6.2-astra", protocol = "openai-completions")
        val key = CustomModelPricing.key(profile.provider())
        assertNotNull(key)
        assertNotEquals(key, CustomModelPricing.key(profile.copy(model = "another").provider()))
        assertNotEquals(key, CustomModelPricing.key(profile.copy(baseUrl = "https://other.example/v1").provider()))
        assertNotEquals(key, CustomModelPricing.key(CustomProviderProfile(name = "Other", baseUrl = profile.baseUrl,
            model = profile.model, protocol = profile.protocol).provider()))
        val prices = CustomModelPricing.parse(listOf("5", "10", "1", "8"))!!
        val usage = TurnTelemetry("turn", inputTokens = 900, outputTokens = 100, cacheReadTokens = 100,
            reasoningTokens = 30, dataSource = UsageDataSource.PROVIDER_REPORTED)
        assertEquals(.0056, prices.estimate(usage, true)!!, .0000001)
        assertNull(prices.estimate(usage, false))
        assertNull(prices.estimate(usage.copy(dataSource = UsageDataSource.LOCAL_ESTIMATE), true))
        assertNull(usage.actualCostUsd)
        assertNull(CustomModelPricing.parse(listOf("NaN", "10", "1", "8")))
    }
}
