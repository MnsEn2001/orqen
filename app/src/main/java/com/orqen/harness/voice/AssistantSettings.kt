package com.orqen.harness.voice

import android.content.Context
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.intelligence.ContextWindowPreset
import com.orqen.harness.intelligence.ManagedRunTokenLimits
import com.orqen.harness.runtime.AiReplyLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

/** Static metadata + explicit repository adapters (VoiceProjectRoute). Unbound keys never appear. */
internal object AssistantSettings {
    private data class Setting(val key: String, val category: String, val title: String, val tags: String,
                               val type: String, val default: String?, val choices: Set<String> = emptySet(),
                               val review: Boolean = false, val nextRun: Boolean = false, val writable: Boolean = true)
    private val boolean = setOf("true", "false")
    private fun flag(key: String, category: String, title: String, tags: String, default: Boolean,
                     nextRun: Boolean = false) =
        Setting(key, category, title, tags, "boolean", default.toString(), boolean, nextRun = nextRun)
    private fun color(key: String, title: String, tags: String) =
        Setting(key, "appearance", title, tags, "color", "default")
    private val entries = listOf(
        Setting("theme", "appearance", "App light/dark theme", "ธีม มืด สว่าง ระบบ mode dark light system",
            "enum", "dark", setOf("system", "light", "dark")),
        color("primary_color", "Primary app color", "สีหลัก เปลี่ยนสีแอป แอบ สีแอป สี แอป ม่วง ฟ้า app colour accent primary"),
        color("accent_color", "Accent color", "สีเสริม accent"),
        color("background_color", "Background color", "พื้นหลัง ดำ background"),
        color("surface_color", "Surface color", "พื้นผิว surface"),
        color("text_color", "Text color", "สีข้อความ ตัวอักษร text"),
        color("user_message_color", "User message color", "สีข้อความผู้ใช้ bubble user"),
        color("assistant_message_color", "Assistant message color", "สีข้อความผู้ช่วย สีข้อความ AI bubble assistant"),
        color("activity_color", "Activity color", "สีกิจกรรม timeline activity"),
        flag("dynamic_color", "appearance", "Use Android colors", "สีตามโทรศัพท์ dynamic color", false),
        Setting("font_scale", "appearance", "App text scale", "ขนาด ตัวหนังสือ ตัวอักษร font size text scale", "float", "1"),
        Setting("ui_density", "appearance", "UI density", "ความหนาแน่น density", "float", "1"),
        flag("animations", "appearance", "Animations", "ภาพเคลื่อนไหว animation", true),
        Setting("speech_rate", "voice", "AI speech speed", "เสียง พูดช้า พูดเร็ว ความเร็ว TTS speech rate speed", "float", "1.0", nextRun = true),
        Setting("app_language", "general", "App display language", "ภาษาแอป เมนู app language locale",
            "enum", "system", com.orqen.harness.ui.theme.AppLanguage.entries.map { it.code }.toSet(), writable = false),
        Setting("global_provider_configured", "providers", "Global Assistant managed route and credential configured",
            "ผู้ให้บริการ global provider configured readiness", "boolean", null, boolean, writable = false),
        Setting("github_connected", "build_and_development", "GitHub connection configured",
            "เชื่อมต่อ github build repository", "boolean", "false", boolean, writable = false),
        Setting("notifications_allowed", "notifications", "Android notification delivery allowed",
            "แจ้งเตือน notification allowed", "boolean", null, boolean, writable = false),
        Setting("storage_available_mib", "storage", "Available app storage (MiB)",
            "พื้นที่จัดเก็บ storage available disk", "integer", null, writable = false),
        flag("tool_output_optimization", "intelligence", "Tool output optimization", "ลดผลเครื่องมือ โทเคน optimization", true, true)
            .copy(review = true),
        Setting("reply_language", "general", "AI reply language", "ภาษาที่ AI ตอบ language",
            "enum", "automatic", setOf("automatic") + AiReplyLanguage.choices),
        flag("auto_compact", "context", "Automatic context compaction", "ย่อบริบท compact RAM", true, true),
        Setting("context_preset", "context", "Context window preset", "บริบท ขนาด context window",
            "enum", "auto", ContextWindowPreset.entries.filter { it != ContextWindowPreset.CUSTOM }.map { it.id }.toSet(),
            review = true, nextRun = true),
        Setting("managed_token_limit", "context", "Managed history cleanup interval", "โทเคน ย่อประวัติ cleanup compact tokens",
            "enum", "default", setOf("default") + ManagedRunTokenLimits.choices.map(Long::toString),
            review = true, nextRun = true),
        flag("smart_retrieval", "intelligence", "Smart retrieval", "ดึงข้อมูลที่เกี่ยวข้อง retrieval", true, true),
        flag("cache_aware_compaction", "intelligence", "Cache-aware compaction", "บริบท แคช cache RAM", true, true),
        flag("deduplicate_tool_results", "intelligence", "Deduplicate tool results", "ลดผลเครื่องมือซ้ำ token", true, true),
        flag("stable_tool_catalog", "intelligence", "Stable tool catalog", "แคช รายการเครื่องมือ prompt cache", false, true),
    ).associateBy { it.key }
    internal val reviewChanges = entries.values.filter { it.review }.map { it.key }.toSet()
    internal val defaults = entries.mapValues { it.value.default }
    private val colors = mapOf(
        "blue" to "#2563EB", "น้ำเงิน" to "#2563EB", "สีฟ้า" to "#0EA5E9", "ฟ้า" to "#0EA5E9",
        "sky blue" to "#0EA5E9", "purple" to "#7C3AED", "ม่วง" to "#7C3AED",
        "dark purple" to "#4C1D95", "ม่วงเข้ม" to "#4C1D95",
        "green" to "#15803D", "เขียว" to "#15803D", "red" to "#DC2626", "แดง" to "#DC2626",
        "pink" to "#DB2777", "ชมพู" to "#DB2777", "orange" to "#EA580C", "ส้ม" to "#EA580C",
        "yellow" to "#EAB308", "เหลือง" to "#EAB308", "teal" to "#0F766E", "เขียวอมฟ้า" to "#0F766E",
        "black" to "#000000", "ดำ" to "#000000", "ดำสนิท" to "#000000",
        "white" to "#FFFFFF", "ขาว" to "#FFFFFF", "default" to "default",
    )
    private val colorPattern = Regex("#[0-9a-fA-F]{6}")
    private val decimal = Regex("[0-9]{1,3}(?:\\.[0-9]{1,2})?")
    fun normalize(key: String, raw: String): String? {
        val setting = entries[key] ?: return null
        val value = raw.trim().lowercase(Locale.ROOT)
        return when (setting.type) {
            "color" -> if (colorPattern.matches(value)) value.uppercase(Locale.ROOT)
            else colors[value] ?: colors[value.removePrefix("สี")]
            "float" -> value.takeIf(decimal::matches)?.toBigDecimalOrNull()?.takeIf {
                val bounds = if (key == "speech_rate") 0.6..1.5 else 0.8..1.5
                it.toDouble() in bounds
            }?.stripTrailingZeros()?.toPlainString()?.let {
                if (key == "speech_rate" && '.' !in it) "$it.0" else it
            }
            "integer" -> value.toLongOrNull()?.takeIf { it >= 0 }?.toString()
            else -> value.takeIf { it in setting.choices }
        }
    }

