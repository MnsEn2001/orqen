package com.orqen.harness.runtime

import org.json.JSONArray
import org.json.JSONObject

/** A short user-facing checklist, not private model reasoning and not a file or shell action. */
internal object ManagedWorkPlan {
    const val TOOL_NAME = "work_plan"
    const val EVENT_TITLE = "Orqen work plan"
    const val ANDROID_BUILD_HANDOFF = "ORQEN_MANAGED_PLAN_INCOMPLETE: Android build verification required."
    const val STEP_TOOL = "work_step"
    const val TOOL_GROUP = "request_tool_group"
    const val REVISE_STEP = "revise_work_step"

    private fun field(type: String) = JSONObject().put("type", type)
    private fun schema(name: String, summary: String, props: JSONObject, required: List<String>): JSONObject {
        val params = JSONObject().put("type", "object")
            .put("properties", props).put("required", JSONArray(required))
        val fn = JSONObject().put("name", name).put("description", summary).put("parameters", params)
        return JSONObject().put("type", "function").put("function", fn)
    }

    fun stepDefinition() = schema(STEP_TOOL,
        "Start the next numbered step, or mark it done only after actual tool evidence. Use blocked only when a concrete missing prerequisite prevents progress, never because implementation is still incomplete.",
        JSONObject().put("step", field("integer")).put("state", field("string")
            .put("enum", JSONArray(listOf("start", "done", "blocked")))).put("reason", field("string")),
        listOf("step", "state"))

    fun groupDefinition() = schema(TOOL_GROUP,
        "Request a missing tool group for the next exchange. This does not grant permission or execute anything.",
        JSONObject().put("group", field("string").put("enum", JSONArray(listOf("read", "edit", "verify", "install", "delete")))),
        listOf("group"))

    fun revisionDefinition() = schema(REVISE_STEP,
        "Revise one unstarted future step when new evidence changes the approach. Keep its number and never remove verification.",
        JSONObject().put("step", field("integer")).put("title", field("string"))
            .put("requires_check", field("boolean")).put("reason", field("string")),
        listOf("step", "title", "reason"))

    data class Revision(val index: Int, val title: String, val requiresCheck: Boolean, val reason: String)

    fun parseRevision(raw: String): Revision? {
        if (raw.length !in 1..500) return null
        val value = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (value.keys().asSequence().any { it !in setOf("step", "title", "requires_check", "reason") }) return null
        val index = (value.opt("step") as? Int)?.takeIf { it in 1..8 } ?: return null
        val cleanTitle = (value.opt("title") as? String)?.let { cleanLine(it, 110) } ?: return null
        val cleanReason = (value.opt("reason") as? String)?.let { cleanLine(it, 120) } ?: return null
        if (value.has("requires_check") && value.opt("requires_check") !is Boolean) return null
        return Revision(index, cleanTitle, value.optBoolean("requires_check"), cleanReason)
    }

    private fun cleanLine(raw: String, max: Int): String? {
        val line = raw.trim()
        if (line.length !in 1..max || line.any(Char::isISOControl) || line.contains("`")) return null
        return redactSecrets(line)
    }

    fun definition(): JSONObject = schema(TOOL_NAME,
        "Show 2–8 concrete user-facing steps before changing project files; name the relevant parts and how to verify them. Optionally declare each step's real prerequisites with after: a map from step number to earlier step numbers. Only use [] for genuinely independent work. Omitted steps keep normal order. Start the next eligible step without waiting.",
        JSONObject().put("steps", field("array").put("items", field("string")).put("minItems", 2).put("maxItems", 8))
            .put("checks", field("array").put("items", field("integer")))
            .put("after", field("object").put("additionalProperties", field("array").put("items", field("integer")))),
        listOf("steps"))

    data class Parsed(val steps: List<String>, val checks: Set<Int>, val after: Map<Int, Set<Int>>)

    fun parse(raw: String): String? = parsePlan(raw)?.steps?.mapIndexed { i, line ->
        "${i + 1}. $line"
    }?.joinToString("\n")

    fun parsePlan(raw: String): Parsed? {
        if (raw.length !in 1..2700) return null
        val input = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (input.keys().asSequence().any { it !in setOf("steps", "checks", "after") }) return null
        val steps = input.optJSONArray("steps") ?: return null
        if (steps.length() !in 2..8) return null
        val clean = (0 until steps.length()).map { index ->
            (steps.opt(index) as? String)?.let { cleanLine(it, 110) } ?: return null
        }
        if (clean.distinct().size != clean.size) return null
        val checkIndices = input.optJSONArray("checks")
        if (input.has("checks") && checkIndices == null) return null
        val checks = (0 until (checkIndices?.length() ?: 0)).map { i ->
            (checkIndices?.opt(i) as? Int)?.takeIf { it in 1..clean.size } ?: return null
        }.toSet()
        val dependencies = input.optJSONObject("after")
        if (input.has("after") && dependencies == null) return null
        val after = linkedMapOf<Int, Set<Int>>()
        if (dependencies != null) dependencies.keys().forEach { key ->
            val index = key.toIntOrNull()?.takeIf { it in 1..clean.size && it.toString() == key } ?: return null
            val items = dependencies.optJSONArray(key)?.takeIf { it.length() < index } ?: return null
            val ids = (0 until items.length()).map { i ->
                (items.opt(i) as? Int)?.takeIf { it in 1 until index } ?: return null
            }
            if (ids.distinct().size != ids.size) return null
            after[index] = ids.toSet()
        }
        return Parsed(clean, checks, after)
    }
}
