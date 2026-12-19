package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DeviceClockAndCallRouteTest {
    @Test fun deviceTimeAndDateAreRenderedFromLocalClock() {
        val sample = ZonedDateTime.of(2026, 12, 15, 23, 4, 0, 0, ZoneId.of("Asia/Bangkok"))
        assertEquals("ตอนนี้ 23 นาฬิกา 4 นาทีค่ะ", callDeviceAnswer("ตอนนี้เวลากี่โมงแล้วครับ", true, sample))
        assertEquals("It’s 11:04 PM on this device.", callDeviceAnswer("What time is it now?", false, sample))
        assertEquals("วันนี้วันที่ 15 เดือน 12 ปี 2569 ค่ะ", callDeviceAnswer("วันนี้วันที่เท่าไหร่", true, sample))
        assertNull(callDeviceAnswer("ช่วยเช็กเวลากี่โมงจากไฟล์", true, sample))
        assertNull(callDeviceAnswer("เท่าไหร่", true, sample))
    }

    @Test fun voiceWaitsForStableRequestedOutputNotASingleTransientSample() {
        val ready = CallRouteStability()
        repeat(4) { assertFalse(ready.sample(true)) }
        assertFalse(ready.sample(false))
        repeat(4) { assertFalse(ready.sample(true)) }
        assertTrue(ready.sample(true))
    }

    @Test fun naturalProjectNamesQuestionUsesTheRegistryAndStartsWithProgress() {
        val question = "แต่ละโปรเจคในแอปของเราชื่ออะไรบ้าง"
        val session = GlobalAssistantSession()
        val rows = listOf(AssistantProject("a", "Kyzer Pixel", "", "GAME"), AssistantProject("b", "Orqen Harness", "", "ANDROID"))
        assertNotNull(session.inventory("ตอนนี้มีโปรเจกต์กี่อัน", rows, thai = true))
        assertTrue(session.inventory("แล้วแต่ละอันชื่ออะไรบ้าง", rows, thai = true).orEmpty().contains("1. Kyzer Pixel"))
        val response = session.inventory(question, rows, thai = true)
        assertTrue(response.orEmpty().contains("1. Kyzer Pixel"))
        assertTrue(response.orEmpty().contains("2. Orqen Harness"))
        assertTrue(shouldAcknowledgeCallCheck(question))
        assertFalse(shouldAcknowledgeCallCheck("สวัสดีครับ"))
    }
}