    fun validate(key: String, value: String) = normalize(key, value) != null

    private val key = AssistantField("key", "Exact setting key discovered by settings_search.")
    private val optionalKey = key.copy(optional = true)
    private val category = AssistantField("category", "Exact category from settings_list_categories.", optional = true)
    private val query = AssistantField("query", "Short search terms (Thai or English).", max = 160)
    private val offset = AssistantField("offset", "Page offset in decimal.", max = 3, optional = true)
    private val value = AssistantField("value", "Requested value encoded as a string.")
    internal val tools = listOf(
        AssistantTool("settings_list_categories", "List categories backed by the local settings repository.", AssistantRisk.READ),
        AssistantTool("settings_list", "List a compact page of registered settings; use category to narrow results.", AssistantRisk.READ, listOf(category, offset)),
        AssistantTool("settings_search", "Find relevant registered setting keys using short Thai or English search terms.", AssistantRisk.READ, listOf(query, category, offset)),
        AssistantTool("settings_get", "Read one current non-secret setting value.", AssistantRisk.READ, listOf(key)),
        AssistantTool("settings_get_schema", "Read the type, choices, default, and runtime timing for one exact key.", AssistantRisk.READ, listOf(key)),
        AssistantTool("settings_get_defaults", "Read one registered default, or a compact page of defaults.", AssistantRisk.READ, listOf(optionalKey, category, offset)),
        AssistantTool("settings_validate", "Validate and normalize a proposed value without applying it.", AssistantRisk.READ, listOf(key, value)),
        AssistantTool("settings_verify", "Compare one current value with its expected value; distinguishes pending runtime use.", AssistantRisk.READ, listOf(key, value)),
        AssistantTool("settings_update", "Persist a supported setting only when the user requests it in this turn.", AssistantRisk.CHANGE, listOf(key, value)),
        AssistantTool("settings_update_batch", "Persist 2–4 settings requested by the user, reporting verified results individually. Budget changes require review.", AssistantRisk.CHANGE,
            listOf(AssistantField("changes", """JSON array string: [{"key":"theme","value":"dark"},...] with distinct keys and string values.""", 900))),
        AssistantTool("settings_restore", "Restore an exact setting to its default, with review.", AssistantRisk.REVIEW, listOf(key)),
        AssistantTool("settings_restore_default", "Restore an exact setting to its default, with review.", AssistantRisk.REVIEW, listOf(key)),
        AssistantTool("settings_history", "List a compact page of verified non-secret settings changes.", AssistantRisk.READ, listOf(optionalKey, offset)),
        AssistantTool("settings_undo", "Undo exactly the latest setting change for the chosen key, only if unchanged since.", AssistantRisk.REVIEW,
            listOf(key, AssistantField("operation_id", "Exact operation ID returned by settings_history."))),
    )
    private val registered = tools.map { it.name }.toSet()

