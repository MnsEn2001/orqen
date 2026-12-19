package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class AssistantControlRoutingTest {
    private val host = object : GlobalAssistantHost {
        override fun projects() = listOf(
            AssistantProject("stable-game", "Kyzer Pixel", "", "GAME"),
            AssistantProject("stable-app", "Orqen", "", "ANDROID"),
        )
        override fun summary(projectId: String): String? = null
        override fun activate(projectId: String): VoiceChatOwner? = null
    }

    @Test fun explicitCommandsHaveSeparateReadAndWriteCapabilities() {
        assertEquals(AssistantAppCommand.DeviceInfo, assistantAppCommand("ช่วยเช็กสเปกเครื่อง"))
        assertEquals(AssistantAppCommand.CallHistory, assistantAppCommand("ตรวจประวัติการโทร"))
        assertEquals(AssistantAppCommand.InspectSkill("Frontend Design"), assistantAppCommand("ตรวจสอบสกิล Frontend Design"))
        assertEquals(AssistantAppCommand.SetTheme("DARK"), assistantAppCommand("เปลี่ยนธีมเป็นมืด"))
        assertNull(assistantAppCommand("อย่าเปลี่ยนธีมเป็นมืด"))
        assertEquals(AssistantAppCommand.ListMcp, assistantAppCommand("ตรวจสอบ MCP"))
        val run = assistantAppCommand("ทดสอบการเชื่อมต่อ MCP GitHub")!!
        assertEquals(AssistantAppCommand.TestMcp("GitHub"), run)
        assertTrue(run.changesOrNavigates)
        assertFalse(AssistantAppCommand.DeviceInfo.changesOrNavigates)
    }

    @Test fun canDispatchToExactProjectWithoutSelectingItFirstButVoiceRequiresAddress() {
        val session = GlobalAssistantSession()
        val text = "ส่งให้โปรเจกต์ Kyzer Pixel: แก้ปุ่มเริ่มเกม"
        assertEquals(GlobalDecision.Work("stable-game", "แก้ปุ่มเริ่มเกม"), session.resolve(text, host, true, true))
        assertTrue(session.resolve(text, host, true, false) is GlobalDecision.Text)
        assertTrue(session.resolve("ส่งให้โปรเจกต์ Missing: แก้ปุ่ม", host, true, true) is GlobalDecision.Text)
        assertTrue(session.resolve("ส่งให้โปรเจกต์ที่หนึ่ง: แก้ปุ่ม", host, true, true) is GlobalDecision.Text)
        session.resolve("ขอรายชื่อโปรเจกต์", host, true, false)
        assertEquals(GlobalDecision.Work("stable-game", "แก้ปุ่ม"),
            session.resolve("ส่งให้โปรเจกต์ที่หนึ่ง: แก้ปุ่ม", host, true, true))
    }
}
