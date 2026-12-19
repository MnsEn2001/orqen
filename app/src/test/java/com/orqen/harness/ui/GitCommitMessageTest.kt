package com.orqen.harness.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitCommitMessageTest {
    @Test fun autoAndManualKeepDifferentText() {
        assertEquals("Automatic preview", resolveGitCommitMessage(true, "Automatic preview", "Manual draft"))
        assertEquals("กำหนดเอง\n\nรายละเอียด", resolveGitCommitMessage(false, "Automatic preview", "  กำหนดเอง\n\nรายละเอียด  "))
    }

    @Test fun manualRefusesBlankNulAndOversizeWithoutFallingBack() {
        listOf("", "  \n", "invalid\u0000text", "X".repeat(MAX_COMMIT_MESSAGE_LENGTH + 1)).forEach {
            assertNull(resolveGitCommitMessage(false, "Automatic preview", it))
        }
        val limit = "X".repeat(MAX_COMMIT_MESSAGE_LENGTH)
        assertEquals(limit, resolveGitCommitMessage(false, "Automatic preview", limit))
    }

    @Test fun importedNameIsSingleLineAndBoundedWithoutSplittingEmoji() {
        assertEquals("โปรเจกต์ RPG", gitCommitProjectLabel("  โปรเจกต์\u0000 \nRPG\t"))
        assertEquals("a".repeat(119), gitCommitProjectLabel("a".repeat(119) + "😀"))
        assertEquals("", gitCommitProjectLabel("\u0000 \t"))
    }
}
