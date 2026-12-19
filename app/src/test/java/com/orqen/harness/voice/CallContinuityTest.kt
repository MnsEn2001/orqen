package com.orqen.harness.voice

import android.app.Application
import android.speech.SpeechRecognizer
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class CallContinuityTest {
    @Test fun extendedWakeNeedsAllForegroundAudioAndUserGates() {
        fun enabled(sdk: Int = 33, opted: Boolean = true, foreground: Boolean = true, muted: Boolean = false,
                    permission: Boolean = true, focus: Boolean = true, active: Boolean = true) =
            canListenForExtendedWake(sdk, opted, foreground, muted, permission, focus, active)
        assertTrue(enabled())
        assertFalse(enabled(sdk = 32))
        assertFalse(enabled(opted = false))
        assertFalse(enabled(foreground = false))
        assertFalse(enabled(muted = true))
        assertFalse(enabled(permission = false))
        assertFalse(enabled(focus = false))
        assertFalse(enabled(active = false))
    }

    @Test fun extendedWakeNeverSubmitsAmbientOrAddressedRequests() {
        fun wake(text: String) = standbyCallAddress(text, listOf("พร้อมแล้ว"))?.words == ""
        assertTrue(wake("ฮัลโหล"))
        assertTrue(wake("พร้อมแล้วครับ"))
        assertFalse(wake("พร้อมแล้ว ช่วยแก้ไฟล์"))
        assertFalse(wake("Orqen, delete something"))
        assertFalse(wake("เราคุยกัน"))
    }

    @Test fun distinguishesWakeEngineErrorsFromOrdinaryNoMatch() {
        assertFalse(standbyFeedRequiresFallback(SpeechRecognizer.ERROR_NO_MATCH))
        assertFalse(standbyFeedRequiresFallback(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(standbyFeedRequiresFallback(SpeechRecognizer.ERROR_AUDIO))
        assertTrue(standbyFeedRequiresFallback(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE))
    }

    @Test fun contextBoundsAndRedactsAndRejectsLegacyRecipient() {
        val lines = JSONArray((1..9).map { i -> JSONObject().put("user", true)
            .put("text", "$i " + "ก".repeat(400)) } +
            JSONObject().put("user", false).put("text", "key sk-abcdefghijklmnopqrst"))
        val stored = JSONObject().put("lines", lines)
        assertTrue(boundedPriorCallContext(stored, "same").isEmpty())
        stored.put("providerPin", "same")
        assertTrue(boundedPriorCallContext(stored, "different").isEmpty())
        val selected = boundedPriorCallContext(stored, "same")
        assertEquals(6, selected.size)
        assertTrue(selected.first().text.startsWith("5 "))
        assertTrue(selected.all { it.text.length <= 350 })
        assertFalse(selected.last().text.contains("sk-abcdefghijklmnopqrst"))
    }

    @Test fun reusePersistsLocallyButRequiresOptInExactChatRecipientAndUndeletedCall() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val owner = VoiceChatOwner("continuity", UUID.randomUUID().toString())
        fun call(o: VoiceChatOwner = owner, pin: String = "account-a"): VoiceCallStart {
            val id = UUID.randomUUID().toString()
            return VoiceCallStart(id, o, "th-TH",
                AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, id, o, pin, null))
        }
        CallContinuityOptions.savePriorContext(ctx, false)
        val first = call()
        val r = VoiceCallHistory.revision.value
        VoiceCallHistory.record(ctx, first, true, "งานที่คุยไว้")
        withTimeout(4000) { VoiceCallHistory.revision.first { it > r } }
        assertTrue(VoiceCallHistory.priorContext(ctx, call()).isEmpty())
        CallContinuityOptions.savePriorContext(ctx, true)
        assertEquals(listOf(VoiceLine(true, "งานที่คุยไว้")), VoiceCallHistory.priorContext(ctx, call()))
        assertTrue(VoiceCallHistory.priorContext(ctx, call(pin = "account-b")).isEmpty())
        assertTrue(VoiceCallHistory.priorContext(ctx, call(o = owner.copy(chatId = "different"))).isEmpty())
        assertTrue(VoiceCallHistory.priorContext(ctx, first).isEmpty())
        VoiceCallHistory.deleteSaved(ctx, owner, setOf(first.id))
        withTimeout(4000) { VoiceCallHistory.revision.first { it > r + 1 } }
        assertTrue(VoiceCallHistory.priorContext(ctx, call()).isEmpty())
    }
}
