package com.orqen.harness.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ApiKeyVault internal constructor(context: Context, private val testKey: SecretKey?) {
    constructor(context: Context) : this(context, null)
    private val preferences = context.getSharedPreferences("orqen_secrets", Context.MODE_PRIVATE)
    private val alias = "orqen-provider-key"

    @Synchronized
    fun put(providerId: String, secret: String) {
        if (secret.isBlank()) return
        val entries = ensurePool(providerId)
        val active = entries.firstOrNull { it.id == activeId(providerId) } ?: entries.firstOrNull()
        if (active == null) {
            add(providerId, "Primary", secret)
        } else {
            putEncrypted(secretKey(providerId, active.id), secret)
        }
    }

    @Synchronized
    fun add(providerId: String, name: String, secret: String): ApiKeyInfo {
        require(secret.isNotBlank()) { "API key cannot be empty" }
        val entries = ensurePool(providerId).toMutableList()
        val entry = ApiKeyInfo(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "API key ${entries.size + 1}" }.take(60),
            isActive = entries.isEmpty(),
        )
        putEncrypted(secretKey(providerId, entry.id), secret)
        entries += entry.copy(isActive = false)
        savePool(providerId, entries)
        if (entries.size == 1) setActiveId(providerId, entry.id)
        return entry.copy(isActive = entries.size == 1)
    }

    @Synchronized
    fun list(providerId: String): List<ApiKeyInfo> {
        val entries = ensurePool(providerId)
        val active = activeId(providerId) ?: entries.firstOrNull()?.id
        return entries.map { it.copy(isActive = it.id == active) }
    }

    @Synchronized
    fun credentials(providerId: String): List<ApiKeyCredential> = list(providerId).mapNotNull { info ->
        getEncrypted(secretKey(providerId, info.id))?.let { secret ->
            ApiKeyCredential(info.id, info.name, secret, info.isActive)
        }
    }.sortedByDescending(ApiKeyCredential::isActive)

    @Synchronized
    fun activate(providerId: String, keyId: String): Boolean {
        if (ensurePool(providerId).none { it.id == keyId }) return false
        setActiveId(providerId, keyId)
        return true
    }

    @Synchronized
    fun remove(providerId: String, keyId: String) {
        val remaining = ensurePool(providerId).filterNot { it.id == keyId }
        removeEncrypted(secretKey(providerId, keyId))
        savePool(providerId, remaining)
        if (activeId(providerId) == keyId) {
            preferences.edit().remove(activeKey(providerId)).apply()
            remaining.firstOrNull()?.let { setActiveId(providerId, it.id) }
        }
    }

    /** Decrypted copy of every saved key, grouped by provider, for password-protected backups. */
    @Synchronized
    fun exportAll(): JSONObject {
        val all = preferences.all.keys
        val providers = all.filter { it.endsWith(".pool") }.map { it.removeSuffix(".pool") } +
            all.filter { it.endsWith(".value") && ".pool." !in it }.map { it.removeSuffix(".value") }
        val result = JSONObject()
        providers.distinct().forEach { providerId ->
            val keys = JSONArray()
            val entries = list(providerId)
            if (entries.isEmpty() && preferences.contains("$providerId.value")) {
                error("A saved credential could not be read for backup")
            }
            entries.forEach { entry ->
                val secret = getEncrypted(secretKey(providerId, entry.id))
                    ?: error("A saved credential could not be read for backup")
                keys.put(JSONObject().put("id", entry.id).put("name", entry.name)
                    .put("secret", secret).put("active", entry.isActive))
            }
            if (keys.length() > 0) result.put(providerId, keys)
        }
        return result
    }

    /** Replaces every saved key with [backup], re-encrypting each with this device's Keystore key. */
    @Synchronized
    fun importAll(backup: JSONObject) {
        // Build a complete encrypted update before replacing any stored credential.
        val editor = preferences.edit().clear()
        for (providerId in backup.keys()) {
            val keys = backup.getJSONArray(providerId)
            val pool = JSONArray()
            val ids = mutableSetOf<String>()
            var active: String? = null
            for (index in 0 until keys.length()) {
                val item = keys.getJSONObject(index)
                val id = item.optString("id").ifBlank { UUID.randomUUID().toString() }
                val secret = item.getString("secret")
                check(ids.add(id) && cleanSecret(secret).isNotBlank()) { "Invalid saved credential in backup" }
                encryptInto(editor, secretKey(providerId, id), secret)
                pool.put(JSONObject().put("id", id).put("name", item.optString("name").ifBlank { "API key" }))
                if (item.optBoolean("active")) active = id
            }
            if (pool.length() == 0) continue
            editor.putString(poolKey(providerId), pool.toString())
                .putString(activeKey(providerId), active ?: pool.getJSONObject(0).getString("id"))
        }
        check(editor.commit()) { "Could not save restored credentials" }
    }

    private fun putEncrypted(storageId: String, secret: String) =
        encryptInto(preferences.edit(), storageId, secret).apply()

    private fun encryptInto(
        editor: android.content.SharedPreferences.Editor, storageId: String, secret: String,
    ): android.content.SharedPreferences.Editor {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(cleanSecret(secret).toByteArray(Charsets.UTF_8))
        return editor.putString("$storageId.iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("$storageId.value", Base64.encodeToString(encrypted, Base64.NO_WRAP))
    }

    fun contains(providerId: String): Boolean = get(providerId) != null

    @Synchronized
    fun remove(providerId: String) {
        ensurePool(providerId).forEach { removeEncrypted(secretKey(providerId, it.id)) }
        preferences.edit()
            .remove("$providerId.iv")
            .remove("$providerId.value")
            .remove(poolKey(providerId))
            .remove(activeKey(providerId))
            .apply()
    }

    @Synchronized
    fun get(providerId: String): String? {
        val active = list(providerId).firstOrNull { it.isActive } ?: return null
        return getEncrypted(secretKey(providerId, active.id))
    }

    /** Removes only this Custom profile, including retired route scopes and encrypted headers. */
    @Synchronized
    internal fun removeCustomProfile(id: String) {
        if (!com.orqen.harness.model.isCustomProviderId(id)) return
        val prefix = "custom-profile:$id:"
        val editor = preferences.edit()
        preferences.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.commit()
    }

    private fun getEncrypted(storageId: String): String? = runCatching {
        val iv = Base64.decode(preferences.getString("$storageId.iv", null), Base64.NO_WRAP)
        val encrypted = Base64.decode(preferences.getString("$storageId.value", null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        // Also clean on read so keys saved before this fix (e.g. a token wrapped across lines) still work.
        cleanSecret(cipher.doFinal(encrypted).toString(Charsets.UTF_8))
    }.getOrNull()

    /**
     * API keys and OAuth tokens never contain whitespace. Terminals often wrap long tokens such as
     * `claude setup-token` output, so pasted secrets can include line breaks or a "Bearer " prefix.
     */
    private fun cleanSecret(secret: String): String =
        secret.trim().removePrefix("Bearer ").removePrefix("bearer ").filterNot(Char::isWhitespace)

    private fun removeEncrypted(storageId: String) {
        preferences.edit().remove("$storageId.iv").remove("$storageId.value").apply()
    }

    private fun ensurePool(providerId: String): List<ApiKeyInfo> {
        readPool(providerId).takeIf(List<ApiKeyInfo>::isNotEmpty)?.let { return it }
        if (!preferences.contains("$providerId.value")) return emptyList()
        val legacySecret = getEncrypted(providerId) ?: return emptyList()
        val legacy = ApiKeyInfo("legacy", "Primary", true)
        // A Keystore failure here runs during app start-up; never let it crash the app (#85).
        runCatching { putEncrypted(secretKey(providerId, legacy.id), legacySecret) }
            .onFailure { return emptyList() }
        savePool(providerId, listOf(legacy))
        setActiveId(providerId, legacy.id)
        return listOf(legacy)
    }

    private fun readPool(providerId: String): List<ApiKeyInfo> = runCatching {
        val array = JSONArray(preferences.getString(poolKey(providerId), "[]"))
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { item ->
                val id = item.optString("id")
                if (id.isBlank()) null else ApiKeyInfo(id, item.optString("name").ifBlank { "API key" })
            }
        }
    }.getOrDefault(emptyList())

    private fun savePool(providerId: String, entries: List<ApiKeyInfo>) {
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name)) }
        preferences.edit().putString(poolKey(providerId), array.toString()).apply()
    }

    private fun activeId(providerId: String): String? = preferences.getString(activeKey(providerId), null)
    private fun setActiveId(providerId: String, id: String) = preferences.edit().putString(activeKey(providerId), id).apply()
    private fun poolKey(providerId: String) = "$providerId.pool"
    private fun activeKey(providerId: String) = "$providerId.active"
    private fun secretKey(providerId: String, id: String) = "$providerId.pool.$id"

    private fun getOrCreateKey(): SecretKey {
        testKey?.let { return it }
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }
}

data class ApiKeyInfo(val id: String, val name: String, val isActive: Boolean = false)

data class ApiKeyCredential(val id: String, val name: String, val secret: String, val isActive: Boolean)
