package com.orqen.harness.data

import android.content.Context
import com.orqen.harness.intelligence.IntelligenceConfig
import com.orqen.harness.intelligence.OrqenIntelligence
import com.orqen.harness.intelligence.OutputLevel
import com.orqen.harness.intelligence.TelemetryDisplayConfig
import com.orqen.harness.intelligence.TurnTelemetry
import com.orqen.harness.intelligence.UsageDisplayMode
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.ChatAttachment
import com.orqen.harness.model.ChangeStatus
import com.orqen.harness.model.WorkArea
import com.orqen.harness.model.WorkReport
import com.orqen.harness.model.WorkReportFile
import com.orqen.harness.model.WorkReportSection
import com.orqen.harness.model.WorkReportStep
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectKind
import com.orqen.harness.model.ProjectType
import com.orqen.harness.model.AndroidTemplate
import com.orqen.harness.model.ProjectChat
import com.orqen.harness.model.ProjectChatMode
import com.orqen.harness.model.CustomProviderProfile
import com.orqen.harness.model.CustomProviderSummary
import com.orqen.harness.model.credentialScope
import com.orqen.harness.model.customHeaderScope
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.defaultDshApiForProvider
import com.orqen.harness.model.projectSlug
import com.orqen.harness.model.providersForAgent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

private const val CUSTOM_PROFILES_KEY = "custom_provider_profiles_v1"
private val CUSTOM_PROFILE_LOCK = Any()
private val ASSISTANT_SETTING_LOCK = Any()

class AppPreferences(private val context: Context) {
    private val preferences = context.getSharedPreferences("orqen_preferences", Context.MODE_PRIVATE)

    internal val assistantSettingsHistory: String
        get() = preferences.getString("assistant_settings_history_v1", "[]") ?: "[]"

    internal fun saveAssistantSettingsHistory(json: String): Boolean =
        preferences.edit().putString("assistant_settings_history_v1", json).commit()

    // The revision and the value share one editor commit. Manual UI and tool writes
    // use the same path, so changing a value away and back cannot revive old undo.
    fun assistantSettingRevision(key: String): Long =
        (if (key == "primary_color" || key == "accent_color") appearance else preferences)
            .getLong("assistant_setting_revision_$key", 0L)

    private fun android.content.SharedPreferences.Editor.revise(key: String, changed: Boolean) = apply {
        if (changed) putLong("assistant_setting_revision_$key", assistantSettingRevision(key) + 1L)
    }

    var onboardingComplete: Boolean
        get() = preferences.getBoolean("onboarding_complete", false)
        set(value) { preferences.edit().putBoolean("onboarding_complete", value).apply() }

    var runtimeSetupComplete: Boolean
        get() = preferences.getBoolean("runtime_setup_complete", false)
        set(value) { preferences.edit().putBoolean("runtime_setup_complete", value).apply() }

    var backgroundSetupComplete: Boolean
        get() = preferences.getBoolean("background_setup_complete", false)
        set(value) { preferences.edit().putBoolean("background_setup_complete", value).apply() }

    var initialLanguageSelected: Boolean
        get() = preferences.getBoolean("initial_language_selected", onboardingComplete || runtimeSetupComplete)
        set(value) { preferences.edit().putBoolean("initial_language_selected", value).apply() }

    /** Coding agent engine the user picked during setup. Absent = pre-agent-choice install → Claude. */
    var agentKind: String
        get() = preferences.getString("agent_kind", AgentKind.CLAUDE_CODE.stableId) ?: AgentKind.CLAUDE_CODE.stableId
        set(value) { preferences.edit().putString("agent_kind", value).apply() }

    /** Agent chosen for the initial runtime installation; used as the leading UI tab. */
    var primaryAgentKind: String
        get() = preferences.getString("primary_agent_kind", "") ?: ""
        set(value) { preferences.edit().putString("primary_agent_kind", value).apply() }

    /**
     * Removes every preference owned by the retired AiPASS provider and repairs a saved
     * selection of it. Returns true when anything changed.
     *
     * Only AiPASS keys are deleted; project data, chat history and the sessions of every other
     * provider are untouched.
     */
    fun migrateRemovedAiPass(): Boolean {
        val repairedAgent = LegacyAiPassState.repairedAgentId(preferences.getString("agent_kind", null))
        val repairedPrimary = LegacyAiPassState.repairedAgentId(preferences.getString("primary_agent_kind", null))
        val staleKeys = preferences.all.keys.filter(LegacyAiPassState::isAiPassDataKey)
        if (repairedAgent == null && repairedPrimary == null && staleKeys.isEmpty()) return false
        preferences.edit().apply {
            repairedAgent?.let { putString("agent_kind", it) }
            if (repairedPrimary != null) remove("primary_agent_kind")
            staleKeys.forEach { remove(it) }
        }.apply()
        return true
    }

    var antigravityModel: String
        get() = preferences.getString("agent_antigravity_model", "") ?: ""
        set(value) { preferences.edit().putString("agent_antigravity_model", value).apply() }

    var antigravityEffort: String
        get() = preferences.getString("agent_antigravity_effort", "high") ?: "high"
        set(value) { preferences.edit().putString("agent_antigravity_effort", value).apply() }

    /** Raw MCP server configuration ({"mcpServers": {...}}) passed to Claude Code (#78). */
    var mcpServersJson: String
        get() = preferences.getString("agent_mcp_servers_json", "").orEmpty()
        set(value) { preferences.edit().putString("agent_mcp_servers_json", value).apply() }

    /** Models the signed-in account offered on the last `agy models` run, in agy's order. */
    var antigravityModels: List<String>
        get() = preferences.getString("agent_antigravity_models", "").orEmpty()
            .split('\n').map(String::trim).filter(String::isNotEmpty)
        set(value) { preferences.edit().putString("agent_antigravity_models", value.joinToString("\n")).apply() }

    var antigravityModelsRefreshedMillis: Long
        get() = preferences.getLong("agent_antigravity_models_refreshed", 0L)
        set(value) { preferences.edit().putLong("agent_antigravity_models_refreshed", value).apply() }

    fun clearAntigravityModelCache() {
        preferences.edit()
            .remove("agent_antigravity_model")
            .remove("agent_antigravity_models")
            .remove("agent_antigravity_models_refreshed")
            .apply()
    }

    var antigravitySignedIn: Boolean
        get() = preferences.getBoolean("agent_antigravity_signed_in", false)
        set(value) { preferences.edit().putBoolean("agent_antigravity_signed_in", value).apply() }

    var antigravityAccountEmail: String
        get() = preferences.getString("agent_antigravity_account_email", "") ?: ""
        set(value) { preferences.edit().putString("agent_antigravity_account_email", value).apply() }

    /** versionCode whose "What's new" dialog the user has already seen. */
    var whatsNewSeenVersionCode: Int
        get() = preferences.getInt("whats_new_seen_code", 0)
        set(value) { preferences.edit().putInt("whats_new_seen_code", value).apply() }

    /** Whether the user has opened Backup & Restore since it was introduced (clears the "new" dot). */
    var backupFeatureSeen: Boolean
        get() = preferences.getBoolean("backup_feature_seen", false)
        set(value) { preferences.edit().putBoolean("backup_feature_seen", value).apply() }

    // --- Orqen intelligence engine -------------------------------------------

