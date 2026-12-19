package com.orqen.harness.backup

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import com.orqen.harness.data.ApiKeyVault
import com.orqen.harness.runtime.AgentEventStore
import com.orqen.harness.runtime.DurableRunKey
import com.orqen.harness.runtime.PortableAgentHistory
import java.io.File
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class PortableAndroidBackupTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @get:Rule val temp = TemporaryFolder()

    @Test fun providerCredentialsKeepPoolOrderAndSelectedKeyAfterReEncryption() {
        val vault = ApiKeyVault(app, SecretKeySpec(ByteArray(32) { 1 }, "AES"))
        val a = vault.add("provider", "First", "test-a")
        val b = vault.add("provider", "Second", "test-b")
        assertTrue(vault.activate("provider", b.id))
        val backup = vault.exportAll()
        val restored = ApiKeyVault(app, SecretKeySpec(ByteArray(32) { 2 }, "AES"))
        restored.importAll(backup)
        assertEquals(listOf(a.id, b.id), restored.list("provider").map { it.id })
        assertEquals("test-b", restored.get("provider"))
    }

    @Test fun typedSettingsKeepProjectMappingsAndExcludePendingBuilds() {
        fun prefs(name: String) = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        prefs("project_provider_bindings").edit().putString("project-x", "provider-p").commit()
        prefs("project_mcp_grants").edit().putStringSet("project-x", setOf("server-1")).commit()
        prefs("orqen_cloud_build").edit()
            .putString("pending:project-x/chat-y", "{}")
            .putString("record:finished", JSONObject().put("status", "SUCCEEDED").toString())
            .putString("record:unfinished", JSONObject().put("status", "PUSHING_CHANGES").toString())
            .commit()
        val stores = PortableBackupSettings(app)
        val snapshot = stores.export()
        assertFalse(snapshot.getJSONObject("orqen_cloud_build").has("pending:project-x/chat-y"))
        listOf("project_provider_bindings", "project_mcp_grants", "orqen_cloud_build").forEach {
            prefs(it).edit().clear().commit()
        }
        stores.restore(snapshot)
        assertEquals("provider-p", prefs("project_provider_bindings").getString("project-x", null))
        assertEquals(setOf("server-1"), prefs("project_mcp_grants").getStringSet("project-x", null))
        assertTrue(prefs("orqen_cloud_build").contains("record:finished"))
        assertFalse(prefs("orqen_cloud_build").contains("record:unfinished"))
    }

    @Test fun fullEncryptedTransferAcrossInstallationsKeepsWorkspaceChatSkillAndProviderCredentials() {
        fun install(name: String) = object : ContextWrapper(app) {
            private val root = temp.newFolder(name)
            override fun getNoBackupFilesDir() = File(root, "private").apply { mkdirs() }
            override fun getFilesDir() = File(root, "files").apply { mkdirs() }
            override fun getSharedPreferences(key: String?, mode: Int) =
                app.getSharedPreferences("$name-$key", mode)
        }
        val original = install("before")
        val destination = install("after")
        class Stores(val context: Context, keyByte: Byte, private var data: JSONObject = JSONObject()) : BackupStores {
            val vault = ApiKeyVault(context, SecretKeySpec(ByteArray(32) { keyByte }, "AES"))
            val settings = PortableBackupSettings(context)
            val history = PortableAgentHistory(context)
            override fun exportPrefs() = data
            override fun importPrefs(prefs: JSONObject) { data = prefs }
            override fun exportSecrets() = vault.exportAll()
            override fun importSecrets(secrets: JSONObject) = vault.importAll(secrets)
            override fun exportPortableSettings() = settings.export()
            override fun importPortableSettings(settings: JSONObject) = this.settings.restore(settings)
            override fun exportRunHistory(destination: File, checkCancelled: () -> Unit) = history.export(destination, checkCancelled)
            override fun restoreRunHistory(source: File) = history.restore(source)
        }
        val data = JSONObject().put("projects_json", JSONObject().put("t", "string").put("v",
            JSONArray().put(JSONObject().put("id", "project-x")).toString()))
        val before = Stores(original, 1, data)
        val after = Stores(destination, 2)
        before.vault.put("provider-x", "example-not-a-real-key")
        original.getSharedPreferences("project_provider_bindings", 0).edit().putString("project-x", "provider-x").commit()
        original.getSharedPreferences("project_mcp_grants", 0).edit().putStringSet("project-x", setOf("mcp-x")).commit()
        val workspace = "workspaces/project-x/hello.txt"
        val chat = "chats/project-x/index.json"
        val skill = "skills/example/SKILL.md"
        for (path in listOf(workspace, chat, skill)) File(original.filesDir, path).apply {
            parentFile.mkdirs()
            writeText(path)
        }
        val run = DurableRunKey("project-x", "chat", "task", "transfer-run")
        AgentEventStore(original).use { it.write(run, "session", "tool_completed", "receipt", toolCallId = "tool") }
        val backup = temp.newFile("roundtrip.mhbackup")
        val password = "backup-password".toCharArray()
        backup.outputStream().use {
            BackupManager(original.filesDir, before, "1.2.41", 2144, privateDir = original.noBackupFilesDir)
                .createBackup(it, password)
        }
        val summary = backup.inputStream().use {
            BackupManager(destination.filesDir, after, "1.2.41", 2144, privateDir = destination.noBackupFilesDir)
                .restore(it, password, includeSettings = true)
        }
        assertTrue(summary.fullSnapshot)
        for (path in listOf(workspace, chat, skill)) assertEquals(path, File(destination.filesDir, path).readText())
        assertEquals("example-not-a-real-key", after.vault.get("provider-x"))
        assertEquals(data.toString(), after.exportPrefs().toString())
        assertEquals("provider-x", destination.getSharedPreferences("project_provider_bindings", 0).getString("project-x", null))
        assertEquals(setOf("mcp-x"), destination.getSharedPreferences("project_mcp_grants", 0).getStringSet("project-x", null))
        AgentEventStore(destination).use { assertEquals("receipt", it.replay(run.runId, 0).single().payload) }
    }

    @Test fun eventHistorySnapshotPreservesToolReceiptsWithoutExecutingThem() {
        fun context(path: File) = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir(): File = path
        }
        val original = context(temp.newFolder("original"))
        val target = context(temp.newFolder("destination"))
        val run = DurableRunKey("p", "chat", "task", "portable-run")
        AgentEventStore(original).use { it.write(run, "session", "tool_completed", "receipt", toolCallId = "id") }
        val transfer = temp.newFile()
        assertTrue(PortableAgentHistory(original).export(transfer) {})
        PortableAgentHistory(target).restore(transfer)
        AgentEventStore(target).use {
            assertEquals(run, it.load("p", "chat")?.run)
            assertEquals("receipt", it.replay(run.runId, 0).single().payload)
        }
    }
}
