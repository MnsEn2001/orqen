package com.orqen.harness.voice

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AssistantGitEvidenceTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun historyDiffAndStatusUseVerifiedObjectsAndNoGitExecution() {
        val base = tmp.newFolder("workspaces").canonicalFile
        val repo = File(base, "one").apply { mkdir() }
        val git = File(repo, ".git").apply { mkdir() }
        val blob = objectFile(git, "blob", "old\n".toByteArray())
        val treeRaw = "100644 code.kt\u0000".toByteArray() +
            blob.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val tree = objectFile(git, "tree", treeRaw)
        val parent = objectFile(git, "commit", "tree $tree\n\nfirst\n".toByteArray())
        val tip = objectFile(git, "commit", "tree $tree\nparent $parent\n\nprivate commit message\n".toByteArray())
        File(git, "HEAD").writeText("ref: refs/heads/main\n")
        File(git, "refs/heads/main").apply { parentFile.mkdirs(); writeText("$tip\n") }
        File(git, "config").writeText("[include]\n  path = /outside/config\n")
        File(repo, "code.kt").writeText("new\n")
        fun run(mode: String, path: String, offset: Int = 0, limit: Int = 1) =
            AssistantProjectEvidence.inspect(base, "one", ".", mode, path, "", offset, limit)
        val history = run("git_history", ".")!!
        assertEquals(tip, history.getString("head_oid"))
        assertEquals(1, history.getInt("next_offset"))
        assertFalse(history.toString().contains("private commit"))
        assertEquals(parent, run("git_history", ".", 1)!!.getJSONArray("commits").getJSONObject(0).getString("commit_oid"))
        val status = run("git_status", "code.kt")!!
        assertEquals("differs_from_head", status.getString("state"))
        assertEquals(64, status.getString("revision_sha256").length)
        val diff = run("git_diff", "code.kt", 0, 5)!!.getJSONArray("untrusted_changed_region")
        assertEquals("old", diff.getJSONObject(0).getString("untrusted_line"))
        assertEquals("new", diff.getJSONObject(1).getString("untrusted_line"))
        File(repo, "code.kt").writeText("old\n")
        assertEquals("matches_head", run("git_status", "code.kt")!!.getString("state"))
        File(git, "objects/${blob.take(2)}/${blob.drop(2)}").writeText("corrupt")
        assertFalse(run("git_diff", "code.kt")!!.getBoolean("available"))
        File(git, "HEAD").writeText("ref: refs/heads/../../outside")
        assertFalse(run("git_history", ".")!!.getBoolean("available"))
        assertNull(run("git_diff", "../other/code.kt"))
    }

    @Test fun dependenciesExposeNamesButNotUrlsAndRejectGitDirectorySymlink() {
        val base = tmp.newFolder("workspaces").canonicalFile
        val repo = File(base, "one").apply { mkdir() }
        File(repo, "package.json").writeText("""{"dependencies":{"example":"https://example.org/private"},"name":"ignored"}""")
        File(repo, "requirements.txt").writeText("requests>=2\n# hidden\n")
        Files.createSymbolicLink(File(repo, ".git").toPath(), tmp.newFolder("outside").toPath())
        fun run(mode: String, path: String) =
            AssistantProjectEvidence.inspect(base, "one", ".", mode, path, "", 0, 15)
        val evidence = run("dependencies", ".").toString()
        assertTrue(evidence.contains("example"))
        assertTrue(evidence.contains("requests"))
        assertFalse(evidence.contains("https://"))
        assertFalse(evidence.contains(">=2"))
        assertNull(run("git_history", "."))
    }

    @Test fun packedHistoryAndIndexDistinguishStagedFromWorking() {
        val base = tmp.newFolder("workspaces").canonicalFile
        val repo = File(base, "one").apply { mkdir() }
        val git = File(repo, ".git").apply { mkdir() }
        val packDir = File(git, "objects/pack").apply { mkdirs() }
        fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-1").digest(bytes)
        fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
        fun id(type: String, raw: ByteArray) = digest(("$type ${raw.size}\u0000").toByteArray() + raw)
        val blob = "original\n".toByteArray()
        val tree = "100644 code.kt\u0000".toByteArray() + id("blob", blob)
        val commit = "tree ${hex(id("tree", tree))}\n\nmessage\n".toByteArray()
        val bodies = listOf(blob, tree, commit)
        val ids = listOf(id("blob", blob), id("tree", tree), id("commit", commit))
        val bin = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bin).apply { writeInt(0x5041434b); writeInt(2); writeInt(3) }
        val offsets = bodies.mapIndexed { i, raw ->
            val here = bin.size()
            var size = raw.size ushr 4
            bin.write((raw.size and 15) or ((3 - i) shl 4) or (if (size > 0) 128 else 0))
            while (size > 0) {
                bin.write((size and 127) or (if (size >= 128) 128 else 0))
                size = size ushr 7
            }
            val zipped = java.io.ByteArrayOutputStream()
            DeflaterOutputStream(zipped).use { it.write(raw) }
            bin.write(zipped.toByteArray())
            here
        }
        val packHash = digest(bin.toByteArray())
        val prefix = "pack-${hex(packHash)}"
        File(packDir, "$prefix.pack").writeBytes(bin.toByteArray() + packHash)
        val idx = java.io.ByteArrayOutputStream()
        val sorted = ids.indices.sortedBy { hex(ids[it]) }
        java.io.DataOutputStream(idx).apply {
            writeInt(0xff744f63.toInt()); writeInt(2)
            for (j in 0..255) writeInt(ids.count { (it[0].toInt() and 255) <= j })
            sorted.forEach { write(ids[it]) }
            repeat(3) { writeInt(0) } // CRC fields are not used; complete pack and object identities are verified.
            sorted.forEach { writeInt(offsets[it]) }
            write(packHash)
        }
        File(packDir, "$prefix.idx").writeBytes(idx.toByteArray() + digest(idx.toByteArray()))
        File(git, "HEAD").writeText("ref: refs/heads/main\n")
        File(git, "packed-refs").writeText("# pack-refs with: peeled fully-peeled sorted\n${hex(ids[2])} refs/heads/main\n")
        val index = java.nio.ByteBuffer.allocate(84)
        index.putInt(0x44495243).putInt(2).putInt(1)
        index.putInt(36, 0x81a4)
        index.position(52)
        index.put(id("blob", "staged\n".toByteArray())).putShort(7.toShort()).put("code.kt".toByteArray())
        val indexBytes = index.array()
        File(git, "index").writeBytes(indexBytes + digest(indexBytes))
        File(repo, "code.kt").writeText("working\n")

        fun run(mode: String, path: String) = AssistantProjectEvidence.inspect(base, "one", ".", mode, path, "", 0, 5)!!
        assertEquals(hex(ids[2]), run("git_history", ".").getString("head_oid"))
        val status = run("git_status", "code.kt")
        assertEquals("modified", status.getString("staged_state"))
        assertEquals("differs_from_index", status.getString("worktree_state"))
        File(repo, "code.kt").writeText("staged\n")
        assertEquals("matches_index", run("git_status", "code.kt").getString("worktree_state"))
        File(git, "index").writeBytes(indexBytes)
        assertFalse(run("git_status", "code.kt").getBoolean("index_available"))
        File(packDir, "$prefix.pack").appendText("invalid")
        assertFalse(run("git_history", ".").getBoolean("available"))
    }

    private fun objectFile(git: File, type: String, body: ByteArray): String {
        val raw = "$type ${body.size}\u0000".toByteArray() + body
        val id = MessageDigest.getInstance("SHA-1").digest(raw).joinToString("") { "%02x".format(it) }
        val file = File(git, "objects/${id.take(2)}/${id.drop(2)}")
        file.parentFile.mkdirs()
        DeflaterOutputStream(file.outputStream()).use { it.write(raw) }
        return id
    }
}