    var intelligenceEnabled: Boolean
        get() = preferences.getBoolean("intelligence_enabled", true)
        set(value) { saveIntelligenceConfig(loadIntelligenceConfig().copy(enabled = value)) }

    var intelligenceOutputLevel: String
        get() = preferences.getString("intelligence_output_level", "balanced") ?: "balanced"
        set(value) { preferences.edit().putString("intelligence_output_level", value).apply() }

    var intelligenceDeduplicate: Boolean
        get() = preferences.getBoolean("intelligence_deduplicate", true)
        set(value) { saveIntelligenceConfig(loadIntelligenceConfig().copy(deduplicateIdenticalResults = value)) }

    /**
     * Reads the stored engine configuration and publishes it to the live engine.
     *
     * Publishing here matters: the engine reads [OrqenIntelligence.config] on the
     * hot path, and without this an app restart would silently fall back to the
     * defaults, so a user who selected Full (exact pass-through) would quietly get
     * Balanced output instead.
     */
    fun loadIntelligenceConfig(): IntelligenceConfig {
        val config = IntelligenceConfig(
            enabled = intelligenceEnabled,
            level = OutputLevel.fromStorage(intelligenceOutputLevel),
            deduplicateIdenticalResults = intelligenceDeduplicate,
            smartRetrieval = preferences.getBoolean("intelligence_smart_retrieval", true),
            cacheAwareCompaction = preferences.getBoolean("intelligence_cache_aware_compaction", true),
            stableManagedTools = preferences.getBoolean("intelligence_stable_managed_tools", false),
        )
        OrqenIntelligence.config = config
        return config
    }

    /** Persists the configuration and publishes it to the live engine immediately. */
    fun saveIntelligenceConfig(config: IntelligenceConfig): Boolean = synchronized(ASSISTANT_SETTING_LOCK) {
        val stored = preferences.edit()
            .putBoolean("intelligence_enabled", config.enabled)
            .putString("intelligence_output_level", config.level.storageId)
            .putBoolean("intelligence_deduplicate", config.deduplicateIdenticalResults)
            .putBoolean("intelligence_smart_retrieval", config.smartRetrieval)
            .putBoolean("intelligence_cache_aware_compaction", config.cacheAwareCompaction)
            .putBoolean("intelligence_stable_managed_tools", config.stableManagedTools)
            .revise("tool_output_optimization", intelligenceEnabled != config.enabled)
            .revise("deduplicate_tool_results", intelligenceDeduplicate != config.deduplicateIdenticalResults)
            .revise("smart_retrieval", preferences.getBoolean("intelligence_smart_retrieval", true) != config.smartRetrieval)
            .revise("cache_aware_compaction", preferences.getBoolean("intelligence_cache_aware_compaction", true) != config.cacheAwareCompaction)
            .revise("stable_tool_catalog", preferences.getBoolean("intelligence_stable_managed_tools", false) != config.stableManagedTools)
            .commit()
        if (stored) OrqenIntelligence.config = config
        stored
    }

    fun loadTelemetryDisplayConfig(): TelemetryDisplayConfig = TelemetryDisplayConfig(
        mode = UsageDisplayMode.fromStorage(preferences.getString("telemetry_display_mode", UsageDisplayMode.COMPACT.storageId)),
        showContextIndicator = preferences.getBoolean("telemetry_show_context", true),
        showTokenUsage = preferences.getBoolean("telemetry_show_tokens", true),
        showCachePercentage = preferences.getBoolean("telemetry_show_cache", true),
        showEstimatedCost = preferences.getBoolean("telemetry_show_cost", true),
        showGenerationSpeed = preferences.getBoolean("telemetry_show_speed", true),
        showRequestDuration = preferences.getBoolean("telemetry_show_duration", true),
        showAgentActivity = preferences.getBoolean("telemetry_show_activity", true),
    )

    fun saveTelemetryDisplayConfig(config: TelemetryDisplayConfig) {
        preferences.edit()
            .putString("telemetry_display_mode", config.mode.storageId)
            .putBoolean("telemetry_show_context", config.showContextIndicator)
            .putBoolean("telemetry_show_tokens", config.showTokenUsage)
            .putBoolean("telemetry_show_cache", config.showCachePercentage)
            .putBoolean("telemetry_show_cost", config.showEstimatedCost)
            .putBoolean("telemetry_show_speed", config.showGenerationSpeed)
            .putBoolean("telemetry_show_duration", config.showRequestDuration)
            .putBoolean("telemetry_show_activity", config.showAgentActivity)
            .apply()
    }

    /**
     * Swarm settings are stored per chat, so turning the team on in one conversation never changes
     * another conversation's agent mode.
     */
    fun loadSwarmConfig(chatId: String): com.orqen.harness.swarm.SwarmConfig? {
        if (chatId.isBlank()) return null
        val raw = preferences.getString("swarm_config_$chatId", null) ?: return null
        return runCatching {
            com.orqen.harness.swarm.SwarmConfigCodec.fromJson(org.json.JSONObject(raw))
        }.getOrNull()
    }

    fun saveSwarmConfig(config: com.orqen.harness.swarm.SwarmConfig) {
        if (config.chatId.isBlank()) return
        preferences.edit()
            .putString("swarm_config_${config.chatId}", com.orqen.harness.swarm.SwarmConfigCodec.toJson(config).toString())
            .apply()
    }

    fun clearSwarmConfig(chatId: String) {
        if (chatId.isBlank()) return
        preferences.edit().remove("swarm_config_$chatId").apply()
    }

    var githubLogin: String
        get() = preferences.getString("github_login", "") ?: ""
        set(value) { preferences.edit().putString("github_login", value).apply() }

    var githubAccountLabels: String
        get() = preferences.getString("github_account_labels", "").orEmpty()
        set(value) { preferences.edit().putString("github_account_labels", value).apply() }

    var githubSelectionRequired: Boolean
        get() = preferences.getBoolean("github_selection_required", false)
        set(value) { preferences.edit().putBoolean("github_selection_required", value).apply() }

    fun projectGitHubAccount(projectId: String): String? =
        preferences.getString("github_account_for_$projectId", null)

    @Synchronized
    fun rememberProjectGitHubAccount(projectId: String, login: String) {
        if (projectGitHubAccount(projectId) == null && com.orqen.harness.cloud.GitHubAccounts.valid(login))
            preferences.edit().putString("github_account_for_$projectId", login).commit()
    }

    fun forgetProjectGitHubAccount(projectId: String) {
        preferences.edit().remove("github_account_for_$projectId").apply()
    }

    fun saveAgentConversation(agent: AgentKind, projectId: String, chatId: String, conversationId: String?) {
        val key = agentConversationKey(agent, projectId, chatId)
        preferences.edit().apply {
            if (conversationId.isNullOrBlank()) remove(key) else putString(key, conversationId)
        }.commit()
    }

    fun loadAgentConversation(agent: AgentKind, projectId: String, chatId: String): String? =
        preferences.getString(agentConversationKey(agent, projectId, chatId), null)

    fun clearAgentConversations(agent: AgentKind) {
        val stable = agent.stableId
        val keys = preferences.all.keys.filter { key ->
            key.startsWith("agent_conversation_${stable}_") ||
                key.startsWith("agent_conversation_v2_${stable}_")
        }
        if (keys.isEmpty()) return
        preferences.edit().apply { keys.forEach(::remove) }.apply()
    }