    private fun Setting.summary() = JSONObject().put("key", key).put("name", title).put("category", category)
    private fun Setting.schema(current: String) = summary().put("description", title).put("type", type)
        .put("choices", JSONArray(choices.sorted())).put("default", default ?: JSONObject.NULL).put("value", current)
        .put("validation", when (type) {
            "color" -> "Opaque #RRGGBB, supported English/Thai color name, or default. Theme enforces legible foreground."
            "float" -> if (key == "speech_rate") "0.6 to 1.5, up to two decimals." else "0.8 to 1.5, up to two decimals."
            else -> "Use an allowed value."
        }).put("scope", "global").put("read_permission", "read_only_or_higher")
        .put("write_permission", if (writable) "editable_with_policy" else "manual_only")
        .put("write_constraint", when (key) {
            "app_language" -> "Change manually to avoid restarting an active call."
            "global_provider_configured" -> "Readiness only; edit provider profiles and keys in secure settings."
            else -> if (writable) "No credentials or permission changes." else "Read-only local system status."
        })
        .put("risk", if (review) "review" else "ordinary")
        .put("timing", if (key == "speech_rate") "next_tts_utterance" else if (nextRun) "next_eligible_request_or_run" else "live")
        .put("repository", "orqen_local")
    private fun Setting.state(current: String) = JSONObject().put("key", key)
        .put("desired", current)
        .put("effective", if (nextRun) JSONObject.NULL else current)
        .put("timing", if (key == "speech_rate") "saved; applies to next TTS utterance, playback not verified" else if (nextRun) "saved; active runtime not verified" else "current repository value")

