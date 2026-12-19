package com.orqen.harness.runtime

import org.json.JSONArray
import org.json.JSONObject

/**
 * How much Orqen asks before acting.
 *
 * The mode is enforced by [PermissionPolicy] for every action Orqen itself
 * performs (terminal runs, package installs, MCP bridge calls, git operations,
 * swarm dispatch) and is forwarded to the CLI runtimes that own their own tool
 * loop, so it changes real behaviour rather than only what the UI says.
 */
enum class PermissionMode(val id: String) {
    /** Ask before every action, including reads. */
    CONFIRM_ALL("confirm_all"),

    /** Read freely; ask before writes, commands and other risky actions. */
    CONFIRM_RISKY("confirm_risky"),

    /** Work inside the workspace automatically, with dangerous commands still gated. */
    FULL_AUTO("full_auto"),

    /** Full access within whatever Android and the runtime permit. */
    FULL_ACCESS("full_access"),
    ;

    companion object {
        fun fromId(id: String?): PermissionMode =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: FULL_AUTO
    }
}

/** Package automation applies only to positively identified installs in Orqen's private runtime. */
enum class PackageInstallPolicy(val id: String) {
    MODE_DEFAULT("mode_default"), ALWAYS_ASK("always_ask"), AUTO_PRIVATE("auto_private");

    companion object {
        fun fromId(id: String?): PackageInstallPolicy = entries.firstOrNull { it.id == id } ?: MODE_DEFAULT
    }
}

/** The action classes the policy understands. */
enum class PermissionCategory(val id: String) {
    FILE_READ("file_read"),
    FILE_WRITE("file_write"),
    FILE_DELETE("file_delete"),
    TERMINAL_COMMAND("terminal_command"),
    PACKAGE_INSTALL("package_install"),
    MCP_TOOL_CALL("mcp_tool_call"),
    BROWSER_ACTION("browser_action"),
    GIT_OPERATION("git_operation"),
    SWARM_WORKER_ACTION("swarm_worker_action"),
    ;

    companion object {
        fun fromId(id: String?): PermissionCategory? = entries.firstOrNull { it.id == id }
    }
}

/** Why a decision was made, so the UI can explain it without guessing. */
enum class PermissionReason {
    MODE_ALLOWS,
    MODE_CONFIRM_ALL,
    MODE_CONFIRM_RISKY,
    MODE_DANGEROUS_COMMAND,
    MODE_FILE_DELETE,
    PACKAGE_INSTALL_ALWAYS_ASKS,
    REMEMBERED_APPROVAL,
    }

sealed interface PermissionDecision {
    data object Allow : PermissionDecision
    data class Ask(val reason: PermissionReason) : PermissionDecision
}

/** A request to act, evaluated before the action runs. */
data class PermissionRequest(
    val category: PermissionCategory,
    val projectId: String,
    /** Extra scope for a remembered approval, e.g. a command family or tool name. */
    val scopeKey: String = "",
    /** Human-readable description shown in the approval dialog; never a secret. */
    val detail: String = "",
    /** Untruncated command used for classification only; it is not shown or remembered. */
    val command: String? = null,
    /** True only for an app-owned, vetted installation plan, never for an AI command. */
    val vettedPrivateInstall: Boolean = false,
)

/**
 * A previously granted approval. Remembered approvals never cross projects.
 */
data class RememberedApproval(
    val projectId: String,
    val category: PermissionCategory,
    val scopeKey: String,
) {
    fun matches(request: PermissionRequest): Boolean =
        projectId == request.projectId && category == request.category && scopeKey == request.scopeKey

    fun toJson(): JSONObject = JSONObject()
        .put("projectId", projectId)
        .put("category", category.id)
        .put("scopeKey", scopeKey)

    companion object {
        fun fromJson(json: JSONObject): RememberedApproval? {
            val category = PermissionCategory.fromId(json.optString("category")) ?: return null
            val projectId = json.optString("projectId")
            if (projectId.isBlank()) return null
            return RememberedApproval(projectId, category, json.optString("scopeKey"))
        }

        fun decode(text: String?): List<RememberedApproval> {
            if (text.isNullOrBlank()) return emptyList()
            val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
            return (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let(::fromJson)
            }
        }

        fun encode(approvals: List<RememberedApproval>): String =
            JSONArray(approvals.map { it.toJson() }).toString()
    }
}

