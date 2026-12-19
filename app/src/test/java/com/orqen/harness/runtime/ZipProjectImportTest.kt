package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipProjectImportTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun projectStagesUsableFilesWithoutProtectedMetadataOrCredentials() {
        val work = tmp.newFolder().toPath()
        val zip = makeZip(
            work,
            "Demo/.Git/" to "",
            "Demo/.Git/config" to "credential fixture",
            "Demo/.env.local" to "fixture",
            "Demo/app/release.jks" to "fixture",
            "Demo/.svn/pristine/data" to "fixture",
            "Demo/.ai/imports/old/project.zip" to "fixture",
            "Demo/.ai/chat-attachments/old.txt" to "fixture",
            "Demo/.orqen/tasks.json" to "fixture",
            "Demo/.gitignore" to ".env.local",
            "Demo/.ai/README.md" to "project instructions",
            "Demo/src/app.kt" to "source",
        )
        val target = work.resolve("out")
        val result = LargeWorkspaceZip.stageProjectImport(zip, target)
        assertEquals(8, result.omittedProtectedEntries)
        assertEquals(3, result.files)
        assertEquals("source", target.resolve("Demo/src/app.kt").toFile().readText())
        assertEquals(".env.local", target.resolve("Demo/.gitignore").toFile().readText())
        assertEquals("project instructions", target.resolve("Demo/.ai/README.md").toFile().readText())
        listOf(".Git", ".env.local", "app", ".svn", ".ai/imports", ".ai/chat-attachments", ".orqen")
            .forEach { assertFalse(it, Files.exists(target.resolve("Demo/$it"))) }
        // Other workspace extraction must continue to fail closed for protected members.
        assertThrows(IllegalArgumentException::class.java) {
            LargeWorkspaceZip.extract(zip, work.resolve("strict"))
        }
        assertFalse(Files.exists(work.resolve("strict")))
    }

    @Test fun emptyAfterFilteringDoesNotCreateAProject() {
        val work = tmp.newFolder().toPath()
        val zip = makeZip(work, "Demo/" to "", "Demo/.git/config" to "fixture")
        val output = work.resolve("out")
        val error = assertThrows(IllegalArgumentException::class.java) {
            LargeWorkspaceZip.stageProjectImport(zip, output)
        }
        assertTrue(error.message.orEmpty().contains("No importable files"))
        assertFalse(Files.exists(output))
    }

    @Test fun unsafePathStillAbortsEvenWhenItMentionsProtectedMetadata() {
        val work = tmp.newFolder().toPath()
        val zip = makeZip(work, "src/index.js" to "source", "Demo/.git/../../outside" to "fixture")
        val target = work.resolve("out")
        assertThrows(IllegalArgumentException::class.java) { LargeWorkspaceZip.stageProjectImport(zip, target) }
        assertFalse(Files.exists(target))
        assertFalse(Files.exists(work.resolve("outside")))
    }

    @Test fun cleanZipNeedsNoOmissionWarning() {
        val work = tmp.newFolder().toPath()
        val zip = makeZip(work, "Demo/index.html" to "source")
        val result = LargeWorkspaceZip.stageProjectImport(zip, work.resolve("out"))
        assertEquals(0, result.omittedProtectedEntries)
        assertEquals(1, result.files)
    }

    private fun makeZip(work: Path, vararg members: Pair<String, String>): Path = work.resolve("project.zip").also { file ->
        ZipOutputStream(file.toFile().outputStream()).use { zip ->
            for ((name, content) in members) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.encodeToByteArray())
                zip.closeEntry()
            }
        }
    }
}
