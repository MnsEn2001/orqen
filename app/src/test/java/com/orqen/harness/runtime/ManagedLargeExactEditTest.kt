package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedLargeExactEditTest {
    @get:Rule val folders = TemporaryFolder()
    private val target = "src/app/navigation/page.tsx"
    private val old = "const mode = \"qr\";"
    private val replacement = "const mode = \"unpaid\";"
    private fun patch(path: String = target, from: String = old, to: String = replacement) =
        JSONObject().put("path", path).put("old_text", from).put("new_text", to)

    @Test fun a191KiBPageCanBeEditedInSectionsWithRecoveryAndExactVerification() {
        val root = folders.newFolder("website")
        val page = File(root, target).also { requireNotNull(it.parentFile).mkdirs() }
        val prefix = "// unchanged\r\n".repeat(6_000)
        val tail = "// ข้อความ\r\n".repeat(4_290)
        val before = prefix + old + "\r\n" + tail
        page.writeText(before)
        assertTrue(page.length() in (190L * 1024)..(220L * 1024))
        val tools = ManagedProjectTools(root.toPath())
        val summary = JSONObject(tools.prepare("read_file", JSONObject().put("path", target)).perform())
        assertEquals("large", summary.getString("kind"))
        val excerpt = tools.prepare("read_file", JSONObject().put("path", target)
            .put("start_line", 6000).put("end_line", 6002)).perform()
        assertTrue(JSONObject(excerpt).getString("content").contains(old))
        val edit = tools.prepare("edit_file", patch())
        val effect = requireNotNull(edit.fileEffect)
        assertEquals(effect.before, tools.fingerprintPath(target))
        assertTrue(edit.rememberProjectEdit)
        assertFalse(edit.alwaysAsk)
        val recovery = ProjectFileRecovery(folders.newFolder("backups").toPath(), root.toPath())
        assertTrue(recovery.capture(effect))
        edit.perform()
        assertEquals(prefix + replacement + "\r\n" + tail, page.readText())
        assertEquals(effect.after, tools.fingerprintPath(target))
        val restored = requireNotNull(recovery.restore(recovery.entries().single().id))
        assertEquals(before, File(root, restored).readText())
        assertEquals(prefix + replacement + "\r\n" + tail, page.readText())
    }

    @Test fun staleAndAmbiguousEditsFailWithoutChangingTheFile() {
        val root = folders.newFolder("stale")
        val page = File(root, "page.tsx")
        val body = "/* retained context */\n".repeat(9_000)
        page.writeText(body + old)
        val tools = ManagedProjectTools(root.toPath())
        val missing = runCatching { tools.prepare("edit_file", patch("page.tsx", "not in file")) }.exceptionOrNull()
        assertTrue(missing is ManagedExactEditFailure && missing.message.orEmpty().contains("not present"))
        val ready = tools.prepare("edit_file", patch("page.tsx"))
        page.appendText("\n$old")
        assertTrue(runCatching { ready.perform() }.exceptionOrNull() is ManagedExactEditFailure)
        val ambiguous = runCatching { tools.prepare("edit_file", patch("page.tsx")) }.exceptionOrNull()
        assertTrue(ambiguous is ManagedExactEditFailure && ambiguous.message.orEmpty().contains("more than once"))
        assertEquals(body + old + "\n$old", page.readText())
    }

    @Test fun enlargedLimitDoesNotApplyToOverwriteProtectedConfigOrLargerResults() {
        val root = folders.newFolder("limits")
        val source = File(root, "page.tsx")
        val config = File(root, "package.json")
        val sourceText = "x".repeat(MANAGED_EXACT_SOURCE_BYTES - old.length) + old
        val configText = "x".repeat(100 * 1024) + old
        source.writeText(sourceText)
        config.writeText(configText)
        val tools = ManagedProjectTools(root.toPath())
        val resultLimit = runCatching { tools.prepare("edit_file", patch("page.tsx")) }.exceptionOrNull()
        assertTrue(resultLimit is ManagedExactEditFailure && resultLimit.message.orEmpty().contains("result would exceed"))
        assertTrue(runCatching { tools.prepare("edit_file", patch("package.json")) }.isFailure)
        assertTrue(runCatching { tools.prepare("write_file", JSONObject().put("path", "page.tsx").put("content", "new")) }.isFailure)
        source.appendText("x")
        val inputLimit = runCatching { tools.prepare("edit_file", patch("page.tsx")) }.exceptionOrNull()
        assertTrue(inputLimit is ManagedExactEditFailure && inputLimit.message.orEmpty().contains("512 KiB"))
        assertEquals(sourceText + "x", source.readText())
        assertEquals(configText, config.readText())
    }

    @Test fun theLargeEditPathStillRejectsSymlinksAndMalformedUtf8() {
        val root = folders.newFolder("paths")
        val outside = File(folders.newFolder("outside"), "external.tsx").apply { writeText(old) }
        Files.createSymbolicLink(File(root, "link.tsx").toPath(), outside.toPath())
        File(root, "malformed.tsx").writeBytes(old.encodeToByteArray() + byteArrayOf(0xc3.toByte()))
        val tools = ManagedProjectTools(root.toPath())
        assertTrue(runCatching { tools.prepare("edit_file", patch("link.tsx")) }.isFailure)
        val malformed = runCatching { tools.prepare("edit_file", patch("malformed.tsx")) }.exceptionOrNull()
        assertTrue(malformed is ManagedExactEditFailure && malformed.message.orEmpty().contains("UTF-8"))
        assertEquals(old, outside.readText())
    }
}
