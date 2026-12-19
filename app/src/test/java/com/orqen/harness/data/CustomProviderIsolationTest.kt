package com.orqen.harness.data

import android.app.Application
import android.content.Context
import com.orqen.harness.model.*
import com.orqen.harness.runtime.ParallelProjectPolicy
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class CustomProviderIsolationTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val store get() = AppPreferences(app)
    private val vault get() = ApiKeyVault(app, SecretKeySpec(ByteArray(32) { 4 }, "AES"))
    private fun entry(name: String, url: String = "https://demo.example/v1") =
        CustomProviderProfile(name = name, baseUrl = url, model = "demo")
    @Before fun clear() {
        listOf("orqen_preferences", "orqen_secrets").forEach {
            app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test fun twoProfilesAtEvenTheSameUrlDoNotReadOrRotateEachOthersKeys() {
        val a = entry("A").provider(); val b = entry("B").provider()
        val keys = vault
        keys.add(a.credentialScope()!!, "first", "synthetic-key-a")
        val backup = keys.add(a.credentialScope()!!, "backup", "synthetic-key-a2")
        keys.put(b.credentialScope()!!, "synthetic-key-b")
        assertTrue(keys.activate(a.credentialScope()!!, backup.id))
        assertEquals("synthetic-key-a2", keys.forProvider(a))
        assertEquals("synthetic-key-b", keys.forProvider(b))
        assertNotEquals(a.selectionId, b.selectionId)
        assertFalse(ParallelProjectPolicy.sharesProfile(a, b))
        assertEquals(listOf(b, a), ParallelProjectPolicy.orderProfiles(a, listOf(a, b)))
    }

    @Test fun changingHostOrBasePathNeverReusesKeyOrHeaders() {
        val record = entry("A")
        val a = record.provider(); val keys = vault
        keys.put(a.credentialScope()!!, "synthetic-key-a")
        store.saveScopedCustomHeaders(keys, a, "X-Fake: A-only")
        val changed = record.copy(baseUrl = "https://demo.example/v2")
        assertNull(keys.forProvider(changed.provider()))
        assertNull(keys.forProvider(record.copy(baseUrl = "https://other.example/v1").provider()))
        assertEquals("", store.customProfile(keys, changed).customHeaders)
        assertEquals("X-Fake: A-only", store.customProfile(keys, record).customHeaders)
        assertEquals("synthetic-key-a", keys.forProvider(record.copy(baseUrl = record.baseUrl + "/").provider()))
    }

    @Test fun migrationPreservesMetadataButDoesNotAssignLegacyMixedKeys() {
        app.getSharedPreferences("orqen_preferences", Context.MODE_PRIVATE).edit()
            .putString("provider_deepseek_harness_kind", "CUSTOM")
            .putString("provider_deepseek_harness_base_url", "https://legacy.example/v1")
            .putString("provider_deepseek_harness_model", "legacy-model").commit()
        val keys = vault
        keys.put("CUSTOM", "synthetic-legacy-mixed-key")
        val provider = store.loadProvider(keys, AgentKind.DEEPSEEK_HARNESS)
        assertEquals("legacy-model", provider.model)
        assertNotNull(provider.customProfileId)
        assertEquals("https://legacy.example/v1", provider.resolvedBaseUrl)
        assertFalse(provider.hasSecret)
        assertNull(keys.forProvider(provider))
        assertNull(keys.forProvider(ProviderProfile(ProviderKind.CUSTOM, provider.baseUrl, provider.model)))
        assertEquals("synthetic-legacy-mixed-key", keys.get("CUSTOM"))
    }

    @Test fun deleteSelectedProfileDoesNotActivateOrDeleteTheOtherOne() {
        val a = entry("A"); val b = entry("B")
        val preferences = store; val keys = vault
        keys.put(a.provider().credentialScope()!!, "synthetic-a")
        keys.put(b.provider().credentialScope()!!, "synthetic-b")
        assertTrue(preferences.saveCustomProvider(a))
        assertTrue(preferences.saveCustomProvider(b))
        preferences.saveProvider(a.provider(), AgentKind.DEEPSEEK_HARNESS)
        assertEquals(a.id, AppPreferences(app).loadProvider(keys, AgentKind.DEEPSEEK_HARNESS).customProfileId)
        assertTrue(preferences.deleteCustomProvider(a.id))
        keys.removeCustomProfile(a.id)
        assertNull(keys.forProvider(a.provider()))
        assertEquals("synthetic-b", keys.forProvider(b.provider()))
        assertNotEquals(b.id, preferences.loadProvider(keys, AgentKind.DEEPSEEK_HARNESS).customProfileId)
        assertEquals(listOf(b.id), AppPreferences(app).customProviders().map { it.id })
        assertFalse(preferences.exportAll().toString().contains("synthetic-b"))
    }
}
