package com.orqen.harness.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectTurnRoutingTest {
    @Test fun politeThaiFollowUpsReachTheCodingAgent() {
        listOf(
            "โอเคผมต้องการเพิ่มในเรื่องของแบบว่าโหมดสำหรับเด็ก",
            "ใช่ประมาณนั้นเลยโอเคช่วยสร้างให้หน่อยช่วยแก้มา",
            "ก็เอาตามนั้นเลยแก้ app ให้ฉันหน่อย",
            "Okay, please fix the layout.",
            "ช่วยแก้ปุ่มให้เล็กลงได้ไหมครับ",
            "Could you add a product detail page?",
        ).forEach { assertEquals(it, ProjectTurn.EXECUTE, ProjectTurn.classify(it)) }
    }

    @Test fun acknowledgmentAloneAndQuestionsDoNotBecomeEdits() {
        listOf(
            "โอเคเข้าใจแล้ว", "โอเคยังไม่ต้องแก้", "โอเค สมมติช่วยสร้างหน้าอื่น",
            "โอเคช่วยวางแผนก่อน", "โอเค เปลี่ยนธีมได้ไหม", "ตัวอย่างคำสั่ง: แก้โค้ด",
            "ช่วยอธิบายว่าต้องแก้ปุ่มยังไงได้ไหม",
        ).forEach { assertEquals(it, ProjectTurn.DISCUSS, ProjectTurn.classify(it)) }
        assertEquals(ProjectTurn.APPROVE, ProjectTurn.classify("โอเคเอาตามนั้นเลย"))
    }
    @Test fun sellaTranscriptStartsApprovedWorkWithoutAskingForMagicWords() {
        assertEquals(ProjectTurn.EXECUTE, ProjectTurn.classify("โอเคทีนี้ช่วยเพิ่มหน้าอื่นด้วยได้ไหม"))
        assertEquals(ProjectTurn.EXECUTE, ProjectTurn.classify(
            "คุณช่วยคิดให้หน่อยแล้วก็จัดองค์ประกอบมาแล้วก็ลองลองแบบทดลองใช้งานหน้าเว็บให้ผมดูด้วย"))
        val confirmations = listOf(
            "โอเคเอาตามนั้นเลยตามที่คุณแนะนำเลย",
            "ok ครับตามนั้นเลยครับ",
            "โอเคถ้างั้นก็เริ่มทำงานได้เลย",
            "ลงมือตามแผน 6 หน้า",
        )
        confirmations.forEach { assertEquals(it, ProjectTurn.APPROVE, ProjectTurn.classify(it)) }
        assertEquals(ProjectTurn.DISCUSS, ProjectTurn.classify("โอเคครับ"))
        assertEquals(ProjectTurn.DISCUSS, ProjectTurn.classify("ลงมือตอนนี้ได้ไหมถ้าสมมติยังไม่พร้อม"))
        assertEquals(ProjectTurn.DISCUSS, ProjectTurn.classify("อย่าเพิ่งลงมือ"))
        assertEquals(ProjectTurn.EXECUTE, ProjectTurn.classify("ช่วยทำตามแผนเดิมเลยครับ"))
        assertEquals(ProjectTurn.DISCUSS, ProjectTurn.classify("แผนเดิมคืออะไร"))
    }

    @Test fun extractsLatestUnexecutedPlanFromOldConfirmationsButNeverFromAnActualRun() {
        val text = "ลำดับที่จะลงมือ: เพิ่ม 6 หน้า HTML และใช้ตะกร้าเดิมร่วมกัน"
        val request = com.orqen.harness.model.ChatMessage(fromUser = true, text = "ok ครับตามนั้นเลยครับ")
        val response = com.orqen.harness.model.ChatMessage(fromUser = false, text = text)
        val history = listOf(request, response)
        assertEquals(text, ProjectTurn.plan(history))
        val worked = response.copy(workItems = listOf(com.orqen.harness.model.ActivityItem("edit_file completed", "index.html")))
        assertEquals(null, ProjectTurn.plan(listOf(request, worked)))
        assertEquals(null, ProjectTurn.plan(emptyList()))
    }
}
