package com.orqen.harness.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalChatTailPolicyTest {
    @Test fun keyboardResizeWithUnchangedTranscriptNeverRequestsScroll() {
        assertFalse(shouldFollowGlobalChatTail("latest", "latest", "latest", 0, 16, false))
    }

    @Test fun newReplyFollowsOnlyIfAlreadyAtTailEvenWhenBusyRowDisappears() {
        assertTrue(shouldFollowGlobalChatTail("busy", "reply", "reply", 0, 16, false))
        assertTrue(shouldFollowGlobalChatTail("prior", "reply", "prior", 5, 16, false))
        assertFalse(shouldFollowGlobalChatTail("prior", "reply", "old", 0, 16, false))
        assertFalse(shouldFollowGlobalChatTail("prior", "reply", "prior", 120, 16, false))
        assertFalse(shouldFollowGlobalChatTail("prior", "reply", "prior", 0, 16, true))
    }

    @Test fun firstLoadedConversationOpensAtTailAndEmptyOneDoesNotScroll() {
        assertTrue(shouldFollowGlobalChatTail(null, "first", null, 0, 16, false))
        assertFalse(shouldFollowGlobalChatTail("prior", null, null, 0, 16, false))
    }
}
