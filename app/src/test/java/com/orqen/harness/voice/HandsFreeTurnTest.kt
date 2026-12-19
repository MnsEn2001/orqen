package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class HandsFreeTurnTest {
    @Test fun addressingMustBeAtTheStartAndHangupIsExact() {
        assertEquals(CallAddress("ช่วยแก้ปุ่ม", true), callAddress("ออร์เคน ช่วยแก้ปุ่ม"))
        assertEquals(CallAddress("help", true), callAddress("Hey Orqen, help"))
        assertFalse(callAddress("แอป Orqen น่าสนใจ").addressed)
        assertEquals(SpokenCallControl.NONE, callControl("วางสายแล้วเกิดอะไรขึ้น"))
        assertEquals(SpokenCallControl.END, callControl("วางสาย"))
        assertEquals(SpokenCallControl.STANDBY, callControl("พักสาย"))
    }

    @Test fun echoMonitorNeedsSustainedSignalRatherThanStartupSpike() {
        val detector = BargeInThreshold()
        val quiet = ShortArray(320) { 100 }
        val voiced = ShortArray(320) { if (it % 2 == 0) 1700 else -1700 }
        repeat(8) { assertFalse(detector.window(voiced, voiced.size)) }
        repeat(7) { assertFalse(detector.window(voiced, voiced.size)) }
        assertFalse(detector.window(quiet, quiet.size))
        repeat(8) { assertFalse(detector.window(voiced, voiced.size)) }
        assertTrue(detector.window(voiced, voiced.size))
    }

    @Test fun finalSegmentsCanMakeOneLongUtteranceWithoutDuplicateFinalResult() {
        val joined = SegmentedSpeech()
        joined.add("ช่วยแก้หน้าเว็บ")
        joined.add("แล้วทดสอบ")
        joined.add("ช่วยแก้หน้าเว็บ แล้วทดสอบ")
        assertEquals("ช่วยแก้หน้าเว็บ แล้วทดสอบ", joined.result())
    }
}
