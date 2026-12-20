package com.orqen.harness.cloud

import org.junit.Assert.*
import org.junit.Test

class ProjectChatPushRequestTest {
    @Test fun capturedOwnerPhraseUsesRequestedBranchButNeverSwitchesIt() {
        for (phrase in listOf("push ขึ้นgit main ให้หน่อย", "ช่วยพุชขึ้น GitHub main ครับ",
            "push origin main", "please push to main")) {
            val request = requireNotNull(ProjectChatPushRequest.fromOwnerText(phrase)) { phrase }
            assertEquals(phrase, "main", request.branch)
            assertTrue(phrase, request.matchesBranch("main"))
            assertFalse(phrase, request.matchesBranch("staging"))
        }
        val unspecified = requireNotNull(ProjectChatPushRequest.fromOwnerText("push ขึ้น GitHub"))
        assertNull(unspecified.branch)
        assertTrue(unspecified.matchesBranch("feature/catalog"))
    }

    @Test fun refusesExplanationsForceQuotedCommandsAndCompositeOperations() {
        for (phrase in listOf("ทำไม push ขึ้น git main ไม่ได้", "อย่า push", "วิธี push git main",
            "git push --force origin main", "push origin main && deploy", "push ขึ้น git main ทับทุกอย่าง",
            "paste:\npush origin main", "\"push origin main\"", "push origin unknown", "push main\u0000")) {
            assertNull(phrase, ProjectChatPushRequest.fromOwnerText(phrase))
        }
    }
}
