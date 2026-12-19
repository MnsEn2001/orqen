package com.orqen.harness.runtime

import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedSourceIndexTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun structuralSearchReturnsExactLocationsAndReparsesChangedBytes() {
        val root = tmp.newFolder()
        val file = File(root, "screen.kt").apply { writeText("package ui\nclass OldScreen\nfun render() {}") }
        val tools = ManagedProjectTools(root.toPath())
        fun lookup(name: String, path: String, query: String = "") =
            JSONObject(tools.prepare(name, JSONObject().put("path", path).put("query", query)).perform())
                .getJSONArray("results")
        val found = lookup("find_symbol", ".", "OldScreen").getJSONObject(0)
        assertEquals("screen.kt", found.getString("path"))
        assertEquals(2, found.getInt("line"))
        assertEquals(2, lookup("get_file_outline", "screen.kt").length())
        file.writeText("package ui\nclass NewScreen\nfun render() {}")
        assertEquals(0, lookup("search_code", ".", "OldScreen").length())
        assertEquals("NewScreen", lookup("find_symbol", ".", "NewScreen").getJSONObject(0).getString("match"))
    }

    @Test fun searchExcludesProtectedAndOutsideLocations() {
        val root = tmp.newFolder()
        val outside = tmp.newFile("outside.kt").apply { writeText("class NoLeak") }
        File(root, ".git").mkdir()
        File(root, ".git/meta.kt").writeText("class NoLeak")
        java.nio.file.Files.createSymbolicLink(File(root, "linked.kt").toPath(), outside.toPath())
        val tools = ManagedProjectTools(root.toPath())
        val action = tools.prepare("search_code", JSONObject().put("path", ".").put("query", "NoLeak"))
        assertEquals(PermissionCategory.FILE_READ, action.category)
        assertEquals(0, JSONObject(action.perform()).getJSONArray("results").length())
    }
}
