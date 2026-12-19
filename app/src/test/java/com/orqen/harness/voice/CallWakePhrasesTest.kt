package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.orqen.harness.OrqenApplication::class)
class CallWakePhrasesTest {
    @Test fun greetingsAndAppNameWakeWithNaturalThaiPoliteness() {
        listOf("ฮัลโหล!", "สวัสดีครับ", "ยัง อยู่ ไหมคะ", "ออแคน", "Hello!", "Are you there?").forEach {
            assertEquals(CallAddress("", true), standbyCallAddress(it))
        }
    }

    @Test fun customPhrasesOnlyWakeAndNeverActAsCommandPrefixes() {
        val saved = listOf("ตื่นได้แล้ว", "Hey Nova")
        assertEquals(CallAddress("", true), standbyCallAddress("ตื่นได้แล้วค่ะ", saved))
        assertEquals(CallAddress("", true), standbyCallAddress("HEY NOVA!", saved))
        assertNull(standbyCallAddress("Hey Nova, delete that", saved))
        assertNull(standbyCallAddress("สวัสดี วันนี้อากาศดี"))
        assertNull(standbyCallAddress("ฮัลโหล ขอคุยกับผมหน่อย"))
        assertEquals(CallAddress("คุยต่อ", true), standbyCallAddress("Orqen คุยต่อ", saved))
    }

    @Test fun savesValidPhrasesAndRejectsDuplicateDefaultAndOverLimit() {
        val app = RuntimeEnvironment.getApplication()
        assertTrue(CallWakePhrases.save(app, listOf(" ตื่นได้แล้ว ", "Hey Nova")))
        assertEquals(setOf("ตื่นได้แล้ว", "Hey Nova"), CallWakePhrases.custom(app).toSet())
        assertFalse(CallWakePhrases.save(app, listOf("Hello")))
        assertFalse(CallWakePhrases.save(app, listOf("Hey Nova", "hey nova!")))
        assertFalse(CallWakePhrases.save(app, (1..9).map { "Phrase $it" }))
        assertFalse(CallWakePhrases.save(app, listOf("x".repeat(37))))
        assertEquals(2, CallWakePhrases.custom(app).size)
        assertTrue(CallWakePhrases.save(app, emptyList()))
        assertTrue(CallWakePhrases.custom(app).isEmpty())
    }
}