    private fun agentConversationKey(agent: AgentKind, projectId: String, chatId: String): String {
        // Antigravity v2 sessions are created with an explicit CLI project so
        // old default-project conversations cannot redirect writes to scratch.
        val version = if (agent == AgentKind.ANTIGRAVITY) "v2_" else ""
        return "agent_conversation_${version}${agent.stableId}_${projectId}_$chatId"
    }

    /** Pinned dsh version recorded when DeepSeek Harness was installed. */
    var dshVersion: String
        get() = preferences.getString("dsh_version", "") ?: ""
        set(value) { preferences.edit().putString("dsh_version", value).apply() }

    // Same store/key as the existing Appearance screen; avoid a second source of truth.
    private val appearance get() = context.getSharedPreferences("orqen_appearance", Context.MODE_PRIVATE)
    var accentPalette: com.orqen.harness.ui.theme.AccentPalette?
        get() = com.orqen.harness.ui.theme.AccentPalette.decode(appearance.getString("accent_pair", null))
        set(value) { saveAccentPalette(value) }

    fun saveAccentPalette(value: com.orqen.harness.ui.theme.AccentPalette?): Boolean = synchronized(ASSISTANT_SETTING_LOCK) {
        val before = accentPalette
        appearance.edit().putString("accent_pair", value?.encode())
            .revise("primary_color", before?.primary != value?.primary)
            .revise("accent_color", before?.secondary != value?.secondary)
            .commit()
    }

    var speechRate: Float
        get() = preferences.getFloat("voice_speech_rate", 1f).takeIf { it in .6f..1.5f } ?: 1f
        set(value) { saveSpeechRate(value) }

    fun saveSpeechRate(value: Float): Boolean = synchronized(ASSISTANT_SETTING_LOCK) {
        require(value in .6f..1.5f)
        preferences.edit().putFloat("voice_speech_rate", value).revise("speech_rate", speechRate != value).commit()
    }

    var themeMode: String
        get() = preferences.getString("theme_mode", "dark") ?: "dark"
        set(value) { saveThemeMode(value) }

    fun saveThemeMode(value: String): Boolean = synchronized(ASSISTANT_SETTING_LOCK) {
        preferences.edit().putString("theme_mode", value).revise("theme", themeMode != value).commit()
    }

    var languageCode: String
        get() = preferences.getString("language_code", "system") ?: "system"
        set(value) { preferences.edit().putString("language_code", value).apply() }

    /**
     * Language the agent must answer in. Empty means "automatic": the model picks
     * the language itself, which is the historical behaviour. A language code such
     * as `th` forces every explanation, question and status update into that
     * language, independently of the language the app UI uses.
     */
    var aiReplyLanguage: String
        get() = preferences.getString("ai_reply_language", "") ?: ""
        set(value) { saveAiReplyLanguage(value) }

    fun saveAiReplyLanguage(value: String): Boolean = synchronized(ASSISTANT_SETTING_LOCK) {
        preferences.edit().putString("ai_reply_language", value).revise("reply_language", aiReplyLanguage != value).commit()
    }

    /** Context window / budget settings for every scope, as JSON. */
    var contextSettingsJson: String
        get() = preferences.getString("context_settings_json", "") ?: ""
        set(value) { saveContextSettingsJson(value) }

    fun saveContextSettingsJson(value: String): Boolean = synchronized(ASSISTANT_SETTING_LOCK) {
        val before = com.orqen.harness.intelligence.ContextSettingsSnapshot.fromJson(contextSettingsJson).global
        val after = com.orqen.harness.intelligence.ContextSettingsSnapshot.fromJson(value).global
        preferences.edit().putString("context_settings_json", value)
            .revise("auto_compact", before.autoCompact != after.autoCompact)
            .revise("context_preset", (before.preset to before.customWindowTokens) != (after.preset to after.customWindowTokens))
            .revise("managed_token_limit", before.managedRunTokenLimit != after.managedRunTokenLimit)
            .commit()
    }

    /** Default agent permission mode id (see PermissionMode). */
    var permissionMode: String
        get() = preferences.getString("permission_mode_v2", "full_access") ?: "full_access"
        set(value) { preferences.edit().putString("permission_mode_v2", value).apply() }

    var packageInstallPolicy: String
        get() = preferences.getString("package_install_policy", "mode_default") ?: "mode_default"
        set(value) { preferences.edit().putString("package_install_policy", value).apply() }

    /** Per-chat permission mode overrides, as a JSON map of chat key to mode id. */
    var permissionModeOverridesJson: String
        get() = preferences.getString("permission_mode_overrides_v2_json", "") ?: ""
        set(value) { preferences.edit().putString("permission_mode_overrides_v2_json", value).apply() }

    /** Owner-selected mode for one workspace. Never restore the retired global override here. */
    fun projectPermissionModeId(projectId: String): String? =
        preferences.getString("project_permission_mode_v1:$projectId", null)

    fun setProjectPermissionModeId(projectId: String, mode: String?, recoverableEdits: Boolean = false) {
        preferences.edit().putString("project_permission_mode_v1:$projectId", mode)
            .putBoolean("project_recoverable_edits_v1:$projectId", recoverableEdits).apply()
    }

    fun recoverableEditsAllowed(projectId: String): Boolean =
        if (preferences.contains("project_permission_mode_v1:$projectId"))
            preferences.getBoolean("project_recoverable_edits_v1:$projectId", false)
        else preferences.getBoolean("all_projects_recoverable_edits_v1", false)

    /** Separate opt-in; old, unused permission keys are not migrated as grants. */
    fun defaultProjectPermissionModeId(): String? =
        preferences.getString("project_permission_default_v1", null)

    fun setPermissionModeForAllProjects(mode: String, recoverableEdits: Boolean = false) {
        preferences.edit().apply {
            preferences.all.keys.filter { it.startsWith("project_permission_mode_v1:") ||
                it.startsWith("project_recoverable_edits_v1:") ||
                !recoverableEdits && it.startsWith("trusted_godot_root_v1:") }.forEach { remove(it) }
            putString("project_permission_default_v1", mode)
            putBoolean("all_projects_recoverable_edits_v1", recoverableEdits)
        }.apply()
    }

    fun godotTrustRoot(projectId: String): String? =
        preferences.getString("trusted_godot_root_v1:$projectId", null)

    fun setGodotTrustRoot(projectId: String, root: String?) {
        preferences.edit().putString("trusted_godot_root_v1:$projectId", root).apply()
    }

    /** Remembered approvals, as a JSON array. Scoped per project. */
    var permissionApprovalsJson: String
        get() = preferences.getString("permission_approvals_v2_json", "") ?: ""
        set(value) { preferences.edit().putString("permission_approvals_v2_json", value).apply() }

    /** Custom global resume prompt. Empty means the built-in default is used. */
    var resumePrompt: String
        get() = preferences.getString("resume_prompt", "") ?: ""
        set(value) { preferences.edit().putString("resume_prompt", value).apply() }

    /** Per-chat resume prompt overrides, as a JSON map of chat key to prompt. */
    var resumePromptOverridesJson: String
        get() = preferences.getString("resume_prompt_overrides_json", "") ?: ""
        set(value) { preferences.edit().putString("resume_prompt_overrides_json", value).apply() }

