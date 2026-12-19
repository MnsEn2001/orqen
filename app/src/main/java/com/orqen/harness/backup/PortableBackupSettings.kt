package com.orqen.harness.backup

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Logical values only; never copy raw preference files, Android Keystore, or process flags. */
internal class PortableBackupSettings(private val context: Context) {
    fun export(): JSONObject = JSONObject().apply {
        stores.forEach { name ->
            val data = JSONObject()
            prefs(name).all.forEach valueLoop@{ (key, value) ->
                if (!isPortable(name, key, value)) return@valueLoop
                val encoded = when (value) {
                    is Boolean -> "bool" to value
                    is Int -> "int" to value
                    is Long -> "long" to value
                    is Float -> "float" to value.toDouble()
                    is String -> "string" to value
                    is Set<*> -> "set" to JSONArray(value.filterIsInstance<String>())
                    else -> return@valueLoop
                }
                data.put(key, JSONObject().put("type", encoded.first).put("value", encoded.second))
            }
            put(name, data)
        }
    }

    fun restore(backup: JSONObject) {
        for (name in stores) {
            val values = backup.optJSONObject(name) ?: continue
            val edit = prefs(name).edit().clear()
            for (key in values.keys()) {
                val entry = values.getJSONObject(key)
                if (!isPortable(name, key, entry.opt("value"))) continue
                when (entry.getString("type")) {
                    "bool" -> edit.putBoolean(key, entry.getBoolean("value"))
                    "int" -> edit.putInt(key, entry.getInt("value"))
                    "long" -> edit.putLong(key, entry.getLong("value"))
                    "float" -> edit.putFloat(key, entry.getDouble("value").toFloat())
                    "string" -> edit.putString(key, entry.getString("value"))
                    "set" -> entry.getJSONArray("value").let { array ->
                        edit.putStringSet(key, (0 until array.length()).map(array::getString).toSet())
                    }
                    else -> throw InvalidBackupException("Unsupported setting type")
                }
            }
            check(edit.commit()) { "Could not save restored settings" }
        }
    }

    // Keep repository associations/preferences and dedup receipts, not a remote build waiting to
    // be redispatched or a stale notification request.
    private fun isPortable(store: String, key: String, value: Any?): Boolean {
        if (store != "orqen_cloud_build") return true
        if (key.startsWith("record:")) return (value as? String)?.let {
            runCatching { JSONObject(it).optString("status") in setOf("SUCCEEDED", "FAILED", "BLOCKED", "IDLE") }
                .getOrDefault(false)
        } == true
        return key.startsWith("repository:") || key.startsWith("settings:") || key.startsWith("remote_dispatch:") ||
            key.startsWith("dispatched_sha:") || key.startsWith("completion_notified:")
    }

    private fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private companion object {
        val stores = listOf(
            "orqen_appearance", "orqen_call_setup", "runtime_chip",
            "orqen_skill_installs", "custom_model_pricing", "chat_model_selection",
            "project_provider_bindings", "global_assistant_provider_binding",
            "project_mcp_grants", "assistant_access", "activity_timeline_expansion",
            "central-memory-controls", "orqen_cloud_build",
        )
    }
}
