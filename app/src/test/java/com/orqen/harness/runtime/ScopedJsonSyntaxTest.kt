package com.orqen.harness.runtime

import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScopedJsonSyntaxTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun writeUtf8(path: java.nio.file.Path, text: String) = Files.write(path, text.toByteArray(Charsets.UTF_8))

    @Test fun checksStrictJsonWithoutInvokingGeneralParser() {
        val folder = tmp.newFolder().toPath()
        val file = folder.resolve("input.json")
        val tools = ManagedProjectTools(folder) { _, _ -> error("External parser must not run") }
        tools.restrictSyntaxToJson { true }
        val args = JSONObject().put("path", "input.json")
        writeUtf8(folder.resolve("unsafe.py"), "print('must not run')")
        assertThrows(Exception::class.java) {
            tools.prepare("check_syntax", JSONObject().put("path", "unsafe.py")).perform()
        }
        writeUtf8(file, """{"number":1.25e-2,"array":[null,true,"x"]}""")
        assertTrue(tools.prepare("check_syntax", args).perform().startsWith("Syntax check passed."))
        for (invalid in listOf("{a:1}", "[1,]", "01", "null true", "[".repeat(65) + "]".repeat(65))) {
            writeUtf8(file, invalid)
            assertTrue(tools.prepare("check_syntax", args).perform().startsWith("Syntax check failed:"))
        }
    }

    @Test fun rejectsSymlinksTraversalAndStaleBinding() {
        val root = tmp.newFolder().toPath()
        val outside = tmp.newFolder().toPath()
        writeUtf8(outside.resolve("input.json"), "null")
        Files.createSymbolicLink(root.resolve("symlink"), outside)
        assertThrows(Exception::class.java) { ScopedJsonSyntax.check(root, "symlink/input.json") { true } }
        assertThrows(Exception::class.java) { ScopedJsonSyntax.check(root, "../input.json") { true } }
        assertThrows(Exception::class.java) { ScopedJsonSyntax.check(root, "input.json") { false } }
        writeUtf8(root.resolve("input.json"), "null")
        var checked = false
        assertThrows(Exception::class.java) { ScopedJsonSyntax.check(root, "input.json") { (!checked).also { checked = true } } }
    }
}
