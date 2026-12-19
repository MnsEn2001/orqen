package com.orqen.harness.runtime

import com.orqen.harness.model.ChatAttachment
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectLocalFilesTest {
    @get:Rule val disk = TemporaryFolder()

    @Test fun identicalRelativePathsAlwaysResolveInsideTheirOwnProject() {
        val a = disk.newFolder("project-a").canonicalFile.toPath()
        val b = disk.newFolder("project-b").canonicalFile.toPath()
        for ((root, text) in listOf(a to "project A", b to "project B")) {
            Files.createDirectories(root.resolve("src"))
            root.resolve("src/index.ts").toFile().writeText(text)
        }
        assertEquals("project A", requireNotNull(ProjectLocalFiles.resolve(a, "src/index.ts")).toFile().readText())
        assertEquals("project B", requireNotNull(ProjectLocalFiles.resolve(b, "src/index.ts")).toFile().readText())
        assertNull(ProjectLocalFiles.resolve(a, "../project-b/src/index.ts"))
        assertNull(ProjectLocalFiles.resolve(a, b.resolve("src/index.ts").toString()))
        Files.createSymbolicLink(a.resolve("elsewhere"), b)
        assertNull(ProjectLocalFiles.resolve(a, "elsewhere/src/index.ts"))
    }

    @Test fun attachmentsAndToolHintsAreBoundToTheExactChatAndWorkspace() {
        val root = disk.newFolder("project").canonicalFile.toPath()
        val other = disk.newFolder("another").canonicalFile.toPath()
        val r = "attachments/chat-2/notes.txt"
        Files.createDirectories(root.resolve(r).parent)
        root.resolve(r).toFile().writeText("notes")
        val attachment = ChatAttachment(displayName = "notes.txt", relativePath = r, mimeType = "text/plain", sizeBytes = 5)
        assertTrue(ProjectLocalFiles.attachments(root, "chat-2", listOf(attachment)))
        assertFalse(ProjectLocalFiles.attachments(root, "chat-1", listOf(attachment)))
        assertFalse(ProjectLocalFiles.attachments(other, "chat-2", listOf(attachment)))
        assertFalse(ProjectLocalFiles.attachments(root, "chat-2", listOf(attachment.copy(sizeBytes = 6))))
        assertFalse(ProjectLocalFiles.attachments(root, "chat-2", listOf(attachment.copy(relativePath = "attachments/chat-2/../../src.ts"))))
        val hints = ProjectLocalFiles.attachmentInstructions(listOf(attachment))
        assertTrue(hints.contains(r) && hints.contains("read_file"))
        assertFalse(hints.contains(root.toString()))
    }
}
