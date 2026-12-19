package com.orqen.harness.data

import org.junit.Assert.*
import org.junit.Test

class AutomaticMemoryTest {
    private val json = """{"kind":"DECISION","title":"UI controls","situation":"The chat action buttons needed a consistent shape.","action":"Use rounded square controls for the Android chat composer.","outcome":"The styling decision was recorded; its rendering has not been checked."}"""

    @Test fun streamHidesMarkerRegardlessOfEverySplitPosition() {
        val raw = "สรุปผลการทดสอบ\n${AutomaticMemory.MARKER}$json"
        for (split in 0..raw.length) {
            val stream = AutomaticMemoryStream()
            val visible = stream.push(raw.take(split)) + stream.push(raw.drop(split))
            assertEquals("สรุปผลการทดสอบ\n", visible)
            assertEquals("" to json, stream.finish())
        }
    }

    @Test fun ordinaryTextAndIncompleteMarkerAreNotSilentlyLost() {
        val stream = AutomaticMemoryStream()
        assertEquals("An example ${AutomaticMemory.MARKER} inline", stream.push("An example ${AutomaticMemory.MARKER} inline"))
        assertEquals("\n", stream.push("\n[orqen_"))
        assertEquals("[orqen_" to null, stream.finish())
        assertEquals("other chat", stream.push("other chat"))
    }

    @Test fun savesOnlyAllowedPlainNotesAsPrivateInProject() {
        val note = requireNotNull(AutomaticMemory.note(json, "project-one"))
        assertEquals(MemoryKind.DECISION, note.kind)
        assertEquals(MemoryOrigin.AI, note.origin)
        assertEquals(CentralMemoryPolicy.hash("project-one"), note.scope)
        assertFalse(note.allowAi)
        assertEquals(MemoryVerification.REPORTED, note.analysis?.verification)
        assertTrue(note.analysis?.outcome?.contains("not been checked") == true)
        assertNull(AutomaticMemory.note(json.replace("DECISION", "FEELING"), "project-one"))
        assertNull(AutomaticMemory.note(json.replace("rounded square controls", "password=ABC123"), "project-one"))
        assertNull(AutomaticMemory.note(json.replace("rounded square controls", "info@example.com"), "project-one"))
        assertNull(AutomaticMemory.note(json.dropLast(1) + ",\"allowAi\":true}", "project-one"))
        assertNull(AutomaticMemory.note("$json\n$json", "project-one"))
    }

    @Test fun rejectsRawUserQuotesLegacySnippetsAndClaimsOfVerification() {
        assertNull(AutomaticMemory.note(json, "p", "Use rounded square controls for the Android chat composer."))
        assertNull(AutomaticMemory.note(json.replace("The styling decision was recorded; its rendering has not been checked.", "Use rounded square controls for the Android chat composer."), "p"))
        assertNull(AutomaticMemory.note("""{"kind":"DECISION","title":"UI controls","details":"This was copied from the user."}""", "p"))
        assertNull(AutomaticMemory.note(json.dropLast(1) + ",\"verification\":\"VERIFIED_CHECK\"}", "p"))
    }

    @Test fun directReplyRemovesMetadataBeforeItCanReachHistory() {
        val (visible, payload) = AutomaticMemory.split("เสร็จแล้ว\n${AutomaticMemory.MARKER}$json")
        assertEquals("เสร็จแล้ว", visible)
        assertEquals(json, payload)
    }
}