/** An app-managed tool can auto-run only if its exact action passes this policy. */
class PermissionPolicy(
    val mode: PermissionMode,
    private val approvals: List<RememberedApproval> = emptyList(),
    private val packagePolicy: PackageInstallPolicy = PackageInstallPolicy.MODE_DEFAULT,
) {
    fun decide(request: PermissionRequest): PermissionDecision {
        val command = request.command ?: request.scopeKey
        if (request.category == PermissionCategory.FILE_DELETE) {
            return PermissionDecision.Ask(PermissionReason.MODE_FILE_DELETE)
        }
        if (request.category in commandCategories && isDangerousCommand(command)) {
            return PermissionDecision.Ask(PermissionReason.MODE_DANGEROUS_COMMAND)
        }
        if (request.category == PermissionCategory.PACKAGE_INSTALL) {
            val automatic = packagePolicy == PackageInstallPolicy.AUTO_PRIVATE ||
                packagePolicy == PackageInstallPolicy.MODE_DEFAULT && mode == PermissionMode.FULL_ACCESS
            return if (automatic && mode != PermissionMode.CONFIRM_ALL &&
                request.vettedPrivateInstall)
                PermissionDecision.Allow else PermissionDecision.Ask(PermissionReason.PACKAGE_INSTALL_ALWAYS_ASKS)
        }
        if (mode == PermissionMode.CONFIRM_ALL) return PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_ALL)
        // An opaque shell expression may delete files indirectly. Never automate it and never
        // reuse approval for it. A shell can dispatch scripts, subprocesses and interpreters.
        if (request.category == PermissionCategory.TERMINAL_COMMAND && !isSimpleReadCommand(command)) {
            return PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_RISKY)
        }
        if (request.category == PermissionCategory.FILE_READ ||
            request.category == PermissionCategory.TERMINAL_COMMAND && isSimpleReadCommand(command)) {
            return PermissionDecision.Allow
        }
        if (mode == PermissionMode.CONFIRM_RISKY && approvals.none { it.matches(request) }) {
            return PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_RISKY)
        }
        return PermissionDecision.Allow
    }

    internal fun hasManagedProjectEditApproval(projectId: String): Boolean = approvals.any {
        it.projectId == projectId && it.category == PermissionCategory.FILE_WRITE &&
            it.scopeKey == MANAGED_PROJECT_EDIT_SCOPE
    }

    fun withApprovals(approvals: List<RememberedApproval>): PermissionPolicy = PermissionPolicy(mode, approvals, packagePolicy)

    companion object {
        internal const val MANAGED_PROJECT_EDIT_SCOPE = "managed:project-source-edits"
        private val commandCategories = setOf(PermissionCategory.TERMINAL_COMMAND, PermissionCategory.GIT_OPERATION, PermissionCategory.PACKAGE_INSTALL)
        // Detect explicit deletion, including ordinary rm. Unknown/obfuscated shell remains untrusted.
        private val destructive = listOf(
            Regex("""(?i)(?:^|[\s;|&(/'"])(?:rm|rmdir|unlink|shred|mkfs(?:\.\w+)?|wipefs|format|dd|fdisk|parted|shutdown|reboot|poweroff|sudo|truncate)(?=\s|$|[;|&)'"<])"""),
            Regex("""(?i)\bfind\b[^\n]*\s-delete\b"""),
            Regex("""(?i)\bgit\b[^\n]*(?:\bclean\b|\breset\b[^\n]*--hard\b|\bpush\b[^\n]*(?:--force\b|--delete\b|(?:^|\s)\+[^\s]+|(?:^|\s):[^\s]+)|\bbranch\b[^\n]*(?:--delete\b|-[dD]\b)|\brm\b)"""),
            Regex("""(?i)\b(?:drop\s+(?:table|database|schema|index)|delete\s+from|truncate\s+table|destroy\b|delete[-_ ](?:repo|repository|volume|disk)|docker\s+\w*\s*(?:prune|rm)\b)"""),
            Regex("""(?i)(?:\b(?:curl|wget)\b[^\n]*\|\s*(?:sh|bash|zsh)\b|>\s*/dev/(?:sd|block|mmcblk)|\bmount\s+-o\s+remount)"""),
        )
        private val packageInstall = Regex("""(?i)\b(?:apt(?:-get)?\s+(?:install|upgrade|dist-upgrade)|pkg\s+install|npm\s+(?:install|i|ci)|(?:pip3?|python3?\s+-m\s+pip)\s+install|(?:yarn|pnpm)\s+(?:install|add)|gem\s+install|cargo\s+install|apk\s+add)\b""")

        fun isDangerousCommand(command: String): Boolean = destructive.any { it.containsMatchIn(command) }
        fun isPackageInstallCommand(command: String): Boolean = packageInstall.containsMatchIn(command)

        // Only fixed inspection commands qualify; no absolute targets, escapes, or new flags.
        fun isSimpleReadCommand(command: String): Boolean =
            inspectShellPaths(command) != null

        internal fun inspectShellPaths(command: String): List<String>? {
            val parts = command.trim().split(' ')
            if (parts == listOf("pwd")) return emptyList()
            if (parts.firstOrNull() != "ls") return null
            val args = parts.drop(1).dropWhile { it.matches(Regex("-[aAlh1]+")) }
            return args.takeIf { paths ->
                paths.all { path ->
                    path.matches(Regex("[A-Za-z0-9_./-]+")) &&
                        !path.startsWith('/') && !path.startsWith('-') &&
                        path.split('/').none { it == ".." || ProtectedProjectPath.isProtected(it) }
                }
            }
        }

        fun categoriseCommand(command: String): PermissionCategory = when {
            isDangerousCommand(command) -> PermissionCategory.TERMINAL_COMMAND
            isPackageInstallCommand(command) -> PermissionCategory.PACKAGE_INSTALL
            else -> PermissionCategory.TERMINAL_COMMAND
        }

        fun canRemember(request: PermissionRequest): Boolean =
            request.category != PermissionCategory.FILE_DELETE &&
                request.category != PermissionCategory.PACKAGE_INSTALL &&
                request.category != PermissionCategory.TERMINAL_COMMAND &&
                (request.category != PermissionCategory.GIT_OPERATION ||
                    !isDangerousCommand(request.command ?: request.scopeKey))
    }
}