    private fun observed(host: VoiceProjectRoute, key: String): String? = host.setting(key)?.let { raw ->
        normalize(key, raw) ?: raw.takeIf { key == "context_preset" && it == "custom" }
    }

    internal fun affectedKeys(tool: String, args: JSONObject): Set<String> = when (tool) {
        "settings_update_batch" -> parseBatch(args.optString("changes"))?.map { it.first }?.toSet().orEmpty()
        else -> setOf(args.optString("key")).filter(String::isNotBlank).toSet()
    }

    /** Each key keeps its own risk even when the model proposes one batch. */
    internal fun alwaysReviewMutation(tool: String, args: JSONObject): Boolean =
        tool in setOf("settings_update", "settings_update_batch") &&
            affectedKeys(tool, args).any { it in reviewChanges }

    data class SettingSnapshot(val value: String, val revision: Long?)
    fun authorizationBinding(host: VoiceProjectRoute, name: String, args: JSONObject): Map<String, SettingSnapshot>? {
        val keys = affectedKeys(name, args)
        if (keys.isEmpty()) return null
        val binding = mutableMapOf<String, SettingSnapshot>()
        for (key in keys) {
            if (entries[key]?.writable != true) return null
            binding[key] = SettingSnapshot(observed(host, key) ?: return null, host.settingRevision(key))
        }
        return binding
    }

    fun reviewDetails(context: Context, host: VoiceProjectRoute, name: String,
                      args: JSONObject, binding: Map<String, SettingSnapshot>): String? {
        val key = args.optString("key")
        val next = when (name) {
            "settings_update_batch" -> parseBatch(args.optString("changes")) ?: return null
            "settings_restore", "settings_restore_default" -> listOf(key to (entries[key]?.default ?: return null))
            "settings_undo" -> {
                val row = latestUndo(history(AppPreferences(context)), key, args.optString("operation_id"),
                    binding[key]?.value, binding[key]?.revision) ?: return null
                listOf(key to row.getString("old"))
            }
            else -> listOf(key to args.optString("value"))
        }
        return next.map { (id, raw) ->
            val setting = entries[id] ?: return null
            val old = binding[id]?.value ?: return null
            val new = normalize(id, raw) ?: return null
            if (host.setting(id) == null || normalize(id, old) == null) return null
            "${setting.title}: $old → $new"
        }.joinToString("\n")
    }

    private fun parseBatch(raw: String): List<Pair<String, String>>? = runCatching {
        val parser = JSONTokener(raw)
        val list = parser.nextValue() as JSONArray
        require(parser.nextClean() == '\u0000' && list.length() in 2..4)
        val pairs = (0 until list.length()).map {
            val row = list.getJSONObject(it)
            require(row.length() == 2 && row.opt("key") is String && row.opt("value") is String)
            row.getString("key").also { k -> require(k in entries) } to
                row.getString("value").also { v -> require(v.length in 1..120 && v.none(Char::isISOControl)) }
        }
        require(pairs.map { it.first }.distinct().size == pairs.size)
        pairs
    }.getOrNull()

    private fun page(items: List<JSONObject>, offset: Int): JSONObject =
        JSONObject().put("count", items.size).put("results", JSONArray(items.drop(offset).take(8))).apply {
            if (offset + 8 < items.size) put("next_offset", offset + 8)
        }

    private fun matching(query: String, settings: List<Setting>): List<Setting> {
        val whole = query.lowercase(Locale.ROOT).trim()
        val terms = whole.split(Regex("[\\s/,_-]+")).filter { it.length >= 2 }
        fun score(s: Setting): Int {
            val raw = "${s.key} ${s.title} ${s.tags}".lowercase(Locale.ROOT)
            if (whole == s.key) return 100
            return (if (whole in raw) 20 else 0) + terms.count { it in raw } * 3 +
                s.tags.split(' ').count { it.length > 2 && it.lowercase(Locale.ROOT) in whole }
        }
        return settings.map { it to score(it) }.filter { it.second > 0 }
            .sortedByDescending { it.second }.map { it.first }
    }

