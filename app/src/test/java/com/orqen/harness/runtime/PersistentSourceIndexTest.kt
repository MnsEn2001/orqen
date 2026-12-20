package com.orqen.harness.runtime

import com.orqen.harness.intelligence.ContextIntelligence
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PersistentSourceIndexTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun reopensByExactRevisionAndIsolatesOtherWorkspaces() {
        val storage = temp.newFolder().toPath()
        val revision = ContextIntelligence.hash("class Foo {}")
        val symbols = listOf(IndexedSymbol("Foo", 1))
        PersistentSourceIndex(storage, "/fixture/one").write("test.kt", revision, symbols)
        val reopened = PersistentSourceIndex(storage, "/fixture/one")
        assertEquals(symbols, reopened.read("test.kt", revision))
        assertNull(reopened.read("test.kt", ContextIntelligence.hash("class Bar {}")))
        assertNull(reopened.read("next.kt", revision))
        assertNull(PersistentSourceIndex(storage, "/fixture/two").read("test.kt", revision))
        val payload = storage.toFile().listFiles()!!.single().readText()
        assertFalse(payload.contains("/fixture"))
        assertFalse(payload.contains("class Foo"))
    }

    @Test fun editedFileReplacesIndexAcrossSessionsAndDeletionCannotReturnIt() {
        val storage = temp.newFolder().toPath()
        val project = temp.newFolder()
        val file = project.resolve("main.kt").apply { writeText("class OldName") }
        fun outline() = JSONObject(ManagedProjectTools(project.toPath(), indexStorage = storage)
            .prepare("get_file_outline", JSONObject().put("path", "main.kt")).perform())
        assertEquals("OldName", outline().getJSONArray("results").getJSONObject(0).getString("match"))
        file.writeText("class NewName")
        assertEquals("NewName", outline().getJSONArray("results").getJSONObject(0).getString("match"))
        assertTrue(file.delete())
        val deleted = outline()
        assertEquals("unavailable", deleted.getString("status"))
        assertTrue(deleted.getBoolean("partial"))
        assertEquals(0, deleted.getJSONArray("results").length())
    }
}