    /**
     * Whether a run that stops for a transient reason continues by itself.
     *
     * On by default: the point of the feature is that a dropped connection or a
     * rate limit no longer ends the task.
     */
    var autoResumeEnabled: Boolean
        get() = preferences.getBoolean("auto_resume_enabled", true)
        set(value) { preferences.edit().putBoolean("auto_resume_enabled", value).apply() }

    /** How many times an in-process run continues before the failure is reported. */
    var autoResumeMaxAttempts: Int
        get() = preferences.getInt("auto_resume_max_attempts", 6)
        set(value) { preferences.edit().putInt("auto_resume_max_attempts", value.coerceIn(0, 50)).apply() }

    /** How many times a run is replayed after the process itself died. */
    var runRecoveryMaxAttempts: Int
        get() = preferences.getInt("run_recovery_max_attempts", 3)
        set(value) { preferences.edit().putInt("run_recovery_max_attempts", value.coerceIn(0, 20)).apply() }

    /**
     * Turn cap handed to the coding CLI.
     *
     * A low cap is a direct cause of a run stopping mid-task, so the default is
     * high enough that a long refactor finishes in one session.
     */
    var agentMaxTurns: Int
        get() = preferences.getInt("agent_max_turns", 1000)
        set(value) { preferences.edit().putInt("agent_max_turns", value.coerceIn(1, 100_000)).apply() }

    var legacySeededCredentialRemoved: Boolean
        get() = preferences.getBoolean("legacy_seeded_credential_removed", false)
        set(value) { preferences.edit().putBoolean("legacy_seeded_credential_removed", value).apply() }

    var testProviderDefaultsVersion: Int
        get() = preferences.getInt("test_provider_defaults_version", 0)
        set(value) { preferences.edit().putInt("test_provider_defaults_version", value).apply() }

    var lastAppUpdateCheckMillis: Long
        get() = preferences.getLong("last_app_update_check_millis", 0L)
        set(value) { preferences.edit().putLong("last_app_update_check_millis", value).apply() }

    /**
     * Debug-only manifest URL override. Empty in release builds; populated via
     * Settings → Update channel in debug builds so a local server (exposed via
     * Cloudflare Tunnel or ngrok) can be tested without publishing a release.
     */
    var debugUpdateManifestUrl: String
        get() = preferences.getString("debug_update_manifest_url", "") ?: ""
        set(value) { preferences.edit().putString("debug_update_manifest_url", value).apply() }

