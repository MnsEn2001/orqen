package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class GlobalAssistantTest {
    private class Host : GlobalAssistantHost {
        val a = AssistantProject("game", "Kyzer Pixel", "", "GAME")
        val b = AssistantProject("app", "Orqen", "", "ANDROID")
        var ordered = listOf(a, b)
        override fun projects() = ordered
        override fun summary(projectId: String) = "Summary $projectId"
        override fun activate(projectId: String) = VoiceChatOwner(projectId, "work")
    }

    @Test fun spokenNumberKeepsTheOriginalProjectAfterRecencyChanges() {
        val host = Host()
        val session = GlobalAssistantSession()
        assertTrue((session.resolve("ช่วยลิสต์รายการโปรเจกต์", host, true, false) as GlobalDecision.Text).message.contains("1. Kyzer Pixel"))
        host.ordered = host.ordered.reversed()
        session.resolve("เข้าโปรเจกต์ที่หนึ่ง", host, true, true)
        assertEquals("game", session.selected)
        session.resolve("เลือกโปรเจกต์ Orqen", host, true, false)
        assertEquals("game", session.selected)
        assertFalse(session.resolve("แก้สีปุ่มในโปรเจกต์ที่สอง", host, true, true) is GlobalDecision.Work)
        assertEquals(GlobalDecision.Text("Summary game"), session.resolve("สรุปโปรเจกต์ที่หนึ่งให้ฟัง", host, true, false))
        assertEquals(GlobalDecision.Work("game", "แก้สีปุ่ม"),
            session.resolve("แก้สีปุ่ม", host, true, true))
    }

    @Test fun unmatchedDuplicateOrDeletedSelectionDoesNotDispatch() {
        val host = Host()
        val session = GlobalAssistantSession()
        assertFalse(session.resolve("เลือกโปรเจกต์ที่หนึ่ง", host, true, false) is GlobalDecision.Work)
        assertNull(session.selected)
        session.resolve("เลือกโปรเจกต์ Orqen", host, true, true)
        assertFalse(session.resolve("ช่วยแก้สีปุ่ม", host, true, false) is GlobalDecision.Work)
        host.ordered = listOf(host.a)
        assertFalse(session.resolve("ช่วยแก้สีปุ่ม", host, true, true) is GlobalDecision.Work)
        host.ordered = listOf(host.a, host.a.copy(id = "duplicate"))
        session.reselect(null)
        session.resolve("เลือกโปรเจกต์ Kyzer Pixel", host, true, true)
        assertNull(session.selected)
    }
}