    private fun history(prefs: AppPreferences): List<JSONObject> = runCatching {
        val rows = JSONArray(prefs.assistantSettingsHistory)
        (0 until rows.length().coerceAtMost(48)).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val key = row.optString("key")
            val old = normalize(key, row.optString("old"))
            val next = normalize(key, row.optString("new"))
            val id = row.optString("operation_id")
            val origin = row.optString("origin")
            if (old == null || next == null || !id.matches(Regex("[a-f0-9]{32}")) ||
                origin !in setOf(GLOBAL_TEXT.chatId, GLOBAL_CALL.chatId)) null
            else JSONObject().put("key", key).put("old", old).put("new", next)
                .put("operation_id", id).put("scope", "global").put("origin", origin)
                .put("verified_at_millis", row.optLong("verified_at_millis")).put("verified", true)
                .apply { row.optLong("revision", -1).takeIf { it >= 0 }?.let { put("revision", it) } }
        }
    }.getOrDefault(emptyList())

    private fun latestUndo(rows: List<JSONObject>, key: String, id: String, value: String?, revision: Long?): JSONObject? =
        rows.firstOrNull { it.optString("key") == key }?.takeIf {
            it.optString("operation_id") == id && it.optString("new") == value &&
                it.optLong("revision", -1) == (revision ?: -1)
        }

    private data class Change(val setting: Setting, val old: String, val next: String, val revision: Long?)

    private fun apply(host: VoiceProjectRoute, change: Change, canContinue: () -> Boolean): String {
        val (setting, old, next, revision) = change
        if (!canContinue() || observed(host, setting.key) != old || host.settingRevision(setting.key) != revision) return "conflict"
        if (old == next) return "unchanged"
        // A failed or interrupted write is not evidence of success, even if it partially applied.
        return try {
            if (host.saveSetting(setting.key, next) && observed(host, setting.key) == next)
                "verified" else "not_verified"
        } catch (stop: CancellationException) {
            throw stop
        } catch (_: Exception) {
            "not_verified"
        }
    }

    suspend fun execute(context: Context, host: VoiceProjectRoute, name: String, args: JSONObject,
                        operationId: String, owner: VoiceChatOwner, canContinue: () -> Boolean): AssistantResult? {
        if (name !in registered) return null
        return withContext(Dispatchers.Main.immediate) {
            fun ok(value: Any) = AssistantResult("succeeded", value)
            fun reject(reason: String) = AssistantResult("rejected", reason)
            if (owner !in setOf(GLOBAL_TEXT, GLOBAL_CALL) || !canContinue()) return@withContext reject("Global settings access expired.")
            val requestedKey = args.optString("key")
            val entry = entries[requestedKey]?.takeIf { observed(host, it.key) != null }
            val current = entry?.let { observed(host, it.key) }
            val start = args.optString("offset", "0").toIntOrNull()?.takeIf { it in 0..500 }
                ?: return@withContext reject("Invalid page offset.")
            val prefs = AppPreferences(context)
            val proposed = args.optString("value")
            val normalized = normalize(requestedKey, proposed)
            when (name) {
                "settings_list_categories" -> ok(JSONArray(entries.values.filter { observed(host, it.key) != null }.groupingBy { it.category }
                    .eachCount().map { (category, n) -> JSONObject().put("category", category).put("count", n) }))
                "settings_list", "settings_search", "settings_get_defaults" -> {
                    if (requestedKey.isNotEmpty() && entry == null) return@withContext reject("That setting is not bound to this app.")
                    val category = args.optString("category")
                    val available = entries.values.filter {
                        (entry == null || it == entry) && (category.isEmpty() || category == it.category) && observed(host, it.key) != null
                    }
                    val selected = if (name == "settings_search") matching(args.getString("query"), available) else available
                    ok(page(selected.map { if (name == "settings_get_defaults") it.summary().put("default", it.default ?: JSONObject.NULL) else it.summary() }, start))
                }
                "settings_get", "settings_verify", "settings_get_schema", "settings_validate" -> {
                    if (entry == null || current == null) return@withContext reject("That setting is not bound to this app.")
                    when (name) {
                        "settings_get" -> ok(entry.state(current))
                        "settings_get_schema" -> ok(entry.schema(current))
                        "settings_validate" -> ok(JSONObject().put("valid", normalized != null).put("normalized", normalized ?: JSONObject.NULL))
                        else -> ok(entry.state(current).put("matches", normalized != null && current == normalized))
                    }
                }
                "settings_history" -> ok(page(history(prefs).filter {
                    requestedKey.isEmpty() || it.optString("key") == requestedKey
                }, start))
                else -> {
                    if (!operationId.matches(Regex("[a-f0-9]{32}"))) return@withContext reject("Missing authorized operation identity.")
                    val previousRows = history(prefs)
                    if (previousRows.any { it.optString("operation_id") == operationId })
                        return@withContext reject("This operation already has a verified result. Read current settings instead of retrying.")
                    val requested = when (name) {
                        "settings_update_batch" -> parseBatch(args.optString("changes"))
                        "settings_restore", "settings_restore_default" -> entry?.let { item -> item.default?.let { listOf(item.key to it) } }
                        "settings_undo" -> {
                            val row = latestUndo(previousRows, requestedKey, args.optString("operation_id"),
                                current, host.settingRevision(requestedKey))
                                ?: return@withContext reject("The setting or its revision changed since the selected operation. Nothing reverted.")
                            listOf(requestedKey to row.getString("old"))
                        }
                        else -> listOf(requestedKey to proposed)
                    } ?: return@withContext reject("Invalid batch or setting.")
                    // Preflight all inputs; no mutation on malformed/unknown/nonreversible state.
                    val changes = requested.map { (k, v) ->
                        val setting = entries[k]?.takeIf { it.writable }
                        val before = observed(host, k)
                        val after = normalize(k, v)
                        if (setting == null || before == null || normalize(k, before) == null || after == null)
                            return@withContext reject("A setting is unsupported, invalid or does not have a reversible current value. Nothing changed.")
                        Change(setting, before, after, host.settingRevision(k))
                    }
                    val rows = mutableListOf<JSONObject>()
                    val audit = mutableListOf<JSONObject>()
                    for (change in changes) {
                        val status = apply(host, change, canContinue)
                        val stored = observed(host, change.setting.key)
                        rows += JSONObject().put("key", change.setting.key).put("status", status)
                            .put("value", stored ?: JSONObject.NULL)
                            .put("repository_verified", status in setOf("verified", "unchanged"))
                            .put("runtime_timing", when {
                                change.setting.key == "speech_rate" -> "next_tts_utterance"
                                change.setting.nextRun -> "next_eligible_request_or_run"
                                else -> "live_setting; view not separately measured"
                            })
                        if (status == "verified") audit += JSONObject().put("key", change.setting.key)
                            .put("old", change.old).put("new", change.next).put("operation_id", operationId)
                            .put("origin", owner.chatId).put("verified_at_millis", System.currentTimeMillis())
                            .apply { host.settingRevision(change.setting.key)?.let { put("revision", it) } }
                    }
                    val recorded = audit.isEmpty() || prefs.saveAssistantSettingsHistory(JSONArray((audit + previousRows).take(48)).toString())
                    val all = rows.all { it.optString("status") in setOf("verified", "unchanged") }
                    AssistantResult(if (all && recorded) "succeeded" else if (audit.isNotEmpty()) "partial" else "failed",
                        JSONObject().put("results", JSONArray(rows)).put("history_saved", recorded))
                }
            }
        }
    }
}
