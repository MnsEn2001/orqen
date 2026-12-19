package com.orqen.harness.voice

import android.media.AudioDeviceInfo
import org.junit.Assert.*
import org.junit.Test

class AssistantAppCommandsTest {
    private class Host : GlobalAssistantHost {
        override fun projects() = (1..10).map { AssistantProject("$it", "Demo $it", "", "APP") }
        override fun summary(projectId: String) = "Demo $projectId"
        override fun activate(projectId: String) = VoiceChatOwner(projectId, "chat")
    }

    @Test fun naturalThaiInventoryDoesNotGoToTheProvider() {
        val s = GlobalAssistantSession()
        val host = Host()
        for (message in listOf("ผมสร้างโปรเจกต์ไปกี่อันแล้ว", "ช่วยเช็คหน่อยว่ามีโปรเจคกี่อันในแอป",
            "ก็หมายถึงว่าแอปที่เราใช้งานกันอยู่ตอนนี้แหละแอปออแคนน่ะ")) {
            assertEquals(message, GlobalDecision.Text("ใน Orqen มี 10 โปรเจกต์ค่ะ"), s.resolve(message, host, true, false))
        }
        assertTrue((s.resolve("ช่วยดู project ใน app ให้หน่อย", host, true, false) as GlobalDecision.Text)
            .message.contains("1. Demo 1"))
        val second = s.resolve("รายการถัดไป", host, true, false) as GlobalDecision.Text
        assertTrue(second.message.contains("9. Demo 9"))
        s.resolve("เลือกโปรเจกต์ที่เก้า", host, true, true)
        assertEquals("9", s.selected)
    }

    @Test fun noInventoryHallucinationWhenTheAppHasNoProjects() {
        assertEquals("ใน Orqen มี 0 โปรเจกต์ค่ะ", GlobalAssistantSession().inventory("ในแอปมีโปรเจกต์กี่อัน", emptyList(), true))
    }

    @Test fun skillMcpAndSettingsUseTypedCommandsNotModelOutput() {
        assertEquals(AssistantAppCommand.InstallSkill("pdf"), assistantAppCommand("ช่วยติดตั้งสกิล pdf ให้หน่อย"))
        assertEquals(AssistantAppCommand.ConfigureMcp("GitHub"), assistantAppCommand("เพิ่ม GitHub MCP"))
        assertEquals(AssistantAppCommand.OptimizeSettings, assistantAppCommand("ช่วยตั้งค่า app ให้เหมาะสม"))
        assertEquals(AssistantAppCommand.ReviewSettings, assistantAppCommand("ช่วยสรุปการตั้งค่าปัจจุบัน"))
        assertNull(assistantAppCommand("วิธีติดตั้งสกิล pdf"))
        assertNull(assistantAppCommand("อย่าติดตั้งสกิล pdf"))
        assertTrue(GlobalAssistantSession().resolve("ติดตั้งสกิล pdf", Host(), true, false) is GlobalDecision.Text)
        assertEquals(GlobalDecision.App(AssistantAppCommand.InstallSkill("pdf")),
            GlobalAssistantSession().resolve("ติดตั้งสกิล pdf", Host(), true, true))
    }

    @Test fun requestedAudioOutputsMapToSeparateBuiltInDevicesAndWakeAliasStrips() {
        assertEquals(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, callAudioTarget(CallAudioOutput.SPEAKER))
        assertEquals(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, callAudioTarget(CallAudioOutput.EARPIECE))
        assertEquals(CallAddress("มีโปรเจกต์กี่อัน", true), callAddress("ออแคน มีโปรเจกต์กี่อัน"))
    }
}
