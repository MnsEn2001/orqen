package com.orqen.harness.companion

import org.json.JSONObject

/** Some compatible providers emit integral JSON values despite a string field schema.
 * Canonicalize only known scheduling numerals. No coercion of IDs, instructions,
 * booleans, decimals or arbitrary/free-form model text. The normal schema and
 * host-side range/route/review rules still validate the result. */
internal object CompanionArguments {
    private val scheduling = setOf("companion_schedule_reminder", "companion_schedule_project", "companion_monitor_project")
    private val integral = Regex("0|[1-9][0-9]{0,4}")
    fun normalize(name: String?, source: JSONObject): JSONObject {
        if (name !in scheduling) return source
        val result = JSONObject().also { copy -> source.keys().forEach { key -> copy.put(key, source.get(key)) } }
        for (key in listOf("delay_minutes", "repeat_minutes", "max_runs")) {
            val raw = result.opt(key)
            if (raw is Number && integral.matches(raw.toString())) result.put(key, raw.toString())
        }
        return result
    }
}
