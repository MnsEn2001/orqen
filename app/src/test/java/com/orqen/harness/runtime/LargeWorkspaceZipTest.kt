package com.orqen.harness.runtime

import com.orqen.harness.model.RuntimeEvent
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LargeWorkspaceZipTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun real161MiBStoredGameAssetStreamsAndKeepsFolderStructure() {
        val work = tmp.newFolder().toPath()
        val archive = work.resolve("game-assets.zip")
        val chunk = ByteArray(128 * 1024) { (it % 251).toByte() }
        val count = 161 * 8
        val bytes = chunk.size.toLong() * count
        val crc = CRC32().apply { repeat(count) { update(chunk) } }.value
        ZipOutputStream(archive.toFile().outputStream().buffered()).use { zip ->
            val entry = ZipEntry("pack/cave_fang/01_idle/sheet.bin").apply {
                method = ZipEntry.STORED
                size = bytes
                this.crc = crc
            }
            zip.putNextEntry(entry)
            repeat(count) { zip.write(chunk) }
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("pack/other/skip.bin"))
            zip.write(byteArrayOf(42))
        }
        val folder = work.resolve("extracted")
        val result = LargeWorkspaceZip.extract(archive, folder, "pack/cave_fang")
        assertEquals(bytes, result.bytes)
        assertEquals(1, result.files)
        assertEquals(bytes, folder.resolve("01_idle/sheet.bin").toFile().length())
        assertFalse(folder.resolve("pack/other").toFile().exists())
    }

    @Test fun sparseTenGiBZip64Uses64BitOffsetsForListingAndExtraction() {
        val work = tmp.newFolder()
        val file = work.resolve("large.zip")
        val name = "pack/cave_fang/idle.png".encodeToByteArray()
        val body = byteArrayOf(11, 22, 33)
        val crc = CRC32().apply { update(body) }.value.toInt()
        fun block(length: Int, set: ByteBuffer.() -> Unit): ByteArray =
            ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN).apply(set).array()
        fun ByteBuffer.short(v: Int) = putShort(v.toShort())
        val local = block(30 + name.size + body.size) {
            putInt(0x04034b50); short(45); short(0); short(0); putInt(0)
            putInt(crc); putInt(body.size); putInt(body.size); short(name.size); short(0)
            put(name); put(body)
        }
        val centralSize = 46 + name.size + 12
        val offset = LargeWorkspaceZip.MAX_ARCHIVE_BYTES - local.size - centralSize - 56 - 20 - 22
        val cpos = offset + local.size
        val central = block(centralSize) {
            putInt(0x02014b50); short(45); short(45); short(0); short(0); putInt(0)
            putInt(crc); putInt(body.size); putInt(body.size); short(name.size); short(12)
            short(0); short(0); short(0); putInt(0); putInt(-1); put(name)
            short(1); short(8); putLong(offset)
        }
        RandomAccessFile(file, "rw").use { out ->
            out.seek(offset)
            out.write(local); out.write(central)
            val here = out.filePointer
            out.write(block(56) {
                putInt(0x06064b50); putLong(44L); short(45); short(45); putInt(0); putInt(0)
                putLong(1); putLong(1); putLong(central.size.toLong()); putLong(cpos)
            })
            out.write(block(20) { putInt(0x07064b50); putInt(0); putLong(here); putInt(1) })
            out.write(block(22) {
                putInt(0x06054b50); short(0); short(0); short(1); short(1)
                putInt(central.size); putInt(-1); short(0)
            })
        }
        assertEquals(LargeWorkspaceZip.MAX_ARCHIVE_BYTES, file.length())
        val tools = ManagedProjectTools(work.toPath())
        val rows = JSONObject(tools.prepare("read_zip", JSONObject().put("path", "large.zip")).perform())
        assertEquals("pack/cave_fang/idle.png", rows.getJSONArray("asset_entries").getString(0))
        val result = tools.expandZip("large.zip", "ready", "pack/cave_fang", {}, {})
        assertEquals(3L, result.bytes)
        assertArrayEquals(body, work.resolve("ready/idle.png").readBytes())
    }

    @Test fun rejectsTraversalProtectedPathsExistingDestinationsAndCancellation() {
        val work = tmp.newFolder().toPath()
        val archive = work.resolve("assets.zip")
        for (name in listOf("../outside", "safe/.git/config", "/absolute", "a\\b")) {
            writeZip(archive.toFile(), name)
            assertThrows(IllegalArgumentException::class.java) { LargeWorkspaceZip.extract(archive, work.resolve("output")) }
            assertFalse(work.resolve("output").toFile().exists())
        }
        writeZip(archive.toFile(), "cave/asset.bin")
        val existing = work.resolve("exists").toFile().apply { mkdir(); resolve("marker").writeText("keep") }
        assertThrows(IllegalArgumentException::class.java) { LargeWorkspaceZip.extract(archive, existing.toPath()) }
        var copied = false
        assertThrows(IllegalStateException::class.java) {
            LargeWorkspaceZip.extract(archive, work.resolve("cancelled"),
                check = { check(!copied) }, progress = { copied = true })
        }
        assertEquals("keep", existing.resolve("marker").readText())
        assertTrue(work.toFile().listFiles()!!.none { it.name.startsWith(".orqen-unzip") })
        assertFalse(work.resolve("cancelled").toFile().exists())
    }

    @Test fun managedRuntimeCanExtractScopedAssetsWithoutPython() = runBlocking {
        val work = tmp.newFolder()
        writeZip(work.resolve("assets.zip"), "pack/01_idle/asset.bin")
        val selected = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val route = ManagedDshRoute.from(selected)!!
        val events = mutableListOf<RuntimeEvent>()
        var turns = 0
        val session = ManagedDshSession({ _, _, _, messages, tools, _ ->
            assertTrue(tools.toString().contains("extract_zip"))
            val message = JSONObject().put("role", "assistant")
            if (turns++ == 0) {
                val function = JSONObject().put("name", "extract_zip")
                    .put("arguments", """{"path":"assets.zip","destination":"assets","prefix":"pack"}""")
                message.put("tool_calls", JSONArray().put(JSONObject().put("id", "z1").put("function", function)))
            } else {
                assertEquals("asset", work.resolve("assets/01_idle/asset.bin").readText())
                assertTrue(messages.toString().contains("destination"))
                message.put("content", "Extracted.")
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("p", "s", work.toPath(), selected, route, PermissionMode.FULL_ACCESS, "fixture",
            "Extract selected assets.zip into assets", { false }, { _, _ -> "" },
            scopedWorkspaceValid = { true }) { events += it }
        assertEquals(2, turns)
        assertTrue(events.filterIsInstance<RuntimeEvent.ToolCompleted>().any { it.toolName == "extract_zip" && it.succeeded == true })
    }

    private fun writeZip(file: File, name: String) = ZipOutputStream(file.outputStream()).use {
        it.putNextEntry(ZipEntry(name)); it.write("asset".encodeToByteArray()); it.closeEntry()
    }
}
