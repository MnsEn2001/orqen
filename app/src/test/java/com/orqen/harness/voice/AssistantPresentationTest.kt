package com.orqen.harness.voice

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.data.TaskPhase
import com.orqen.harness.ui.voiceReplyPlainText
import org.junit.Assert.*
import org.junit.Test

class AssistantPresentationTest {
    @Test fun rejectsMalformedMultilineAndTruncatedDsml() {
        val leaked = listOf(
            "<| DSML\n< | DSML | invoke name=\"project_start_task\">\n< | DSML | parameter name=\"task\">unfinished",
            "<｜DSML｜function_calls>data",
            "ทำให้แล้วค่ะ\n< | DSML | parameter",
            "</ | DSML | invoke>",
            "<tool_call>{\"arguments\": {}}"
        )
        leaked.forEach {
            assertTrue(it, hasLeakedToolMarkup(it))
            assertEquals("", assistantPresentationText(it))
            assertEquals("", voiceReplyPlainText(it))
        }
        assertFalse(hasLeakedToolMarkup("บอกสั้น ๆ ว่าแก้ตรงไหน"))
        assertFalse(hasLeakedToolMarkup("Use 1 < 2 or review the DSML description."))
    }

    @Test fun onlyVerifiedReceiptsCanReplaceBrokenModelOutput() {
        val broken = "ส่งงานสำเร็จแล้ว <|DSML|invoke>work"
        assertEquals("ยังไม่ยืนยัน", finishAssistantPresentation(broken, null, "เกิดข้อผิดพลาด", "ยังไม่ยืนยัน"))
        assertEquals("รับเข้าคิวแล้ว", finishAssistantPresentation(broken, "รับเข้าคิวแล้ว", "เกิดข้อผิดพลาด", "ยังไม่ยืนยัน"))
        assertEquals("ข้อความปกติ", finishAssistantPresentation("ข้อความปกติ", null, "เกิดข้อผิดพลาด", "ยังไม่ยืนยัน"))
    }

    @Test fun spokenSummaryDoesNotReciteCodeCommandsOrInternalIds() {
        val input = "ตรวจเสร็จแล้วค่ะ\n```kotlin\nval paymentId = \"hidden\"\n```\n" +
            "ป้ายแสดงแล้วค่ะ `project_start_task` 2abc234d-1234-4321-8246-123456789abc\n" +
            "\$ npm run lint\nตรวจรายละเอียดได้ในแชทค่ะ"
        val result = spokenAssistantProse(input)
        assertTrue(result.contains("ตรวจเสร็จแล้วค่ะ"))
        assertTrue(result.contains("ตรวจรายละเอียดได้ในแชทค่ะ"))
        for (technical in listOf("project_start_task", "paymentId", "npm run", "123456789abc"))
            assertFalse(result.contains(technical))
    }

    @Test fun recognizesColloquialContinuationWithoutTreatingCasualSpeechAsWork() {
        val words = "ก็ทำต่องานที่แบบค้างอยู่ใน project อ่ะ"
        assertEquals(words, spokenContinuationText(words, VoiceAgentAccess.FULL))
        assertEquals(words, spokenContinuationText(words, VoiceAgentAccess.ASK))
        assertNull(spokenContinuationText("ก็อยากรู้ว่าค้างอยู่ตรงไหน", VoiceAgentAccess.FULL))
        assertNull(spokenContinuationText("ก็ทำต่องานของอีกแชท", VoiceAgentAccess.FULL))
    }

    @Test fun onlyEligibleLocalFinishedWorkCanGetReadFirstFollowUp() {
        val owner = VoiceChatOwner("scope", "chat")
        val task = TaskCheckpoint("one", owner.projectId, owner.chatId, "agent", "model",
            originalPrompt = "Update tabs", phase = TaskPhase.DONE, resumeOnRequest = true,
            managedRouteIdentity = "route", projectProviderRevision = "revision")
        assertTrue(mayCheckFinishedVoiceWork(task))
        assertTrue(matchesBoundVoiceCheckpoint(task, owner, "route", "revision", "agent", "model"))
        assertFalse(matchesBoundVoiceCheckpoint(task, owner.copy(chatId = "other"), "route", "revision", "agent", "model"))
        assertFalse(matchesBoundVoiceCheckpoint(task, owner, "other", "revision", "agent", "model"))
        assertFalse(mayCheckFinishedVoiceWork(task.copy(workflowRunId = 29)))
        assertFalse(mayCheckFinishedVoiceWork(task.copy(apkReady = true)))
        assertFalse(mayCheckFinishedVoiceWork(task.copy(phase = TaskPhase.CANCELLED)))
        assertFalse(mayCheckFinishedVoiceWork(task.copy(resumeOnRequest = false)))
        assertFalse(mayCheckFinishedVoiceWork(task.copy(originalPrompt = "<| DSML | invoke>")))
    }
}
