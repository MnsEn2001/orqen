package com.orqen.harness.browser

import org.junit.Assert.*
import org.junit.Test

class AssistantBrowserStructureTest {
    @Test fun boundedFixedSchemaReturnsCounts() {
        val result = AssistantBrowserStructure.decode("[12,false,2,1,0,1,3,0,1]")!!
        assertEquals(12, result.getInt("elements_sampled"))
        assertEquals(3, result.getInt("fields"))
        assertFalse(result.getBoolean("sample_capped"))
        assertEquals(9, result.length())
        assertTrue(AssistantBrowserStructure.decode("[2000,true,0,0,0,0,0,0,0]")!!.getBoolean("sample_capped"))
    }

    @Test fun rejectsPageStringsAndMalformedRendererResponses() {
        listOf(
            "[12,false,2,1,0,1,\"secret\",0,1]",
            "[12,false,2,1,0,1,3,0,1,\"extra\"]",
            "[12,false,13,1,0,1,3,0,1]",
            "[12,false,12,1,0,1,3,0,1]",
            "[12,true,2,1,0,1,3,0,1]",
            "[2001,true,2,1,0,1,3,0,1]",
            "null",
        ).forEach { assertNull(AssistantBrowserStructure.decode(it)) }
    }
}
