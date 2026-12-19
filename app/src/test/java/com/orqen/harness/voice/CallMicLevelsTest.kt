package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class CallMicLevelsTest {
    @Test fun measuredLevelsAreBoundedAndSmoothed() {
        assertEquals(0f, normalizedRms(-30f))
        assertEquals(1f, normalizedRms(30f))
        assertEquals(0f, normalizedRms(Float.NaN))
        assertTrue(smoothCallLevel(0f, 1f) > .4f)
        assertTrue(smoothCallLevel(1f, 0f) > .5f)
    }

    @Test fun meterThrottlesAndRejectsClearFromOtherCall() {
        CallMicLevels.clear("meter-test")
        CallMicLevels.sample("meter-test", 9f, 1_000)
        val earlier = CallMicLevels.levels.value!!
        assertTrue(earlier.level > 0)
        CallMicLevels.sample("meter-test", 11f, 1_010)
        assertEquals(earlier, CallMicLevels.levels.value)
        CallMicLevels.sample("meter-test", -9f, 1_300)
        assertEquals(0f, CallMicLevels.levels.value!!.level)
        CallMicLevels.clear("other")
        assertEquals("meter-test", CallMicLevels.levels.value!!.sessionId)
        CallMicLevels.clear("meter-test")
        assertNull(CallMicLevels.levels.value)
    }
}