    /** Development stacks the user picked during onboarding (names of DevStack). */
    var selectedDevStacks: Set<String>
        get() {
            val raw = preferences.getString("selected_dev_stacks", null) ?: return emptySet()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.toSet()
            }.getOrDefault(emptySet())
        }
        set(value) {
            val arr = JSONArray()
            value.sorted().forEach(arr::put)
            preferences.edit().putString("selected_dev_stacks", arr.toString()).apply()
        }


    /** Raw string access for specialist stores that own their own encoding. */
    internal fun rawString(key: String): String = preferences.getString(key, "") ?: ""

    internal fun putRawString(key: String, value: String) {
        preferences.edit().putString(key, value).apply()
    }

    /** Synchronous persistence for an operation ledger transaction, not UI settings. */
    internal fun commitRawString(key: String, value: String) {
        check(preferences.edit().putString(key, value).commit()) { "Could not persist the operation checkpoint." }
    }

    /** Every portable setting, typed, for backups. Device-only state stays out. */
    fun exportAll(): JSONObject {
        val result = JSONObject()
        preferences.all.forEach { (key, value) ->
            if (key in DEVICE_ONLY_KEYS || value == null) return@forEach
            val (type, encoded) = when (value) {
                is Boolean -> "bool" to value
                is Int -> "int" to value
                is Long -> "long" to value
                is Float -> "float" to value.toDouble()
                is String -> "string" to value
                is Set<*> -> "set" to JSONArray(value.filterIsInstance<String>())
                else -> return@forEach
            }
            result.put(key, JSONObject().put("t", type).put("v", encoded))
        }
        return result
    }

    /** Replaces portable settings with [backup] while keeping this device's install state. */
    fun importAll(backup: JSONObject) {
        val kept = preferences.all.filterKeys { it in DEVICE_ONLY_KEYS }
        val editor = preferences.edit().clear()
        kept.forEach { (key, value) -> editor.putTyped(key, value) }
        backup.keys().forEach { key ->
            if (key in DEVICE_ONLY_KEYS) return@forEach
            val item = backup.optJSONObject(key) ?: return@forEach
            when (item.optString("t")) {
                "bool" -> editor.putBoolean(key, item.optBoolean("v"))
                "int" -> editor.putInt(key, item.optInt("v"))
                "long" -> editor.putLong(key, item.optLong("v"))
                "float" -> editor.putFloat(key, item.optDouble("v").toFloat())
                "string" -> editor.putString(key, item.optString("v"))
                "set" -> item.optJSONArray("v")?.let { array ->
                    editor.putStringSet(key, (0 until array.length()).map(array::optString).toSet())
                }
            }
        }
        check(editor.commit()) { "Could not save restored settings" }
    }

    private fun android.content.SharedPreferences.Editor.putTyped(key: String, value: Any?) {
        when (value) {
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is String -> putString(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }

    fun saveProvider(input: ProviderProfile, agent: AgentKind? = null) {
        val profile = if (input.kind == ProviderKind.CUSTOM && input.customProfileId == null) {
            val engine = agent?.takeUnless { it == AgentKind.ANTIGRAVITY } ?: AgentKind.DEEPSEEK_HARNESS
            val matching = customProviders().firstOrNull {
                it.baseUrl == input.baseUrl.trim().trimEnd('/') && it.model == input.model && it.engine == engine
            }
            val record = matching ?: CustomProviderProfile(
                name = runCatching { java.net.URI(input.baseUrl).host }.getOrNull().orEmpty().ifBlank { "Custom" },
                baseUrl = input.baseUrl, model = input.model, engine = engine, protocol = input.dshApi,
            ).cleaned()
            if (record != null && (matching != null || saveCustomProvider(record)))
                input.copy(customProfileId = record.id, customProfileName = record.name, customEngine = record.engine)
            else input
        } else input
        val editor = preferences.edit()
            .putString("provider_kind", profile.kind.name)
            .putString("provider_custom_profile_id", profile.customProfileId)
            .putString("provider_base_url", profile.baseUrl)
            .putString("provider_model", profile.model)
            .putString("provider_dsh_api", profile.dshApi)
            .putString("provider_openrouter_order", profile.openRouterProviderOrder)
            .putBoolean("provider_openrouter_allow_fallbacks", profile.openRouterAllowFallbacks)
        if (agent != null) {
            val prefix = providerPrefix(agent)
            editor
                .putString("${prefix}kind", profile.kind.name)
                .putString("${prefix}custom_profile_id", profile.customProfileId)
                .putString("${prefix}base_url", profile.baseUrl)
                .putString("${prefix}model", profile.model)
                .putString("${prefix}dsh_api", profile.dshApi)
                .putString("${prefix}openrouter_order", profile.openRouterProviderOrder)
                .putBoolean("${prefix}openrouter_allow_fallbacks", profile.openRouterAllowFallbacks)
        }
        editor.apply()
    }

    private fun writeCustomProfiles(profiles: List<CustomProviderProfile>): android.content.SharedPreferences.Editor {
        val json = JSONArray()
        profiles.forEach { entry ->
            json.put(JSONObject().put("id", entry.id).put("name", entry.name).put("baseUrl", entry.baseUrl)
                .put("model", entry.model).put("engine", entry.engine.stableId).put("protocol", entry.protocol))
        }
        return preferences.edit().putString(CUSTOM_PROFILES_KEY, json.toString())
    }

    /** Old keys cannot be assigned to a vendor from a combined pool. Migrate metadata only. */
    internal fun customProviders(): List<CustomProviderProfile> = synchronized(CUSTOM_PROFILE_LOCK) {
        if (!preferences.contains(CUSTOM_PROFILES_KEY)) {
            val migrated = mutableListOf<CustomProviderProfile>()
            val prefixes = listOf(AgentKind.CLAUDE_CODE, AgentKind.DEEPSEEK_HARNESS).map {
                providerPrefix(it) to it
            } + ("provider_" to AgentKind.fromStored(agentKind))
            val bindings = mutableMapOf<String, String>()
            for ((prefix, savedEngine) in prefixes) {
                if (preferences.getString("${prefix}kind", null) != ProviderKind.CUSTOM.name) continue
                val url = preferences.getString("${prefix}base_url", "").orEmpty()
                val model = preferences.getString("${prefix}model", "").orEmpty()
                if (url.isBlank() || model.isBlank()) continue
                val existing = migrated.firstOrNull { it.baseUrl == url && it.model == model && it.engine == savedEngine }
                val entry = existing ?: CustomProviderProfile(
                    name = runCatching { java.net.URI(url).host }.getOrNull().orEmpty().ifBlank { "Custom ${migrated.size + 1}" },
                    baseUrl = url, model = model,
                    engine = if (savedEngine == AgentKind.ANTIGRAVITY) AgentKind.DEEPSEEK_HARNESS else savedEngine,
                    protocol = preferences.getString("${prefix}dsh_api", null)
                        ?: defaultDshApiForProvider(ProviderKind.CUSTOM),
                ).cleaned()?.also(migrated::add) ?: continue
                bindings["${prefix}custom_profile_id"] = entry.id
            }
            writeCustomProfiles(migrated).also { editor ->
                bindings.forEach { (key, id) -> editor.putString(key, id) }
            }.commit()
            return@synchronized migrated
        }
        val json = runCatching { JSONArray(preferences.getString(CUSTOM_PROFILES_KEY, "[]")) }.getOrElse { JSONArray() }
        (0 until json.length()).mapNotNull { i ->
            json.optJSONObject(i)?.let {
                CustomProviderProfile(
                    id = it.optString("id"), name = it.optString("name"), baseUrl = it.optString("baseUrl"),
                    model = it.optString("model"), engine = AgentKind.fromStored(it.optString("engine")),
                    protocol = it.optString("protocol"),
                ).cleaned()
            }
        }.distinctBy { it.id }
    }

    internal fun customProviderSummaries(vault: ApiKeyVault) = customProviders().map { entry ->
        val profile = entry.provider()
        CustomProviderSummary(entry, profile.credentialScope()?.let(vault::contains) == true,
            profile.customHeaderScope()?.let(vault::contains) == true)
    }

    internal fun customProfile(vault: ApiKeyVault, entry: CustomProviderProfile): ProviderProfile {
        val plain = entry.provider()
        val headers = plain.customHeaderScope()?.let(vault::get)?.let { encoded ->
            runCatching { java.util.Base64.getUrlDecoder().decode(encoded).decodeToString() }.getOrDefault("")
        }.orEmpty()
        return plain.copy(hasSecret = plain.credentialScope()?.let(vault::contains) == true, customHeaders = headers)
    }

    internal fun saveCustomProvider(entry: CustomProviderProfile): Boolean = synchronized(CUSTOM_PROFILE_LOCK) {
        val clean = entry.cleaned() ?: return@synchronized false
        val old = customProviders()
        writeCustomProfiles(old.filterNot { it.id == clean.id } + clean).commit()
    }

    internal fun deleteCustomProvider(id: String): Boolean = synchronized(CUSTOM_PROFILE_LOCK) {
        val entries = customProviders()
        if (entries.none { it.id == id }) return@synchronized false
        val editor = writeCustomProfiles(entries.filterNot { it.id == id })
        val prefixes = listOf("provider_") + AgentKind.entries.map(::providerPrefix)
        prefixes.filter { preferences.getString("${it}custom_profile_id", "") == id }.forEach { prefix ->
            editor.remove("${prefix}custom_profile_id")
            // Do not silently choose a different custom vendor for a deleted selection.
            editor.remove("${prefix}kind")
                .remove("${prefix}base_url").remove("${prefix}model").remove("${prefix}dsh_api")
        }
        editor.commit()
    }

    internal fun saveScopedCustomHeaders(vault: ApiKeyVault, profile: ProviderProfile, headers: String) {
        val scope = profile.customHeaderScope() ?: return
        if (headers.isBlank()) vault.remove(scope)
        else vault.put(scope, java.util.Base64.getUrlEncoder().encodeToString(headers.toByteArray()))
    }

    fun loadProvider(vault: ApiKeyVault, agent: AgentKind? = null): ProviderProfile {
        val custom = customProviders()
        val prefix = agent?.let(::providerPrefix)
        val hasAgentProfile = prefix != null && preferences.contains("${prefix}kind")
        val sourcePrefix = if (hasAgentProfile) prefix.orEmpty() else "provider_"
        val storedKind = runCatching {
            ProviderKind.valueOf(preferences.getString("${sourcePrefix}kind", null).orEmpty())
        }.getOrNull()
        val storedBaseUrl = storedKind?.let {
            preferences.getString("${sourcePrefix}base_url", it.defaultBaseUrl) ?: it.defaultBaseUrl
        }.orEmpty()
        val storedModel = storedKind?.let {
            preferences.getString("${sourcePrefix}model", it.defaultModel) ?: it.defaultModel
        }.orEmpty()
        // Older builds copied the global Claude/Anthropic default into a new
        // DeepSeek Harness profile. Treat that untouched, keyless placeholder
        // as unconfigured so DeepSeek opens on its own official provider.
        val legacyClaudeDefaultInDeepSeek = agent == AgentKind.DEEPSEEK_HARNESS &&
            storedKind == ProviderKind.ANTHROPIC &&
            !vault.contains(ProviderKind.ANTHROPIC.name) &&
            storedBaseUrl == ProviderKind.ANTHROPIC.defaultBaseUrl &&
            storedModel == ProviderKind.ANTHROPIC.defaultModel
        val kind = when {
            agent == null -> storedKind ?: ProviderKind.ANTHROPIC
            agent == AgentKind.DEEPSEEK_HARNESS && (!hasAgentProfile || legacyClaudeDefaultInDeepSeek) -> ProviderKind.DEEPSEEK
            storedKind != null && storedKind in providersForAgent(agent) -> storedKind
            agent == AgentKind.DEEPSEEK_HARNESS -> ProviderKind.DEEPSEEK
            else -> ProviderKind.ANTHROPIC
        }
        if (kind == ProviderKind.CUSTOM) {
            val selected = preferences.getString("${sourcePrefix}custom_profile_id", null)
            val entry = custom.singleOrNull { it.id == selected }
            if (entry != null && (agent == null || entry.engine == agent)) return customProfile(vault, entry)
            val fallback = if (agent == AgentKind.DEEPSEEK_HARNESS) ProviderKind.DEEPSEEK else ProviderKind.ANTHROPIC
            return ProviderProfile(fallback, hasSecret = vault.contains(fallback.name))
        }
        val useStoredValues = storedKind == kind
        val savedModel = if (useStoredValues) {
            preferences.getString("${sourcePrefix}model", kind.defaultModel) ?: kind.defaultModel
        } else {
            kind.defaultModel
        }
        // DeepSeek retired its legacy alias. Migrate only DeepSeek profiles so
        // custom and gateway providers keep their independently selected model.
        val model = if (
            kind == ProviderKind.DEEPSEEK &&
            savedModel in setOf("deepseek-chat", "deepseek-reasoner")
        ) {
            kind.defaultModel.also {
                preferences.edit().putString("${sourcePrefix}model", it).apply()
            }
        } else {
            savedModel
        }
        val baseUrl = if (useStoredValues) {
            preferences.getString("${sourcePrefix}base_url", kind.defaultBaseUrl) ?: kind.defaultBaseUrl
        } else {
            kind.defaultBaseUrl
        }
        return ProviderProfile(
            kind = kind,
            baseUrl = baseUrl,
            model = model,
            hasSecret = vault.contains(kind.name),
            dshApi = if (useStoredValues) {
                preferences.getString("${sourcePrefix}dsh_api", defaultDshApiForProvider(kind))
                    ?: defaultDshApiForProvider(kind)
            } else {
                defaultDshApiForProvider(kind)
            },
            openRouterProviderOrder = if (useStoredValues) {
                preferences.getString("${sourcePrefix}openrouter_order", "").orEmpty()
            } else {
                ""
            },
            openRouterAllowFallbacks = if (useStoredValues) {
                preferences.getBoolean("${sourcePrefix}openrouter_allow_fallbacks", true)
            } else {
                true
            },
        )
    }

    private fun providerPrefix(agent: AgentKind): String = "provider_${agent.stableId.replace('-', '_')}_"

    fun saveProjects(projects: List<Project>) {
        val arr = JSONArray()
        projects.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("description", p.description)
                put("language", p.language)
                put("slug", p.slug)
                put("rootPath", p.rootPath)
                put("updatedAtMillis", p.updatedAtMillis)
                put("kind", p.kind.name)
                put("type", p.type.name)
                if (p.typeExplicitlySelected) put("typeExplicitlySelected", true)
                p.androidTemplate?.let { put("androidTemplate", it.name) }
                p.gameApkApplicationId?.let { put("gameApkApplicationId", it) }
            })
        }
        preferences.edit().putString("projects_json", arr.toString()).apply()
    }

    fun loadProjects(): List<Project> {
        val raw = preferences.getString("projects_json", null) ?: return emptyList()
        var needsSave = false
        var droppedEntries = false
        val list = runCatching {
            val arr = JSONArray(raw)
            val usedSlugs = mutableSetOf<String>()
            (0 until arr.length()).mapNotNull { i -> runCatching {
                val obj = arr.getJSONObject(i)
                val id = obj.getString("id")
                val name = obj.getString("name")
                val storedKind = obj.optString("kind", ProjectKind.PROJECT.name)
                if (!obj.has("kind") || storedKind == "QUICK_CHAT") needsSave = true
                val requestedSlug = obj.optString("slug").ifBlank { projectSlug(name) }
                var slug = requestedSlug
                if (!usedSlugs.add(slug)) {
                    slug = "$requestedSlug-${id.take(6)}"
                    var suffix = 2
                    while (!usedSlugs.add(slug)) slug = "$requestedSlug-${suffix++}"
                }
                if (slug != obj.optString("slug")) needsSave = true
                var millis = obj.optLong("updatedAtMillis", 0L)
                if (millis <= 0L) {
                    val workspaceDir = File(context.filesDir, "workspaces/$id")
                    millis = if (workspaceDir.exists() && workspaceDir.lastModified() > 0L) {
                        workspaceDir.lastModified()
                    } else {
                        System.currentTimeMillis() - 3600_000L
                    }
                    needsSave = true
                }
                Project(
                    id = id,
                    name = name,
                    description = obj.optString("description", ""),
                    language = obj.optString("language", ""),
                    slug = slug,
                    rootPath = obj.optString("rootPath", "").takeIf { root ->
                        root.isBlank() || (!root.startsWith('/') && !root.contains(".."))
                    } ?: "",
                    updatedAtMillis = millis,
                    kind = when (storedKind) {
                        "QUICK_CHAT" -> ProjectKind.QUICK_PROJECT
                        else -> runCatching { ProjectKind.valueOf(storedKind) }
                            .getOrDefault(ProjectKind.PROJECT)
                    },
                    type = runCatching {
                        ProjectType.valueOf(obj.optString("type", ProjectType.GENERAL.name))
                    }.getOrDefault(ProjectType.GENERAL),
                    typeExplicitlySelected = obj.optBoolean("typeExplicitlySelected"),
                    gameApkApplicationId = obj.optString("gameApkApplicationId").takeIf(String::isNotBlank),
                    androidTemplate = obj.optString("androidTemplate").takeIf(String::isNotBlank)?.let {
                        runCatching { AndroidTemplate.valueOf(it) }.getOrNull()
                    },
                )
            }.onFailure { droppedEntries = true }.getOrNull() }
        }.getOrElse {
            droppedEntries = true
            emptyList()
        }

        if (droppedEntries) {
            // Keep the unreadable original so a later save can never silently destroy it.
            preferences.edit().putString("projects_json_corrupt_backup", raw).apply()
            android.util.Log.w("AppPreferences", "Skipped unreadable project entries; original kept as backup")
        }
        if (needsSave && list.isNotEmpty() && !droppedEntries) {
            saveProjects(list)
        }
        return list
    }

    private val chatsDir = File(context.filesDir, "chats").also { it.mkdirs() }

    fun saveProjectChats(projectId: String, chats: List<ProjectChat>) {
        val projectDir = File(chatsDir, projectId).also { it.mkdirs() }
        val arr = JSONArray()
        chats.forEach { chat ->
            arr.put(JSONObject().apply {
                put("id", chat.id)
                put("title", chat.title)
                put("createdAtMillis", chat.createdAtMillis)
                put("updatedAtMillis", chat.updatedAtMillis)
                put("mode", chat.mode.id)
            })
        }
        File(projectDir, "index.json").writeText(arr.toString())
    }

    fun loadProjectChats(projectId: String): List<ProjectChat> {
        val projectDir = File(chatsDir, projectId).also { it.mkdirs() }
        val index = File(projectDir, "index.json")
        if (index.exists()) {
            val parsed = runCatching {
                val arr = JSONArray(index.readText())
                (0 until arr.length()).mapNotNull { i ->
                    runCatching {
                        val obj = arr.getJSONObject(i)
                        ProjectChat(
                            id = obj.getString("id"),
                            title = obj.optString("title", "Chat"),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
                            mode = ProjectChatMode.fromId(obj.optString("mode")),
                        )
                    }.getOrNull()
                }.sortedByDescending { it.updatedAtMillis }
            }.getOrNull()
            if (parsed != null) return parsed
            // The index is unreadable: rebuild it from the chat files so conversations are not lost.
            runCatching { index.copyTo(File(projectDir, "index.json.corrupt-${System.currentTimeMillis()}")) }
            val rebuilt = rebuildChatIndex(projectDir)
            saveProjectChats(projectId, rebuilt)
            return rebuilt
        }

        // Migrate the original one-file-per-project conversation without losing it.
        val legacy = File(chatsDir, "$projectId.json")
        val legacyMessages = loadLegacyMessages(legacy)
        val now = System.currentTimeMillis()
        val chat = ProjectChat(
            id = "main",
            title = legacyMessages.firstOrNull { it.fromUser }?.text?.toChatTitle() ?: "Main chat",
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        saveProjectChats(projectId, listOf(chat))
        if (legacyMessages.isNotEmpty()) saveMessages(projectId, chat.id, legacyMessages)
        return listOf(chat)
    }

    private fun rebuildChatIndex(projectDir: File): List<ProjectChat> =
        projectDir.listFiles { file ->
            file.isFile && file.name.endsWith(".json") && file.name != "index.json" && !file.name.startsWith(".")
        }.orEmpty().map { file ->
            val id = file.name.removeSuffix(".json")
            val firstUserText = loadLegacyMessages(file).firstOrNull { it.fromUser }?.text
            ProjectChat(
                id = id,
                title = firstUserText?.toChatTitle() ?: "Recovered chat",
                createdAtMillis = file.lastModified(),
                updatedAtMillis = file.lastModified(),
            )
        }.sortedByDescending { it.updatedAtMillis }

    /** True when the project has at least one chat transcript file with content, without parsing it. */
    fun hasChatContent(projectId: String): Boolean {
        val projectDir = File(chatsDir, projectId)
        val legacy = File(chatsDir, "$projectId.json")
        if (legacy.isFile && legacy.length() > 2) return true
        return projectDir.listFiles { file ->
            file.isFile && file.name.endsWith(".json") && file.name != "index.json" &&
                !file.name.startsWith(".") && file.length() > 2
        }?.isNotEmpty() == true
    }

    @Synchronized
    fun saveMessages(projectId: String, chatId: String, messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("fromUser", m.fromUser)
                put("text", m.text)
                put("createdAt", m.createdAt.toString())
                m.completedAt?.let { put("completedAt", it.toString()) }
                put("attachments", JSONArray().apply {
                    m.attachments.forEach { attachment ->
                        put(JSONObject().apply {
                            put("id", attachment.id)
                            put("displayName", attachment.displayName)
                            put("relativePath", attachment.relativePath)
                            put("mimeType", attachment.mimeType)
                            put("sizeBytes", attachment.sizeBytes)
                        })
                    }
                })
                put("workedMillis", m.workedMillis)
                if (m.superseded) put("superseded", true)
                if (m.steeringRead) put("steeringRead", true)
                m.replyTo?.let { ref ->
                    put("replyTo", JSONObject().put("messageId", ref.messageId)
                        .put("preview", ref.preview).put("fromUser", ref.fromUser))
                }
                if (m.edited) {
                    put("edited", true)
                    m.originalText?.let { put("originalText", it) }
                }
                put("workItems", JSONArray().apply {
                    m.workItems.forEach { item ->
                        put(JSONObject().apply {
                            put("title", item.title)
                            put("detail", item.detail)
                            put("isComplete", item.isComplete)
                            put("isCommand", item.isCommand)
                            put("isWorkPlan", item.isWorkPlan)
                            item.recoveryPlanPayload?.let { put("recoveryPlanPayload", it) }
                            item.recoveryPlanSessionId?.let { put("recoveryPlanSessionId", it) }
                            item.toolStartedAtMillis?.let { put("toolStartedAtMillis", it) }
                            item.toolFinishedAtMillis?.let { put("toolFinishedAtMillis", it) }
                            item.toolDurationMillis?.let { put("toolDurationMillis", it) }
                            item.executionSucceeded?.let { put("executionSucceeded", it) }
                            if (item.planElapsedMillis.isNotEmpty()) {
                                put("planElapsedMillis", JSONObject().apply {
                                    item.planElapsedMillis.forEach { (step, elapsed) -> put(step.toString(), elapsed) }
                                })
                            }
                        })
                    }
                })
                m.workReport?.let { report -> put("workReport", report.toJson()) }
                m.turnTelemetry?.let { telemetry -> put("turnTelemetry", telemetry.toJson()) }
                m.cloudBuildResult?.let { cloud -> put("cloudBuildResult", com.orqen.harness.cloud.CloudBuildStore.encodeRecordJson(cloud)) }
            })
        }
        val projectDir = File(chatsDir, projectId).also { it.mkdirs() }
        val destination = File(projectDir, "$chatId.json")
        val temporary = File(projectDir, ".$chatId.json.tmp")
        temporary.writeText(arr.toString())
        if (!temporary.renameTo(destination)) {
            temporary.copyTo(destination, overwrite = true)
            temporary.delete()
        }
    }

    fun loadMessages(projectId: String, chatId: String): List<ChatMessage> {
        val file = File(File(chatsDir, projectId), "$chatId.json")
        return loadLegacyMessages(file)
    }

    /**
     * Unsent composer text, keyed by chat id inside the project's chat directory.
     *
     * It is a real file next to the transcripts instead of saved-instance state, so the draft
     * survives the process being killed or the task being swiped away — the composer restores it
     * when the user comes back, even days later.
     */
    @Synchronized
    fun saveChatDraft(projectId: String, chatId: String, text: String) {
        if (projectId.isBlank() || chatId.isBlank()) return
        val projectDir = File(chatsDir, projectId).also { it.mkdirs() }
        val file = File(projectDir, "drafts.json")
        val drafts = runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
        if (text.isBlank()) drafts.remove(chatId) else drafts.put(chatId, text)
        val temporary = File(projectDir, ".drafts.json.tmp")
        temporary.writeText(drafts.toString())
        if (!temporary.renameTo(file)) {
            temporary.copyTo(file, overwrite = true)
            temporary.delete()
        }
    }

    fun loadChatDraft(projectId: String, chatId: String): String {
        if (projectId.isBlank() || chatId.isBlank()) return ""
        val file = File(File(chatsDir, projectId), "drafts.json")
        if (!file.isFile) return ""
        return runCatching { JSONObject(file.readText()).optString(chatId, "") }.getOrDefault("")
    }

    /** Drops every draft of a deleted chat; callers remove the chat file separately. */
    fun deleteChatDraft(projectId: String, chatId: String) = saveChatDraft(projectId, chatId, "")

    /**
     * Removes one chat transcript and its unsent draft. The caller saves the chat index
     * separately so the remaining chats keep their order and titles.
     */
    fun deleteProjectChat(projectId: String, chatId: String) {
        if (projectId.isBlank() || chatId.isBlank()) return
        runCatching { File(File(chatsDir, projectId), "$chatId.json").delete() }
        runCatching { deleteChatDraft(projectId, chatId) }
    }

    fun deleteProjectChats(projectId: String) {
        File(chatsDir, projectId).deleteRecursively()
        File(chatsDir, "$projectId.json").delete()
    }

    private fun loadLegacyMessages(file: File): List<ChatMessage> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).mapNotNull { i -> runCatching {
                val obj = arr.getJSONObject(i)
                ChatMessage(
                    id = obj.getString("id"),
                    fromUser = obj.getBoolean("fromUser"),
                    text = obj.getString("text"),
                    createdAt = runCatching { Instant.parse(obj.getString("createdAt")) }
                        .getOrDefault(Instant.now()),
                    completedAt = obj.optString("completedAt")
                        .takeIf { it.isNotBlank() && obj.has("completedAt") }
                        ?.let { stored -> runCatching { Instant.parse(stored) }.getOrNull() },
                    attachments = obj.optJSONArray("attachments")?.let { attachments ->
                        (0 until attachments.length()).mapNotNull { index ->
                            runCatching {
                                attachments.getJSONObject(index).let { attachment ->
                                    ChatAttachment(
                                        id = attachment.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                                        displayName = attachment.getString("displayName"),
                                        relativePath = attachment.getString("relativePath"),
                                        mimeType = attachment.optString("mimeType", "application/octet-stream"),
                                        sizeBytes = attachment.optLong("sizeBytes", 0L),
                                    )
                                }
                            }.getOrNull()
                        }
                    }.orEmpty(),
                    workedMillis = obj.optLong("workedMillis", 0L),
                    edited = obj.optBoolean("edited", false),
                    superseded = obj.optBoolean("superseded", false),
                    steeringRead = obj.optBoolean("steeringRead", false),
                    replyTo = obj.optJSONObject("replyTo")?.let { ref ->
                        val id = ref.optString("messageId")
                        val preview = ref.optString("preview").take(480)
                        if (id.isBlank() || preview.isBlank()) null
                        else com.orqen.harness.model.ChatReplyReference(id, preview, ref.optBoolean("fromUser"))
                    },
                    originalText = obj.optString("originalText").takeIf { it.isNotBlank() && obj.has("originalText") },
                    workItems = obj.optJSONArray("workItems")?.let { workItems ->
                        (0 until workItems.length()).mapNotNull { index ->
                            runCatching {
                                workItems.getJSONObject(index).let { item ->
                                    com.orqen.harness.model.ActivityItem(
                                        title = item.optString("title"),
                                        detail = item.optString("detail"),
                                        isComplete = item.optBoolean("isComplete", true),
                                        isCommand = item.optBoolean("isCommand", false),
                                        isWorkPlan = item.optBoolean("isWorkPlan", false),
                                        recoveryPlanPayload = (item.opt("recoveryPlanPayload") as? String)?.take(16_384),
                                        recoveryPlanSessionId = (item.opt("recoveryPlanSessionId") as? String)?.take(200),
                                        toolStartedAtMillis = item.optLong("toolStartedAtMillis", -1L).takeIf { it > 0L },
                                        toolFinishedAtMillis = item.optLong("toolFinishedAtMillis", -1L).takeIf { it > 0L },
                                        toolDurationMillis = item.optLong("toolDurationMillis", -1L).takeIf { it >= 0L },
                                        executionSucceeded = item.opt("executionSucceeded") as? Boolean,
                                        planElapsedMillis = item.optJSONObject("planElapsedMillis")?.let { times ->
                                            (1..8).mapNotNull { step ->
                                                times.optLong(step.toString(), -1L).takeIf { it >= 0L }?.let { step to it }
                                            }.toMap()
                                        }.orEmpty(),
                                    )
                                }
                            }.getOrNull()
                        }
                    }.orEmpty(),
                    workReport = obj.optJSONObject("workReport")?.let { report ->
                        runCatching { report.toWorkReport() }.getOrNull()
                    },
                    turnTelemetry = obj.optJSONObject("turnTelemetry")?.let { telemetry ->
                        runCatching { TurnTelemetry.fromJson(telemetry) }.getOrNull()
                    },
                    cloudBuildResult = obj.optJSONObject("cloudBuildResult")?.let { cloud ->
                        runCatching { com.orqen.harness.cloud.CloudBuildStore.parseRecordJson(cloud) }.getOrNull()
                    },
                )
            }.getOrNull() }
        }.getOrElse {
            // Keep a copy before a later save overwrites the unreadable transcript.
            runCatching { file.copyTo(File(file.parentFile, "${file.name}.corrupt-${System.currentTimeMillis()}")) }
            emptyList()
        }
    }

    private fun String.toChatTitle(): String {
        val clean = replace(Regex("\\s+"), " ").trim()
        return if (clean.length <= 42) clean else clean.take(39).trimEnd() + "…"
    }

    private fun WorkReport.toJson(): JSONObject = JSONObject().apply {
        put("durationMillis", durationMillis)
        put("createdAtMillis", createdAtMillis)
        put("sections", JSONArray().apply {
            sections.forEach { section ->
                put(JSONObject().apply {
                    put("area", section.area.name)
                    put("files", JSONArray().apply {
                        section.files.forEach { file ->
                            put(JSONObject().apply {
                                put("path", file.path)
                                put("kind", file.kind.name)
                                put("additions", file.additions)
                                put("deletions", file.deletions)
                            })
                        }
                    })
                })
            }
        })
        put("steps", JSONArray().apply {
            steps.forEach { step ->
                put(JSONObject().apply {
                    put("command", step.command)
                    put("succeeded", step.succeeded)
                })
            }
        })
    }

    private fun JSONObject.toWorkReport(): WorkReport = WorkReport(
        durationMillis = optLong("durationMillis", 0L),
        createdAtMillis = optLong("createdAtMillis", 0L),
        sections = optJSONArray("sections")?.let { sections ->
            (0 until sections.length()).mapNotNull { index ->
                runCatching {
                    sections.getJSONObject(index).let { section ->
                        WorkReportSection(
                            area = runCatching {
                                WorkArea.valueOf(section.optString("area"))
                            }.getOrDefault(WorkArea.OTHER),
                            files = section.optJSONArray("files")?.let { files ->
                                (0 until files.length()).mapNotNull { fileIndex ->
                                    runCatching {
                                        files.getJSONObject(fileIndex).let { file ->
                                            WorkReportFile(
                                                path = file.optString("path"),
                                                kind = runCatching {
                                                    ChangeStatus.valueOf(file.optString("kind"))
                                                }.getOrDefault(ChangeStatus.MODIFIED),
                                                additions = file.optInt("additions", 0),
                                                deletions = file.optInt("deletions", 0),
                                            )
                                        }
                                    }.getOrNull()
                                }
                            }.orEmpty(),
                        )
                    }
                }.getOrNull()
            }
        }.orEmpty(),
        steps = optJSONArray("steps")?.let { steps ->
            (0 until steps.length()).mapNotNull { index ->
                runCatching {
                    steps.getJSONObject(index).let { step ->
                        WorkReportStep(
                            command = step.optString("command"),
                            succeeded = step.optBoolean("succeeded", true),
                        )
                    }
                }.getOrNull()
            }
        }.orEmpty(),
    )

    companion object {
        /** Install and update state that describes this phone, not the user's work. */
        val DEVICE_ONLY_KEYS = setOf(
            "runtime_setup_complete",
            "background_setup_complete",
            "last_app_update_check_millis",
            "debug_update_manifest_url",
            "test_provider_defaults_version",
            "dsh_version",
            "whats_new_seen_code",
            "backup_feature_seen",
        )
    }
}