/** Safe default and hard per-tool gates that remain in force at every approval level. */
internal object ProjectSafetyDefaults {
    val mode = PermissionMode.FULL_ACCESS
    val packageInstallPolicy = PackageInstallPolicy.MODE_DEFAULT
    fun decide(request: PermissionRequest, selectedMode: PermissionMode = mode): PermissionDecision {
        if (request.category in setOf(PermissionCategory.BROWSER_ACTION, PermissionCategory.MCP_TOOL_CALL)) {
            return PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_RISKY)
        }
        return PermissionPolicy(selectedMode, packagePolicy = packageInstallPolicy).decide(request)
    }
}

/** Consumed by actual runtime guards, not the CLI's bypass switch. */
object RuntimePermissionMode {
    val mode: PermissionMode = ProjectSafetyDefaults.mode
    val packageInstallPolicy: PackageInstallPolicy = ProjectSafetyDefaults.packageInstallPolicy

    fun projectMode(savedModeId: String?): PermissionMode =
        PermissionMode.entries.firstOrNull { it.id == savedModeId } ?: mode
}

fun PermissionMode.toClaudeDefaultMode(): String = "default"
fun PermissionMode.allowsUnattendedRuntimeTools(): Boolean = false

/** Recognizable credential and privileged configuration paths are never routine project inputs. */
internal object ProtectedProjectPath {
    fun isProtected(part: String): Boolean = part.lowercase().let { name ->
        name in setOf(".git", ".claude", ".agents", ".codex", ".ssh", ".aws", ".kube",
            ".netrc", "netrc", ".npmrc", ".pypirc", "gradle.properties", "local.properties",
            "authorized_keys", "kubeconfig", "google-services.json", "googleservice-info.plist",
            "token.json", "tokens.json", "token.txt", "tokens.txt", "auth.json") ||
            name == ".env" || name.startsWith(".env.") || name == "env" || name.startsWith("env.") ||
            name.startsWith("id_rsa") || name.startsWith("id_ed25519") || name.startsWith("id_ecdsa") ||
            "secret" in name || "credential" in name || "service-account" in name ||
            listOf(".jks", ".keystore", ".pem", ".key", ".p12", ".pfx", ".kdbx").any(name::endsWith)
    }
}
