package com.orqen.harness.ui

import android.app.Application
import com.orqen.harness.voice.AssistantTypedTurns
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class GlobalAssistantConversationTest {
    @Test fun sameConversationContinuesAcrossViewsAndRejectsDuplicateAdmission() = runBlocking {
        val entered = CompletableDeferred<String>()
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val conversation = GlobalAssistantConversation(RuntimeEnvironment.getApplication(), this, { error("fake runner") }) { text, _ ->
            calls++
            entered.complete(text)
            release.await()
        }
        conversation.edit("Inspect project A")
        assertTrue(conversation.send(false))
        assertTrue(conversation.state.value.busy)
        assertTrue(AssistantTypedTurns.running)
        assertEquals("Inspect project A", entered.await())
        // Home and Chat see the same owner; a switch cannot admit another turn.
        val chatView = conversation
        chatView.edit("Next request")
        assertFalse(chatView.send(false))
        assertEquals("Next request", conversation.state.value.text)
        release.complete(Unit)
        withTimeout(2000) { while (conversation.state.value.busy) yield() }
        assertEquals(1, calls)
        assertFalse(AssistantTypedTurns.running)
        assertEquals("Next request", conversation.state.value.text)
    }

    @Test fun explicitStopReleasesBusyButDoesNotResendDraft() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val conversation = GlobalAssistantConversation(RuntimeEnvironment.getApplication(), this, { error("fake runner") }) { _, _ ->
            entered.complete(Unit)
            awaitCancellation()
        }
        conversation.edit("Task")
        assertTrue(conversation.send(false))
        entered.await()
        conversation.edit("New draft")
        conversation.stop()
        withTimeout(2000) { while (conversation.state.value.busy) yield() }
        assertFalse(AssistantTypedTurns.running)
        assertEquals("New draft", conversation.state.value.text)
    }
}
